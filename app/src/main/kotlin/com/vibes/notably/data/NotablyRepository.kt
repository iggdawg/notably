package com.vibes.notably.data

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.vibes.notably.BuildConfig
import com.vibes.notably.model.AppSettings
import com.vibes.notably.model.BackgroundSyncStatus
import com.vibes.notably.model.PhotoCacheStats
import com.vibes.notably.model.ScanBatchResult
import com.vibes.notably.model.ScannedPhotoRecord
import com.vibes.notably.model.formatByteSize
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
  private val scannedPhotosDir: File
    get() = File(appContext.filesDir, NotablyCacheDocumentsProvider.SCANNED_PHOTOS_DIR_NAME).apply {
      if (!exists()) mkdirs()
    }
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

  private val _cacheStats = MutableStateFlow(computeCacheStats())
  val cacheStats: StateFlow<PhotoCacheStats> = _cacheStats.asStateFlow()

  private val _backgroundSyncStatus = MutableStateFlow(loadBackgroundSyncStatus())
  val backgroundSyncStatus: StateFlow<BackgroundSyncStatus> = _backgroundSyncStatus.asStateFlow()

  private fun loadBackgroundSyncStatus(): BackgroundSyncStatus {
    val raw = prefs.getString(KEY_BG_SYNC_STATUS_JSON, null) ?: return BackgroundSyncStatus()
    return runCatching { json.decodeFromString<BackgroundSyncStatus>(raw) }
      .getOrDefault(BackgroundSyncStatus())
  }

  fun recordBackgroundSyncEvent(trigger: String, summary: String) {
    val updated = BackgroundSyncStatus(
      lastRunMillis = System.currentTimeMillis(),
      lastTrigger = trigger,
      lastSummary = summary,
    )
    _backgroundSyncStatus.value = updated
    prefs.edit().putString(KEY_BG_SYNC_STATUS_JSON, json.encodeToString(updated)).apply()
  }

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
    if (
      base.geminiModel == "gemini-4-argon" ||
      base.geminiModel == "gemini-4-hydrogen"
    ) {
      base = base.copy(geminiModel = "gemini-helium")
      prefs.edit().putString(KEY_SETTINGS_JSON, json.encodeToString(base)).apply()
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
      File(scannedPhotosDir, "$id.jpg").delete()
    }
    refreshCacheStats()
    notifyDocumentsChanged()
    val updated = _records.value.filterNot { it.id == id }
    _records.value = updated
    saveRecordsInternal(updated)
  }

  private fun computeCacheStats(): PhotoCacheStats {
    val dir = scannedPhotosDir
    val files = dir.listFiles()?.filter { it.isFile }.orEmpty()
    val totalBytes = files.sumOf { it.length() }
    return PhotoCacheStats(
      fileCount = files.size,
      totalBytes = totalBytes,
      cacheDirPath = dir.absolutePath,
    )
  }

  fun refreshCacheStats() {
    _cacheStats.value = computeCacheStats()
  }

  /**
   * Deletes all cached JPEG copies in `filesDir/scanned_photos` and returns (deletedCount, freedBytes).
   */
  suspend fun purgeScannedCache(): Pair<Int, Long> = withContext(Dispatchers.IO) {
    val dir = scannedPhotosDir
    val files = dir.listFiles()?.filter { it.isFile }.orEmpty()
    var deletedCount = 0
    var freedBytes = 0L
    for (file in files) {
      val len = file.length()
      if (file.delete()) {
        deletedCount++
        freedBytes += len
      }
    }
    refreshCacheStats()
    notifyDocumentsChanged()
    _statusMessage.value = if (deletedCount > 0) {
      "Purged $deletedCount cached photo(s) • Freed ${formatByteSize(freedBytes)}"
    } else {
      "Scanned photo cache is already empty"
    }
    deletedCount to freedBytes
  }

  private fun notifyDocumentsChanged() {
    runCatching {
      val authority = "${appContext.packageName}.documents"
      appContext.contentResolver.notifyChange(
        DocumentsContract.buildChildDocumentsUri(
          authority,
          NotablyCacheDocumentsProvider.ROOT_DOC_ID,
        ),
        null,
      )
    }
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
      val outFile = File(scannedPhotosDir, "$recordId.jpg")
      FileOutputStream(outFile).use { out ->
        bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
      }
      refreshCacheStats()
      notifyDocumentsChanged()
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
        sourceMediaUri = uriStr,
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
        (it.mediaUri == uriStr || it.mediaUri == persistedUriStr || it.sourceMediaUri == uriStr) &&
          uriStr != "demo://$demoSampleId"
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
   * Queries Android MediaStore ONLY for newly added photos taken at or after the high-water mark
   * timestamp (`KEY_WATERMARK_EPOCH_SEC`) in chronological oldest-first (`DATE_ADDED ASC`) order.
   *
   * This ensures Notably NEVER scans your historical pre-install photo roll while guaranteeing
   * that if you take dozens of photos off-grid without cell service, every single photo is
   * preserved in queue and synced sequentially once connectivity returns.
   */
  suspend fun scanNewMediaStorePhotos(maxPhotosToScan: Int = 8): ScanBatchResult = scanMutex.withLock {
    withContext(Dispatchers.IO) {
      _isScanning.value = true
      try {
        val currentSettings = _settings.value
        val alreadyScannedUris = _records.value
          .flatMap { listOfNotNull(it.mediaUri, it.sourceMediaUri) }
          .toSet()
        val alreadyScannedNames = _records.value.map { it.displayName }.toSet()
        val watermarkEpochSec = prefs.getLong(
          KEY_WATERMARK_EPOCH_SEC,
          System.currentTimeMillis() / 1000L,
        )

        val projection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.MediaColumns.IS_PENDING,
          )
        } else {
          arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
          )
        }
        // Match photos added at or after the watermark timestamp, oldest first!
        val selection = "${MediaStore.Images.Media.DATE_ADDED} >= ?"
        val selectionArgs = arrayOf(watermarkEpochSec.toString())
        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} ASC, ${MediaStore.Images.Media._ID} ASC"

        val candidates = mutableListOf<Triple<Uri, String, Long>>()
        var extraPendingCount = 0
        var inFlightCameraPhotosCount = 0
        var firstInFlightDateAddedSec: Long? = null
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
            val isPendingCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
              cursor.getColumnIndex(MediaStore.MediaColumns.IS_PENDING)
            } else {
              -1
            }

            while (cursor.moveToNext()) {
              val id = cursor.getLong(idCol)
              val name = cursor.getString(nameCol) ?: "IMG_$id.jpg"
              val dateAddedSec = cursor.getLong(dateAddedCol)
              val bucket = if (bucketCol >= 0) cursor.getString(bucketCol) ?: "" else ""
              val isPending = if (isPendingCol >= 0) cursor.getInt(isPendingCol) != 0 else false
              if (isPending) {
                inFlightCameraPhotosCount++
                if (firstInFlightDateAddedSec == null) {
                  firstInFlightDateAddedSec = dateAddedSec
                }
                continue
              }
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
              if (candidates.size < maxPhotosToScan) {
                candidates.add(Triple(contentUri, name, dateAddedSec))
              } else {
                extraPendingCount++
              }
            }
          }
        }

        if (candidates.isEmpty()) {
          if (inFlightCameraPhotosCount == 0) {
            _statusMessage.value = "Watching for new photos — no new pictures taken since last check."
          }
          return@withContext ScanBatchResult(
            scannedCount = 0,
            notableCount = 0,
            hasMorePending = false,
            pendingRemainingCount = 0,
            hasInFlightCameraPhotos = inFlightCameraPhotosCount > 0,
          )
        }

        var scannedCount = 0
        var notableFoundCount = 0

        // Process oldest-to-newest and save the high-water mark after each photo succeeds
        // so partial progress across a large offline backlog is never lost if signal drops mid-sync.
        for ((index, candidate) in candidates.withIndex()) {
          val (uri, name, dateAddedSec) = candidate
          val matchedSpec = DemoPhotoGenerator.matchByDisplayName(name)
          try {
            val record = scanSingleUri(
              uri = uri,
              displayNameOverride = name,
              demoSampleId = matchedSpec?.id,
            )
            scannedCount++
            if (record.analysis.isNotable) {
              notableFoundCount++
            }
            val safeWatermarkTarget = if (firstInFlightDateAddedSec != null) {
              minOf(dateAddedSec, firstInFlightDateAddedSec)
            } else {
              dateAddedSec
            }
            if (safeWatermarkTarget > newestDateAddedSec) {
              newestDateAddedSec = safeWatermarkTarget
            }
            prefs.edit().putLong(KEY_WATERMARK_EPOCH_SEC, newestDateAddedSec).apply()
          } catch (e: TransientApiException) {
            val remainingUnscanned = (candidates.size - index) + extraPendingCount
            _statusMessage.value =
              "⚠️ ${e.message} ($remainingUnscanned photo(s) queued for automatic sync when online)."
            throw e
          }
        }

        _statusMessage.value = if (extraPendingCount > 0) {
          "Scanned $scannedCount photo(s) ($notableFoundCount notable) • Syncing $extraPendingCount more queued photo(s)…"
        } else {
          "Scanned $scannedCount new photo(s): $notableFoundCount notable discovery(s)!"
        }
        ScanBatchResult(
          scannedCount = scannedCount,
          notableCount = notableFoundCount,
          hasMorePending = extraPendingCount > 0,
          pendingRemainingCount = extraPendingCount,
          hasInFlightCameraPhotos = inFlightCameraPhotosCount > 0,
        )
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
    private const val KEY_BG_SYNC_STATUS_JSON = "bg_sync_status_json_v1"

    @Volatile
    private var instance: NotablyRepository? = null

    fun getInstance(context: Context): NotablyRepository {
      return instance ?: synchronized(this) {
        instance ?: NotablyRepository(context.applicationContext).also { instance = it }
      }
    }
  }
}
