package com.vibes.notably.ui.main

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vibes.notably.data.DemoPhotoGenerator
import com.vibes.notably.data.DemoSampleSpec
import com.vibes.notably.data.NotableAnalyzer
import com.vibes.notably.data.NotablyRepository
import com.vibes.notably.model.AppSettings
import com.vibes.notably.model.BackgroundSyncStatus
import com.vibes.notably.model.NotableCategory
import com.vibes.notably.model.PhotoCacheStats
import com.vibes.notably.model.ScannedPhotoRecord
import com.vibes.notably.notifications.GogglesNotificationHelper
import com.vibes.notably.worker.PhotoScanWorker
import com.vibes.notably.worker.PhotoWatcherService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class FeedFilter(val label: String) {
  ALL_NOTABLE("All Notable"),
  PEOPLE("👤 People"),
  PLACES("🏛️ Places"),
  THINGS("🎨 Things"),
  SKIPPED("📷 Skipped"),
}

data class MainUiState(
  val records: List<ScannedPhotoRecord> = emptyList(),
  val filteredRecords: List<ScannedPhotoRecord> = emptyList(),
  val selectedFilter: FeedFilter = FeedFilter.ALL_NOTABLE,
  val settings: AppSettings = AppSettings(),
  val isScanning: Boolean = false,
  val statusMessage: String? = null,
  val selectedRecord: ScannedPhotoRecord? = null,
) {
  val notableCount: Int get() = records.count { it.analysis.isNotable }
  val skippedCount: Int get() = records.count { !it.analysis.isNotable }
}

class MainScreenViewModel(application: Application) : AndroidViewModel(application) {

  private val repo = NotablyRepository.getInstance(application)

  private val _selectedFilter = MutableStateFlow(FeedFilter.ALL_NOTABLE)
  private val _selectedRecordId = MutableStateFlow<String?>(null)

  private val _activeDemoScanSpec = MutableStateFlow<DemoSampleSpec?>(null)
  val activeDemoScanSpec: StateFlow<DemoSampleSpec?> = _activeDemoScanSpec.asStateFlow()

  private val _isTestingApi = MutableStateFlow(false)
  val isTestingApi: StateFlow<Boolean> = _isTestingApi.asStateFlow()

  private val _apiTestStatus = MutableStateFlow<String?>(null)
  val apiTestStatus: StateFlow<String?> = _apiTestStatus.asStateFlow()

  val cacheStats: StateFlow<PhotoCacheStats> = repo.cacheStats
  val backgroundSyncStatus: StateFlow<BackgroundSyncStatus> = repo.backgroundSyncStatus

  fun refreshCacheStats() {
    repo.refreshCacheStats()
  }

  fun purgeCache() {
    viewModelScope.launch {
      repo.purgeScannedCache()
    }
  }

  val uiState: StateFlow<MainUiState> = combine(
    repo.records,
    repo.settings,
    repo.isScanning,
    repo.statusMessage,
    combine(_selectedFilter, _selectedRecordId) { filter, id -> filter to id },
  ) { records, settings, isScanning, statusMsg, (filter, selectedId) ->
    val filtered = when (filter) {
      FeedFilter.ALL_NOTABLE -> records.filter { it.analysis.isNotable }
      FeedFilter.PEOPLE -> records.filter { it.analysis.isNotable && it.analysis.category == NotableCategory.PERSON }
      FeedFilter.PLACES -> records.filter { it.analysis.isNotable && it.analysis.category == NotableCategory.PLACE }
      FeedFilter.THINGS -> records.filter { it.analysis.isNotable && it.analysis.category == NotableCategory.THING }
      FeedFilter.SKIPPED -> records.filter { !it.analysis.isNotable }
    }
    MainUiState(
      records = records,
      filteredRecords = filtered,
      selectedFilter = filter,
      settings = settings,
      isScanning = isScanning,
      statusMessage = statusMsg,
      selectedRecord = records.firstOrNull { it.id == selectedId },
    )
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5_000),
    initialValue = MainUiState(),
  )

  fun selectFilter(filter: FeedFilter) {
    _selectedFilter.value = filter
  }

  fun openRecordDetails(recordId: String?) {
    _selectedRecordId.value = recordId
  }

  fun dismissStatusMessage() {
    repo.clearStatusMessage()
  }

  fun showStatusMessage(message: String) {
    repo.postStatusMessage(message)
  }

  fun updateSettings(transform: (AppSettings) -> AppSettings) {
    repo.updateSettings(transform)
    val app = getApplication<Application>()
    val updated = repo.settings.value
    PhotoScanWorker.syncWorkerSchedule(app, updated.autoScanNewPhotos)
    PhotoWatcherService.syncServiceState(
      app,
      shouldRun = updated.autoScanNewPhotos && updated.persistentBackgroundWatcher,
    )
  }

  fun onPermissionsGranted() {
    val app = getApplication<Application>()
    val current = repo.settings.value
    repo.markWatermarkNow()
    PhotoScanWorker.syncWorkerSchedule(app, current.autoScanNewPhotos)
    PhotoWatcherService.syncServiceState(
      app,
      shouldRun = current.autoScanNewPhotos && current.persistentBackgroundWatcher,
    )
    repo.postStatusMessage("Permissions granted! Watching for new pictures you take from now on.")
  }

  fun testApiConnection(apiKeyDraft: String) {
    viewModelScope.launch {
      val cleanKey = apiKeyDraft.trim()
      repo.updateSettings { it.copy(geminiApiKey = cleanKey) }
      _isTestingApi.value = true
      _apiTestStatus.value = "Testing Gemini API connection…"
      val model = repo.settings.value.geminiModel
      val result = NotableAnalyzer.verifyApiKey(apiKey = cleanKey, preferredModel = model)
      result.fold(
        onSuccess = { msg ->
          _apiTestStatus.value = "✅ $msg"
          repo.postStatusMessage(msg)
        },
        onFailure = { err ->
          _apiTestStatus.value = "❌ ${err.message ?: "Connection failed"}"
          repo.postStatusMessage("API test failed: ${err.message?.take(80)}")
        },
      )
      _isTestingApi.value = false
    }
  }

  fun scanRecentCameraPhotos() {
    viewModelScope.launch {
      val app = getApplication<Application>()
      runCatching {
        var hasMore = true
        var batches = 0
        while (hasMore && batches < 5) {
          val result = repo.scanNewMediaStorePhotos(maxPhotosToScan = 8)
          batches++
          hasMore = result.hasMorePending
        }
        if (hasMore) {
          PhotoScanWorker.schedulePendingOfflineSync(app, replace = true)
        }
      }.onFailure {
        PhotoScanWorker.schedulePendingOfflineSync(app, replace = false)
      }
    }
  }

  fun scanPickedPhoto(uri: Uri) {
    viewModelScope.launch {
      runCatching {
        val record = repo.scanSingleUri(uri = uri, forceNotifyIfNotable = true)
        _selectedRecordId.value = record.id
      }.onFailure { err ->
        repo.postStatusMessage("⚠️ ${err.message ?: "Scan failed — please try again."}")
      }
    }
  }

  /**
   * Simulates taking a new photo with the phone camera:
   * saves the sample image with EXIF GPS tags into MediaStore, runs the Goggles analyzer,
   * and pops up the rich Android system notification if notable!
   */
  fun simulateNewCameraPhoto(spec: DemoSampleSpec) {
    viewModelScope.launch {
      _activeDemoScanSpec.value = spec
      val app = getApplication<Application>()
      val savedUri = DemoPhotoGenerator.saveSamplePhotoToMediaStore(app, spec)
        ?: Uri.parse("demo://${spec.id}")
      val record = repo.scanSingleUri(
        uri = savedUri,
        displayNameOverride = "${spec.fileNamePrefix}_${System.currentTimeMillis() % 10000}.jpg",
        demoSampleId = spec.id,
        forceNotifyIfNotable = true,
      )
      _activeDemoScanSpec.value = null
      if (!record.analysis.isNotable) {
        _selectedFilter.value = FeedFilter.SKIPPED
      } else if (_selectedFilter.value == FeedFilter.SKIPPED) {
        _selectedFilter.value = FeedFilter.ALL_NOTABLE
      }
      _selectedRecordId.value = record.id
    }
  }

  fun resendNotification(record: ScannedPhotoRecord) {
    val app = getApplication<Application>()
    val ok = GogglesNotificationHelper.postDiscoveryNotification(
      context = app,
      record = record,
      drawReticle = repo.settings.value.drawReticleInNotification,
    )
    if (ok) {
      repo.postStatusMessage("Popped up notification for ${record.analysis.title}!")
    } else {
      repo.postStatusMessage("Grant Notification permission first to see popup alerts.")
    }
  }

  fun deleteRecord(id: String) {
    if (_selectedRecordId.value == id) {
      _selectedRecordId.value = null
    }
    repo.deleteRecord(id)
  }

  fun resetSamples() {
    repo.resetToSampleDiscoveries()
  }
}
