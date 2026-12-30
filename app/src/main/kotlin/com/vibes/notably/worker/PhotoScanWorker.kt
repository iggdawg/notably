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
import kotlinx.coroutines.CancellationException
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

    val isUriTrigger = tags.contains(TAG_URI_TRIGGER)
    val isPendingSync = tags.contains(TAG_PENDING_SYNC)
    val triggerLabel = when {
      isUriTrigger -> "Photo Trigger"
      isPendingSync -> "Offline Catch-Up"
      tags.contains(TAG_IN_FLIGHT_FOLLOWUP) -> "Camera Finalize Check"
      tags.contains(TAG_PERIODIC) -> "Periodic Check"
      else -> "Background Worker"
    }

    return try {
      var totalScanned = 0
      var totalNotable = 0
      var batchesRun = 0
      var hasMore = true
      var hasInFlight = false
      var inFlightWaits = 0

      while ((hasMore || (hasInFlight && inFlightWaits < 2)) &&
        batchesRun < MAX_BATCHES_PER_WORKER_RUN &&
        !isStopped
      ) {
        val batch = repo.scanNewMediaStorePhotos(maxPhotosToScan = BATCH_SIZE)
        totalScanned += batch.scannedCount
        totalNotable += batch.notableCount
        hasMore = batch.hasMorePending
        hasInFlight = batch.hasInFlightCameraPhotos
        batchesRun++

        if (hasMore && !isStopped) {
          delay(400L)
        } else if (hasInFlight && !isStopped && inFlightWaits < 2) {
          // Camera app is still finalizing HDR+ JPEG (IS_PENDING = 1); wait briefly and re-check
          inFlightWaits++
          delay(3500L)
        }
      }

      if (hasMore) {
        // More off-grid photos remain in the queue; chain an immediate continuation run
        // using APPEND_OR_REPLACE when called from inside the pending-sync worker itself
        // so we never cancel our own running coroutine.
        schedulePendingOfflineSync(
          context = applicationContext,
          policy = if (isPendingSync) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE,
        )
      } else if (hasInFlight) {
        scheduleInFlightFollowUp(applicationContext)
      }

      val summary = when {
        totalScanned > 0 -> "Scanned $totalScanned photo(s) • $totalNotable notable"
        hasInFlight -> "Waiting for camera to finish saving photo"
        else -> "Checked gallery • 0 new photos"
      }
      repo.recordBackgroundSyncEvent(trigger = triggerLabel, summary = summary)

      rearmContentUriTrigger(
        context = applicationContext,
        fromUriTriggerWorker = isUriTrigger,
      )
      Result.success()
    } catch (e: CancellationException) {
      // Never swallow coroutine cancellation; let WorkManager handle it cleanly.
      throw e
    } catch (e: Exception) {
      repo.recordBackgroundSyncEvent(
        trigger = triggerLabel,
        summary = "Deferred for retry (${e.message?.take(60) ?: "network unavailable"})",
      )
      rearmContentUriTrigger(
        context = applicationContext,
        fromUriTriggerWorker = isUriTrigger,
      )
      if (isPendingSync) {
        Result.retry()
      } else {
        schedulePendingOfflineSync(applicationContext, policy = ExistingWorkPolicy.KEEP)
        Result.success()
      }
    }
  }

  companion object {
    private const val URI_TRIGGER_WORK_NAME = "notably_mediastore_uri_trigger"
    private const val PENDING_SYNC_WORK_NAME = "notably_pending_offline_sync"
    private const val IN_FLIGHT_WORK_NAME = "notably_in_flight_camera_followup"
    private const val PERIODIC_WORK_NAME = "notably_periodic_photo_scan"

    private const val TAG_URI_TRIGGER = "tag_notably_uri_trigger"
    private const val TAG_PENDING_SYNC = "tag_notably_pending_offline_sync"
    private const val TAG_IN_FLIGHT_FOLLOWUP = "tag_notably_in_flight_followup"
    private const val TAG_PERIODIC = "tag_notably_periodic_scan"

    private const val BATCH_SIZE = 8
    private const val MAX_BATCHES_PER_WORKER_RUN = 5

    fun syncWorkerSchedule(context: Context, enabled: Boolean) {
      val workManager = WorkManager.getInstance(context)
      if (enabled) {
        scheduleContentUriTrigger(context, policy = ExistingWorkPolicy.KEEP)
        schedulePeriodicFallback(context)
      } else {
        workManager.cancelUniqueWork(URI_TRIGGER_WORK_NAME)
        workManager.cancelUniqueWork(PENDING_SYNC_WORK_NAME)
        workManager.cancelUniqueWork(IN_FLIGHT_WORK_NAME)
        workManager.cancelUniqueWork(PERIODIC_WORK_NAME)
      }
    }

    /**
     * Re-arms the MediaStore ContentUriTrigger safely:
     * - When called from inside the currently running URI trigger worker itself, uses
     *   [ExistingWorkPolicy.APPEND_OR_REPLACE] so the next trigger queues immediately after
     *   this run completes WITHOUT cancelling the active worker.
     * - Otherwise uses [ExistingWorkPolicy.KEEP] so an already-armed trigger isn't reset.
     */
    private fun rearmContentUriTrigger(context: Context, fromUriTriggerWorker: Boolean) {
      val policy = if (fromUriTriggerWorker) {
        ExistingWorkPolicy.APPEND_OR_REPLACE
      } else {
        ExistingWorkPolicy.KEEP
      }
      scheduleContentUriTrigger(context, policy = policy)
    }

    fun scheduleContentUriTrigger(
      context: Context,
      policy: ExistingWorkPolicy = ExistingWorkPolicy.KEEP,
    ) {
      val constraints = Constraints.Builder()
        .addContentUriTrigger(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true)
        .setTriggerContentUpdateDelay(3000L, TimeUnit.MILLISECONDS)
        .setTriggerContentMaxDelay(15_000L, TimeUnit.MILLISECONDS)
        .build()

      val request = OneTimeWorkRequestBuilder<PhotoScanWorker>()
        .setConstraints(constraints)
        .addTag(TAG_URI_TRIGGER)
        .build()

      WorkManager.getInstance(context).enqueueUniqueWork(
        URI_TRIGGER_WORK_NAME,
        policy,
        request,
      )
    }

    /**
     * Schedules a network-constrained catch-up job that waits for cell or Wi-Fi connectivity
     * (`NetworkType.CONNECTED`) and then drains all photos taken while off-grid.
     */
    fun schedulePendingOfflineSync(
      context: Context,
      replace: Boolean = false,
      policy: ExistingWorkPolicy = if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
    ) {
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
        policy,
        request,
      )
    }

    private fun scheduleInFlightFollowUp(context: Context) {
      val request = OneTimeWorkRequestBuilder<PhotoScanWorker>()
        .setInitialDelay(12L, TimeUnit.SECONDS)
        .addTag(TAG_IN_FLIGHT_FOLLOWUP)
        .build()

      WorkManager.getInstance(context).enqueueUniqueWork(
        IN_FLIGHT_WORK_NAME,
        ExistingWorkPolicy.REPLACE,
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
        .addTag(TAG_PERIODIC)
        .build()

      WorkManager.getInstance(context).enqueueUniquePeriodicWork(
        PERIODIC_WORK_NAME,
        ExistingPeriodicWorkPolicy.KEEP,
        periodicRequest,
      )
    }
  }
}
