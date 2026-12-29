package com.puantajtakip.app

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.puantajtakip.app.ui.AppTab
import com.puantajtakip.app.ui.PuantajViewModel
import com.puantajtakip.app.ui.screens.AdminSettingsScreen
import com.puantajtakip.app.ui.screens.HomeScreen
import com.puantajtakip.app.ui.screens.ReportsScreen
import com.puantajtakip.app.ui.screens.UserSettingsScreen
import com.puantajtakip.app.ui.theme.PuantajTheme
import com.puantajtakip.app.worker.MonthEndNotificationHelper

class MainActivity : ComponentActivity() {

    private val viewModel: PuantajViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            PuantajTheme {
                PuantajRootScreen(
                    viewModel = viewModel,
                    onLaunchEmailIntent = { emailIntent ->
                        try {
                            startActivity(emailIntent)
                        } catch (_: ActivityNotFoundException) {
                            viewModel.postMessage("Cihazda uygun e-posta uygulaması bulunamadı.")
                        }
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshBatteryOptimizationState()
        viewModel.refreshVerification()
        viewModel.syncGeofence(force = false, fromForeground = true)
    }

    override fun onPause() {
        super.onPause()
        // Auto-lock Admin Mode whenever the app goes to background
        viewModel.lockAdminSession(silent = true)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val targetMonth = MonthEndNotificationHelper.parseTargetMonthFromIntent(intent)
        if (targetMonth != null) {
            intent?.removeExtra(MonthEndNotificationHelper.EXTRA_OPEN_REPORT_EMAIL)
            viewModel.handleMonthEndNotificationTap(targetMonth)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PuantajRootScreen(
    viewModel: PuantajViewModel,
    onLaunchEmailIntent: (Intent) -> Unit
) {
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val verification by viewModel.verification.collectAsStateWithLifecycle()
    val gpsTimestamp by viewModel.gpsTimestamp.collectAsStateWithLifecycle()
    val geofenceStatus by viewModel.geofenceStatus.collectAsStateWithLifecycle()
    val autoCheckLogs by viewModel.autoCheckLogs.collectAsStateWithLifecycle()
    val isPocketServiceRunning by viewModel.isPocketServiceRunning.collectAsStateWithLifecycle()
    val isBatteryOptimizationIgnored by viewModel.isBatteryOptimizationIgnored.collectAsStateWithLifecycle()
    val isAdminUnlocked by viewModel.isAdminUnlocked.collectAsStateWithLifecycle()
    val adminLockoutSeconds by viewModel.adminLockoutSeconds.collectAsStateWithLifecycle()
    val isCheckingSensors by viewModel.isCheckingSensors.collectAsStateWithLifecycle()
    val isBusyAction by viewModel.isBusyAction.collectAsStateWithLifecycle()
    val activeShift by viewModel.activeShift.collectAsStateWithLifecycle()
    val todayRecords by viewModel.todayRecords.collectAsStateWithLifecycle()
    val monthSummary by viewModel.monthSummary.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val pendingEmailIntent by viewModel.pendingEmailIntent.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshVerification(preferFreshGpsTime = true)
        viewModel.syncGeofence(force = true, fromForeground = true)
    }

    val backgroundLocationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.syncGeofence(force = true, fromForeground = true)
        if (!granted) {
            viewModel.postMessage("Otomatik giriş/çıkış için Konum iznini 'Her zaman izin ver' olarak ayarlayın.")
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Result handled when firing notifications */ }

    LaunchedEffect(Unit) {
        val initialPermissions = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        locationPermissionLauncher.launch(initialPermissions.toTypedArray())
    }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    LaunchedEffect(pendingEmailIntent) {
        pendingEmailIntent?.let { intent ->
            viewModel.consumePendingEmailIntent()
            onLaunchEmailIntent(intent)
        }
    }

    val requestBackgroundLocation: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            backgroundLocationPermissionLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        } else {
            viewModel.syncGeofence(force = true, fromForeground = true)
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = when (selectedTab) {
                            AppTab.HOME -> "Puantaj Takip"
                            AppTab.REPORTS -> "Aylık Raporlar"
                            AppTab.SETTINGS -> "Kullanıcı Ayarları"
                            AppTab.ADMIN -> "Yönetici Ayarları"
                        },
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == AppTab.HOME,
                    onClick = { viewModel.selectTab(AppTab.HOME) },
                    icon = { Icon(Icons.Rounded.Fingerprint, contentDescription = null) },
                    label = { Text(AppTab.HOME.labelTr) }
                )
                NavigationBarItem(
                    selected = selectedTab == AppTab.REPORTS,
                    onClick = { viewModel.selectTab(AppTab.REPORTS) },
                    icon = { Icon(Icons.Rounded.Assessment, contentDescription = null) },
                    label = { Text(AppTab.REPORTS.labelTr) }
                )
                NavigationBarItem(
                    selected = selectedTab == AppTab.SETTINGS,
                    onClick = { viewModel.selectTab(AppTab.SETTINGS) },
                    icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                    label = { Text(AppTab.SETTINGS.labelTr) }
                )
                NavigationBarItem(
                    selected = selectedTab == AppTab.ADMIN,
                    onClick = { viewModel.selectTab(AppTab.ADMIN) },
                    icon = { Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null) },
                    label = { Text(AppTab.ADMIN.labelTr) }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                AppTab.HOME -> HomeScreen(
                    settings = settings,
                    verification = verification,
                    gpsTimestamp = gpsTimestamp,
                    readLiveGpsTime = viewModel::readLiveGpsTime,
                    geofenceStatus = geofenceStatus,
                    autoCheckLogs = autoCheckLogs,
                    isPocketServiceRunning = isPocketServiceRunning,
                    isBatteryOptimizationIgnored = isBatteryOptimizationIgnored,
                    isCheckingSensors = isCheckingSensors,
                    isBusyAction = isBusyAction,
                    activeShift = activeShift,
                    todayRecords = todayRecords,
                    onRefreshVerification = { viewModel.refreshVerification(preferFreshGpsTime = true) },
                    onRequestLocationPermission = {
                        locationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    },
                    onRequestBackgroundLocationPermission = requestBackgroundLocation,
                    onOpenBatterySettings = {
                        val ctx = viewModel.getApplication<android.app.Application>()
                        val directIntent = Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                            data = android.net.Uri.parse("package:${ctx.packageName}")
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        val fallbackIntent = Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        runCatching { ctx.startActivity(directIntent) }
                            .onFailure {
                                runCatching { ctx.startActivity(fallbackIntent) }
                                    .onFailure {
                                        viewModel.postMessage("Ayarlar → Uygulamalar → Puantaj Takip → Pil → Kısıtlanmamış seçeneğini açın.")
                                    }
                            }
                    },
                    onOpenSettings = { viewModel.selectTab(AppTab.ADMIN) },
                    onCheckIn = viewModel::performCheckIn,
                    onCheckOut = viewModel::performCheckOut
                )

                AppTab.REPORTS -> ReportsScreen(
                    summary = monthSummary,
                    settings = settings,
                    canDeleteRecords = !settings.isAdminLockConfigured || isAdminUnlocked,
                    isBusy = isBusyAction,
                    onPreviousMonth = { viewModel.shiftSelectedMonth(-1) },
                    onNextMonth = { viewModel.shiftSelectedMonth(1) },
                    onExportEmail = { viewModel.exportAndPrepareEmail() },
                    onOpenSettings = { viewModel.selectTab(AppTab.ADMIN) },
                    onDeleteRecord = viewModel::deleteRecord,
                    onUpdateNote = viewModel::updateRecordNote
                )

                AppTab.SETTINGS -> UserSettingsScreen(
                    settings = settings,
                    onSaveUserSettings = viewModel::saveUserSettings,
                    onRequestNotificationPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onSendTestNotification = viewModel::sendTestMonthEndNotification,
                    onOpenAdminTab = { viewModel.selectTab(AppTab.ADMIN) }
                )

                AppTab.ADMIN -> AdminSettingsScreen(
                    settings = settings,
                    isAdminUnlocked = isAdminUnlocked,
                    adminLockoutSeconds = adminLockoutSeconds,
                    geofenceStatus = geofenceStatus,
                    hasBackgroundLocationPermission = viewModel.hasBackgroundLocationPermission(),
                    isCheckingSensors = isCheckingSensors,
                    onSaveAdminSettings = viewModel::saveAdminSettings,
                    onUnlockAdmin = viewModel::tryUnlockAdmin,
                    onLockAdmin = { viewModel.lockAdminSession() },
                    onSetupAdminPinAndLock = viewModel::setupAdminPinAndLock,
                    onChangeAdminPin = viewModel::changeAdminPin,
                    onCaptureCurrentGps = viewModel::captureCurrentGpsForSettings,
                    onCaptureCurrentWifi = viewModel::captureCurrentWifiForSettings,
                    onRequestBackgroundLocationPermission = requestBackgroundLocation
                )
            }
        }
    }
}
