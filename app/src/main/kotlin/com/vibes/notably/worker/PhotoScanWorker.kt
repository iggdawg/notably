package com.vibes.notably.worker

import android.content.Context
import android.provider.MediaStore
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

    return try {
      repo.scanNewMediaStorePhotos(maxPhotosToScan = 4)
      // Re-arm the ContentUriTrigger so future camera photos continue triggering background scans
      scheduleContentUriTrigger(applicationContext, replace = true)
      Result.success()
    } catch (e: Exception) {
      scheduleContentUriTrigger(applicationContext, replace = true)
      Result.retry()
    }
  }

  companion object {
    private const val URI_TRIGGER_WORK_NAME = "notably_mediastore_uri_trigger"
    private const val PERIODIC_WORK_NAME = "notably_periodic_photo_scan"

    fun syncWorkerSchedule(context: Context, enabled: Boolean) {
      val workManager = WorkManager.getInstance(context)
      if (enabled) {
        scheduleContentUriTrigger(context, replace = false)
        schedulePeriodicFallback(context)
      } else {
        workManager.cancelUniqueWork(URI_TRIGGER_WORK_NAME)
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
