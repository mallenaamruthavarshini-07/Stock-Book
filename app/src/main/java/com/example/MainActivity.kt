package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.StockBookViewModel
import com.example.ui.components.AmbientMagicBackground
import com.example.ui.components.BiNavLabel
import com.example.ui.components.LocalAppLanguage
import com.example.ui.components.SyncVisualState
import com.example.ui.screens.AlertsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.MySalesScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SalesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashIntroScreen
import com.example.ui.screens.SyncConflictsScreen
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.MyStockBookTheme

private data class NavTab(
    val route: String,
    val labelRes: Int,
    val iconOutlined: ImageVector,
    val iconFilled: ImageVector
)

private object Routes {
    const val MY_STOCKS = "my_stocks"
    const val SALES = "sales"
    const val MY_SALES = "my_sales"
    const val DASHBOARD = "dashboard"
    const val REPORTS = "reports"
    const val SETTINGS = "settings"
    const val ALERTS = "alerts"
    const val SYNC = "sync"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: StockBookViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()

            MyStockBookTheme(
                themeMode = settings.themeMode,
                isTelugu = settings.languageCode != "en"
            ) {
                CompositionLocalProvider(LocalAppLanguage provides settings.languageCode) {
                    StockBookRoot(vm = vm)
                }
            }
        }
    }
}

@Composable
private fun StockBookRoot(vm: StockBookViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val activeUser by vm.activeUser.collectAsStateWithLifecycle()
    val savedUsers by vm.savedUsers.collectAsStateWithLifecycle()
    val products by vm.products.collectAsStateWithLifecycle()
    val subProducts by vm.subProducts.collectAsStateWithLifecycle()
    val movements by vm.movements.collectAsStateWithLifecycle()
    val sales by vm.sales.collectAsStateWithLifecycle()
    val saleItems by vm.saleItems.collectAsStateWithLifecycle()
    val alerts by vm.alerts.collectAsStateWithLifecycle()
    val syncQueue by vm.syncQueue.collectAsStateWithLifecycle()
    val pendingCount by vm.pendingSyncCount.collectAsStateWithLifecycle()
    val conflicts by vm.conflicts.collectAsStateWithLifecycle()
    val metrics by vm.metrics.collectAsStateWithLifecycle()
    val subProductSummaries by vm.subProductSummaries.collectAsStateWithLifecycle()
    val reportDateMillis by vm.reportDateMillis.collectAsStateWithLifecycle()
    val dateReport by vm.dateReport.collectAsStateWithLifecycle()
    val isSyncing by vm.isSyncing.collectAsStateWithLifecycle()
    val isOnline by vm.isOnline.collectAsStateWithLifecycle()
    val csvPreview by vm.csvPreview.collectAsStateWithLifecycle()
    val authError by vm.authError.collectAsStateWithLifecycle()
    val authBusy by vm.authBusy.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        vm.events.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val systemDark = isSystemInDarkTheme()
    var showSplash by rememberSaveable { mutableStateOf(true) }
    // First page after login MUST be My Stocks
    var currentRoute by remember { mutableStateOf(Routes.MY_STOCKS) }
    var previousRoute by remember { mutableStateOf(Routes.MY_STOCKS) }

    LaunchedEffect(currentRoute, activeUser?.id, showSplash) {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    // Reset to My Stocks whenever a user signs in
    LaunchedEffect(activeUser?.id) {
        if (activeUser != null) {
            currentRoute = Routes.MY_STOCKS
            previousRoute = Routes.MY_STOCKS
        }
    }

    val openSettings: () -> Unit = {
        if (currentRoute != Routes.SETTINGS) previousRoute = currentRoute
        currentRoute = Routes.SETTINGS
    }

    val bottomTabs = remember {
        listOf(
            NavTab(Routes.MY_STOCKS, R.string.nav_my_stocks, Icons.Outlined.Inventory2, Icons.Filled.Inventory2),
            NavTab(Routes.SALES, R.string.nav_sales, Icons.Outlined.PointOfSale, Icons.Filled.PointOfSale),
            NavTab(Routes.MY_SALES, R.string.nav_my_sales, Icons.AutoMirrored.Outlined.ReceiptLong, Icons.AutoMirrored.Filled.ReceiptLong),
            NavTab(Routes.DASHBOARD, R.string.nav_dashboard, Icons.Outlined.Dashboard, Icons.Filled.Dashboard),
            NavTab(Routes.REPORTS, R.string.nav_reports, Icons.Outlined.Assessment, Icons.Filled.Assessment)
        )
    }

    val railTabs = remember {
        bottomTabs + NavTab(Routes.SETTINGS, R.string.nav_settings, Icons.Outlined.Settings, Icons.Filled.Settings)
    }

    val toggleTheme: () -> Unit = {
        val currentlyDark = when (settings.themeMode) {
            AppThemeMode.DARK -> true
            AppThemeMode.LIGHT -> false
            AppThemeMode.SYSTEM -> systemDark
        }
        vm.setTheme(if (currentlyDark) AppThemeMode.LIGHT else AppThemeMode.DARK)
    }

    val user = activeUser
    val screenStage = when {
        showSplash -> "splash"
        user == null -> "welcome"
        else -> "app"
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AmbientMagicBackground(
            mode = settings.ambienceMode,
            boostIntensity = showSplash || user == null
        )

        AnimatedContent(
            targetState = screenStage,
            transitionSpec = {
                (fadeIn(tween(680)) + scaleIn(initialScale = 0.96f, animationSpec = tween(680))) togetherWith
                    fadeOut(tween(520))
            },
            label = "root_stage_transition"
        ) { stage ->
            when (stage) {
                "splash" -> {
                    SplashIntroScreen(
                        ambienceMode = settings.ambienceMode,
                        onFinished = { showSplash = false }
                    )
                }

                "welcome" -> {
                    Scaffold(
                        containerColor = Color.Transparent,
                        snackbarHost = { SnackbarHost(snackbarHostState) }
                    ) { innerPadding ->
                        Box(modifier = Modifier.padding(innerPadding)) {
                            AuthScreen(
                                savedUsers = savedUsers,
                                ambienceMode = settings.ambienceMode,
                                busy = authBusy,
                                errorPair = authError,
                                onContinueWithPin = vm::continueWithNameAndPin,
                                onResetPin = vm::resetPin,
                                onSelectSavedUser = vm::switchAccount,
                                onToggleTheme = toggleTheme,
                                onClearError = vm::clearAuthError
                            )
                        }
                    }
                }

                else -> if (user != null) {
                    val (syncState, syncLabelRes, syncCountPrefix) = when {
                        conflicts.isNotEmpty() -> Triple(SyncVisualState.CONFLICT, R.string.status_conflict, conflicts.size)
                        isSyncing -> Triple(SyncVisualState.SYNCING, R.string.status_syncing, null)
                        settings.serverBaseUrl.isBlank() -> Triple(SyncVisualState.OFFLINE, R.string.status_offline, null)
                        pendingCount > 0 -> Triple(SyncVisualState.PENDING, R.string.status_pending, pendingCount)
                        !isOnline -> Triple(SyncVisualState.OFFLINE, R.string.status_offline, null)
                        else -> Triple(SyncVisualState.SYNCED, R.string.status_synced, null)
                    }

                    val isSubScreen = currentRoute in listOf(Routes.ALERTS, Routes.SYNC)

                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val useRail = maxWidth >= 600.dp
                        val hideBottomBar = isSubScreen || currentRoute == Routes.SETTINGS

                        Scaffold(
                            containerColor = Color.Transparent,
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            bottomBar = {
                                if (!useRail && !hideBottomBar) {
                                    NavigationBar(
                                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                                        tonalElevation = 6.dp
                                    ) {
                                        bottomTabs.forEach { tab ->
                                            val selected = currentRoute == tab.route
                                            NavigationBarItem(
                                                selected = selected,
                                                onClick = { currentRoute = tab.route },
                                                icon = {
                                                    Icon(
                                                        imageVector = if (selected) tab.iconFilled else tab.iconOutlined,
                                                        contentDescription = stringResource(tab.labelRes)
                                                    )
                                                },
                                                label = { BiNavLabel(tab.labelRes) }
                                            )
                                        }
                                    }
                                }
                            }
                        ) { innerPadding ->
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                            ) {
                                if (useRail && !isSubScreen) {
                                    NavigationRail(
                                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                                    ) {
                                        railTabs.forEach { tab ->
                                            val selected = currentRoute == tab.route
                                            NavigationRailItem(
                                                selected = selected,
                                                onClick = {
                                                    if (tab.route == Routes.SETTINGS && currentRoute != Routes.SETTINGS) {
                                                        previousRoute = currentRoute
                                                    }
                                                    currentRoute = tab.route
                                                },
                                                icon = { Icon(if (selected) tab.iconFilled else tab.iconOutlined, contentDescription = stringResource(tab.labelRes)) },
                                                label = { BiNavLabel(tab.labelRes) }
                                            )
                                        }
                                    }
                                }

                                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                                    when (currentRoute) {
                                        Routes.MY_STOCKS -> InventoryScreen(
                                            products = products,
                                            subProducts = subProducts,
                                            summaries = subProductSummaries,
                                            movements = movements,
                                            onSaveMainProduct = vm::saveMainProduct,
                                            onDeleteMainProduct = vm::deleteMainProduct,
                                            onAddSubProduct = vm::addSubProduct,
                                            onUpdateSubProduct = vm::updateSubProductDetails,
                                            onDeleteSubProduct = vm::deleteSubProduct,
                                            onAddNewStock = vm::addNewStock,
                                            onContinueOldStock = vm::continueWithOldStock,
                                            onOpenSettings = openSettings
                                        )

                                        Routes.SALES -> SalesScreen(
                                            products = products,
                                            subProducts = subProducts,
                                            sales = sales,
                                            saleItems = saleItems,
                                            onRecordSale = { spId, qty -> vm.recordSubProductSale(spId, qty) }
                                        )

                                        Routes.MY_SALES -> MySalesScreen(
                                            sales = sales,
                                            saleItems = saleItems,
                                            onEditSaleQty = vm::editSaleQuantity,
                                            onCancelSale = vm::cancelSale
                                        )

                                        Routes.DASHBOARD -> DashboardScreen(
                                            user = user,
                                            metrics = metrics,
                                            recentMovements = movements,
                                            alertCount = alerts.size,
                                            ambienceMode = settings.ambienceMode,
                                            syncState = syncState,
                                            syncLabelRes = syncLabelRes,
                                            syncCountPrefix = syncCountPrefix,
                                            onOpenSync = { currentRoute = Routes.SYNC },
                                            onOpenAlerts = { currentRoute = Routes.ALERTS },
                                            onOpenMyStocks = { currentRoute = Routes.MY_STOCKS },
                                            onOpenSales = { currentRoute = Routes.SALES },
                                            onOpenMySales = { currentRoute = Routes.MY_SALES },
                                            onOpenReports = { currentRoute = Routes.REPORTS },
                                            onOpenSettings = openSettings
                                        )

                                        Routes.REPORTS -> ReportsScreen(
                                            selectedDateMillis = reportDateMillis,
                                            dateReport = dateReport,
                                            subProductSummaries = subProductSummaries,
                                            onSelectDate = vm::setReportDate,
                                            onOpenSettings = openSettings
                                        )

                                        Routes.SETTINGS -> SettingsScreen(
                                            user = user,
                                            savedUsers = savedUsers,
                                            settings = settings,
                                            csvPreview = csvPreview,
                                            pendingCount = pendingCount,
                                            conflictCount = conflicts.size,
                                            onSetTheme = vm::setTheme,
                                            onSetLanguage = vm::setLanguage,
                                            onSetAmbience = vm::setAmbience,
                                            onSetAutoSync = vm::setAutoSync,
                                            onSaveServerUrl = vm::saveServerUrl,
                                            onTestConnection = vm::testServerConnection,
                                            onOpenSyncScreen = { currentRoute = Routes.SYNC },
                                            onExportProductsCsv = vm::generateProductsCsv,
                                            onPreviewCsvImport = vm::previewCsvImport,
                                            onCommitCsvImport = vm::commitCsvImport,
                                            onClearCsvPreview = vm::clearCsvPreview,
                                            onGenerateBackupJson = vm::generateBackupJson,
                                            onRestoreBackupJson = vm::restoreBackupJson,
                                            onSwitchAccount = vm::switchAccount,
                                            onLogout = vm::logout,
                                            onDeleteAccount = vm::deleteAccount,
                                            onMessage = vm::postMessage,
                                            onBack = if (!useRail) ({ currentRoute = previousRoute }) else null
                                        )

                                        Routes.ALERTS -> AlertsScreen(
                                            alerts = alerts,
                                            onAcknowledge = vm::acknowledgeAlert,
                                            onGoToMyStocks = { currentRoute = Routes.MY_STOCKS },
                                            onBack = { currentRoute = Routes.DASHBOARD }
                                        )

                                        Routes.SYNC -> SyncConflictsScreen(
                                            queue = syncQueue,
                                            conflicts = conflicts,
                                            isSyncing = isSyncing,
                                            serverUrl = settings.serverBaseUrl,
                                            onSyncNow = vm::syncNow,
                                            onRetryAll = vm::retryFailedSync,
                                            onResolveConflict = vm::resolveConflict,
                                            onBack = { currentRoute = Routes.DASHBOARD }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
