package com.vibes.notably.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.vibes.notably.MainActivity
import com.vibes.notably.R
import com.vibes.notably.data.NotablyRepository

/**
 * Optional low-priority Foreground Service ("Always-On Background Watcher") that keeps
 * [MediaStoreWatcher] running continuously in the background, bypassing OEM Doze /
 * App Standby throttling so newly snapped photos are detected within seconds even hours
 * after closing the app.
 */
class PhotoWatcherService : Service() {

  private lateinit var watcher: MediaStoreWatcher

  override fun onCreate() {
    super.onCreate()
    watcher = MediaStoreWatcher(applicationContext, triggerLabel = "Always-On Service")
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val repo = NotablyRepository.getInstance(applicationContext)
    val settings = repo.settings.value
    if (!settings.autoScanNewPhotos || !settings.persistentBackgroundWatcher) {
      stopSelf()
      return START_NOT_STICKY
    }

    ensureWatcherChannel(this)
    val notification = buildWatcherNotification(this)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      ServiceCompat.startForeground(
        this,
        WATCHER_NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
      )
    } else {
      startForeground(WATCHER_NOTIFICATION_ID, notification)
    }

    watcher.startWatching()
    return START_STICKY
  }

  override fun onDestroy() {
    if (::watcher.isInitialized) {
      watcher.stopWatching()
    }
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  companion object {
    private const val WATCHER_CHANNEL_ID = "notably_background_watcher_status"
    private const val WATCHER_NOTIFICATION_ID = 42001

    fun syncServiceState(context: Context, shouldRun: Boolean): Boolean {
      val appCtx = context.applicationContext
      return if (shouldRun) {
        runCatching {
          ContextCompat.startForegroundService(appCtx, Intent(appCtx, PhotoWatcherService::class.java))
          true
        }.getOrDefault(false)
      } else {
        runCatching {
          appCtx.stopService(Intent(appCtx, PhotoWatcherService::class.java))
        }
        true
      }
    }

    private fun ensureWatcherChannel(context: Context) {
      val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      if (manager.getNotificationChannel(WATCHER_CHANNEL_ID) == null) {
        val channel = NotificationChannel(
          WATCHER_CHANNEL_ID,
          "Background Photo Watcher",
          NotificationManager.IMPORTANCE_LOW,
        ).apply {
          description = "Silent status indicator while Notably's always-on camera monitor is active."
          setShowBadge(false)
          enableVibration(false)
          enableLights(false)
        }
        manager.createNotificationChannel(channel)
      }
    }

    private fun buildWatcherNotification(context: Context) =
      NotificationCompat.Builder(context, WATCHER_CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_stat_notably)
        .setContentTitle("Notably is watching for new photos")
        .setContentText("New camera shots are analyzed automatically in the background")
        .setOngoing(true)
        .setSilent(true)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        .setContentIntent(
          PendingIntent.getActivity(
            context,
            WATCHER_NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).apply {
              flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
          )
        )
        .build()
  }
}
