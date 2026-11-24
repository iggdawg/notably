package com.vibes.notably.worker

import android.content.Context
import android.provider.MediaStore
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.vibes.notably.data.NotablyRepository
import kotlinx.coroutines.delay
import java.util.concurrent.TimeUnit

class PhotoScanWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

  override suspend fun doWork(): Result {
    val repo = NotablyRepository.getInstance(applicationContext)
    val settings = repo.settings.value
    if (!settings.autoScanNewPhotos) {
      return Result.success()
    }

    // Always re-arm the ContentUriTrigger so future camera shots continue waking Notably
    scheduleContentUriTrigger(applicationContext, replace = true)

    return try {
      var batchesRun = 0
      var hasMore = true
      while (hasMore && batchesRun < MAX_BATCHES_PER_WORKER_RUN && !isStopped) {
        val batch = repo.scanNewMediaStorePhotos(maxPhotosToScan = BATCH_SIZE)
        batchesRun++
        hasMore = batch.hasMorePending
        if (hasMore && !isStopped) {
          delay(400L)
        }
      }
      if (hasMore) {
        // More off-grid photos remain in the queue; schedule an immediate continuation run
        schedulePendingOfflineSync(applicationContext, replace = true)
      }
      Result.success()
    } catch (e: Exception) {
      // Ensure a NetworkType.CONNECTED catch-up job is queued to drain the offline backlog
      // as soon as cell/Wi-Fi coverage returns.
      schedulePendingOfflineSync(applicationContext, replace = false)
      if (tags.contains(TAG_PENDING_SYNC)) {
        Result.retry()
      } else {
        Result.success()
      }
    }
  }

  companion object {
    private const val URI_TRIGGER_WORK_NAME = "notably_mediastore_uri_trigger"
    private const val PENDING_SYNC_WORK_NAME = "notably_pending_offline_sync"
    private const val PERIODIC_WORK_NAME = "notably_periodic_photo_scan"
    private const val TAG_PENDING_SYNC = "tag_notably_pending_offline_sync"

    private const val BATCH_SIZE = 8
    private const val MAX_BATCHES_PER_WORKER_RUN = 5

    fun syncWorkerSchedule(context: Context, enabled: Boolean) {
      val workManager = WorkManager.getInstance(context)
      if (enabled) {
        scheduleContentUriTrigger(context, replace = false)
        schedulePeriodicFallback(context)
      } else {
        workManager.cancelUniqueWork(URI_TRIGGER_WORK_NAME)
        workManager.cancelUniqueWork(PENDING_SYNC_WORK_NAME)
        workManager.cancelUniqueWork(PERIODIC_WORK_NAME)
      }
    }

    fun scheduleContentUriTrigger(context: Context, replace: Boolean) {
      val constraints = Constraints.Builder()
        .addContentUriTrigger(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true)
        .setTriggerContentUpdateDelay(1500L, TimeUnit.MILLISECONDS)
        .setTriggerContentMaxDelay(10_000L, TimeUnit.MILLISECONDS)
        .build()

      val request = OneTimeWorkRequestBuilder<PhotoScanWorker>()
        .setConstraints(constraints)
        .build()

      WorkManager.getInstance(context).enqueueUniqueWork(
        URI_TRIGGER_WORK_NAME,
        if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
        request,
      )
    }

    /**
     * Schedules a network-constrained catch-up job that waits for cell or Wi-Fi connectivity
     * (`NetworkType.CONNECTED`) and then drains all photos taken while off-grid.
     */
    fun schedulePendingOfflineSync(context: Context, replace: Boolean = false) {
      val constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

      val request = OneTimeWorkRequestBuilder<PhotoScanWorker>()
        .setConstraints(constraints)
        .addTag(TAG_PENDING_SYNC)
        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15L, TimeUnit.SECONDS)
        .build()

      WorkManager.getInstance(context).enqueueUniqueWork(
        PENDING_SYNC_WORK_NAME,
        if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
        request,
      )
    }

    private fun schedulePeriodicFallback(context: Context) {
      val constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

      val periodicRequest = PeriodicWorkRequestBuilder<PhotoScanWorker>(
        15, TimeUnit.MINUTES
      )
        .setConstraints(constraints)
        .build()

      WorkManager.getInstance(context).enqueueUniquePeriodicWork(
        PERIODIC_WORK_NAME,
        ExistingPeriodicWorkPolicy.KEEP,
        periodicRequest,
      )
    }
  }
}
