package com.vibes.notably

import android.app.Application
import com.vibes.notably.data.NotablyRepository
import com.vibes.notably.notifications.GogglesNotificationHelper
import com.vibes.notably.worker.MediaStoreWatcher
import com.vibes.notably.worker.PhotoScanWorker

class NotablyApplication : Application() {

  private lateinit var processMediaStoreWatcher: MediaStoreWatcher

  override fun onCreate() {
    super.onCreate()
    GogglesNotificationHelper.ensureChannel(this)
    val repo = NotablyRepository.getInstance(this)
    PhotoScanWorker.syncWorkerSchedule(this, repo.settings.value.autoScanNewPhotos)

    // Keep live MediaStore + Network observer active for the entire lifetime of the app process
    // (not torn down when MainActivity closes).
    processMediaStoreWatcher = MediaStoreWatcher(applicationContext, triggerLabel = "Live Watcher")
    processMediaStoreWatcher.startWatching()
  }
}
