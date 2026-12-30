package com.vibes.notably.worker

import android.content.Context
import android.database.ContentObserver
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.vibes.notably.data.NotablyRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Live ContentObserver on MediaStore.Images.Media.EXTERNAL_CONTENT_URI + NetworkCallback
 * for near-instant Google Goggles detection when a new photo is taken or when cell/Wi-Fi
 * coverage returns after taking photos off-grid.
 */
class MediaStoreWatcher(
  private val appContext: Context,
  private val triggerLabel: String = "Live Watcher",
) {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var debounceJob: Job? = null
  private var isRegistered = false
  private var isNetworkCallbackRegistered = false

  private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
    override fun onChange(selfChange: Boolean, uri: Uri?) {
      super.onChange(selfChange, uri)
      triggerDebouncedSync(delayMs = 2000L)
    }
  }

  private val networkCallback = object : ConnectivityManager.NetworkCallback() {
    override fun onAvailable(network: Network) {
      super.onAvailable(network)
      // When cell or Wi-Fi coverage returns, automatically drain any queued off-grid photos
      triggerDebouncedSync(delayMs = 2000L)
    }
  }

  private fun triggerDebouncedSync(delayMs: Long) {
    val repo = NotablyRepository.getInstance(appContext)
    if (!repo.settings.value.autoScanNewPhotos) return

    debounceJob?.cancel()
    debounceJob = scope.launch {
      delay(delayMs)
      try {
        var totalScanned = 0
        var totalNotable = 0
        var hasMore = true
        var hasInFlight = false
        var inFlightWaits = 0
        var batches = 0

        while ((hasMore || (hasInFlight && inFlightWaits < 2)) && batches < 4) {
          val result = repo.scanNewMediaStorePhotos(maxPhotosToScan = 6)
          totalScanned += result.scannedCount
          totalNotable += result.notableCount
          hasMore = result.hasMorePending
          hasInFlight = result.hasInFlightCameraPhotos
          batches++
          if (hasMore) {
            delay(400L)
          } else if (hasInFlight && inFlightWaits < 2) {
            inFlightWaits++
            delay(3500L)
          }
        }
        if (totalScanned > 0) {
          repo.recordBackgroundSyncEvent(
            trigger = triggerLabel,
            summary = "Scanned $totalScanned photo(s) • $totalNotable notable",
          )
        }
        if (hasMore) {
          PhotoScanWorker.schedulePendingOfflineSync(appContext, replace = true)
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        repo.recordBackgroundSyncEvent(
          trigger = triggerLabel,
          summary = "Deferred for retry (${e.message?.take(60) ?: "network unavailable"})",
        )
        PhotoScanWorker.schedulePendingOfflineSync(appContext, replace = false)
      }
    }
  }

  fun startWatching() {
    if (!isRegistered) {
      runCatching {
        appContext.contentResolver.registerContentObserver(
          MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
          true,
          observer,
        )
        isRegistered = true
      }
    }
    if (!isNetworkCallbackRegistered) {
      runCatching {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val request = NetworkRequest.Builder()
          .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
          .build()
        cm?.registerNetworkCallback(request, networkCallback)
        isNetworkCallbackRegistered = true
      }
    }
  }

  fun stopWatching() {
    debounceJob?.cancel()
    if (isRegistered) {
      runCatching {
        appContext.contentResolver.unregisterContentObserver(observer)
      }
      isRegistered = false
    }
    if (isNetworkCallbackRegistered) {
      runCatching {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        cm?.unregisterNetworkCallback(networkCallback)
      }
      isNetworkCallbackRegistered = false
    }
  }
}
