package com.example

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.model.AppLanguage
import com.example.model.VpnConnectionState
import com.example.ui.MainViewModel
import com.example.ui.components.GlassBottomBar
import com.example.ui.components.LiquidBackground
import com.example.ui.components.NavBarItemData
import com.example.ui.screens.AppBypassScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LogsScreen
import com.example.ui.screens.NameConfigDialog
import com.example.ui.screens.QrScannerScreen
import com.example.ui.screens.ServersScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StatsScreen
import com.example.ui.theme.KingVpnTheme

object KingVpnRoutes {
    const val HOME = "home"
    const val SERVERS = "servers"
    const val STATS = "stats"
    const val LOGS = "logs"
    const val SETTINGS = "settings"
    const val QR_SCANNER = "qr_scanner"
    const val APP_BYPASS = "app_bypass"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            KingVpnRootApp()
        }
    }
}

@Composable
private fun KingVpnRootApp(
    viewModel: MainViewModel = viewModel()
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val healthStatus by viewModel.healthStatus.collectAsStateWithLifecycle()
    val statusNote by viewModel.statusNote.collectAsStateWithLifecycle()
    val selectedServer by viewModel.selectedServer.collectAsStateWithLifecycle()
    val activeServerId by viewModel.activeServerId.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val filteredServers by viewModel.filteredServers.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val protocolFilter by viewModel.protocolFilter.collectAsStateWithLifecycle()
    val sortOption by viewModel.sortOption.collectAsStateWithLifecycle()
    val testingServerIds by viewModel.testingServerIds.collectAsStateWithLifecycle()
    val isImporting by viewModel.isImporting.collectAsStateWithLifecycle()
    val logEntries by viewModel.logEntries.collectAsStateWithLifecycle()
    val totalLogCount by viewModel.totalLogCount.collectAsStateWithLifecycle()
    val isLogsPaused by viewModel.isLogsPaused.collectAsStateWithLifecycle()
    val pendingLogsCount by viewModel.pendingLogsCount.collectAsStateWithLifecycle()
    val pendingImportQueue by viewModel.pendingImportQueue.collectAsStateWithLifecycle()
    val pendingImportIndex by viewModel.pendingImportIndex.collectAsStateWithLifecycle()
    val pendingImportTotal by viewModel.pendingImportTotal.collectAsStateWithLifecycle()
    val telegramState by viewModel.telegramState.collectAsStateWithLifecycle()

    val isPersian = settings.language == AppLanguage.PERSIAN
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val snackbarHostState = remember { SnackbarHostState() }
    var autoConnectAttempted by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Notification optional; VPN tunnel operates regardless */ }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.connectSelectedServer(context)
        } else {
            viewModel.clearError()
            snackbarHostState.currentSnackbarData?.dismiss()
        }
    }

    fun triggerConnectWithPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            settings.showNotification &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        val prepareIntent = VpnService.prepare(context)
        if (prepareIntent != null) {
            vpnPermissionLauncher.launch(prepareIntent)
        } else {
            viewModel.connectSelectedServer(context)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Honor auto-connect preference once on startup when a server is ready and VPN permission exists.
    LaunchedEffect(settings.autoConnect, selectedServer?.id) {
        if (!autoConnectAttempted &&
            settings.autoConnect &&
            selectedServer != null &&
            connectionState == VpnConnectionState.DISCONNECTED &&
            VpnService.prepare(context) == null
        ) {
            autoConnectAttempted = true
            viewModel.connectSelectedServer(context)
        }
    }

    val navItems = remember(isPersian) {
        listOf(
            NavBarItemData(
                route = KingVpnRoutes.HOME,
                label = if (isPersian) "خانه" else "Home",
                iconSelected = Icons.Rounded.Home,
                iconUnselected = Icons.Outlined.Home,
                testTag = "nav_home"
            ),
            NavBarItemData(
                route = KingVpnRoutes.SERVERS,
                label = if (isPersian) "سرورها" else "Servers",
                iconSelected = Icons.Rounded.Dns,
                iconUnselected = Icons.Outlined.Dns,
                testTag = "nav_servers"
            ),
            NavBarItemData(
                route = KingVpnRoutes.STATS,
                label = if (isPersian) "آمار" else "Stats",
                iconSelected = Icons.Rounded.BarChart,
                iconUnselected = Icons.Outlined.BarChart,
                testTag = "nav_stats"
            ),
            NavBarItemData(
                route = KingVpnRoutes.LOGS,
                label = if (isPersian) "گزارش‌ها" else "Logs",
                iconSelected = Icons.Rounded.Terminal,
                iconUnselected = Icons.Outlined.Terminal,
                testTag = "nav_logs"
            ),
            NavBarItemData(
                route = KingVpnRoutes.SETTINGS,
                label = if (isPersian) "تنظیمات" else "Settings",
                iconSelected = Icons.Rounded.Settings,
                iconUnselected = Icons.Outlined.Settings,
                testTag = "nav_settings"
            )
        )
    }

    KingVpnTheme(
        themeMode = settings.themeMode,
        language = settings.language
    ) {
        LiquidBackground(connectionState = connectionState) {
            Scaffold(
                containerColor = Color.Transparent,
                snackbarHost = {
                    val hideBottomBar = currentRoute == KingVpnRoutes.QR_SCANNER ||
                        currentRoute == KingVpnRoutes.APP_BYPASS
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .navigationBarsPadding()
                            .padding(bottom = if (!hideBottomBar) 84.dp else 16.dp)
                    )
                }
            ) { _ ->
                Box(modifier = Modifier.fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = KingVpnRoutes.HOME,
                        enterTransition = {
                            fadeIn(tween(240)) + slideIntoContainer(
                                AnimatedContentTransitionScope.SlideDirection.Start,
                                tween(260)
                            )
                        },
                        exitTransition = { fadeOut(tween(180)) },
                        popEnterTransition = { fadeIn(tween(200)) },
                        popExitTransition = {
                            fadeOut(tween(180)) + slideOutOfContainer(
                                AnimatedContentTransitionScope.SlideDirection.End,
                                tween(240)
                            )
                        }
                    ) {
                        composable(KingVpnRoutes.HOME) {
                            HomeScreen(
                                connectionState = connectionState,
                                healthStatus = healthStatus,
                                statusNote = statusNote,
                                selectedServer = selectedServer,
                                stats = stats,
                                errorMessage = errorMessage,
                                isPersian = isPersian,
                                dnsLabel = settings.primaryDnsServer(),
                                onPowerClick = {
                                    when (connectionState) {
                                        VpnConnectionState.CONNECTED,
                                        VpnConnectionState.CONNECTING -> viewModel.disconnect(context)
                                        VpnConnectionState.DISCONNECTING -> Unit
                                        VpnConnectionState.DISCONNECTED,
                                        VpnConnectionState.ERROR -> {
                                            if (selectedServer == null) {
                                                navController.navigate(KingVpnRoutes.SERVERS) {
                                                    launchSingleTop = true
                                                }
                                            } else {
                                                triggerConnectWithPermission()
                                            }
                                        }
                                    }
                                },
                                onOpenServers = {
                                    navController.navigate(KingVpnRoutes.SERVERS) {
                                        popUpTo(KingVpnRoutes.HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                onOpenLogs = {
                                    navController.navigate(KingVpnRoutes.LOGS) {
                                        popUpTo(KingVpnRoutes.HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                onOpenSettings = {
                                    navController.navigate(KingVpnRoutes.SETTINGS) {
                                        popUpTo(KingVpnRoutes.HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                onDismissError = { viewModel.clearError() }
                            )
                        }

                        composable(KingVpnRoutes.SERVERS) {
                            ServersScreen(
                                servers = filteredServers,
                                selectedServerId = selectedServer?.id,
                                activeServerId = activeServerId,
                                connectionState = connectionState,
                                searchQuery = searchQuery,
                                protocolFilter = protocolFilter,
                                sortOption = sortOption,
                                testingServerIds = testingServerIds,
                                isImporting = isImporting,
                                isPersian = isPersian,
                                onSearchChange = viewModel::setSearchQuery,
                                onProtocolFilterChange = viewModel::setProtocolFilter,
                                onSortChange = viewModel::setSortOption,
                                onSelectServer = viewModel::selectServer,
                                onImportRaw = { raw, onFinished -> viewModel.importConfigText(raw, onFinished) },
                                onImportJsonFile = { rawJson, fileName -> viewModel.importJsonFile(rawJson, fileName) },
                                onImportManual = { draft, onOk, onErr ->
                                    viewModel.importManualDraft(draft, onOk, onErr)
                                },
                                onOpenQrScanner = {
                                    navController.navigate(KingVpnRoutes.QR_SCANNER)
                                },
                                onTestServer = viewModel::testServerLatency,
                                onTestAll = viewModel::testAllLatencies,
                                onRenameServer = viewModel::renameServer,
                                onDeleteServer = { server -> viewModel.deleteServer(context, server) },
                                telegramState = telegramState,
                                onGetLatestTelegramConfigs = viewModel::fetchLatestTelegramConfigs,
                                onRefreshTelegramConfigs = viewModel::refreshLatestConfigs,
                                onSelectTelegramConfig = viewModel::selectTelegramConfig,
                                onImportTelegramConfig = viewModel::importTelegramConfig,
                                onImportAllTelegramConfigs = viewModel::importAllTelegramConfigs,
                                onConnectTelegramConfig = {
                                    viewModel.connectSelectedTelegramConfig {
                                        navController.navigate(KingVpnRoutes.HOME) {
                                            popUpTo(KingVpnRoutes.HOME) { saveState = true }
                                            launchSingleTop = true
                                        }
                                        triggerConnectWithPermission()
                                    }
                                },
                                onDismissTelegramDialog = viewModel::dismissTelegramDialog
                            )
                        }

                        composable(KingVpnRoutes.STATS) {
                            StatsScreen(
                                connectionState = connectionState,
                                selectedServer = selectedServer,
                                stats = stats,
                                isPersian = isPersian
                            )
                        }

                        composable(KingVpnRoutes.LOGS) {
                            LogsScreen(
                                entries = logEntries,
                                totalCount = totalLogCount,
                                isPaused = isLogsPaused,
                                pendingWhilePaused = pendingLogsCount,
                                isPersian = isPersian,
                                onTogglePause = viewModel::toggleLogsPause,
                                onClearLogs = viewModel::clearLogs
                            )
                        }

                        composable(KingVpnRoutes.SETTINGS) {
                            SettingsScreen(
                                settings = settings,
                                totalLogCount = totalLogCount,
                                onLanguageChange = viewModel::setLanguage,
                                onThemeChange = viewModel::setThemeMode,
                                onAutoConnectChange = viewModel::setAutoConnect,
                                onStartOnBootChange = viewModel::setStartOnBoot,
                                onDnsPresetChange = viewModel::setDnsPreset,
                                onSaveCustomDns = viewModel::saveCustomDns,
                                onShowNotificationChange = viewModel::setShowNotification,
                                onEnableIpv6Change = viewModel::setEnableIpv6,
                                onOpenAppBypass = {
                                    navController.navigate(KingVpnRoutes.APP_BYPASS) {
                                        launchSingleTop = true
                                    }
                                },
                                onOpenLogs = {
                                    navController.navigate(KingVpnRoutes.LOGS) {
                                        popUpTo(KingVpnRoutes.HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                onClearLogs = viewModel::clearLogs,
                                onClearAllConfigs = { viewModel.clearAllConfigs(context) }
                            )
                        }

                        composable(KingVpnRoutes.APP_BYPASS) {
                            AppBypassScreen(
                                savedBypassedPackages = settings.bypassedPackages,
                                isVpnConnected = connectionState == VpnConnectionState.CONNECTED,
                                isPersian = isPersian,
                                onBack = { navController.popBackStack() },
                                onConfirm = { selected ->
                                    viewModel.saveBypassedPackages(context, selected) {
                                        navController.popBackStack()
                                    }
                                }
                            )
                        }

                        composable(KingVpnRoutes.QR_SCANNER) {
                            QrScannerScreen(
                                isPersian = isPersian,
                                onCodeScanned = { code ->
                                    viewModel.importConfigText(code)
                                    navController.popBackStack()
                                },
                                onBack = { navController.popBackStack() },
                                onMessage = { msg ->
                                    viewModel.showMessage(msg)
                                }
                            )
                        }
                    }

                    if (currentRoute != KingVpnRoutes.QR_SCANNER && currentRoute != KingVpnRoutes.APP_BYPASS) {
                        GlassBottomBar(
                            items = navItems,
                            currentRoute = currentRoute,
                            onSelect = { route ->
                                if (currentRoute != route) {
                                    navController.navigate(route) {
                                        popUpTo(KingVpnRoutes.HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }

                    pendingImportQueue.firstOrNull()?.let { pendingConfig ->
                        NameConfigDialog(
                            config = pendingConfig,
                            currentIndex = pendingImportIndex,
                            totalCount = pendingImportTotal.coerceAtLeast(1),
                            isPersian = isPersian,
                            onSaveSingle = { name, onErr ->
                                viewModel.confirmPendingImportName(name, onErr)
                            },
                            onSaveAllWithPrefix = { prefix, onErr ->
                                viewModel.saveAllPendingWithPrefix(prefix, onErr)
                            },
                            onSkip = { viewModel.skipPendingImport() },
                            onCancelAll = { viewModel.cancelPendingImports() }
                        )
                    }
                }
            }
        }
    }
}
