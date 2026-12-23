package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.domain.ChartCatalog
import com.example.domain.GlobalMarketsFormatter
import com.example.domain.OptionChainEngine
import com.example.security.configureAppCheck
import com.example.ui.AlchemistViewModel
import com.example.ui.BacktestViewModel
import com.example.ui.LiveChartViewModel
import com.example.ui.screens.AlchemistAiScreen
import com.example.ui.screens.BacktestScreen
import com.example.ui.screens.ConnectSettingsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.GlobalMarketsScreen
import com.example.ui.screens.LiveChartScreen
import com.example.ui.screens.OptionChainScreen
import com.example.ui.screens.OrdersReportsScreen
import com.example.ui.screens.PhoneLoginScreen
import com.example.ui.theme.AlchemistAlgoTheme
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary

private enum class DeskTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DESK("desk", R.string.nav_desk, Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    ALCHEMIST("alchemist", R.string.nav_alchemist, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    BACKTEST("backtest", R.string.nav_backtest, Icons.Filled.ShowChart, Icons.Outlined.ShowChart),
    LEDGER("ledger", R.string.nav_ledger, Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong),
    CONNECT("connect", R.string.nav_connect, Icons.Filled.Tune, Icons.Outlined.Tune)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Step 1: Configure Firebase App Check with launch intent before any UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            AlchemistAlgoTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AlchemistAppRoot()
                }
            }
        }
    }
}

@Composable
private fun AlchemistAppRoot(
    vm: AlchemistViewModel = viewModel(),
    backtestVm: BacktestViewModel = viewModel(),
    liveChartVm: LiveChartViewModel = viewModel()
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val btResult by backtestVm.result.collectAsStateWithLifecycle()
    val btSavedRuns by backtestVm.savedRuns.collectAsStateWithLifecycle()
    val btRunning by backtestVm.isRunning.collectAsStateWithLifecycle()
    val btError by backtestVm.error.collectAsStateWithLifecycle()
    val aiLoading by vm.aiLoading.collectAsStateWithLifecycle()
    val aiError by vm.aiError.collectAsStateWithLifecycle()
    val chainInsight by vm.chainAiInsight.collectAsStateWithLifecycle()
    val chainScanning by vm.chainAiLoading.collectAsStateWithLifecycle()
    val chainScanError by vm.chainAiError.collectAsStateWithLifecycle()
    val eodLoading by vm.eodLoading.collectAsStateWithLifecycle()
    val eodError by vm.eodError.collectAsStateWithLifecycle()
    val brokerTesting by vm.brokerTesting.collectAsStateWithLifecycle()
    val brokerFeedback by vm.brokerFeedback.collectAsStateWithLifecycle()
    val whatsAppTesting by vm.whatsAppTesting.collectAsStateWithLifecycle()
    val autoPilotStatus by vm.autoPilotStatus.collectAsStateWithLifecycle()
    val globalMarketsState by vm.globalMarketsState.collectAsStateWithLifecycle()
    val liveChartState by liveChartVm.uiState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    var currentTab by remember { mutableStateOf(DeskTab.DESK) }
    var ledgerInitialTab by remember { mutableIntStateOf(0) }
    var showFullOptionChain by remember { mutableStateOf(false) }
    var showGlobalMarkets by remember { mutableStateOf(false) }
    var showLiveCharts by remember { mutableStateOf(false) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Gracefully continue whether granted or denied */ }

    LaunchedEffect(Unit) {
        vm.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(state.settings.isLoggedIn) {
        if (state.settings.isLoggedIn && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    if (!state.settings.isLoggedIn) {
        PhoneLoginScreen(
            onLoginSuccess = { cc, raw, name ->
                vm.completePhoneLogin(cc, raw, name)
            }
        )
        return
    }

    if (showLiveCharts) {
        BackHandler { showLiveCharts = false }
    } else if (showFullOptionChain) {
        BackHandler { showFullOptionChain = false }
    } else if (showGlobalMarkets) {
        BackHandler { showGlobalMarkets = false }
    } else if (currentTab != DeskTab.DESK) {
        BackHandler { currentTab = DeskTab.DESK }
    }

    val showingFullOverlay = showFullOptionChain || showGlobalMarkets || showLiveCharts

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail && !showingFullOverlay) {
                    NavigationBar(
                        containerColor = SlateSurface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        DeskTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (tab == DeskTab.LEDGER) ledgerInitialTab = 0
                                    currentTab = tab
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = EmeraldProfit,
                                    selectedTextColor = EmeraldProfit,
                                    indicatorColor = EmeraldContainer,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag("nav_${tab.route}")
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
                if (useRail && !showingFullOverlay) {
                    NavigationRail(
                        containerColor = SlateSurface,
                        modifier = Modifier
                            .fillMaxHeight()
                            .statusBarsPadding()
                    ) {
                        DeskTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    if (tab == DeskTab.LEDGER) ledgerInitialTab = 0
                                    currentTab = tab
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = EmeraldProfit,
                                    selectedTextColor = EmeraldProfit,
                                    indicatorColor = EmeraldContainer,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag("rail_${tab.route}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(ObsidianBg)
                ) {
                    if (showLiveCharts) {
                        LiveChartScreen(
                            chartState = liveChartState,
                            onBack = { showLiveCharts = false },
                            onSetActive = liveChartVm::setScreenActive,
                            onSetFrozen = liveChartVm::setFrozen,
                            onSelectInstrument = liveChartVm::selectInstrumentById,
                            onSelectTimeframe = liveChartVm::selectTimeframe,
                            onUpdateSettings = liveChartVm::updateSettings,
                            onRefreshNow = liveChartVm::refreshNow,
                            onShareWhatsApp = { text ->
                                vm.shareTextToWhatsAppApp(text, "LIVE_CHART_ANALYSIS_SHARE")
                            }
                        )
                    } else if (showFullOptionChain) {
                        OptionChainScreen(
                            state = state,
                            onBack = { showFullOptionChain = false },
                            onSelectIndex = vm::setPreferredIndex,
                            onRefreshTick = vm::refreshMarketSnapshotsNow,
                            onExecuteChainLeg = { chain, leg, side ->
                                vm.executeOptionChainLeg(chain, leg, side)
                            },
                            onShareChainLegWhatsApp = { chain, leg ->
                                vm.shareTextToWhatsAppApp(
                                    OptionChainEngine.formatChainLegForWhatsApp(chain, leg),
                                    "OPTION_CHAIN_LEG_SHARE"
                                )
                            }
                        )
                    } else if (showGlobalMarkets) {
                        GlobalMarketsScreen(
                            globalState = globalMarketsState,
                            onBack = { showGlobalMarkets = false },
                            onRefreshNow = vm::refreshGlobalMarketsNow,
                            onShareWhatsApp = { asset ->
                                vm.shareTextToWhatsAppApp(
                                    GlobalMarketsFormatter.formatForWhatsApp(asset),
                                    "GLOBAL_MARKET_SHARE"
                                )
                            },
                            onOpenChart = { asset ->
                                liveChartVm.selectInstrumentById(asset.id)
                                showLiveCharts = true
                            }
                        )
                    } else when (currentTab) {
                        DeskTab.DESK -> DashboardScreen(
                            state = state,
                            onToggleBot = vm::toggleBotAutoTrade,
                            onSelectIndex = vm::setPreferredIndex,
                            onCloseOrder = vm::closeOrderManually,
                            onSquareOffAll = vm::squareOffAllOpen,
                            onShareOrderWhatsApp = { order ->
                                vm.shareTextToWhatsAppApp(vm.formatOrderAlert(order), "ORDER_SHARE")
                            },
                            onNavigateToAlchemist = { currentTab = DeskTab.ALCHEMIST },
                            onNavigateToConnect = { currentTab = DeskTab.CONNECT },
                            onNavigateToReports = {
                                ledgerInitialTab = 1
                                currentTab = DeskTab.LEDGER
                            },
                            onSimulateVixSpike = vm::simulateVixSpikePaper,
                            onCoolVix = vm::coolVixPaper,
                            onToggleOrderTrailing = vm::toggleOrderTrailing,
                            autoPilotStatus = autoPilotStatus,
                            onDisarmAutopilot = vm::disarmAutopilot,
                            onNavigateToPnlCharts = {
                                ledgerInitialTab = 2
                                currentTab = DeskTab.LEDGER
                            },
                            onNavigateToOptionChain = { showFullOptionChain = true },
                            onSyncLiveNow = vm::refreshMarketSnapshotsNow,
                            onRunAutoAnalysisNow = vm::runAutonomousAnalysisNow,
                            globalMarketsState = globalMarketsState,
                            onNavigateToGlobalMarkets = { showGlobalMarkets = true },
                            onNavigateToLiveCharts = {
                                val preferred = ChartCatalog.byIndexSymbol(state.settings.preferredIndex.symbol)
                                liveChartVm.selectInstrumentById(preferred.id)
                                showLiveCharts = true
                            }
                        )

                        DeskTab.ALCHEMIST -> AlchemistAiScreen(
                            state = state,
                            isLoading = aiLoading,
                            aiError = aiError,
                            onSelectIndex = vm::setPreferredIndex,
                            onToggleStrategy = vm::toggleStrategy,
                            onRunAiAnalysis = vm::runAlchemistAiAnalysis,
                            onExecuteSignal = vm::executeSignal,
                            onShareSignalWhatsApp = { signal ->
                                vm.shareTextToWhatsAppApp(
                                    "ALCHEMIST AI SIGNAL · ${signal.contractSymbol}\n" +
                                        "Bias: ${signal.bias} (${signal.confidence}%) | ${signal.strategyTitle}\n" +
                                        "Entry: ₹${signal.entryPrice} | SL: ₹${signal.stopLoss} | Target: ₹${signal.targetPrice}\n" +
                                        signal.whatsappSummary,
                                    "SIGNAL_SHARE"
                                )
                            },
                            chainInsight = chainInsight,
                            chainScanning = chainScanning,
                            chainScanError = chainScanError,
                            onScanOptionChain = vm::runOptionChainAiScan,
                            onShareChainInsightWhatsApp = { summary ->
                                vm.shareTextToWhatsAppApp(summary, "OPTION_CHAIN_SHARE")
                            },
                            onOpenFullOptionChain = { showFullOptionChain = true }
                        )

                        DeskTab.BACKTEST -> BacktestScreen(
                            defaultCapital = state.settings.allocatedCapital,
                            defaultRiskPct = state.settings.maxRiskPerTradePct,
                            defaultVixFilterEnabled = state.settings.vixFilterEnabled,
                            defaultVixExtreme = state.settings.vixExtremeThreshold,
                            result = btResult,
                            savedRuns = btSavedRuns,
                            isRunning = btRunning,
                            error = btError,
                            onRunBacktest = backtestVm::runBacktest,
                            onDeleteSavedRun = backtestVm::deleteSavedRun,
                            onShareWhatsApp = { summary ->
                                vm.shareTextToWhatsAppApp(summary, "BACKTEST_SHARE")
                            }
                        )

                        DeskTab.LEDGER -> OrdersReportsScreen(
                            state = state,
                            initialTab = ledgerInitialTab,
                            eodLoading = eodLoading,
                            eodError = eodError,
                            onCloseOrder = vm::closeOrderManually,
                            onShareOrderWhatsApp = { order ->
                                vm.shareTextToWhatsAppApp(vm.formatOrderAlert(order), "ORDER_SHARE")
                            },
                            onGenerateEodReport = vm::generateEodReport,
                            onShareReportWhatsApp = { report ->
                                vm.shareTextToWhatsAppApp(vm.formatReportAlert(report), "EOD_SHARE")
                            },
                            onShareAnalyticsWhatsApp = { summary ->
                                vm.shareTextToWhatsAppApp(summary, "PNL_ANALYTICS_SHARE")
                            }
                        )

                        DeskTab.CONNECT -> ConnectSettingsScreen(
                            state = state,
                            vault = vm.vault,
                            brokerTesting = brokerTesting,
                            brokerFeedback = brokerFeedback,
                            whatsAppTesting = whatsAppTesting,
                            onTestAndSaveBroker = vm::selectAndTestBroker,
                            onSetTradeMode = vm::setTradeMode,
                            autoPilotStatus = autoPilotStatus,
                            onUpdateAutoPilotSettings = vm::updateAutoPilotSettings,
                            onDisarmAutopilot = vm::disarmAutopilot,
                            onSaveWhatsApp = vm::saveWhatsAppConfig,
                            onTestWhatsApp = vm::sendTestWhatsApp,
                            onShareDirectWhatsApp = { text ->
                                vm.shareTextToWhatsAppApp(text, "DIRECT_PING")
                            },
                            onClearWhatsAppLogs = vm::clearWhatsAppLogs,
                            onSaveFundAndRisk = vm::saveFundAndRisk,
                            onSaveVixFilter = vm::saveVixFilter,
                            onSaveTrailingSlConfig = vm::saveTrailingSlConfig,
                            onClearPaperLedger = vm::clearPaperLedger,
                            onLogout = vm::logout
                        )
                    }
                }
            }
        }
    }
}
