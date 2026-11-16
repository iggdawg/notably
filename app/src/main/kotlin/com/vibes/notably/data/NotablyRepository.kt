package com.vibes.notably.data

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import com.vibes.notably.BuildConfig
import com.vibes.notably.model.AppSettings
import com.vibes.notably.model.ScannedPhotoRecord
import com.vibes.notably.notifications.GogglesNotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class NotablyRepository private constructor(private val appContext: Context) {

  private val prefs = appContext.getSharedPreferences("notably_prefs", Context.MODE_PRIVATE)
  private val recordsFile = File(appContext.filesDir, "notably_records_v1.json")
  private val scanMutex = Mutex()

  private val json = Json {
    ignoreUnknownKeys = true
    prettyPrint = true
    encodeDefaults = true
  }

  init {
    // Initialize the high-water mark timestamp on first run so background scanning ONLY
    // inspects brand-new photos taken from this moment forward, never old camera roll history.
    if (!prefs.contains(KEY_WATERMARK_EPOCH_SEC)) {
      prefs.edit().putLong(KEY_WATERMARK_EPOCH_SEC, System.currentTimeMillis() / 1000L).apply()
    }
  }

  private val _settings = MutableStateFlow(loadSettings())
  val settings: StateFlow<AppSettings> = _settings.asStateFlow()

  private val _records = MutableStateFlow(loadOrSeedRecords())
  val records: StateFlow<List<ScannedPhotoRecord>> = _records.asStateFlow()

  private val _isScanning = MutableStateFlow(false)
  val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

  private val _statusMessage = MutableStateFlow<String?>(null)
  val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

  private fun loadSettings(): AppSettings {
    val raw = prefs.getString(KEY_SETTINGS_JSON, null)
    val parsed = if (raw != null) {
      runCatching { json.decodeFromString<AppSettings>(raw) }.getOrNull()
    } else {
      null
    }
    var base = parsed ?: AppSettings()
    if (!prefs.getBoolean(KEY_MIGRATED_DEFAULT_35_LITE, false)) {
      base = base.copy(geminiModel = "gemini-3.5-flash-lite")
      prefs.edit()
        .putBoolean(KEY_MIGRATED_DEFAULT_35_LITE, true)
        .putString(KEY_SETTINGS_JSON, json.encodeToString(base))
        .apply()
    }
    return if (base.geminiApiKey.isBlank() && BuildConfig.DEFAULT_GEMINI_API_KEY.isNotBlank()) {
      base.copy(geminiApiKey = BuildConfig.DEFAULT_GEMINI_API_KEY)
    } else {
      base
    }
  }

  fun updateSettings(transform: (AppSettings) -> AppSettings) {
    val updated = transform(_settings.value)
    _settings.value = updated
    prefs.edit().putString(KEY_SETTINGS_JSON, json.encodeToString(updated)).apply()
  }

  /**
   * Resets the watermark to the current timestamp so only photos taken from now on are scanned.
   */
  fun markWatermarkNow() {
    prefs.edit().putLong(KEY_WATERMARK_EPOCH_SEC, System.currentTimeMillis() / 1000L).apply()
  }

  fun clearStatusMessage() {
    _statusMessage.value = null
  }

  fun postStatusMessage(msg: String) {
    _statusMessage.value = msg
  }

  private fun loadOrSeedRecords(): List<ScannedPhotoRecord> {
    if (recordsFile.exists()) {
      val existing = runCatching {
        json.decodeFromString<List<ScannedPhotoRecord>>(recordsFile.readText())
      }.getOrNull()
      if (!existing.isNullOrEmpty()) {
        return existing.sortedByDescending { it.scannedAtMillis }
      }
    }
    val seeded = createInitialSeedRecords()
    saveRecordsInternal(seeded)
    return seeded
  }

  private fun createInitialSeedRecords(): List<ScannedPhotoRecord> {
    val now = System.currentTimeMillis()
    val seedIds = listOf("eiffel_tower", "albert_einstein", "mona_lisa")
    return seedIds.mapIndexedNotNull { index, sampleId ->
      val spec = DemoPhotoGenerator.findBySampleId(sampleId) ?: return@mapIndexedNotNull null
      val offsetMs = (index + 1) * 18 * 60 * 1000L
      ScannedPhotoRecord(
        id = "seed_${spec.id}",
        mediaUri = "demo://${spec.id}",
        displayName = "${spec.fileNamePrefix}.jpg",
        dateTakenMillis = now - offsetMs,
        scannedAtMillis = now - offsetMs + 2500L,
        latitude = spec.latitude,
        longitude = spec.longitude,
        analysis = spec.result,
        notified = true,
        demoSampleId = spec.id,
      )
    }
  }

  private fun saveRecordsInternal(list: List<ScannedPhotoRecord>) {
    runCatching {
      recordsFile.writeText(json.encodeToString(list))
    }
  }

  fun deleteRecord(id: String) {
    runCatching {
      File(File(appContext.filesDir, "scanned_photos"), "$id.jpg").delete()
    }
    val updated = _records.value.filterNot { it.id == id }
    _records.value = updated
    saveRecordsInternal(updated)
  }

  /**
   * Persists a local 960px JPEG copy of a scanned photo inside `filesDir/scanned_photos/{recordId}.jpg`.
   * Android's Photo Picker (`content://media/picker/...`) grants only temporary URI read access
   * that expires when the app closes; caching a local copy guarantees the user's photo always
   * displays across app restarts and reboots.
   */
  private fun persistScannedPhotoCopy(sourceUriStr: String, recordId: String): String {
    if (sourceUriStr.startsWith("demo://")) return sourceUriStr
    return runCatching {
      val uri = Uri.parse(sourceUriStr)
      runCatching {
        appContext.contentResolver.takePersistableUriPermission(
          uri,
          Intent.FLAG_GRANT_READ_URI_PERMISSION,
        )
      }
      val bitmap = NotableAnalyzer.loadDownscaledBitmap(appContext, sourceUriStr, maxDimension = 960)
        ?: return@runCatching sourceUriStr
      val dir = File(appContext.filesDir, "scanned_photos").apply { mkdirs() }
      val outFile = File(dir, "$recordId.jpg")
      FileOutputStream(outFile).use { out ->
        bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
      }
      Uri.fromFile(outFile).toString()
    }.getOrDefault(sourceUriStr)
  }

  fun resetToSampleDiscoveries() {
    val seeded = createInitialSeedRecords()
    _records.value = seeded
    saveRecordsInternal(seeded)
    markWatermarkNow()
    _statusMessage.value = "Restored sample Google Goggles discoveries"
  }

  /**
   * Scans a single photo URI (from MediaStore observer, Photo Picker, Camera, or Demo generator),
   * stores the record, and triggers the rich notification if notable!
   */
  suspend fun scanSingleUri(
    uri: Uri,
    displayNameOverride: String? = null,
    demoSampleId: String? = null,
    forceNotifyIfNotable: Boolean = false,
  ): ScannedPhotoRecord = withContext(Dispatchers.IO) {
    _isScanning.value = true
    try {
      val uriStr = uri.toString()
      val displayName = displayNameOverride ?: resolveDisplayName(uri) ?: "IMG_${System.currentTimeMillis()}.jpg"
      val currentSettings = _settings.value

      _statusMessage.value = "Goggles scanning $displayName…"

      val (analysis, metadata) = NotableAnalyzer.analyzePhoto(
        context = appContext,
        uriString = uriStr,
        displayName = displayName,
        settings = currentSettings,
        demoSampleId = demoSampleId,
        onProgressStatus = { msg -> _statusMessage.value = msg },
      )

      val now = System.currentTimeMillis()
      val shouldNotify = if (forceNotifyIfNotable) {
        analysis.isNotable
      } else {
        currentSettings.shouldNotifyFor(analysis)
      }

      val recordId = UUID.randomUUID().toString()
      val persistedUriStr = persistScannedPhotoCopy(uriStr, recordId)

      var record = ScannedPhotoRecord(
        id = recordId,
        mediaUri = persistedUriStr,
        displayName = displayName,
        dateTakenMillis = now,
        scannedAtMillis = now,
        latitude = metadata.latitude,
        longitude = metadata.longitude,
        analysis = analysis,
        notified = false,
        demoSampleId = demoSampleId,
      )

      if (shouldNotify) {
        val posted = GogglesNotificationHelper.postDiscoveryNotification(
          context = appContext,
          record = record,
          drawReticle = currentSettings.drawReticleInNotification,
        )
        record = record.copy(notified = posted)
      }

      val updated = listOf(record) + _records.value.filterNot {
        (it.mediaUri == uriStr || it.mediaUri == persistedUriStr) && uriStr != "demo://$demoSampleId"
      }
      _records.value = updated
      saveRecordsInternal(updated)

      _statusMessage.value = if (analysis.isNotable) {
        "${analysis.category.badgeEmoji} Found ${analysis.title} (${analysis.notabilityScore}% match)!" +
          if (record.notified) " Notification popped up." else ""
      } else {
        "Scanned $displayName — No notable person, place, or thing found (quietly skipped)."
      }

      record
    } finally {
      _isScanning.value = false
    }
  }

  /**
   * Queries Android MediaStore ONLY for newly added photos taken after the high-water mark
   * timestamp (`KEY_WATERMARK_EPOCH_SEC`), ensuring Notably NEVER scans your historical photo roll.
   */
  suspend fun scanNewMediaStorePhotos(maxPhotosToScan: Int = 5): Int = scanMutex.withLock {
    withContext(Dispatchers.IO) {
      _isScanning.value = true
      try {
        val currentSettings = _settings.value
        val alreadyScannedUris = _records.value.map { it.mediaUri }.toSet()
        val alreadyScannedNames = _records.value.map { it.displayName }.toSet()
        val watermarkEpochSec = prefs.getLong(
          KEY_WATERMARK_EPOCH_SEC,
          System.currentTimeMillis() / 1000L,
        )

        val projection = arrayOf(
          MediaStore.Images.Media._ID,
          MediaStore.Images.Media.DISPLAY_NAME,
          MediaStore.Images.Media.DATE_ADDED,
          MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
        )
        // Only match photos added at or after the watermark timestamp!
        val selection = "${MediaStore.Images.Media.DATE_ADDED} >= ?"
        val selectionArgs = arrayOf(watermarkEpochSec.toString())
        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

        val candidates = mutableListOf<Triple<Uri, String, Long>>()
        var newestDateAddedSec = watermarkEpochSec

        runCatching {
          appContext.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            sortOrder,
          )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val bucketCol = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)

            while (cursor.moveToNext() && candidates.size < maxPhotosToScan) {
              val id = cursor.getLong(idCol)
              val name = cursor.getString(nameCol) ?: "IMG_$id.jpg"
              val dateAddedSec = cursor.getLong(dateAddedCol)
              val bucket = if (bucketCol >= 0) cursor.getString(bucketCol) ?: "" else ""
              val contentUri = ContentUris.withAppendedId(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                id,
              )
              if (contentUri.toString() in alreadyScannedUris || name in alreadyScannedNames) {
                continue
              }
              if (currentSettings.cameraFolderOnly) {
                val isCamera = bucket.contains("Camera", ignoreCase = true) ||
                  name.startsWith("IMG_", ignoreCase = true) ||
                  name.startsWith("PXL_", ignoreCase = true)
                if (!isCamera) continue
              }
              candidates.add(Triple(contentUri, name, dateAddedSec))
            }
          }
        }

        if (candidates.isEmpty()) {
          _statusMessage.value = "Watching for new photos — no new pictures taken since last check."
          return@withContext 0
        }

        var notableFoundCount = 0
        var transientFailure: TransientApiException? = null
        var allSucceeded = true

        // Process oldest-to-newest so watermark only advances up to the last successfully analyzed photo
        for ((uri, name, dateAddedSec) in candidates.reversed()) {
          val matchedSpec = DemoPhotoGenerator.matchByDisplayName(name)
          try {
            val record = scanSingleUri(
              uri = uri,
              displayNameOverride = name,
              demoSampleId = matchedSpec?.id,
            )
            if (record.analysis.isNotable) {
              notableFoundCount++
            }
            if (allSucceeded && dateAddedSec > newestDateAddedSec) {
              newestDateAddedSec = dateAddedSec
            }
          } catch (e: TransientApiException) {
            allSucceeded = false
            transientFailure = e
            _statusMessage.value = "⚠️ ${e.message} — Photo kept in queue for automatic retry."
          }
        }

        // Advance high-water mark only up to the newest photo that succeeded without transient failure
        prefs.edit().putLong(KEY_WATERMARK_EPOCH_SEC, newestDateAddedSec).apply()

        if (transientFailure != null) {
          throw transientFailure
        }

        _statusMessage.value =
          "Scanned ${candidates.size} new photo(s): $notableFoundCount notable discovery(s)!"
        candidates.size
      } finally {
        _isScanning.value = false
      }
    }
  }

  private fun resolveDisplayName(uri: Uri): String? {
    return runCatching {
      appContext.contentResolver.query(
        uri,
        arrayOf(MediaStore.Images.Media.DISPLAY_NAME),
        null,
        null,
        null,
      )?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
      }
    }.getOrNull() ?: uri.lastPathSegment
  }

  companion object {
    private const val KEY_SETTINGS_JSON = "settings_json_v1"
    private const val KEY_WATERMARK_EPOCH_SEC = "watermark_epoch_sec_v1"
    private const val KEY_MIGRATED_DEFAULT_35_LITE = "migrated_default_35_lite_v1"

    @Volatile
    private var instance: NotablyRepository? = null

    fun getInstance(context: Context): NotablyRepository {
      return instance ?: synchronized(this) {
        instance ?: NotablyRepository(context.applicationContext).also { instance = it }
      }
    }
  }
}
