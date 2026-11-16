package com.vibes.notably.ui.main

import com.vibes.notably.data.DemoPhotoGenerator
import com.vibes.notably.model.AppSettings
import com.vibes.notably.model.NormalizedBoundingBox
import com.vibes.notably.model.NotableAnalysisResult
import com.vibes.notably.model.NotableCategory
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
}
