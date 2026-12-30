package com.vibes.notably.ui.main

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import com.vibes.notably.data.DemoPhotoGenerator
import com.vibes.notably.data.DemoSampleSpec
import com.vibes.notably.data.NotableAnalyzer
import com.vibes.notably.data.NotablyCacheDocumentsProvider
import com.vibes.notably.model.AppSettings
import com.vibes.notably.model.BackgroundSyncStatus
import com.vibes.notably.model.NormalizedBoundingBox
import com.vibes.notably.model.NotableCategory
import com.vibes.notably.model.PhotoCacheStats
import com.vibes.notably.model.ScannedPhotoRecord
import com.vibes.notably.ui.theme.NotablyTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class BottomTab(val title: String) {
  DISCOVERIES("Discoveries"),
  GOGGLES_LAB("Goggles Lab"),
  SETTINGS("Settings"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
  onItemClick: (NavKey) -> Unit = {},
  initialDiscoveryId: String? = null,
  sharedImageUri: Uri? = null,
  viewModel: MainScreenViewModel = viewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val activeDemoSpec by viewModel.activeDemoScanSpec.collectAsStateWithLifecycle()
  val isTestingApi by viewModel.isTestingApi.collectAsStateWithLifecycle()
  val apiTestStatus by viewModel.apiTestStatus.collectAsStateWithLifecycle()
  val cacheStats by viewModel.cacheStats.collectAsStateWithLifecycle()
  val backgroundSyncStatus by viewModel.backgroundSyncStatus.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  var currentTab by rememberSaveable { mutableStateOf(BottomTab.DISCOVERIES) }
  var isBatteryUnrestricted by remember {
    mutableStateOf(isIgnoringBatteryOptimizations(context))
  }
  val snackbarHostState = remember { SnackbarHostState() }

  // Refresh scanned photo cache stats & battery status whenever Settings opens or app resumes
  LaunchedEffect(currentTab) {
    if (currentTab == BottomTab.SETTINGS) {
      viewModel.refreshCacheStats()
      isBatteryUnrestricted = isIgnoringBatteryOptimizations(context)
    }
  }
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        viewModel.refreshCacheStats()
        isBatteryUnrestricted = isIgnoringBatteryOptimizations(context)
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  // Open specific discovery when launched from a notification tap
  LaunchedEffect(initialDiscoveryId) {
    if (!initialDiscoveryId.isNullOrBlank()) {
      viewModel.openRecordDetails(initialDiscoveryId)
    }
  }

  // Scan shared image when launched via Android Share Sheet (ACTION_SEND)
  LaunchedEffect(sharedImageUri) {
    if (sharedImageUri != null) {
      viewModel.scanPickedPhoto(sharedImageUri)
    }
  }

  // Display status snackbars
  LaunchedEffect(uiState.statusMessage) {
    val msg = uiState.statusMessage
    if (!msg.isNullOrBlank()) {
      snackbarHostState.showSnackbar(msg)
      viewModel.dismissStatusMessage()
    }
  }

  // Check runtime permissions (Notifications + Media Read)
  var permissionsGranted by remember {
    mutableStateOf(checkEssentialPermissions(context))
  }
  val permissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions()
  ) {
    permissionsGranted = checkEssentialPermissions(context)
    if (permissionsGranted) {
      viewModel.onPermissionsGranted()
    }
  }

  val photoPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      viewModel.scanPickedPhoto(uri)
    }
  }

  val cacheExplorerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult()
  ) {
    viewModel.refreshCacheStats()
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Surface(
              color = MaterialTheme.colorScheme.primaryContainer,
              shape = RoundedCornerShape(10.dp),
            ) {
              Icon(
                imageVector = Icons.Default.ImageSearch,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(7.dp).size(22.dp),
              )
            }
            Column {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Text(
                  text = "Notably",
                  style = MaterialTheme.typography.titleLarge,
                  fontWeight = FontWeight.Bold,
                )
                Surface(
                  color = if (uiState.settings.autoScanNewPhotos) {
                    Color(0xFF00C853).copy(alpha = 0.16f)
                  } else {
                    MaterialTheme.colorScheme.surfaceVariant
                  },
                  shape = CircleShape,
                ) {
                  Text(
                    text = if (uiState.settings.autoScanNewPhotos) "● GOGGLES ON" else "○ PAUSED",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (uiState.settings.autoScanNewPhotos) {
                      Color(0xFF00C853)
                    } else {
                      MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                  )
                }
              }
              Text(
                text = "Auto-Notify on Notable People, Places & Things",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        },
        actions = {
          IconButton(
            onClick = {
              photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
              )
            }
          ) {
            Icon(
              imageVector = Icons.Default.PhotoLibrary,
              contentDescription = "Pick photo to scan",
            )
          }
          IconButton(
            onClick = { viewModel.scanRecentCameraPhotos() },
            enabled = !uiState.isScanning,
          ) {
            if (uiState.isScanning) {
              CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
              )
            } else {
              Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = "Scan recent camera photos",
              )
            }
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.surface,
        ),
      )
    },
    bottomBar = {
      NavigationBar {
        NavigationBarItem(
          selected = currentTab == BottomTab.DISCOVERIES,
          onClick = { currentTab = BottomTab.DISCOVERIES },
          icon = {
            Icon(Icons.Default.Explore, contentDescription = null)
          },
          label = { Text("Discoveries (${uiState.notableCount})") },
        )
        NavigationBarItem(
          selected = currentTab == BottomTab.GOGGLES_LAB,
          onClick = { currentTab = BottomTab.GOGGLES_LAB },
          icon = {
            Icon(Icons.Default.Science, contentDescription = null)
          },
          label = { Text("Goggles Lab") },
        )
        NavigationBarItem(
          selected = currentTab == BottomTab.SETTINGS,
          onClick = { currentTab = BottomTab.SETTINGS },
          icon = {
            Icon(Icons.Default.Settings, contentDescription = null)
          },
          label = { Text("Settings") },
        )
      }
    },
    snackbarHost = { SnackbarHost(snackbarHostState) },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
    ) {
      when (currentTab) {
        BottomTab.DISCOVERIES -> DiscoveriesTabContent(
          uiState = uiState,
          permissionsGranted = permissionsGranted,
          onRequestPermissions = {
            permissionLauncher.launch(requiredPermissionsArray())
          },
          onToggleAutoScan = { enabled ->
            viewModel.updateSettings { it.copy(autoScanNewPhotos = enabled) }
          },
          onFilterSelect = viewModel::selectFilter,
          onScanCameraRoll = viewModel::scanRecentCameraPhotos,
          onPickPhoto = {
            photoPickerLauncher.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
          },
          onSimulateSample = viewModel::simulateNewCameraPhoto,
          onOpenRecord = { viewModel.openRecordDetails(it.id) },
          onResendNotification = viewModel::resendNotification,
        )

        BottomTab.GOGGLES_LAB -> GogglesLabTabContent(
          isScanning = uiState.isScanning,
          activeDemoSpec = activeDemoSpec,
          onTriggerSample = viewModel::simulateNewCameraPhoto,
          onPickCustomPhoto = {
            photoPickerLauncher.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
          },
        )

        BottomTab.SETTINGS -> SettingsTabContent(
          uiState = uiState,
          cacheStats = cacheStats,
          backgroundSyncStatus = backgroundSyncStatus,
          isBatteryUnrestricted = isBatteryUnrestricted,
          isTestingApi = isTestingApi,
          apiTestStatus = apiTestStatus,
          onUpdateSettings = viewModel::updateSettings,
          onTestApiConnection = viewModel::testApiConnection,
          onRequestUnrestrictedBattery = {
            requestIgnoreBatteryOptimizations(context)
          },
          onPurgeCache = viewModel::purgeCache,
          onOpenCacheFolder = {
            val error = openCacheFolderInFileExplorer(
              context = context,
              fallbackLauncher = cacheExplorerLauncher::launch,
            )
            if (error != null) {
              viewModel.showStatusMessage(error)
            }
          },
          onResetSamples = viewModel::resetSamples,
        )
      }

      val selectedRecord = uiState.selectedRecord
      if (selectedRecord != null) {
        DiscoveryDetailSheet(
          record = selectedRecord,
          onDismiss = { viewModel.openRecordDetails(null) },
          onPopNotification = { viewModel.resendNotification(selectedRecord) },
          onDelete = { viewModel.deleteRecord(selectedRecord.id) },
        )
      }
    }
  }
}

@Composable
private fun DiscoveriesTabContent(
  uiState: MainUiState,
  permissionsGranted: Boolean,
  onRequestPermissions: () -> Unit,
  onToggleAutoScan: (Boolean) -> Unit,
  onFilterSelect: (FeedFilter) -> Unit,
  onScanCameraRoll: () -> Unit,
  onPickPhoto: () -> Unit,
  onSimulateSample: (DemoSampleSpec) -> Unit,
  onOpenRecord: (ScannedPhotoRecord) -> Unit,
  onResendNotification: (ScannedPhotoRecord) -> Unit,
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // 1. Permission Banner if Notifications or Media access not yet granted
    if (!permissionsGranted) {
      item {
        Card(
          colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
          ),
          shape = RoundedCornerShape(16.dp),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Default.NotificationsActive,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
              )
              Text(
                text = "Enable Photo Watcher & Notification Popups",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
              )
            }
            Text(
              text = "Grant notification and photo access so Notably can automatically inspect new pictures you take and pop up a rich Google Goggles alert whenever a notable person, place, or thing appears.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Button(
              onClick = onRequestPermissions,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text("Grant Notification & Camera Roll Permissions")
            }
          }
        }
      }
    }

    // 2. Google Goggles Background Watcher Status Card
    item {
      ElevatedCard(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(
          containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = Icons.Default.AutoAwesome,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = "Background Camera Watcher",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                )
              }
              Text(
                text = if (uiState.settings.autoScanNewPhotos) {
                  "Watching MediaStore for new photos • Notifies on ≥${uiState.settings.minNotabilityScore}% match"
                } else {
                  "Background photo scanning is currently paused"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = uiState.settings.autoScanNewPhotos,
              onCheckedChange = onToggleAutoScan,
            )
          }

          AnimatedVisibility(visible = uiState.isScanning) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
              Text(
                text = "Google Goggles vision engine analyzing photo for notable people, places, or things…",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              onClick = onScanCameraRoll,
              enabled = !uiState.isScanning,
              modifier = Modifier.weight(1f),
            ) {
              Icon(
                imageVector = Icons.Default.CameraAlt,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.width(6.dp))
              Text("Scan Camera Roll")
            }
            OutlinedButton(
              onClick = onPickPhoto,
              enabled = !uiState.isScanning,
              modifier = Modifier.weight(1f),
            ) {
              Icon(
                imageVector = Icons.Default.PhotoLibrary,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.width(6.dp))
              Text("Analyze Photo")
            }
          }

          HorizontalDivider()

          // Quick "Simulate Camera Shot" strip to test the notification popup immediately
          Text(
            text = "INSTANT TEST: SIMULATE NEW CAMERA PHOTO & NOTIFICATION",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
          )
          LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(DemoPhotoGenerator.samples, key = { it.id }) { spec ->
              AssistChip(
                onClick = { onSimulateSample(spec) },
                enabled = !uiState.isScanning,
                label = {
                  Text(
                    text = "${spec.result.category.badgeEmoji} ${spec.result.title}",
                    maxLines = 1,
                  )
                },
              )
            }
          }
        }
      }
    }

    // 3. Category Filter Bar
    item {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FeedFilter.entries.forEach { filter ->
          val count = when (filter) {
            FeedFilter.ALL_NOTABLE -> uiState.notableCount
            FeedFilter.PEOPLE -> uiState.records.count { it.analysis.isNotable && it.analysis.category == NotableCategory.PERSON }
            FeedFilter.PLACES -> uiState.records.count { it.analysis.isNotable && it.analysis.category == NotableCategory.PLACE }
            FeedFilter.THINGS -> uiState.records.count { it.analysis.isNotable && it.analysis.category == NotableCategory.THING }
            FeedFilter.SKIPPED -> uiState.skippedCount
          }
          FilterChip(
            selected = uiState.selectedFilter == filter,
            onClick = { onFilterSelect(filter) },
            label = { Text("${filter.label} ($count)") },
          )
        }
      }
    }

    // 4. Discovery Cards List
    if (uiState.filteredRecords.isEmpty()) {
      item {
        OutlinedCard(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(16.dp),
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Default.ImageSearch,
              contentDescription = null,
              modifier = Modifier.size(44.dp),
              tint = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = "No photos in '${uiState.selectedFilter.label}' yet",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = "Take a picture with your camera, tap 'Scan Camera Roll', or tap any of the Instant Test chips above to see Notably detect a notable person, place, or thing and pop up a notification!",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    } else {
      items(uiState.filteredRecords, key = { it.id }) { record ->
        DiscoveryCard(
          record = record,
          onClick = { onOpenRecord(record) },
          onPopNotification = { onResendNotification(record) },
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiscoveryCard(
  record: ScannedPhotoRecord,
  onClick: () -> Unit,
  onPopNotification: () -> Unit,
) {
  val analysis = record.analysis
  val context = LocalContext.current

  ElevatedCard(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick),
    shape = RoundedCornerShape(20.dp),
  ) {
    Column {
      // Photo Header with Animated Google Goggles Bounding-Box Reticle
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(215.dp)
      ) {
        GogglesPhotoThumbnail(
          uriString = record.mediaUri,
          demoSampleId = record.demoSampleId,
          boundingBox = analysis.boundingBox,
          category = analysis.category,
          title = analysis.title,
          modifier = Modifier.fillMaxSize(),
        )

        // Top-left Category Pill
        Surface(
          color = Color(0xCC0B1219),
          shape = RoundedCornerShape(50),
          modifier = Modifier
            .align(Alignment.TopStart)
            .padding(12.dp),
        ) {
          Text(
            text = "${analysis.category.badgeEmoji} ${analysis.category.label} • ${analysis.subcategory}",
            color = Color.White,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          )
        }

        // Top-right Notability Confidence Badge
        if (analysis.isNotable) {
          Surface(
            color = Color(0xFF00E5FF),
            shape = RoundedCornerShape(50),
            modifier = Modifier
              .align(Alignment.TopEnd)
              .padding(12.dp),
          ) {
            Text(
              text = "${analysis.notabilityScore}% Notable",
              color = Color(0xFF06161E),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.ExtraBold,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
          }
        }
      }

      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.Top,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = analysis.title,
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
            )
            if (analysis.subtitle.isNotBlank()) {
              Text(
                text = analysis.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium,
              )
            }
          }
          Text(
            text = formatTimestamp(record.scannedAtMillis),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        Text(
          text = analysis.summary,
          style = MaterialTheme.typography.bodyMedium,
          maxLines = 3,
          overflow = TextOverflow.Ellipsis,
        )

        if (analysis.funFacts.isNotEmpty()) {
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
            shape = RoundedCornerShape(12.dp),
          ) {
            Row(
              modifier = Modifier.padding(10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Default.Info,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
              )
              Text(
                text = analysis.funFacts.first(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }

        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.Center,
        ) {
          if (analysis.isNotable) {
            OutlinedButton(
              onClick = onPopNotification,
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
              Icon(
                imageVector = Icons.Default.NotificationsActive,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(Modifier.width(6.dp))
              Text("Pop Notification")
            }
          }

          if (!analysis.wikipediaUrl.isNullOrBlank()) {
            TextButton(
              onClick = {
                runCatching {
                  context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(analysis.wikipediaUrl)))
                }
              }
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(Modifier.width(4.dp))
              Text("Wikipedia")
            }
          }

          Spacer(Modifier.weight(1f))

          TextButton(onClick = onClick) {
            Text("Full Details →")
          }
        }
      }
    }
  }
}

/**
 * Renders the photo bitmap along with the signature Google Goggles glowing bounding-box reticle
 * and subtle scanning animation.
 */
@Composable
fun GogglesPhotoThumbnail(
  uriString: String,
  demoSampleId: String?,
  boundingBox: NormalizedBoundingBox?,
  category: NotableCategory,
  title: String,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val loadState by produceState<Pair<Bitmap?, Boolean>>(
    initialValue = null to false,
    uriString,
    demoSampleId,
  ) {
    val bmp = withContext(Dispatchers.IO) {
      NotableAnalyzer.loadDownscaledBitmap(context, uriString, maxDimension = 960)
        ?: demoSampleId?.let { DemoPhotoGenerator.renderSampleBitmap(it, 960, 720) }
    }
    value = bmp to true
  }
  val bitmap = loadState.first
  val isLoaded = loadState.second

  val infiniteTransition = rememberInfiniteTransition(label = "goggles_reticle")
  val pulseAlpha by infiniteTransition.animateFloat(
    initialValue = 0.65f,
    targetValue = 1.0f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 1400, easing = LinearEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "pulse_alpha",
  )

  Box(
    modifier = modifier.background(Color(0xFF0E151F)),
    contentAlignment = Alignment.Center,
  ) {
    val bmp = bitmap
    if (bmp != null) {
      Image(
        bitmap = bmp.asImageBitmap(),
        contentDescription = title,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
    } else if (isLoaded) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = Icons.Default.ImageSearch,
          contentDescription = null,
          tint = Color.White.copy(alpha = 0.45f),
          modifier = Modifier.size(32.dp),
        )
        Text(
          text = "Cached image purged",
          style = MaterialTheme.typography.labelSmall,
          color = Color.White.copy(alpha = 0.6f),
        )
      }
    }

    if (boundingBox != null) {
      val clamped = boundingBox.clamped()
      val reticleColor = when (category) {
        NotableCategory.PERSON -> Color(0xFFFFAB40)
        NotableCategory.PLACE -> Color(0xFF00E5FF)
        NotableCategory.THING -> Color(0xFF69F0AE)
        NotableCategory.NONE -> Color(0xFFB0BEC5)
      }

      Canvas(modifier = Modifier.fillMaxSize()) {
        val left = (clamped.xmin / 1000f) * size.width
        val top = (clamped.ymin / 1000f) * size.height
        val right = (clamped.xmax / 1000f) * size.width
        val bottom = (clamped.ymax / 1000f) * size.height
        val boxW = (right - left).coerceAtLeast(24f)
        val boxH = (bottom - top).coerceAtLeast(24f)

        // Translucent target highlight fill
        drawRoundRect(
          color = reticleColor.copy(alpha = 0.11f * pulseAlpha),
          topLeft = Offset(left, top),
          size = Size(boxW, boxH),
          cornerRadius = CornerRadius(12.dp.toPx()),
        )

        // Dashed inner Goggles viewfinder box
        drawRoundRect(
          color = reticleColor.copy(alpha = 0.65f * pulseAlpha),
          topLeft = Offset(left, top),
          size = Size(boxW, boxH),
          cornerRadius = CornerRadius(12.dp.toPx()),
          style = Stroke(
            width = 1.8.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f),
          ),
        )

        // Heavy glowing corner brackets
        val corner = (minOf(boxW, boxH) * 0.20f).coerceIn(16.dp.toPx(), 42.dp.toPx())
        val strokeW = 3.5.dp.toPx()
        val c = reticleColor.copy(alpha = pulseAlpha)

        // Top-Left
        drawLine(c, Offset(left, top), Offset(left + corner, top), strokeW, StrokeCap.Round)
        drawLine(c, Offset(left, top), Offset(left, top + corner), strokeW, StrokeCap.Round)
        // Top-Right
        drawLine(c, Offset(right - corner, top), Offset(right, top), strokeW, StrokeCap.Round)
        drawLine(c, Offset(right, top), Offset(right, top + corner), strokeW, StrokeCap.Round)
        // Bottom-Left
        drawLine(c, Offset(left, bottom - corner), Offset(left, bottom), strokeW, StrokeCap.Round)
        drawLine(c, Offset(left, bottom), Offset(left + corner, bottom), strokeW, StrokeCap.Round)
        // Bottom-Right
        drawLine(c, Offset(right - corner, bottom), Offset(right, bottom), strokeW, StrokeCap.Round)
        drawLine(c, Offset(right, bottom - corner), Offset(right, bottom), strokeW, StrokeCap.Round)
      }
    }
  }
}

@Composable
private fun GogglesLabTabContent(
  isScanning: Boolean,
  activeDemoSpec: DemoSampleSpec?,
  onTriggerSample: (DemoSampleSpec) -> Unit,
  onPickCustomPhoto: () -> Unit,
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      Card(
        colors = CardDefaults.cardColors(
          containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
        shape = RoundedCornerShape(18.dp),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = "Google Goggles Camera Roll Simulator",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
          )
          Text(
            text = "Tap any test scene below to save a new photo with EXIF metadata directly into your phone's MediaStore gallery. Notably will detect the new picture, analyze whether a notable Person, Place, or Thing is in it, and pop up the rich BigPicture Android notification!",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
          )
          Button(
            onClick = onPickCustomPhoto,
            enabled = !isScanning,
            colors = ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
            ),
          ) {
            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Or Pick Any Photo from Your Phone")
          }
        }
      }
    }

    items(DemoPhotoGenerator.samples, key = { it.id }) { spec ->
      val isThisRunning = isScanning && activeDemoSpec?.id == spec.id
      ElevatedCard(
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier = Modifier
              .size(width = 110.dp, height = 90.dp)
              .clip(RoundedCornerShape(12.dp))
          ) {
            GogglesPhotoThumbnail(
              uriString = "demo://${spec.id}",
              demoSampleId = spec.id,
              boundingBox = spec.result.boundingBox,
              category = spec.result.category,
              title = spec.result.title,
              modifier = Modifier.fillMaxSize(),
            )
          }

          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Badge(
                containerColor = if (spec.result.isNotable) {
                  MaterialTheme.colorScheme.primary
                } else {
                  MaterialTheme.colorScheme.outline
                }
              ) {
                Text(
                  text = "${spec.result.category.badgeEmoji} ${spec.result.category.label}",
                  modifier = Modifier.padding(horizontal = 4.dp),
                )
              }
            }
            Text(
              text = spec.displayTitle,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = if (spec.result.isNotable) {
                "Triggers heads-up notification (${spec.result.notabilityScore}% match)"
              } else {
                "Mundane control photo — verifies no notification spam"
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
              onClick = { onTriggerSample(spec) },
              enabled = !isScanning,
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
              if (isThisRunning) {
                CircularProgressIndicator(
                  modifier = Modifier.size(16.dp),
                  strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(6.dp))
                Text("Scanning…")
              } else {
                Icon(
                  imageVector = Icons.Default.CameraAlt,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(if (spec.result.isNotable) "Snap & Notify" else "Snap Control Photo")
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsTabContent(
  uiState: MainUiState,
  cacheStats: PhotoCacheStats,
  backgroundSyncStatus: BackgroundSyncStatus,
  isBatteryUnrestricted: Boolean,
  isTestingApi: Boolean,
  apiTestStatus: String?,
  onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
  onTestApiConnection: (String) -> Unit,
  onRequestUnrestrictedBattery: () -> Unit,
  onPurgeCache: () -> Unit,
  onOpenCacheFolder: () -> Unit,
  onResetSamples: () -> Unit,
) {
  val settings = uiState.settings
  var apiKeyInput by remember(settings.geminiApiKey) { mutableStateOf(settings.geminiApiKey) }
  var showKey by rememberSaveable { mutableStateOf(false) }
  var showPurgeConfirmDialog by remember { mutableStateOf(false) }

  if (showPurgeConfirmDialog) {
    AlertDialog(
      onDismissRequest = { showPurgeConfirmDialog = false },
      title = { Text("Purge Scanned Photo Cache?") },
      text = {
        Text(
          "This will delete ${cacheStats.fileCount} cached photo(s) from disk and free ${cacheStats.formattedSize}. Discovery summaries will stay in your feed."
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showPurgeConfirmDialog = false
            onPurgeCache()
          },
          colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
          ),
        ) {
          Text("Purge")
        }
      },
      dismissButton = {
        TextButton(onClick = { showPurgeConfirmDialog = false }) {
          Text("Cancel")
        }
      },
    )
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    // 1. Gemini API Configuration Card
    ElevatedCard(shape = RoundedCornerShape(18.dp)) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(Icons.Default.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Text(
            text = "Gemini Vision AI Configuration",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }
        Text(
          text = "Notably uses the Gemini Interactions API (gemini-3.5-flash-lite by default) + Wikipedia REST API to recognize notable people, landmarks, artworks, and things in your photos.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedTextField(
          value = apiKeyInput,
          onValueChange = { apiKeyInput = it },
          label = { Text("Gemini API Key (AI Studio)") },
          placeholder = { Text("AIzaSy...") },
          singleLine = true,
          visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
          trailingIcon = {
            IconButton(onClick = { showKey = !showKey }) {
              Icon(
                imageVector = if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                contentDescription = "Toggle key visibility",
              )
            }
          },
          modifier = Modifier.fillMaxWidth(),
        )

        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          val models = listOf("gemini-3.5-flash-lite", "gemini-3.8-flash", "gemini-helium", "gemini-4-neon")
          models.forEach { modelName ->
            val labelText = when (modelName) {
              "gemini-helium" -> "gemini-helium (medium)"
              "gemini-4-neon" -> "gemini-neon (medium)"
              else -> modelName
            }
            FilterChip(
              selected = settings.geminiModel == modelName,
              onClick = { onUpdateSettings { it.copy(geminiModel = modelName) } },
              label = { Text(labelText, style = MaterialTheme.typography.labelSmall) },
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = {
              onUpdateSettings { it.copy(geminiApiKey = apiKeyInput.trim()) }
            },
            modifier = Modifier.weight(1f),
          ) {
            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Save API Key")
          }

          OutlinedButton(
            onClick = { onTestApiConnection(apiKeyInput) },
            enabled = !isTestingApi,
            modifier = Modifier.weight(1f),
          ) {
            if (isTestingApi) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
              Spacer(Modifier.width(6.dp))
              Text("Testing…")
            } else {
              Text("Test API")
            }
          }
        }

        if (!apiTestStatus.isNullOrBlank()) {
          Text(
            text = apiTestStatus,
            style = MaterialTheme.typography.bodySmall,
            color = if (apiTestStatus.startsWith("✅")) {
              Color(0xFF00C853)
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant
            },
            fontWeight = FontWeight.Medium,
          )
        }
      }
    }

    // 2. Notification & Category Triggers Card
    ElevatedCard(shape = RoundedCornerShape(18.dp)) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "What Should Trigger a Notification?",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )

        SettingSwitchRow(
          title = "👤 Notable People",
          subtitle = "Public figures, scientists, artists, historical portraits & statues",
          checked = settings.notifyPeople,
          onCheckedChange = { v -> onUpdateSettings { it.copy(notifyPeople = v) } },
        )
        SettingSwitchRow(
          title = "🏛️ Notable Places",
          subtitle = "Landmarks, monuments, architecture, bridges & national parks",
          checked = settings.notifyPlaces,
          onCheckedChange = { v -> onUpdateSettings { it.copy(notifyPlaces = v) } },
        )
        SettingSwitchRow(
          title = "🎨 Notable Things",
          subtitle = "Famous paintings, museum artifacts, spacecraft, books & plaques",
          checked = settings.notifyThings,
          onCheckedChange = { v -> onUpdateSettings { it.copy(notifyThings = v) } },
        )

        HorizontalDivider()

        Text(
          text = "Minimum Notability Score Threshold: ${settings.minNotabilityScore}%",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
        )
        Slider(
          value = settings.minNotabilityScore.toFloat(),
          onValueChange = { v ->
            onUpdateSettings { it.copy(minNotabilityScore = v.toInt()) }
          },
          valueRange = 40f..90f,
          steps = 9,
        )

        SettingSwitchRow(
          title = "Draw Google Goggles Reticle in Notification",
          subtitle = "Highlights the detected person, place, or thing with glowing corner brackets inside the notification image",
          checked = settings.drawReticleInNotification,
          onCheckedChange = { v -> onUpdateSettings { it.copy(drawReticleInNotification = v) } },
        )
        SettingSwitchRow(
          title = "Camera Folder Only (DCIM/Camera)",
          subtitle = "Ignore screenshots and downloaded images when background scanning",
          checked = settings.cameraFolderOnly,
          onCheckedChange = { v -> onUpdateSettings { it.copy(cameraFolderOnly = v) } },
        )
      }
    }

    // 3. Background Reliability & Health Card
    ElevatedCard(shape = RoundedCornerShape(18.dp)) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(Icons.Default.Bolt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Text(
            text = "Background Reliability & Health",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }

        Surface(
          color = if (isBatteryUnrestricted) {
            Color(0xFF00C853).copy(alpha = 0.12f)
          } else {
            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
          },
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = if (isBatteryUnrestricted) {
                "Battery Usage: Unrestricted ✅"
              } else {
                "Battery Usage: Optimized / Restricted ⚠️"
              },
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = if (isBatteryUnrestricted) {
                "Android is allowing Notably to run background photo checks without Doze throttling."
              } else {
                "Android Doze & battery optimization can delay background photo scans until you reopen the app. Set Notably to Unrestricted for reliable background alerts."
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!isBatteryUnrestricted) {
              Button(
                onClick = onRequestUnrestrictedBattery,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text("Allow Unrestricted Background Activity")
              }
            }
          }
        }

        SettingSwitchRow(
          title = "Always-On Background Watcher Service",
          subtitle = "Keeps a silent low-priority status notification active so new camera shots are detected within seconds even on strict OEM battery savers",
          checked = settings.persistentBackgroundWatcher,
          onCheckedChange = { v -> onUpdateSettings { it.copy(persistentBackgroundWatcher = v) } },
        )

        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerHighest,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(
              text = if (backgroundSyncStatus.lastRunMillis > 0L) {
                "Last Background Check: ${formatTimestamp(backgroundSyncStatus.lastRunMillis)} (${backgroundSyncStatus.lastTrigger})"
              } else {
                "Last Background Check: Waiting for first background run"
              },
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
            )
            if (backgroundSyncStatus.lastSummary.isNotBlank()) {
              Text(
                text = backgroundSyncStatus.lastSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }

    // 4. Scanned Photo Cache Storage Card
    ElevatedCard(shape = RoundedCornerShape(18.dp)) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(Icons.Default.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Text(
            text = "Scanned Photo Cache",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
        }

        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerHighest,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = "Disk Usage: ${cacheStats.formattedSize} (${cacheStats.fileCount} cached photo${if (cacheStats.fileCount == 1) "" else "s"})",
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = cacheStats.cacheDirPath.ifBlank { "filesDir/scanned_photos" },
              style = MaterialTheme.typography.labelSmall,
              fontFamily = FontFamily.Monospace,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        Text(
          text = "Notably stores 960px JPEG copies of scanned photos here so thumbnails remain visible after temporary system Photo Picker permissions expire.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = onOpenCacheFolder,
            modifier = Modifier.weight(1f),
          ) {
            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Open Folder")
          }

          OutlinedButton(
            onClick = { showPurgeConfirmDialog = true },
            enabled = cacheStats.fileCount > 0,
            colors = ButtonDefaults.outlinedButtonColors(
              contentColor = MaterialTheme.colorScheme.error,
            ),
            modifier = Modifier.weight(1f),
          ) {
            Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Purge Cache")
          }
        }
      }
    }

    // 4. Stats & Reset Card
    OutlinedCard(shape = RoundedCornerShape(18.dp)) {
      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "Scan Statistics",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = "Total Photos Analyzed: ${uiState.records.size} • Notable Found: ${uiState.notableCount} • Everyday Skipped: ${uiState.skippedCount}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
          onClick = onResetSamples,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text("Restore Default Goggles Sample Discoveries")
        }
      }
    }
  }
}

@Composable
private fun SettingSwitchRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DiscoveryDetailSheet(
  record: ScannedPhotoRecord,
  onDismiss: () -> Unit,
  onPopNotification: () -> Unit,
  onDelete: () -> Unit,
) {
  val analysis = record.analysis
  val context = LocalContext.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Header bar
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          shape = RoundedCornerShape(50),
        ) {
          Text(
            text = "${analysis.category.badgeEmoji} ${analysis.category.label} • ${analysis.subcategory}",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          )
        }
        IconButton(onClick = onDismiss) {
          Icon(Icons.Default.Close, contentDescription = "Close")
        }
      }

      // Full image with Goggles bounding-box overlay
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(250.dp)
          .clip(RoundedCornerShape(18.dp))
      ) {
        GogglesPhotoThumbnail(
          uriString = record.mediaUri,
          demoSampleId = record.demoSampleId,
          boundingBox = analysis.boundingBox,
          category = analysis.category,
          title = analysis.title,
          modifier = Modifier.fillMaxSize(),
        )
      }

      Text(
        text = analysis.title,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
      )
      if (analysis.subtitle.isNotBlank()) {
        Text(
          text = analysis.subtitle,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }

      // Confidence & Source chips
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AssistChip(
          onClick = {},
          label = { Text("Notability Score: ${analysis.notabilityScore}%") },
        )
        AssistChip(
          onClick = {},
          label = { Text("Engine: ${analysis.analysisSource}") },
        )
      }

      if (!analysis.locationName.isNullOrBlank()) {
        Text(
          text = "📍 Location: ${analysis.locationName}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Text(
        text = analysis.summary,
        style = MaterialTheme.typography.bodyLarge,
      )

      if (!analysis.wikipediaExtract.isNullOrBlank() && analysis.wikipediaExtract != analysis.summary) {
        Card(
          colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
          ),
          shape = RoundedCornerShape(14.dp),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              text = "Wikipedia Encyclopedia Extract",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = analysis.wikipediaExtract,
              style = MaterialTheme.typography.bodySmall,
            )
          }
        }
      }

      if (analysis.funFacts.isNotEmpty()) {
        Text(
          text = "Notable Facts & Trivia",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
        analysis.funFacts.forEachIndexed { idx, fact ->
          Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
          ) {
            Badge(containerColor = MaterialTheme.colorScheme.primary) {
              Text("${idx + 1}", modifier = Modifier.padding(2.dp))
            }
            Text(
              text = fact,
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      HorizontalDivider()

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (analysis.isNotable) {
          Button(
            onClick = onPopNotification,
            modifier = Modifier.weight(1f),
          ) {
            Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Pop Notification")
          }
        }

        if (!analysis.wikipediaUrl.isNullOrBlank()) {
          OutlinedButton(
            onClick = {
              runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(analysis.wikipediaUrl)))
              }
            },
            modifier = Modifier.weight(1f),
          ) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Wikipedia")
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        TextButton(
          onClick = {
            val shareIntent = Intent.createChooser(
              Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(
                  Intent.EXTRA_TEXT,
                  "${analysis.category.badgeEmoji} ${analysis.title} — ${analysis.summary} ${analysis.wikipediaUrl ?: ""}".trim()
                )
              },
              "Share Notable Discovery"
            )
            context.startActivity(shareIntent)
          }
        ) {
          Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("Share Discovery")
        }

        TextButton(onClick = onDelete) {
          Icon(
            Icons.Default.DeleteOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(4.dp))
          Text("Remove", color = MaterialTheme.colorScheme.error)
        }
      }

      Spacer(Modifier.height(24.dp))
    }
  }
}

private fun isIgnoringBatteryOptimizations(context: android.content.Context): Boolean {
  return runCatching {
    val pm = context.getSystemService(android.content.Context.POWER_SERVICE) as? PowerManager
    pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
  }.getOrDefault(false)
}

private fun requestIgnoreBatteryOptimizations(context: android.content.Context) {
  val directIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
    data = Uri.parse("package:${context.packageName}")
  }
  val startedDirect = runCatching {
    context.startActivity(directIntent)
    true
  }.getOrDefault(false)
  if (startedDirect) return

  val listIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
  val startedList = runCatching {
    context.startActivity(listIntent)
    true
  }.getOrDefault(false)
  if (startedList) return

  runCatching {
    context.startActivity(
      Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.parse("package:${context.packageName}")
      }
    )
  }
}

private fun openCacheFolderInFileExplorer(
  context: android.content.Context,
  fallbackLauncher: (Intent) -> Unit,
): String? {
  val authority = "${context.packageName}.documents"
  val rootUri = DocumentsContract.buildRootUri(authority, NotablyCacheDocumentsProvider.ROOT_ID)
  val docUri = DocumentsContract.buildDocumentUri(authority, NotablyCacheDocumentsProvider.ROOT_DOC_ID)

  val viewCandidates = listOf(
    Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(rootUri, DocumentsContract.Root.MIME_TYPE_ITEM)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    },
    Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(docUri, DocumentsContract.Document.MIME_TYPE_DIR)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    },
    Intent(Intent.ACTION_VIEW).apply {
      data = rootUri
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    },
  )

  for (intent in viewCandidates) {
    val started = runCatching {
      context.startActivity(intent)
      true
    }.getOrDefault(false)
    if (started) return null
  }

  val openDocIntent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
    addCategory(Intent.CATEGORY_OPENABLE)
    type = "image/*"
    putExtra(DocumentsContract.EXTRA_INITIAL_URI, docUri)
    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
  }
  val launchedFallback = runCatching {
    fallbackLauncher(openDocIntent)
    true
  }.getOrDefault(false)
  return if (launchedFallback) null else "No compatible file explorer app found on this device."
}

private fun requiredPermissionsArray(): Array<String> {
  return buildList {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      add(Manifest.permission.POST_NOTIFICATIONS)
      add(Manifest.permission.READ_MEDIA_IMAGES)
    } else {
      add(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      add(Manifest.permission.ACCESS_MEDIA_LOCATION)
    }
  }.toTypedArray()
}

private fun checkEssentialPermissions(context: android.content.Context): Boolean {
  val notifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.POST_NOTIFICATIONS
    ) == PackageManager.PERMISSION_GRANTED
  } else {
    true
  }
  val mediaOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.READ_MEDIA_IMAGES
    ) == PackageManager.PERMISSION_GRANTED
  } else {
    ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.READ_EXTERNAL_STORAGE
    ) == PackageManager.PERMISSION_GRANTED
  }
  return notifOk && mediaOk
}

private fun formatTimestamp(millis: Long): String {
  val sdf = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
  return sdf.format(Date(millis))
}

@Preview(showBackground = true)
@Composable
fun MainScreenPreview() {
  NotablyTheme {
    val sampleRecord = ScannedPhotoRecord(
      id = "preview_1",
      mediaUri = "demo://eiffel_tower",
      displayName = "IMG_EIFFEL.jpg",
      dateTakenMillis = System.currentTimeMillis(),
      scannedAtMillis = System.currentTimeMillis(),
      analysis = DemoPhotoGenerator.samples.first().result,
      notified = true,
      demoSampleId = "eiffel_tower",
    )
    DiscoveryCard(
      record = sampleRecord,
      onClick = {},
      onPopNotification = {},
    )
  }
}
