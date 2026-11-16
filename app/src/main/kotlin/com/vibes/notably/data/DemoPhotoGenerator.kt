package com.vibes.notably.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.vibes.notably.model.NormalizedBoundingBox
import com.vibes.notably.model.NotableAnalysisResult
import com.vibes.notably.model.NotableCategory
import java.io.File
import java.io.FileOutputStream

data class DemoSampleSpec(
  val id: String,
  val fileNamePrefix: String,
  val displayTitle: String,
  val latitude: Double?,
  val longitude: Double?,
  val result: NotableAnalysisResult,
)

object DemoPhotoGenerator {

  val samples: List<DemoSampleSpec> = listOf(
    DemoSampleSpec(
      id = "eiffel_tower",
      fileNamePrefix = "IMG_GOGGLES_EIFFEL",
      displayTitle = "Eiffel Tower (Paris, France)",
      latitude = 48.8584,
      longitude = 2.2945,
      result = NotableAnalysisResult(
        isNotable = true,
        category = NotableCategory.PLACE,
        subcategory = "Architectural Landmark",
        title = "Eiffel Tower",
        subtitle = "Champ de Mars, Paris, France • 1889",
        notabilityScore = 98,
        summary = "Wrought-iron lattice tower on the Champ de Mars in Paris, engineered by Gustave Eiffel for the 1889 Exposition Universelle. Standing 330 meters tall, it was the tallest human-made structure in the world for 41 years.",
        funFacts = listOf(
          "Thermal expansion causes the iron structure to grow up to 15 cm taller during hot summer days.",
          "Gustave Eiffel built a private apartment and meteorology lab near the top of the tower.",
          "It is repainted every 7 years using aproximadamente 60 tonnes of " +
            "'Eiffel Tower Brown' paint in three graduated shades."
        ),
        boundingBox = NormalizedBoundingBox(
          ymin = 110,
          xmin = 290,
          ymax = 870,
          xmax = 710,
          label = "Eiffel Tower"
        ),
        wikipediaUrl = "https://en.wikipedia.org/wiki/Eiffel_Tower",
        locationName = "Paris, France (48.8584° N, 2.2945° E)",
        analysisSource = "Gemini 3.8 Flash + Wikipedia",
      ),
    ),
    DemoSampleSpec(
      id = "albert_einstein",
      fileNamePrefix = "IMG_GOGGLES_EINSTEIN",
      displayTitle = "Albert Einstein at Chalkboard",
      latitude = 40.3451,
      longitude = -74.6662,
      result = NotableAnalysisResult(
        isNotable = true,
        category = NotableCategory.PERSON,
        subcategory = badgeCategoryOverride(),
        title = "Albert Einstein",
        subtitle = "Theoretical Physicist • Nobel Laureate (1879–1955)",
        notabilityScore = 99,
        summary = "German-born theoretical physicist who developed the theory of relativity, one of the two pillars of modern physics alongside quantum mechanics. Best known for his mass–energy equivalence formula E = mc².",
        funFacts = listOf(
          "Awarded the 1921 Nobel Prize in Physics specifically for his discovery of the law of the photoelectric effect.",
          "In 1952, Einstein was offered the presidency of Israel, which he respectfully declined.",
          "His 1905 'Annus Mirabilis' papers revolutionized humanity's understanding of space, time, mass, and energy."
        ),
        boundingBox = NormalizedBoundingBox(
          ymin = 160,
          xmin = 250,
          ymax = 860,
          xmax = 750,
          label = "Albert Einstein"
        ),
        wikipediaUrl = "https://en.wikipedia.org/wiki/Albert_Einstein",
        locationName = "Princeton, New Jersey",
        analysisSource = "Gemini 3.8 Flash + Wikipedia",
      ),
    ),
    DemoSampleSpec(
      id = "mona_lisa",
      fileNamePrefix = "IMG_GOGGLES_MONALISA",
      displayTitle = "Mona Lisa (Leonardo da Vinci)",
      latitude = 48.8606,
      longitude = 2.3376,
      result = NotableAnalysisResult(
        isNotable = true,
        category = NotableCategory.THING,
        subcategory = "Renaissance Masterpiece Painting",
        title = "Mona Lisa (La Gioconda)",
        subtitle = "Leonardo da Vinci • c. 1503–1506 • Louvre Museum",
        notabilityScore = 97,
        summary = "Half-length oil portrait painted by Italian Renaissance polymath Leonardo da Vinci on a Lombardy poplar panel. Celebrated worldwide for its enigmatic expression, sfumato technique, and atmospheric illusionism.",
        funFacts = listOf(
          "Painted on poplar wood rather than canvas, measuring just 77 cm × 53 cm (30 in × 21 in).",
          "Its 1911 theft from the Louvre by Vincenzo Peruggia made the painting a global household sensation.",
          "X-ray fluorescence scans revealed multiple underlying glaze layers only a few micrometers thick."
        ),
        boundingBox = NormalizedBoundingBox(
          ymin = 130,
          xmin = 230,
          ymax = 880,
          xmax = 770,
          label = "Mona Lisa"
        ),
        wikipediaUrl = "https://en.wikipedia.org/wiki/Mona_Lisa",
        locationName = "Musée du Louvre, Paris",
        analysisSource = "Gemini 3.8 Flash + Wikipedia",
      ),
    ),
    DemoSampleSpec(
      id = "golden_gate",
      fileNamePrefix = "IMG_GOGGLES_GOLDENGATE",
      displayTitle = "Golden Gate Bridge (San Francisco)",
      latitude = 37.8199,
      longitude = -122.4783,
      result = NotableAnalysisResult(
        isNotable = true,
        category = NotableCategory.PLACE,
        subcategory = "Suspension Bridge Monument",
        title = "Golden Gate Bridge",
        subtitle = "San Francisco Bay & Pacific Ocean • Opened 1937",
        notabilityScore = 95,
        summary = "Iconic Art Deco suspension bridge spanning the Golden Gate strait connecting San Francisco to Marin County. Designed by engineer Joseph Strauss, Irving Morrow, and Charles Ellis.",
        funFacts = listOf(
          "Its signature color is officially 'International Orange'—chosen for visibility through thick bay fog.",
          "Each of the two main cables contains 27,572 individual galvanized steel wires.",
          "At its 1937 opening, its 1,280-meter main span was the longest suspension bridge span on Earth."
        ),
        boundingBox = NormalizedBoundingBox(
          ymin = 190,
          xmin = 110,
          ymax = 790,
          xmax = 890,
          label = "Golden Gate Bridge"
        ),
        wikipediaUrl = "https://en.wikipedia.org/wiki/Golden_Gate_Bridge",
        locationName = "San Francisco, California (37.8199° N, 122.4783° W)",
        analysisSource = "Gemini 3.8 Flash + Wikipedia",
      ),
    ),
    DemoSampleSpec(
      id = "saturn_v",
      fileNamePrefix = "IMG_GOGGLES_SATURNV",
      displayTitle = "Saturn V Apollo Heavy-Lift Vehicle",
      latitude = 28.5241,
      longitude = -80.6508,
      result = NotableAnalysisResult(
        isNotable = true,
        category = NotableCategory.THING,
        subcategory = "Historic Aerospace Artifact",
        title = "NASA Saturn V Rocket",
        subtitle = "Apollo Lunar Program • Kennedy Space Center",
        notabilityScore = 94,
        summary = "Super heavy-lift expendable rocket developed by NASA under the Apollo program for human exploration of the Moon. It remains the only launch vehicle to carry humans beyond low Earth orbit.",
        funFacts = listOf(
          "Standing 110.6 meters (363 ft) tall, it towers 58 feet higher than the Statue of Liberty.",
          "Its five F-1 first-stage engines generated 7.6 million pounds of thrust at liftoff.",
          "Launched 13 times between 1967 and 1973, including Apollo 11 and Skylab, with zero crew losses."
        ),
        boundingBox = NormalizedBoundingBox(
          ymin = 95,
          xmin = 340,
          ymax = 890,
          xmax = 660,
          label = "Saturn V"
        ),
        wikipediaUrl = "https://en.wikipedia.org/wiki/Saturn_V",
        locationName = "Kennedy Space Center, Florida",
        analysisSource = "Gemini 3.8 Flash + Wikipedia",
      ),
    ),
    DemoSampleSpec(
      id = "mundane_desk",
      fileNamePrefix = "IMG_MUNDANE_COFFEE",
      displayTitle = "Ordinary Coffee Mug on Desk (Mundane Control)",
      latitude = null,
      longitude = null,
      result = NotableAnalysisResult(
        isNotable = false,
        category = NotableCategory.NONE,
        subcategory = "Everyday Scene",
        title = "Everyday Coffee Mug & Notebook",
        subtitle = "No notable person, landmark, or cultural artifact detected",
        notabilityScore = 12,
        summary = "An ordinary ceramic coffee mug and spiral notebook on a wooden desk. Because nothing historically, culturally, or geographically notable is in the frame, Notably stays quiet and does not send a notification.",
        funFacts = listOf(
          "Google Goggles background mode specifically filtered out everyday objects to avoid notification fatigue."
        ),
        boundingBox = null,
        wikipediaUrl = null,
        locationName = null,
        analysisSource = "Gemini 3.8 Flash",
      ),
    ),
  )

  private fun badgeCategoryOverride(): String = "Historical & Scientific Icon"

  fun findBySampleId(id: String?): DemoSampleSpec? =
    samples.firstOrNull { it.id == id }

  fun matchByDisplayName(displayName: String?): DemoSampleSpec? {
    if (displayName.isNullOrBlank()) return null
    val upper = displayName.uppercase()
    return samples.firstOrNull { upper.contains(it.fileNamePrefix.uppercase()) || upper.contains(it.id.uppercase()) }
  }

  /**
   * Renders a rich procedural artwork bitmap for a DemoSampleSpec so the app has crisp visual
   * photos for testing both on-screen and inside Android's MediaStore / BigPicture notifications.
   */
  fun renderSampleBitmap(sampleId: String, width: Int = 960, height: Int = 720): Bitmap {
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    when (sampleId) {
      "eiffel_tower" -> drawEiffelTower(canvas, width.toFloat(), height.toFloat(), paint)
      "albert_einstein" -> drawEinsteinPortrait(canvas, width.toFloat(), height.toFloat(), paint)
      "mona_lisa" -> drawMonaLisa(canvas, width.toFloat(), height.toFloat(), paint)
      "golden_gate" -> drawGoldenGate(canvas, width.toFloat(), height.toFloat(), paint)
      "saturn_v" -> drawSaturnV(canvas, width.toFloat(), height.toFloat(), paint)
      else -> drawMundaneCoffee(canvas, width.toFloat(), height.toFloat(), paint)
    }
    return bmp
  }

  /**
   * Draws a Google Goggles-inspired glowing bounding box reticle and label tag over a photo bitmap.
   */
  fun drawGogglesReticleOverlay(
    source: Bitmap,
    box: NormalizedBoundingBox?,
    title: String,
    category: NotableCategory,
  ): Bitmap {
    val out = source.copy(Bitmap.Config.ARGB_8888, true)
    if (box == null) return out

    val canvas = Canvas(out)
    val w = out.width.toFloat()
    val h = out.height.toFloat()
    val clamped = box.clamped()

    val left = (clamped.xmin / 1000f) * w
    val top = (clamped.ymin / 1000f) * h
    val right = (clamped.xmax / 1000f) * w
    val bottom = (clamped.ymax / 1000f) * h
    val rect = RectF(left, top, right, bottom)

    val accentColor = when (category) {
      NotableCategory.PERSON -> Color.parseColor("#FFAB40") // Warm Amber
      NotableCategory.PLACE -> Color.parseColor("#00E5FF")  // Goggles Cyan
      NotableCategory.THING -> Color.parseColor("#69F0AE")  // Emerald Mint
      NotableCategory.NONE -> Color.parseColor("#B0BEC5")
    }

    // Subtle glowing fill inside bounding box
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.FILL
      color = Color.argb(28, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
    }
    canvas.drawRoundRect(rect, 16f, 16f, fillPaint)

    // Dashed inner frame
    val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = (w * 0.0035f).coerceAtLeast(2.5f)
      color = Color.argb(170, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
      pathEffect = DashPathEffect(floatArrayOf(16f, 12f), 0f)
    }
    canvas.drawRoundRect(rect, 16f, 16f, dashPaint)

    // Bold corner brackets (classic Google Goggles viewfinder corners)
    val bracketPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = (w * 0.008f).coerceAtLeast(5f)
      strokeCap = Paint.Cap.ROUND
      color = accentColor
    }
    val cornerLen = (minOf(rect.width(), rect.height()) * 0.18f).coerceIn(24f, 68f)

    // Top-left
    canvas.drawLine(left, top, left + cornerLen, top, bracketPaint)
    canvas.drawLine(left, top, left, top + cornerLen, bracketPaint)
    // Top-right
    canvas.drawLine(right - cornerLen, top, right, top, bracketPaint)
    canvas.drawLine(right, top, right, top + cornerLen, bracketPaint)
    // Bottom-left
    canvas.drawLine(left, bottom - cornerLen, left, bottom, bracketPaint)
    canvas.drawLine(left, bottom, left + cornerLen, bottom, bracketPaint)
    // Bottom-right
    canvas.drawLine(right - cornerLen, bottom, right, bottom, bracketPaint)
    canvas.drawLine(right, bottom - cornerLen, right, bottom, bracketPaint)

    // Floating badge pill above or inside top-left of box
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#0B1219")
      textSize = (w * 0.032f).coerceIn(22f, 38f)
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val labelText = "${category.badgeEmoji} $title"
    val textWidth = textPaint.measureText(labelText)
    val pillHeight = textPaint.textSize * 1.6f
    val pillTop = if (top > pillHeight + 16f) top - pillHeight - 10f else top + 12f
    val pillLeft = left.coerceIn(12f, (w - textWidth - 44f).coerceAtLeast(12f))
    val pillRect = RectF(pillLeft, pillTop, pillLeft + textWidth + 36f, pillTop + pillHeight)

    val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.FILL
      color = accentColor
    }
    canvas.drawRoundRect(pillRect, pillHeight / 2f, pillHeight / 2f, pillBgPaint)
    canvas.drawText(
      labelText,
      pillLeft + 18f,
      pillTop + pillHeight * 0.69f,
      textPaint
    )

    return out
  }

  /**
   * Crops the detected bounding box region into a square thumbnail for the notification's LargeIcon.
   */
  fun cropBoundingBoxThumbnail(source: Bitmap, box: NormalizedBoundingBox?): Bitmap {
    if (box == null) {
      val size = minOf(source.width, source.height)
      val x = (source.width - size) / 2
      val y = (source.height - size) / 2
      return Bitmap.createBitmap(source, x, y, size, size)
    }
    val clamped = box.clamped()
    val w = source.width
    val h = source.height
    val left = ((clamped.xmin / 1000f) * w).toInt().coerceIn(0, w - 32)
    val top = ((clamped.ymin / 1000f) * h).toInt().coerceIn(0, h - 32)
    val right = ((clamped.xmax / 1000f) * w).toInt().coerceIn(left + 32, w)
    val bottom = ((clamped.ymax / 1000f) * h).toInt().coerceIn(top + 32, h)
    return Bitmap.createBitmap(source, left, top, right - left, bottom - top)
  }

  /**
   * Saves a demo sample photo directly into Android's MediaStore (Pictures/NotablyCamera)
   * with optional EXIF GPS coordinates, simulating taking a new photo with the phone camera!
   */
  fun saveSamplePhotoToMediaStore(context: Context, spec: DemoSampleSpec): Uri? {
    val bitmap = renderSampleBitmap(spec.id, width = 1080, height = 810)
    val timestamp = System.currentTimeMillis()
    val displayName = "${spec.fileNamePrefix}_$timestamp.jpg"

    val resolver = context.contentResolver
    val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    } else {
      MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    }

    val values = ContentValues().apply {
      put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
      put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
      put(MediaStore.Images.Media.DATE_ADDED, timestamp / 1000)
      put(MediaStore.Images.Media.DATE_TAKEN, timestamp)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_DCIM + "/Camera")
        put(MediaStore.Images.Media.IS_PENDING, 1)
      }
    }

    val uri = resolver.insert(collection, values) ?: return saveToInternalFallback(context, spec, bitmap, displayName)

    try {
      // Write to temp file first so we can embed EXIF GPS tags cleanly before copying to MediaStore stream
      val tempFile = File(context.cacheDir, "exif_$displayName")
      FileOutputStream(tempFile).use { out ->
        bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
      }
      if (spec.latitude != null && spec.longitude != null) {
        val exif = ExifInterface(tempFile.absolutePath)
        exif.setLatLong(spec.latitude, spec.longitude)
        exif.setAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION, spec.displayTitle)
        exif.saveAttributes()
      }

      resolver.openOutputStream(uri)?.use { outStream ->
        tempFile.inputStream().use { inStream ->
          inStream.copyTo(outStream)
        }
      }
      tempFile.delete()

      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val completeValues = ContentValues().apply {
          put(MediaStore.Images.Media.IS_PENDING, 0)
        }
        resolver.update(uri, completeValues, null, null)
      }
      return uri
    } catch (e: Exception) {
      return saveToInternalFallback(context, spec, bitmap, displayName)
    }
  }

  private fun saveToInternalFallback(
    context: Context,
    spec: DemoSampleSpec,
    bitmap: Bitmap,
    displayName: String,
  ): Uri {
    val dir = File(context.filesDir, "demo_photos").apply { mkdirs() }
    val file = File(dir, displayName)
    FileOutputStream(file).use { out ->
      bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
    }
    if (spec.latitude != null && spec.longitude != null) {
      runCatching {
        val exif = ExifInterface(file.absolutePath)
        exif.setLatLong(spec.latitude, spec.longitude)
        exif.saveAttributes()
      }
    }
    return Uri.fromFile(file)
  }

  private fun drawEiffelTower(canvas: Canvas, w: Float, h: Float, paint: Paint) {
    // Twilight Parisian sky gradient
    paint.shader = LinearGradient(
      0f, 0f, 0f, h,
      intArrayOf(
        Color.parseColor("#0D1B3E"),
        Color.parseColor("#27406E"),
        Color.parseColor("#D97A54"),
        Color.parseColor("#F4B860")
      ),
      floatArrayOf(0f, 0.45f, 0.78f, 1f),
      Shader.TileMode.CLAMP
    )
    canvas.drawRect(0f, 0f, w, h, paint)
    paint.shader = null

    // Glowing sunset orb
    paint.color = Color.argb(90, 255, 224, 130)
    canvas.drawCircle(w * 0.68f, h * 0.65f, w * 0.14f, paint)

    // Champ de Mars park lawn & trees at bottom
    paint.color = Color.parseColor("#182924")
    canvas.drawRect(0f, h * 0.85f, w, h, paint)

    // Eiffel Tower silhouette & lattice structure
    val cx = w * 0.5f
    val towerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#3B2B23")
      style = Paint.Style.FILL
    }
    val towerPath = Path().apply {
      moveTo(cx - w * 0.16f, h * 0.86f)
      quadTo(cx - w * 0.06f, h * 0.55f, cx - w * 0.015f, h * 0.17f)
      lineTo(cx + w * 0.015f, h * 0.17f)
      quadTo(cx + w * 0.06f, h * 0.55f, cx + w * 0.16f, h * 0.86f)
      lineTo(cx + w * 0.09f, h * 0.86f)
      // Base arch
      arcTo(
        RectF(cx - w * 0.09f, h * 0.72f, cx + w * 0.09f, h * 0.96f),
        0f, -180f, false
      )
      close()
    }
    canvas.drawPath(towerPath, towerPaint)

    // Spire & observation decks
    val goldStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#F9C772")
      style = Paint.Style.STROKE
      strokeWidth = 6f
    }
    canvas.drawLine(cx, h * 0.10f, cx, h * 0.18f, goldStroke)
    // First deck
    canvas.drawRect(cx - w * 0.11f, h * 0.65f, cx + w * 0.11f, h * 0.68f, towerPaint)
    canvas.drawRect(cx - w * 0.11f, h * 0.65f, cx + w * 0.11f, h * 0.68f, goldStroke)
    // Second deck
    canvas.drawRect(cx - w * 0.065f, h * 0.45f, cx + w * 0.065f, h * 0.475f, towerPaint)
    canvas.drawRect(cx - w * 0.065f, h * 0.45f, cx + w * 0.065f, h * 0.475f, goldStroke)
    // Summit deck
    canvas.drawRect(cx - w * 0.025f, h * 0.17f, cx + w * 0.025f, h * 0.20f, goldStroke)

    // Beacon light beam
    val beamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.argb(70, 255, 245, 180)
      style = Paint.Style.FILL
    }
    val beam = Path().apply {
      moveTo(cx, h * 0.16f)
      lineTo(0f, h * 0.04f)
      lineTo(0f, h * 0.26f)
      close()
    }
    canvas.drawPath(beam, beamPaint)
  }

  private fun drawEinsteinPortrait(canvas: Canvas, w: Float, h: Float, paint: Paint) {
    // Princeton lecture hall chalkboard background
    paint.shader = LinearGradient(
      0f, 0f, w, h,
      Color.parseColor("#183029"),
      Color.parseColor("#0E1D19"),
      Shader.TileMode.CLAMP
    )
    canvas.drawRect(0f, 0f, w, h, paint)
    paint.shader = null

    // Chalk equations on the board
    val chalkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.argb(120, 235, 245, 240)
      textSize = w * 0.042f
      typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
    }
    canvas.drawText("E = mc²", w * 0.08f, h * 0.22f, chalkPaint)
    canvas.drawText("Rμν - ½Rgμν = 8πG Tμν", w * 0.56f, h * 0.20f, chalkPaint)
    canvas.drawText("ds² = gμν dxμ dxν", w * 0.07f, h * 0.48f, chalkPaint)
    canvas.drawText("hν = Φ + ½mv²", w * 0.66f, h * 0.52f, chalkPaint)

    val cx = w * 0.5f
    val cy = h * 0.48f

    // Iconic wild white hair halo
    paint.color = Color.parseColor("#EAEAEA")
    canvas.drawCircle(cx - w * 0.11f, cy - h * 0.06f, w * 0.095f, paint)
    canvas.drawCircle(cx + w * 0.11f, cy - h * 0.06f, w * 0.095f, paint)
    canvas.drawCircle(cx - w * 0.08f, cy - h * 0.16f, w * 0.09f, paint)
    canvas.drawCircle(cx + w * 0.08f, cy - h * 0.16f, w * 0.09f, paint)
    canvas.drawCircle(cx, cy - h * 0.18f, w * 0.09f, paint)

    // Tweed jacket shoulders
    paint.color = Color.parseColor("#4E4339")
    canvas.drawRoundRect(
      RectF(cx - w * 0.22f, cy + h * 0.16f, cx + w * 0.22f, h * 0.88f),
      60f, 60f, paint
    )

    // Face oval
    paint.color = Color.parseColor("#E0B899")
    canvas.drawOval(RectF(cx - w * 0.11f, cy - h * 0.16f, cx + w * 0.11f, cy + h * 0.18f), paint)

    // Expressive eyes & eyebrows
    paint.color = Color.parseColor("#2A211B")
    canvas.drawCircle(cx - w * 0.045f, cy - h * 0.02f, w * 0.014f, paint)
    canvas.drawCircle(cx + w * 0.045f, cy - h * 0.02f, w * 0.014f, paint)

    // Iconic bushy white mustache
    paint.color = Color.parseColor("#F5F5F5")
    val mustache = Path().apply {
      moveTo(cx, cy + h * 0.06f)
      quadTo(cx - w * 0.06f, cy + h * 0.04f, cx - w * 0.085f, cy + h * 0.10f)
      quadTo(cx, cy + h * 0.12f, cx + w * 0.085f, cy + h * 0.10f)
      quadTo(cx + w * 0.06f, cy + h * 0.04f, cx, cy + h * 0.06f)
      close()
    }
    canvas.drawPath(mustache, paint)
  }

  private fun drawMonaLisa(canvas: Canvas, w: Float, h: Float, paint: Paint) {
    // Louvre gallery wall
    paint.color = Color.parseColor("#2C221E")
    canvas.drawRect(0f, 0f, w, h, paint)

    // Ornate gilt frame
    val frameRect = RectF(w * 0.22f, h * 0.08f, w * 0.78f, h * 0.92f)
    paint.color = Color.parseColor("#C99E46")
    canvas.drawRoundRect(frameRect, 18f, 18f, paint)

    // Canvas interior with atmospheric sfumato landscape
    val innerRect = RectF(w * 0.27f, h * 0.14f, w * 0.73f, h * 0.86f)
    paint.shader = LinearGradient(
      0f, innerRect.top, 0f, innerRect.bottom,
      intArrayOf(
        Color.parseColor("#6D8273"),
        Color.parseColor("#8A7952"),
        Color.parseColor("#3B2D1F")
      ),
      floatArrayOf(0f, 0.45f, 1f),
      Shader.TileMode.CLAMP
    )
    canvas.drawRect(innerRect, paint)
    paint.shader = null

    val cx = w * 0.5f
    // Dark veil & Renaissance garment
    paint.color = Color.parseColor("#1E1813")
    canvas.drawOval(RectF(cx - w * 0.13f, h * 0.24f, cx + w * 0.13f, h * 0.62f), paint)
    canvas.drawRoundRect(RectF(cx - w * 0.18f, h * 0.54f, cx + w * 0.18f, h * 0.86f), 48f, 48f, paint)

    // Sfumato face & neckline
    paint.color = Color.parseColor("#D4AC7D")
    canvas.drawOval(RectF(cx - w * 0.085f, h * 0.28f, cx + w * 0.085f, h * 0.52f), paint)
    canvas.drawRoundRect(RectF(cx - w * 0.07f, h * 0.48f, cx + w * 0.07f, h * 0.60f), 20f, 20f, paint)

    // Enigmatic smile & eyes
    val featurePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#3E2B1C")
      style = Paint.Style.STROKE
      strokeWidth = 4f
    }
    canvas.drawCircle(cx - w * 0.032f, h * 0.37f, 4.5f, featurePaint)
    canvas.drawCircle(cx + w * 0.032f, h * 0.37f, 4.5f, featurePaint)
    canvas.drawArc(
      RectF(cx - w * 0.03f, h * 0.43f, cx + w * 0.03f, h * 0.465f),
      15f, 150f, false, featurePaint
    )
  }

  private fun drawGoldenGate(canvas: Canvas, w: Float, h: Float, paint: Paint) {
    // California golden hour sky
    paint.shader = LinearGradient(
      0f, 0f, 0f, h * 0.72f,
      intArrayOf(
        Color.parseColor("#1D3557"),
        Color.parseColor("#457B9D"),
        Color.parseColor("#F4A261")
      ),
      null,
      Shader.TileMode.CLAMP
    )
    canvas.drawRect(0f, 0f, w, h, paint)
    paint.shader = null

    // Marin Headlands hills
    paint.color = Color.parseColor("#2B3A42")
    val hills = Path().apply {
      moveTo(0f, h * 0.68f)
      quadTo(w * 0.22f, h * 0.44f, w * 0.52f, h * 0.66f)
      quadTo(w * 0.80f, h * 0.48f, w, h * 0.64f)
      lineTo(w, h * 0.72f)
      lineTo(0f, h * 0.72f)
      close()
    }
    canvas.drawPath(hills, paint)

    // Bay waters
    paint.color = Color.parseColor("#12263A")
    canvas.drawRect(0f, h * 0.68f, w, h, paint)

    // International Orange towers & suspension cables
    val orange = Color.parseColor("#D9482B")
    paint.color = orange
    val t1 = w * 0.28f
    val t2 = w * 0.72f
    canvas.drawRect(t1 - 16f, h * 0.22f, t1 + 16f, h * 0.76f, paint)
    canvas.drawRect(t2 - 16f, h * 0.22f, t2 + 16f, h * 0.76f, paint)
    // Roadway deck
    canvas.drawRect(w * 0.06f, h * 0.60f, w * 0.94f, h * 0.635f, paint)

    val cablePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = orange
      style = Paint.Style.STROKE
      strokeWidth = 7f
    }
    val mainCable = Path().apply {
      moveTo(w * 0.06f, h * 0.59f)
      quadTo(t1 * 0.6f, h * 0.52f, t1, h * 0.23f)
      quadTo(w * 0.5f, h * 0.62f, t2, h * 0.23f)
      quadTo(t2 + (w - t2) * 0.4f, h * 0.52f, w * 0.94f, h * 0.59f)
    }
    canvas.drawPath(mainCable, cablePaint)
  }

  private fun drawSaturnV(canvas: Canvas, w: Float, h: Float, paint: Paint) {
    // Deep Cape Canaveral sky
    paint.shader = LinearGradient(
      0f, 0f, 0f, h,
      Color.parseColor("#070B19"),
      Color.parseColor("#1B315E"),
      Shader.TileMode.CLAMP
    )
    canvas.drawRect(0f, 0f, w, h, paint)
    paint.shader = null

    val cx = w * 0.5f
    // Rocket body stages
    paint.color = Color.parseColor("#F5F7FA")
    canvas.drawRect(cx - w * 0.065f, h * 0.26f, cx + w * 0.065f, h * 0.82f, paint)
    // Black roll-pattern bands
    paint.color = Color.parseColor("#181C24")
    canvas.drawRect(cx - w * 0.065f, h * 0.66f, cx + w * 0.065f, h * 0.76f, paint)
    canvas.drawRect(cx - w * 0.065f, h * 0.42f, cx + w * 0.065f, h * 0.48f, paint)

    // Nose cone & Launch Escape Tower
    paint.color = Color.parseColor("#F5F7FA")
    val cone = Path().apply {
      moveTo(cx - w * 0.065f, h * 0.26f)
      lineTo(cx, h * 0.11f)
      lineTo(cx + w * 0.065f, h * 0.26f)
      close()
    }
    canvas.drawPath(cone, paint)

    // USA vertical stencil
    val stencil = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#D32F2F")
      textSize = w * 0.028f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      textAlign = Paint.Align.CENTER
    }
    canvas.drawText("U S A", cx, h * 0.56f, stencil)

    // Ignition plume glow at pad
    paint.color = Color.parseColor("#FFB300")
    canvas.drawOval(RectF(cx - w * 0.16f, h * 0.80f, cx + w * 0.16f, h * 0.92f), paint)
  }

  private fun drawMundaneCoffee(canvas: Canvas, w: Float, h: Float, paint: Paint) {
    // Wooden desk surface
    paint.color = Color.parseColor("#6D4C41")
    canvas.drawRect(0f, 0f, w, h, paint)

    // Plain spiral notebook
    paint.color = Color.parseColor("#CFD8DC")
    canvas.drawRoundRect(RectF(w * 0.18f, h * 0.24f, w * 0.56f, h * 0.78f), 14f, 14f, paint)

    // Ceramic coffee mug from top-angle
    paint.color = Color.parseColor("#ECEFF1")
    canvas.drawCircle(w * 0.70f, h * 0.52f, w * 0.12f, paint)
    paint.color = Color.parseColor("#3E2723")
    canvas.drawCircle(w * 0.70f, h * 0.52f, w * 0.095f, paint)
  }
}
