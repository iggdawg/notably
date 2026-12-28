package com.vibes.notably.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Base64
import androidx.exifinterface.media.ExifInterface
import com.vibes.notably.model.AppSettings
import com.vibes.notably.model.NormalizedBoundingBox
import com.vibes.notably.model.NotableAnalysisResult
import com.vibes.notably.model.NotableCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder

data class PhotoMetadata(
  val latitude: Double? = null,
  val longitude: Double? = null,
  val imageDescription: String? = null,
)

/**
 * Thrown when the Gemini API experiences a transient failure (timeout, offline, 503 High Demand,
 * or 429 Rate Limit) even after retries and model fallback, signaling that the photo should be
 * retried later rather than marked as "mundane / not notable".
 */
class TransientApiException(
  message: String,
  val httpCode: Int? = null,
  cause: Throwable? = null,
) : IOException(message, cause)

object NotableAnalyzer {

  private const val GEMINI_INTERACTIONS_URL =
    "https://generativelanguage.googleapis.com/v1beta/interactions"
  private const val API_REVISION = "2026-05-20"
  private val FALLBACK_MODELS = listOf(
    "gemini-3.5-flash-lite",
    "gemini-3.1-flash-lite",
    "gemini-3.8-flash",
    "gemini-2.5-flash",
  )

  private fun buildModelFallbackChain(preferredModel: String): List<String> {
    val primary = preferredModel.ifBlank { "gemini-3.5-flash-lite" }
    return buildList {
      add(primary)
      for (fb in FALLBACK_MODELS) {
        if (fb !in this) add(fb)
      }
    }
  }

  internal fun thinkingLevelForModel(model: String): String? {
    return if (model == "gemini-helium" || model == "gemini-neon" || model.startsWith("gemini-4-")) {
      "medium"
    } else {
      null
    }
  }

  private fun buildGenerationConfigForModel(model: String): JSONObject? {
    return thinkingLevelForModel(model)?.let { level ->
      JSONObject().put("thinking_level", level)
    }
  }

  /**
   * Returns true if the device currently has an active network with internet capability.
   */
  fun isNetworkConnected(context: Context): Boolean {
    return runCatching {
      val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return@runCatching true
      val active = cm.activeNetwork ?: return@runCatching false
      val caps = cm.getNetworkCapabilities(active) ?: return@runCatching false
      caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true)
  }

  /**
   * Extracts EXIF GPS coordinates and description tag from a content:// or file:// Uri.
   */
  fun extractMetadata(context: Context, uri: Uri): PhotoMetadata {
    return runCatching {
      context.contentResolver.openInputStream(uri)?.use { stream ->
        val exif = ExifInterface(stream)
        val latLong = exif.latLong
        val desc = exif.getAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION)
        PhotoMetadata(
          latitude = latLong?.getOrNull(0),
          longitude = latLong?.getOrNull(1),
          imageDescription = desc,
        )
      } ?: PhotoMetadata()
    }.getOrDefault(PhotoMetadata())
  }

  /**
   * Loads and downscales a Bitmap from a Uri (or returns a Demo Sample bitmap for demo:// URIs).
   */
  fun loadDownscaledBitmap(context: Context, uriString: String, maxDimension: Int = 1024): Bitmap? {
    if (uriString.startsWith("demo://")) {
      val sampleId = uriString.removePrefix("demo://")
      return DemoPhotoGenerator.renderSampleBitmap(sampleId, width = 960, height = 720)
    }
    return runCatching {
      val uri = Uri.parse(uriString)
      val localFile = if (uri.scheme == "file") uri.path?.let { File(it) } else null

      val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      if (localFile != null && localFile.exists()) {
        BitmapFactory.decodeFile(localFile.absolutePath, boundsOptions)
      } else {
        context.contentResolver.openInputStream(uri)?.use { stream ->
          BitmapFactory.decodeStream(stream, null, boundsOptions)
        }
      }
      val rawW = boundsOptions.outWidth
      val rawH = boundsOptions.outHeight
      if (rawW <= 0 || rawH <= 0) return null

      var sampleSize = 1
      while (rawW / sampleSize > maxDimension * 2 || rawH / sampleSize > maxDimension * 2) {
        sampleSize *= 2
      }
      val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
      val decoded = if (localFile != null && localFile.exists()) {
        BitmapFactory.decodeFile(localFile.absolutePath, decodeOptions)
      } else {
        context.contentResolver.openInputStream(uri)?.use { stream ->
          BitmapFactory.decodeStream(stream, null, decodeOptions)
        }
      } ?: return null

      val longest = maxOf(decoded.width, decoded.height)
      if (longest <= maxDimension) {
        decoded
      } else {
        val scale = maxDimension.toFloat() / longest.toFloat()
        val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
        val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
        Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
      }
    }.getOrNull()
  }

  /**
   * Verifies the configured Gemini API key and model with a lightweight call to the
   * Gemini Interactions API (`POST /v1beta/interactions`), including automatic 429 & 503 failover.
   */
  suspend fun verifyApiKey(
    apiKey: String,
    preferredModel: String,
  ): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanKey = apiKey.trim()
      if (cleanKey.isEmpty()) {
        throw IllegalStateException("Please enter a Gemini API key first.")
      }
      val model = preferredModel.ifBlank { "gemini-3.5-flash-lite" }
      val modelsToTry = buildModelFallbackChain(model)

      val failureReasons = mutableListOf<String>()
      var firstTriggerCode: Int? = null

      for ((idx, m) in modelsToTry.withIndex()) {
        val requestBody = JSONObject().apply {
          put("model", m)
          put("input", "Reply with the single word OK.")
          buildGenerationConfigForModel(m)?.let { put("generation_config", it) }
        }
        val conn = (URL(GEMINI_INTERACTIONS_URL).openConnection() as HttpURLConnection).apply {
          requestMethod = "POST"
          connectTimeout = 15_000
          readTimeout = 20_000
          doOutput = true
          setRequestProperty("Content-Type", "application/json")
          setRequestProperty("x-goog-api-key", cleanKey)
          setRequestProperty("Api-Revision", API_REVISION)
        }
        try {
          conn.outputStream.use { out ->
            out.write(requestBody.toString().toByteArray(Charsets.UTF_8))
          }
          val code = conn.responseCode
          val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()
            ?.use { it.readText() }
            ?: ""

          if (code in 200..299) {
            val reply = extractOutputTextFromInteraction(JSONObject(body)) ?: "OK"
            return@runCatching if (idx == 0) {
              "Connected to $m (Response: ${reply.take(24)})"
            } else {
              "Connected via $m (HTTP ${firstTriggerCode ?: 429} fallback for $model)"
            }
          } else if (code in listOf(429, 503, 500, 502, 504, 404) && idx < modelsToTry.lastIndex) {
            if (firstTriggerCode == null) firstTriggerCode = code
            failureReasons.add("$m -> HTTP $code")
            continue
          } else {
            failureReasons.add("$m -> HTTP $code")
            throw IllegalStateException("HTTP $code on $m (tried: ${failureReasons.joinToString(", ")}): $body")
          }
        } catch (e: IOException) {
          failureReasons.add("$m -> ${e.javaClass.simpleName}")
          if (idx < modelsToTry.lastIndex) {
            continue
          }
          throw IllegalStateException("Network error across models (${failureReasons.joinToString(", ")}): ${e.message}")
        }
      }
      throw IllegalStateException("Connection failed across models: ${failureReasons.joinToString(", ")}")
    }
  }

  /**
   * Analyzes a photo for notable people, places, or things, replicating and modernizing
   * Google Goggles background photo discovery.
   *
   * Includes:
   * - Exponential backoff retry on timeouts & HTTP 503 / 429
   * - Automatic fallback to `gemini-3.5-flash-lite` if the primary model returns 503 High Demand
   * - Throws [TransientApiException] if all cloud attempts and GPS fallbacks fail transiently,
   *   so the caller queues the photo for retry instead of marking it as "not notable".
   */
  suspend fun analyzePhoto(
    context: Context,
    uriString: String,
    displayName: String,
    settings: AppSettings,
    demoSampleId: String? = null,
    onProgressStatus: ((String) -> Unit)? = null,
  ): Pair<NotableAnalysisResult, PhotoMetadata> = withContext(Dispatchers.IO) {
    val metadata = if (uriString.startsWith("demo://")) {
      val spec = DemoPhotoGenerator.findBySampleId(uriString.removePrefix("demo://"))
      PhotoMetadata(spec?.latitude, spec?.longitude, spec?.displayTitle)
    } else {
      extractMetadata(context, Uri.parse(uriString))
    }

    val matchedDemo = DemoPhotoGenerator.findBySampleId(demoSampleId)
      ?: DemoPhotoGenerator.matchByDisplayName(displayName)
      ?: DemoPhotoGenerator.samples.firstOrNull {
        metadata.imageDescription != null && metadata.imageDescription == it.displayTitle
      }

    // Built-in Demo Sample photos always succeed immediately even offline
    if (matchedDemo != null && (settings.geminiApiKey.isBlank() || !isNetworkConnected(context))) {
      val enriched = if (isNetworkConnected(context)) {
        enrichWithWikipedia(matchedDemo.result)
      } else {
        matchedDemo.result
      }
      return@withContext enriched to PhotoMetadata(
        latitude = metadata.latitude ?: matchedDemo.latitude,
        longitude = metadata.longitude ?: matchedDemo.longitude,
        imageDescription = metadata.imageDescription ?: matchedDemo.displayTitle,
      )
    }

    // Fast-fail if completely offline (no cell/Wi-Fi coverage) so photos queue instantly
    // without burning battery on multi-minute socket timeouts.
    if (!isNetworkConnected(context)) {
      throw TransientApiException(
        message = "No cell or Wi-Fi connection — photo queued to scan automatically when back online",
      )
    }

    val apiKey = settings.geminiApiKey.trim()
    val bitmap = loadDownscaledBitmap(context, uriString, maxDimension = 1024)
    var transientError: TransientApiException? = null

    // 1. If a Gemini API key is configured and we have a bitmap, call Gemini with retry + fallback
    if (apiKey.isNotEmpty() && bitmap != null) {
      try {
        val geminiResult = callGeminiWithRetryAndFallback(
          bitmap = bitmap,
          apiKey = apiKey,
          preferredModel = settings.geminiModel.ifBlank { "gemini-3.5-flash-lite" },
          metadata = metadata,
          displayName = displayName,
          onProgressStatus = onProgressStatus,
        )
        val enriched = enrichWithWikipedia(geminiResult)
        return@withContext enriched to metadata
      } catch (e: TransientApiException) {
        transientError = e
      } catch (_: Exception) {
        // Non-transient error (e.g., invalid API key), fall through to Demo / GPS fallback
      }
    }

    // 2. If it's a built-in Demo Sample photo, return its curated result if API was unreachable
    if (matchedDemo != null) {
      val enriched = enrichWithWikipedia(matchedDemo.result)
      return@withContext enriched to PhotoMetadata(
        latitude = metadata.latitude ?: matchedDemo.latitude,
        longitude = metadata.longitude ?: matchedDemo.longitude,
        imageDescription = metadata.imageDescription ?: matchedDemo.displayTitle,
      )
    }

    // 3. If the photo has EXIF GPS coordinates, query Wikipedia GeoSearch to identify nearby notable landmarks!
    if (metadata.latitude != null && metadata.longitude != null) {
      val geoLandmark = queryWikipediaGeoSearch(metadata.latitude, metadata.longitude)
      if (geoLandmark != null) {
        return@withContext geoLandmark to metadata
      }
    }

    // 4. If a transient API failure (timeout / 503 high demand) occurred and no GPS landmark matched,
    // propagate the TransientApiException so the photo is NOT falsely marked as mundane/skipped!
    if (transientError != null) {
      throw transientError
    }

    // 5. Fallback when no Gemini API key is configured and photo has no GPS landmark match
    val fallbackResult = NotableAnalysisResult(
      isNotable = false,
      category = NotableCategory.NONE,
      subcategory = if (apiKey.isEmpty()) "API Key Needed for Full Vision" else "No Notable Subject",
      title = displayName.substringBeforeLast('.').ifBlank { "Camera Photo" },
      subtitle = if (apiKey.isEmpty()) {
        "Add your Gemini API key in Settings to enable full AI visual recognition"
      } else {
        "No notable person, landmark, or artifact detected in this photo"
      },
      notabilityScore = 15,
      summary = if (apiKey.isEmpty()) {
        "This photo didn't contain EXIF GPS landmark coordinates. Configure a Gemini API key in the Settings tab so Notably can visually inspect every new photo for notable people, places, artworks, books, and things—or try the built-in Goggles Demo Samples!"
      } else {
        "Scanned photo and found an everyday scene without a specific notable person, landmark, or historical/cultural artifact."
      },
      funFacts = emptyList(),
      boundingBox = null,
      wikipediaUrl = null,
      locationName = null,
      analysisSource = if (apiKey.isEmpty()) "Local EXIF / GeoSearch" else settings.geminiModel,
    )
    fallbackResult to metadata
  }

  /**
   * Calls the preferred Gemini model and automatically fails over across the fallback chain
   * (`gemini-3.5-flash-lite` -> `gemini-3.1-flash-lite` -> `gemini-2.5-flash`) on HTTP 429 (Rate Limit),
   * HTTP 503 (High Demand), server errors, or timeouts.
   */
  private suspend fun callGeminiWithRetryAndFallback(
    bitmap: Bitmap,
    apiKey: String,
    preferredModel: String,
    metadata: PhotoMetadata,
    displayName: String,
    onProgressStatus: ((String) -> Unit)? = null,
  ): NotableAnalysisResult {
    val modelsToTry = buildModelFallbackChain(preferredModel)
    val failureSummary = mutableListOf<String>()
    var initialFailureCode: Int? = null
    var lastTransientError: TransientApiException? = null

    for ((modelIndex, model) in modelsToTry.withIndex()) {
      val maxAttemptsForModel = if (modelIndex == 0) 2 else 1
      for (attempt in 1..maxAttemptsForModel) {
        try {
          val result = callGeminiInteractionsApi(
            bitmap = bitmap,
            apiKey = apiKey,
            model = model,
            metadata = metadata,
            displayName = displayName,
          )
          return if (modelIndex > 0) {
            val reasonTag = if (initialFailureCode != null) "HTTP $initialFailureCode Fallback" else "Fallback"
            result.copy(analysisSource = "$model ($reasonTag)")
          } else {
            result
          }
        } catch (e: TransientApiException) {
          lastTransientError = e
          if (initialFailureCode == null && e.httpCode != null) {
            initialFailureCode = e.httpCode
          }
          // On HTTP 429 (Quota/Rate Limit) or 404, do not retry the exact same model;
          // jump straight to the next fallback model (`gemini-3.5-flash-lite`, etc.)!
          if (e.httpCode == 429 || e.httpCode == 404) {
            failureSummary.add("$model (HTTP ${e.httpCode})")
            if (modelIndex < modelsToTry.lastIndex) {
              val nextModel = modelsToTry[modelIndex + 1]
              onProgressStatus?.invoke("$model returned HTTP ${e.httpCode} — falling back to $nextModel…")
              delay(400L)
            }
            break
          }

          val isLastAttemptForModel = attempt == maxAttemptsForModel
          if (isLastAttemptForModel) {
            failureSummary.add("$model (${e.httpCode?.let { "HTTP $it" } ?: "Timeout/Offline"})")
            // If failure was a raw network timeout or unreachable socket (httpCode == null),
            // do not waste minutes trying other models on the exact same unreachable host.
            if (e.httpCode == null) {
              throw TransientApiException(
                message = e.message ?: "Connection to Gemini timed out — photo queued for retry",
                httpCode = null,
                cause = e,
              )
            }
            if (modelIndex < modelsToTry.lastIndex) {
              val nextModel = modelsToTry[modelIndex + 1]
              onProgressStatus?.invoke("$model busy — falling back to $nextModel…")
              delay(600L)
            }
          } else {
            // Brief backoff before retrying same model on 503/timeout
            delay(1200L)
          }
        }
      }
    }

    val summaryText = failureSummary.joinToString(", ")
    throw TransientApiException(
      message = "All Gemini models rate-limited or busy ($summaryText)",
      httpCode = lastTransientError?.httpCode,
      cause = lastTransientError,
    )
  }

  /**
   * Calls the modern Gemini Interactions API (`POST /v1beta/interactions`) with inline base64 image
   * and structured JSON schema output.
   */
  private fun callGeminiInteractionsApi(
    bitmap: Bitmap,
    apiKey: String,
    model: String,
    metadata: PhotoMetadata,
    displayName: String,
  ): NotableAnalysisResult {
    val base64Jpeg = encodeBitmapToBase64(bitmap, quality = 82)
    val gpsHint = if (metadata.latitude != null && metadata.longitude != null) {
      "EXIF GPS coordinates where photo was taken: (${metadata.latitude}, ${metadata.longitude}). Use this as a helpful geographic clue if the image shows architecture, a monument, or natural scenery."
    } else {
      "No EXIF GPS coordinates available."
    }

    val prompt = """
      You are the modern AI engine for Google Goggles on Android.
      Examine this photo taken on the user's phone (filename: $displayName. $gpsHint).
      Determine whether the image contains anything NOTABLE:
      1. PERSON: A notable public figure, historical figure, famous artist/scientist/celebrity, or statue/portrait of a famous person.
      2. PLACE: A recognizable landmark, monument, historic building, architectural icon, national park, famous street/bridge, or notable tourist destination.
      3. THING: A famous artwork/painting/sculpture, notable historical artifact, iconic vehicle/spacecraft, famous book/album cover, notable plaque/sign, or rare/notable biological species.
      4. NONE: An ordinary everyday photo (blank wall, generic selfie, messy desk, plain food, screenshot, blurry floor) with nothing specifically notable.

      Only set is_notable = true if there is genuinely something notable worth notifying the user about (notability_score >= 60).
      If is_notable is true, provide:
      - The specific name in `title` (e.g., "Eiffel Tower", "Golden Gate Bridge", "Mona Lisa", "Albert Einstein")
      - A concise `subtitle` with location, creator, or era
      - A rich, informative 2-3 sentence encyclopedia summary in `summary`
      - 3 fascinating trivia or historical facts in `fun_facts`
      - Normalized bounding box coordinates (`ymin`, `xmin`, `ymax`, `xmax` from 0 to 1000) tightly framing the notable subject in the image
      - The exact English Wikipedia article title in `wikipedia_query`
    """.trimIndent()

    val schemaJson = JSONObject().apply {
      put("type", "object")
      put(
        "properties",
        JSONObject().apply {
          put("is_notable", JSONObject().put("type", "boolean").put("description", "True only if the photo contains a notable person, place, or thing."))
          put(
            "category",
            JSONObject()
              .put("type", "string")
              .put("enum", JSONArray().put("PERSON").put("PLACE").put("THING").put("NONE"))
          )
          put("subcategory", JSONObject().put("type", "string").put("description", "Short label such as 'Architectural Landmark', 'Renaissance Painting', 'Historical Figure', etc."))
          put("title", JSONObject().put("type", "string").put("description", "Specific name of the notable person, place, or thing."))
          put("subtitle", JSONObject().put("type", "string").put("description", "Location, era, or role subtitle."))
          put("notability_score", JSONObject().put("type", "integer").put("description", "Confidence and cultural significance score from 0 to 100."))
          put("summary", JSONObject().put("type", "string").put("description", "2-3 sentence encyclopedia explanation of the notable subject."))
          put(
            "fun_facts",
            JSONObject()
              .put("type", "array")
              .put("items", JSONObject().put("type", "string"))
          )
          put("ymin", JSONObject().put("type", "integer").put("description", "Top bounding box coordinate normalized 0..1000"))
          put("xmin", JSONObject().put("type", "integer").put("description", "Left bounding box coordinate normalized 0..1000"))
          put("ymax", JSONObject().put("type", "integer").put("description", "Bottom bounding box coordinate normalized 0..1000"))
          put("xmax", JSONObject().put("type", "integer").put("description", "Right bounding box coordinate normalized 0..1000"))
          put("wikipedia_query", JSONObject().put("type", "string").put("description", "Exact English Wikipedia page title for this notable subject, or empty string."))
          put("location_name", JSONObject().put("type", "string").put("description", "City/Country or museum where this subject is located, if applicable."))
        }
      )
      put(
        "required",
        JSONArray()
          .put("is_notable")
          .put("category")
          .put("subcategory")
          .put("title")
          .put("subtitle")
          .put("notability_score")
          .put("summary")
          .put("fun_facts")
          .put("ymin")
          .put("xmin")
          .put("ymax")
          .put("xmax")
          .put("wikipedia_query")
      )
    }

    val requestBody = JSONObject().apply {
      put("model", model)
      buildGenerationConfigForModel(model)?.let { put("generation_config", it) }
      put(
        "input",
        JSONArray().apply {
          put(
            JSONObject()
              .put("type", "text")
              .put("text", prompt)
          )
          put(
            JSONObject()
              .put("type", "image")
              .put("data", base64Jpeg)
              .put("mime_type", "image/jpeg")
          )
        }
      )
      put(
        "response_format",
        JSONObject().apply {
          put("type", "text")
          put("mime_type", "application/json")
          put("schema", schemaJson)
        }
      )
    }

    val conn = (URL(GEMINI_INTERACTIONS_URL).openConnection() as HttpURLConnection).apply {
      requestMethod = "POST"
      connectTimeout = 20_000
      readTimeout = 35_000
      doOutput = true
      setRequestProperty("Content-Type", "application/json")
      setRequestProperty("x-goog-api-key", apiKey)
      setRequestProperty("Api-Revision", API_REVISION)
    }

    val code: Int
    val responseString: String
    try {
      conn.outputStream.use { out ->
        out.write(requestBody.toString().toByteArray(Charsets.UTF_8))
      }
      code = conn.responseCode
      responseString = (if (code in 200..299) conn.inputStream else conn.errorStream)
        ?.bufferedReader()
        ?.use { it.readText() }
        ?: ""
    } catch (e: SocketTimeoutException) {
      throw TransientApiException(
        message = "Connection to Gemini ($model) timed out. Will retry automatically.",
        cause = e,
      )
    } catch (e: IOException) {
      throw TransientApiException(
        message = "Network unreachable while contacting Gemini ($model). Will retry when online.",
        cause = e,
      )
    }

    if (code == 503 || code == 429 || code == 500 || code == 502 || code == 504 || code == 404) {
      val reason = if (code == 503) {
        "$model is currently experiencing high demand (HTTP 503)"
      } else if (code == 429) {
        "Rate limit reached on $model (HTTP 429)"
      } else {
        "Temporary server error on $model (HTTP $code)"
      }
      throw TransientApiException(
        message = reason,
        httpCode = code,
      )
    }

    if (code !in 200..299) {
      throw IllegalStateException("Gemini API error HTTP $code: $responseString")
    }

    val root = JSONObject(responseString)
    val outputJsonText = extractOutputTextFromInteraction(root)
      ?: throw IllegalStateException("No model_output text found in Interaction response")

    val parsed = JSONObject(outputJsonText)
    val isNotable = parsed.optBoolean("is_notable", false)
    val category = NotableCategory.fromString(parsed.optString("category", "NONE"))
    val title = parsed.optString("title", "Unknown Subject")
    val ymin = parsed.optInt("ymin", 150)
    val xmin = parsed.optInt("xmin", 150)
    val ymax = parsed.optInt("ymax", 850)
    val xmax = parsed.optInt("xmax", 850)

    val factsArray = parsed.optJSONArray("fun_facts")
    val facts = buildList {
      if (factsArray != null) {
        for (i in 0 until factsArray.length()) {
          val f = factsArray.optString(i).trim()
          if (f.isNotEmpty()) add(f)
        }
      }
    }

    val wikiQuery = parsed.optString("wikipedia_query", "").trim()
    val wikiUrl = if (wikiQuery.isNotEmpty()) {
      "https://en.wikipedia.org/wiki/${URLEncoder.encode(wikiQuery.replace(' ', '_'), "UTF-8")}"
    } else {
      null
    }

    return NotableAnalysisResult(
      isNotable = isNotable && category != NotableCategory.NONE,
      category = if (isNotable) category else NotableCategory.NONE,
      subcategory = parsed.optString("subcategory", category.label),
      title = title,
      subtitle = parsed.optString("subtitle", ""),
      notabilityScore = parsed.optInt("notability_score", if (isNotable) 80 else 10).coerceIn(0, 100),
      summary = parsed.optString("summary", ""),
      funFacts = facts,
      boundingBox = if (isNotable) {
        NormalizedBoundingBox(
          ymin = ymin,
          xmin = xmin,
          ymax = ymax,
          xmax = xmax,
          label = title
        ).clamped()
      } else {
        null
      },
      wikipediaUrl = wikiUrl,
      locationName = parsed.optString("location_name", "").takeIf { it.isNotBlank() },
      analysisSource = thinkingLevelForModel(model)?.let { "$model ($it)" } ?: model,
    )
  }

  /**
   * Extracts output text from an Interactions API JSON response:
   * checks top-level `output_text`, or iterates `steps` backwards for `type == "model_output"`.
   */
  internal fun extractOutputTextFromInteraction(root: JSONObject): String? {
    val direct = root.optString("output_text", "").trim()
    if (direct.isNotEmpty() && direct != "null") {
      return direct
    }
    val interactionObj = root.optJSONObject("interaction") ?: root
    val nestedDirect = interactionObj.optString("output_text", "").trim()
    if (nestedDirect.isNotEmpty() && nestedDirect != "null") {
      return nestedDirect
    }
    val steps = interactionObj.optJSONArray("steps") ?: return null
    for (i in steps.length() - 1 downTo 0) {
      val step = steps.optJSONObject(i) ?: continue
      if (step.optString("type") == "model_output") {
        val contentArr = step.optJSONArray("content") ?: continue
        val sb = StringBuilder()
        for (j in 0 until contentArr.length()) {
          val part = contentArr.optJSONObject(j) ?: continue
          if (part.optString("type") == "text") {
            sb.append(part.optString("text", ""))
          }
        }
        if (sb.isNotEmpty()) return sb.toString().trim()
      }
    }
    return null
  }

  /**
   * Enriches a notable analysis result with live Wikipedia REST API summary & canonical URL if reachable.
   */
  private fun enrichWithWikipedia(result: NotableAnalysisResult): NotableAnalysisResult {
    if (!result.isNotable) return result
    val slug = result.wikipediaUrl?.substringAfterLast("/wiki/")
      ?: URLEncoder.encode(result.title.replace(' ', '_'), "UTF-8")

    return runCatching {
      val apiUrl = "https://en.wikipedia.org/api/rest_v1/page/summary/$slug"
      val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 5_000
        readTimeout = 5_000
        setRequestProperty("User-Agent", "NotablyAndroidApp/1.0 (GoogleGogglesRevival)")
      }
      if (conn.responseCode !in 200..299) return@runCatching result
      val body = conn.inputStream.bufferedReader().use { it.readText() }
      val json = JSONObject(body)
      val extract = json.optString("extract", "").trim()
      val desktopUrl = json.optJSONObject("content_urls")
        ?.optJSONObject("desktop")
        ?.optString("page")
        ?: result.wikipediaUrl

      result.copy(
        wikipediaUrl = desktopUrl ?: result.wikipediaUrl,
        wikipediaExtract = extract.takeIf { it.isNotEmpty() } ?: result.wikipediaExtract,
      )
    }.getOrDefault(result)
  }

  /**
   * Uses Wikipedia GeoSearch API to identify notable places/landmarks near EXIF GPS coordinates.
   */
  private fun queryWikipediaGeoSearch(lat: Double, lon: Double): NotableAnalysisResult? {
    return runCatching {
      val url =
        "https://en.wikipedia.org/w/api.php?action=query&list=geosearch&gscoord=$lat|$lon&gsradius=1000&gslimit=1&format=json"
      val conn = (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 6_000
        readTimeout = 6_000
        setRequestProperty("User-Agent", "NotablyAndroidApp/1.0 (GoogleGogglesRevival)")
      }
      if (conn.responseCode !in 200..299) return null
      val body = conn.inputStream.bufferedReader().use { it.readText() }
      val json = JSONObject(body)
      val geoList = json.optJSONObject("query")?.optJSONArray("geosearch") ?: return null
      if (geoList.length() == 0) return null

      val first = geoList.getJSONObject(0)
      val title = first.optString("title", "").takeIf { it.isNotBlank() } ?: return null
      val distMeters = first.optInt("dist", 0)
      val slug = URLEncoder.encode(title.replace(' ', '_'), "UTF-8")

      val baseResult = NotableAnalysisResult(
        isNotable = true,
        category = NotableCategory.PLACE,
        subcategory = "Geotagged Landmark (${distMeters}m away)",
        title = title,
        subtitle = "Identified via photo EXIF GPS (${"%.4f".format(lat)}, ${"%.4f".format(lon)})",
        notabilityScore = 85,
        summary = "Notable landmark located ${distMeters}m from where this photo was taken.",
        funFacts = listOf(
          "Matched via EXIF GPS coordinates (${"%.4f".format(lat)}, ${"%.4f".format(lon)}) against Wikipedia GeoSearch."
        ),
        boundingBox = NormalizedBoundingBox(150, 150, 850, 850, title),
        wikipediaUrl = "https://en.wikipedia.org/wiki/$slug",
        locationName = "${"%.4f".format(lat)}°, ${"%.4f".format(lon)}°",
        analysisSource = "Wikipedia GeoSearch",
      )
      val enriched = enrichWithWikipedia(baseResult)
      if (!enriched.wikipediaExtract.isNullOrBlank()) {
        enriched.copy(summary = enriched.wikipediaExtract)
      } else {
        enriched
      }
    }.getOrNull()
  }

  private fun encodeBitmapToBase64(bitmap: Bitmap, quality: Int = 82): String {
    val out = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
    return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
  }
}
