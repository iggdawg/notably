package com.vibes.notably.model

import kotlinx.serialization.Serializable

@Serializable
enum class NotableCategory(
  val label: String,
  val badgeEmoji: String,
  val description: String,
) {
  PERSON(
    label = "Notable Person",
    badgeEmoji = "👤",
    description = "Public figures, historical icons, artists, scientists & leaders",
  ),
  PLACE(
    label = "Notable Place",
    badgeEmoji = "🏛️",
    description = "Landmarks, monuments, architecture, national parks & historic sites",
  ),
  THING(
    label = "Notable Thing",
    badgeEmoji = "🎨",
    description = "Artworks, artifacts, books, classic vehicles, plaques & rare species",
  ),
  NONE(
    label = "Everyday Photo",
    badgeEmoji = "📷",
    description = "Ordinary scene with no notable person, place, or thing detected",
  );

  companion object {
    fun fromString(value: String?): NotableCategory {
      return when (value?.trim()?.uppercase()) {
        "PERSON", "PEOPLE", "HUMAN", "CELEBRITY", "HISTORICAL_FIGURE" -> PERSON
        "PLACE", "LANDMARK", "LOCATION", "MONUMENT", "BUILDING", "ARCHITECTURE" -> PLACE
        "THING", "OBJECT", "ARTWORK", "PAINTING", "ARTIFACT", "PRODUCT", "BOOK", "VEHICLE" -> THING
        else -> NONE
      }
    }
  }
}

/**
 * Normalized bounding box in 0..1000 coordinates (standard Gemini vision detection scale).
 */
@Serializable
data class NormalizedBoundingBox(
  val ymin: Int,
  val xmin: Int,
  val ymax: Int,
  val xmax: Int,
  val label: String = "",
) {
  fun clamped(): NormalizedBoundingBox = NormalizedBoundingBox(
    ymin = ymin.coerceIn(0, 950),
    xmin = xmin.coerceIn(0, 950),
    ymax = ymax.coerceIn((ymin + 50).coerceAtMost(1000), 1000),
    xmax = xmax.coerceIn((xmin + 50).coerceAtMost(1000), 1000),
    label = label,
  )
}

@Serializable
data class NotableAnalysisResult(
  val isNotable: Boolean,
  val category: NotableCategory,
  val subcategory: String,
  val title: String,
  val subtitle: String,
  val notabilityScore: Int,
  val summary: String,
  val funFacts: List<String> = emptyList(),
  val boundingBox: NormalizedBoundingBox? = null,
  val wikipediaUrl: String? = null,
  val wikipediaExtract: String? = null,
  val locationName: String? = null,
  val analysisSource: String = "Gemini 3.5 Flash-Lite",
)

@Serializable
data class ScannedPhotoRecord(
  val id: String,
  val mediaUri: String,
  val displayName: String,
  val dateTakenMillis: Long,
  val scannedAtMillis: Long,
  val latitude: Double? = null,
  val longitude: Double? = null,
  val analysis: NotableAnalysisResult,
  val notified: Boolean = false,
  val demoSampleId: String? = null,
  val sourceMediaUri: String? = null,
)

data class ScanBatchResult(
  val scannedCount: Int,
  val notableCount: Int,
  val hasMorePending: Boolean,
  val pendingRemainingCount: Int = 0,
  val hasInFlightCameraPhotos: Boolean = false,
)

@Serializable
data class BackgroundSyncStatus(
  val lastRunMillis: Long = 0L,
  val lastTrigger: String = "",
  val lastSummary: String = "",
)

@Serializable
data class AppSettings(
  val geminiApiKey: String = "",
  val geminiModel: String = "gemini-3.5-flash-lite",
  val autoScanNewPhotos: Boolean = true,
  val persistentBackgroundWatcher: Boolean = false,
  val cameraFolderOnly: Boolean = false,
  val notifyPeople: Boolean = true,
  val notifyPlaces: Boolean = true,
  val notifyThings: Boolean = true,
  val minNotabilityScore: Int = 60,
  val drawReticleInNotification: Boolean = true,
) {
  fun shouldNotifyFor(result: NotableAnalysisResult): Boolean {
    if (!result.isNotable) return false
    if (result.notabilityScore < minNotabilityScore) return false
    return when (result.category) {
      NotableCategory.PERSON -> notifyPeople
      NotableCategory.PLACE -> notifyPlaces
      NotableCategory.THING -> notifyThings
      NotableCategory.NONE -> false
    }
  }
}

data class PhotoCacheStats(
  val fileCount: Int = 0,
  val totalBytes: Long = 0L,
  val cacheDirPath: String = "",
) {
  val formattedSize: String
    get() = formatByteSize(totalBytes)
}

fun formatByteSize(bytes: Long): String {
  val safeBytes = bytes.coerceAtLeast(0L)
  return when {
    safeBytes < 1024L -> "$safeBytes B"
    safeBytes < 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f KB", safeBytes / 1024.0)
    safeBytes < 1024L * 1024L * 1024L ->
      String.format(java.util.Locale.US, "%.2f MB", safeBytes / (1024.0 * 1024.0))
    else -> String.format(java.util.Locale.US, "%.2f GB", safeBytes / (1024.0 * 1024.0 * 1024.0))
  }
}
