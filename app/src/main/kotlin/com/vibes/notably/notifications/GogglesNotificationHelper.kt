package com.vibes.notably.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.vibes.notably.MainActivity
import com.vibes.notably.R
import com.vibes.notably.data.DemoPhotoGenerator
import com.vibes.notably.data.NotableAnalyzer
import com.vibes.notably.model.ScannedPhotoRecord

object GogglesNotificationHelper {

  const val CHANNEL_ID = "notably_goggles_discoveries"
  const val EXTRA_DISCOVERY_ID = "extra_discovery_id"

  fun ensureChannel(context: Context) {
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val existing = manager.getNotificationChannel(CHANNEL_ID)
    if (existing == null) {
      val channel = NotificationChannel(
        CHANNEL_ID,
        "Notable Photo Discoveries",
        NotificationManager.IMPORTANCE_HIGH,
      ).apply {
        description =
          "Pops up with the photo and details whenever a new picture contains a notable person, place, or thing."
        enableVibration(true)
        enableLights(true)
      }
      manager.createNotificationChannel(channel)
    }
  }

  fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS
      ) == PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  /**
   * Posts a rich Google Goggles-style BigPicture notification with the photo, cropped subject thumbnail,
   * bounding-box reticle, and information about the notable person, place, or thing.
   */
  fun postDiscoveryNotification(
    context: Context,
    record: ScannedPhotoRecord,
    drawReticle: Boolean = true,
  ): Boolean {
    ensureChannel(context)
    if (!hasNotificationPermission(context)) {
      return false
    }

    val analysis = record.analysis
    val rawBitmap = NotableAnalyzer.loadDownscaledBitmap(context, record.mediaUri, maxDimension = 960)
      ?: record.demoSampleId?.let { DemoPhotoGenerator.renderSampleBitmap(it, 960, 720) }
      ?: DemoPhotoGenerator.renderSampleBitmap("eiffel_tower", 960, 720)

    val bigPictureBitmap = if (drawReticle && analysis.boundingBox != null) {
      DemoPhotoGenerator.drawGogglesReticleOverlay(
        source = rawBitmap,
        box = analysis.boundingBox,
        title = analysis.title,
        category = analysis.category,
      )
    } else {
      rawBitmap
    }

    val subjectCropBitmap = DemoPhotoGenerator.cropBoundingBoxThumbnail(
      source = rawBitmap,
      box = analysis.boundingBox,
    )

    val notificationId = record.id.hashCode()

    val openIntent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      putExtra(EXTRA_DISCOVERY_ID, record.id)
    }
    val contentPendingIntent = PendingIntent.getActivity(
      context,
      notificationId,
      openIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val titleText = "${analysis.category.badgeEmoji} ${analysis.category.label}: ${analysis.title}"
    val shortSnippet = buildString {
      if (analysis.subtitle.isNotBlank()) {
        append(analysis.subtitle)
        append(" • ")
      }
      append(analysis.summary)
    }

    val style = NotificationCompat.BigPictureStyle()
      .bigPicture(bigPictureBitmap)
      .bigLargeIcon(null as Bitmap?)
      .setBigContentTitle("${analysis.category.badgeEmoji} ${analysis.title} (${analysis.notabilityScore}% Match)")
      .setSummaryText(analysis.summary)

    val builder = NotificationCompat.Builder(context, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_stat_notably)
      .setContentTitle(titleText)
      .setContentText(shortSnippet)
      .setSubText(analysis.subcategory)
      .setLargeIcon(subjectCropBitmap)
      .setStyle(style)
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
      .setAutoCancel(true)
      .setContentIntent(contentPendingIntent)
      .addAction(
        android.R.drawable.ic_menu_info_details,
        "Explore Details",
        contentPendingIntent,
      )

    if (!analysis.wikipediaUrl.isNullOrBlank()) {
      val wikiIntent = Intent(Intent.ACTION_VIEW, Uri.parse(analysis.wikipediaUrl))
      val wikiPending = PendingIntent.getActivity(
        context,
        notificationId + 1,
        wikiIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
      builder.addAction(
        android.R.drawable.ic_menu_compass,
        "Wikipedia",
        wikiPending,
      )
    }

    val shareText = buildString {
      append("${analysis.category.badgeEmoji} Spotted with Notably: ${analysis.title}\n")
      if (analysis.subtitle.isNotBlank()) append("${analysis.subtitle}\n")
      append("\n${analysis.summary}\n")
      if (!analysis.wikipediaUrl.isNullOrBlank()) {
        append("\nLearn more: ${analysis.wikipediaUrl}")
      }
    }
    val shareIntent = Intent.createChooser(
      Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Notable Discovery: ${analysis.title}")
        putExtra(Intent.EXTRA_TEXT, shareText)
      },
      "Share Discovery"
    ).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }
    val sharePending = PendingIntent.getActivity(
      context,
      notificationId + 2,
      shareIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    builder.addAction(
      android.R.drawable.ic_menu_share,
      "Share",
      sharePending,
    )

    return runCatching {
      NotificationManagerCompat.from(context).notify(notificationId, builder.build())
      true
    }.getOrDefault(false)
  }
}
