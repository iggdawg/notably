package com.vibes.notably

import android.animation.ObjectAnimator
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.animation.AnticipateInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.animation.doOnEnd
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.vibes.notably.data.NotablyRepository
import com.vibes.notably.notifications.GogglesNotificationHelper
import com.vibes.notably.ui.theme.NotablyTheme
import com.vibes.notably.worker.MediaStoreWatcher
import com.vibes.notably.worker.PhotoScanWorker

class MainActivity : ComponentActivity() {

  private lateinit var mediaStoreWatcher: MediaStoreWatcher
  private var requestedDiscoveryId by mutableStateOf<String?>(null)
  private var sharedImageUri by mutableStateOf<Uri?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    val splashScreen = installSplashScreen()
    super.onCreate(savedInstanceState)

    // Smooth Material 3 splash screen exit transition (zoom-lock + fade)
    splashScreen.setOnExitAnimationListener { splashScreenViewProvider ->
      val splashView = splashScreenViewProvider.view
      val iconView = splashScreenViewProvider.iconView

      val scaleX = ObjectAnimator.ofFloat(iconView, View.SCALE_X, 1f, 1.25f)
      val scaleY = ObjectAnimator.ofFloat(iconView, View.SCALE_Y, 1f, 1.25f)
      val fadeOut = ObjectAnimator.ofFloat(splashView, View.ALPHA, 1f, 0f)

      scaleX.duration = 260L
      scaleY.duration = 260L
      fadeOut.duration = 260L
      fadeOut.interpolator = AnticipateInterpolator(0.8f)

      fadeOut.doOnEnd { splashScreenViewProvider.remove() }
      scaleX.start()
      scaleY.start()
      fadeOut.start()
    }

    GogglesNotificationHelper.ensureChannel(this)
    val repo = NotablyRepository.getInstance(this)
    PhotoScanWorker.syncWorkerSchedule(this, repo.settings.value.autoScanNewPhotos)

    mediaStoreWatcher = MediaStoreWatcher(applicationContext)
    mediaStoreWatcher.startWatching()

    handleIncomingIntent(intent)

    enableEdgeToEdge()
    setContent {
      NotablyTheme {
        Surface(
          modifier = Modifier.fillMaxSize(),
          color = MaterialTheme.colorScheme.background,
        ) {
          MainNavigation(
            initialDiscoveryId = requestedDiscoveryId,
            sharedImageUri = sharedImageUri,
          )
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    handleIncomingIntent(intent)
  }

  private fun handleIncomingIntent(intent: Intent?) {
    if (intent == null) return
    val discoveryId = intent.getStringExtra(GogglesNotificationHelper.EXTRA_DISCOVERY_ID)
    if (!discoveryId.isNullOrBlank()) {
      requestedDiscoveryId = discoveryId
    }
    if (intent.action == Intent.ACTION_SEND && intent.type?.startsWith("image/") == true) {
      val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
      } else {
        @Suppress("DEPRECATION")
        intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
      }
      if (uri != null) {
        sharedImageUri = uri
      }
    }
  }

  override fun onDestroy() {
    super.onDestroy()
    if (::mediaStoreWatcher.isInitialized) {
      mediaStoreWatcher.stopWatching()
    }
  }
}
