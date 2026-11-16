package com.vibes.notably.worker

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.vibes.notably.data.NotablyRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Live ContentObserver on MediaStore.Images.Media.EXTERNAL_CONTENT_URI for near-instant
 * Google Goggles detection within ~1 second whenever a new photo is taken or saved to gallery.
 */
class MediaStoreWatcher(private val appContext: Context) {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var debounceJob: Job? = null
  private var isRegistered = false

  private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
    override fun onChange(selfChange: Boolean, uri: Uri?) {
      super.onChange(selfChange, uri)
      val repo = NotablyRepository.getInstance(appContext)
      if (!repo.settings.value.autoScanNewPhotos) return

      debounceJob?.cancel()
      debounceJob = scope.launch {
        // Wait briefly for camera app to finish flushing JPEG & EXIF data (IS_PENDING -> 0)
        delay(1200L)
        repo.scanNewMediaStorePhotos(maxPhotosToScan = 2)
      }
    }
  }

  fun startWatching() {
    if (isRegistered) return
    runCatching {
      appContext.contentResolver.registerContentObserver(
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
        true,
        observer,
      )
      isRegistered = true
    }
  }

  fun stopWatching() {
    if (!isRegistered) return
    runCatching {
      appContext.contentResolver.unregisterContentObserver(observer)
    }
    isRegistered = false
  }
}
