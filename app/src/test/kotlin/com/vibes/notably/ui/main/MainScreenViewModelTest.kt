package com.vibes.notably.ui.main

import com.vibes.notably.data.DemoPhotoGenerator
import com.vibes.notably.data.NotableAnalyzer
import com.vibes.notably.model.AppSettings
import com.vibes.notably.model.BackgroundSyncStatus
import com.vibes.notably.model.NormalizedBoundingBox
import com.vibes.notably.model.NotableAnalysisResult
import com.vibes.notably.model.NotableCategory
import com.vibes.notably.model.PhotoCacheStats
import com.vibes.notably.model.ScanBatchResult
import com.vibes.notably.model.ScannedPhotoRecord
import com.vibes.notably.model.formatByteSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MainScreenViewModelTest {

  @Test
  fun shouldNotifyFor_notablePlaceAboveThreshold_returnsTrue() {
    val settings = AppSettings(
      notifyPlaces = true,
      minNotabilityScore = 60,
    )
    val eiffel = DemoPhotoGenerator.findBySampleId("eiffel_tower")!!.result
    assertTrue(settings.shouldNotifyFor(eiffel))
  }

  @Test
  fun shouldNotifyFor_mundanePhoto_returnsFalse() {
    val settings = AppSettings(minNotabilityScore = 50)
    val mundane = DemoPhotoGenerator.findBySampleId("mundane_desk")!!.result
    assertFalse(settings.shouldNotifyFor(mundane))
  }

  @Test
  fun shouldNotifyFor_disabledCategory_returnsFalse() {
    val settings = AppSettings(
      notifyPeople = false,
      notifyPlaces = true,
      notifyThings = true,
      minNotabilityScore = 60,
    )
    val einstein = DemoPhotoGenerator.findBySampleId("albert_einstein")!!.result
    assertEquals(NotableCategory.PERSON, einstein.category)
    assertFalse(settings.shouldNotifyFor(einstein))
  }

  @Test
  fun shouldNotifyFor_belowScoreThreshold_returnsFalse() {
    val settings = AppSettings(minNotabilityScore = 85)
    val lowConfidence = NotableAnalysisResult(
      isNotable = true,
      category = NotableCategory.THING,
      subcategory = "Statue",
      title = "Local Park Statue",
      subtitle = "City Park",
      notabilityScore = 65,
      summary = "A local park statue.",
    )
    assertFalse(settings.shouldNotifyFor(lowConfidence))
  }

  @Test
  fun boundingBox_clamped_keepsValidCoordinates() {
    val box = NormalizedBoundingBox(ymin = -20, xmin = 100, ymax = 1200, xmax = 800, label = "Test")
    val clamped = box.clamped()
    assertEquals(0, clamped.ymin)
    assertEquals(100, clamped.xmin)
    assertEquals(1000, clamped.ymax)
    assertEquals(800, clamped.xmax)
  }

  @Test
  fun demoPhotoGenerator_matchesSampleByDisplayName() {
    val match = DemoPhotoGenerator.matchByDisplayName("IMG_GOGGLES_MONALISA_12345.jpg")
    assertNotNull(match)
    assertEquals("mona_lisa", match?.id)
    assertEquals(NotableCategory.THING, match?.result?.category)
  }

  @Test
  fun formatByteSize_formatsBytesKbMbGbAccurately() {
    assertEquals("0 B", formatByteSize(0L))
    assertEquals("512 B", formatByteSize(512L))
    assertEquals("1.5 KB", formatByteSize(1536L))
    assertEquals("2.50 MB", formatByteSize(2L * 1024L * 1024L + 512L * 1024L))
    assertEquals("1.00 GB", formatByteSize(1024L * 1024L * 1024L))
  }

  @Test
  fun photoCacheStats_formattedSizeUsesByteFormatter() {
    val stats = PhotoCacheStats(fileCount = 3, totalBytes = 204_800L, cacheDirPath = "/tmp/scanned_photos")
    assertEquals("200.0 KB", stats.formattedSize)
  }

  @Test
  fun thinkingLevelForModel_usesMediumForHeliumAndNeonAndNullOtherwise() {
    assertEquals("medium", NotableAnalyzer.thinkingLevelForModel("gemini-helium"))
    assertEquals("medium", NotableAnalyzer.thinkingLevelForModel("gemini-4-neon"))
    assertEquals(null, NotableAnalyzer.thinkingLevelForModel("gemini-3.5-flash-lite"))
    assertEquals(null, NotableAnalyzer.thinkingLevelForModel("gemini-3.8-flash"))
  }

  @Test
  fun scanBatchResult_tracksRemainingOfflineBacklogAndSourceUri() {
    val batch = ScanBatchResult(
      scannedCount = 8,
      notableCount = 2,
      hasMorePending = true,
      pendingRemainingCount = 14,
    )
    assertTrue(batch.hasMorePending)
    assertEquals(14, batch.pendingRemainingCount)

    val eiffel = DemoPhotoGenerator.findBySampleId("eiffel_tower")!!.result
    val record = ScannedPhotoRecord(
      id = "rec_1",
      mediaUri = "file:///data/user/0/com.vibes.notably/files/scanned_photos/rec_1.jpg",
      displayName = "PXL_20261123_120000.jpg",
      dateTakenMillis = 1000L,
      scannedAtMillis = 2000L,
      analysis = eiffel,
      sourceMediaUri = "content://media/external/images/media/42",
    )
    assertEquals("content://media/external/images/media/42", record.sourceMediaUri)
  }

  @Test
  fun backgroundSyncStatus_andInFlightPendingFlag_preserveDefaults() {
    val batch = ScanBatchResult(
      scannedCount = 0,
      notableCount = 0,
      hasMorePending = false,
      hasInFlightCameraPhotos = true,
    )
    assertTrue(batch.hasInFlightCameraPhotos)
    assertFalse(AppSettings().persistentBackgroundWatcher)

    val status = BackgroundSyncStatus(
      lastRunMillis = 1_700_000_000_000L,
      lastTrigger = "Photo Trigger",
      lastSummary = "Scanned 1 photo(s) • 1 notable",
    )
    assertEquals("Photo Trigger", status.lastTrigger)
  }
}
