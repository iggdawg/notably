package com.vibes.notably.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.vibes.notably.data.NotablyRepository

class BootCompletedReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent?) {
    if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
      val repo = NotablyRepository.getInstance(context)
      val settings = repo.settings.value
      PhotoScanWorker.syncWorkerSchedule(context, settings.autoScanNewPhotos)
      PhotoWatcherService.syncServiceState(
        context,
        shouldRun = settings.autoScanNewPhotos && settings.persistentBackgroundWatcher,
      )
    }
  }
}
