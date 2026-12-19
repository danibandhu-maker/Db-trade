package com.example.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AlchemistAiService
import com.example.data.local.AlchemistSignalEntity
import com.example.data.local.AppDatabase
import com.example.data.local.BrokerConfigEntity
import com.example.data.local.EodReportEntity
import com.example.data.local.TradeOrderEntity
import com.example.data.local.UserPreferences
import com.example.data.local.UserSettings
import com.example.data.local.WhatsAppLogEntity
import com.example.data.remote.BrokerApiService
import com.example.data.remote.BrokerCredentials
import com.example.data.remote.NotificationHelper
import com.example.data.remote.WhatsAppService
import com.example.domain.AlchemistQuantEngine
import com.example.domain.AlchemistStrategy
import com.example.domain.AutoPilotCoordinator
import com.example.domain.AutoPilotStage
import com.example.domain.AutoPilotStatus
import com.example.domain.BrokerType
import com.example.domain.ExpiryCycle
import com.example.domain.ExpirySelectorEngine
import com.example.domain.FormatUtils
import com.example.domain.MarketSnapshot
import com.example.domain.OptionChainAiInsight
import com.example.domain.OptionChainEngine
import com.example.domain.OptionSide
import com.example.domain.RiskStatus
import com.example.domain.TradeMode
import com.example.domain.TradeOrderSuggestion
import com.example.domain.TrailingStage
import com.example.domain.TrailingStopConfig
import com.example.domain.TrailingStopEngine
import com.example.domain.UnderlyingIndex
import com.example.domain.VolatilityRegime
import com.example.domain.VolatilityRegimeEvaluator
import com.example.domain.VolatilityRegimeStatus
import com.example.security.SecureVault
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

private const val TAG = "AlchemistViewModel"

data class MainUiState(
    val settings: UserSettings = UserSettings(),
    val orders: List<TradeOrderEntity> = emptyList(),
    val signals: List<AlchemistSignalEntity> = emptyList(),
    val whatsappLogs: List<WhatsAppLogEntity> = emptyList(),
    val eodReports: List<EodReportEntity> = emptyList(),
    val brokerConfigs: List<BrokerConfigEntity> = emptyList(),
    val snapshots: Map<UnderlyingIndex, MarketSnapshot> = AlchemistQuantEngine.initialSnapshots(),
    val equityCurve: List<Double> = emptyList(),
    val riskStatus: RiskStatus = RiskStatus(
        allocatedCapital = 250000.0,
        availableCapital = 250000.0,
        usedMargin = 0.0,
        realizedPnlToday = 0.0,
        unrealizedPnl = 0.0,
        totalPnlToday = 0.0,
        dailyLossLimit = 7500.0,
        dailyProfitTarget = 15000.0,
        openCount = 0,
        maxOpenPositions = 3,
        killSwitchTriggered = false,
        killSwitchReason = null
    ),
    val volatilityStatus: VolatilityRegimeStatus = VolatilityRegimeEvaluator.evaluate(
        currentVix = 13.42,
        sessionOpenVix = 13.42,
        filterEnabled = true,
        cautionThreshold = 18.0,
        extremeThreshold = 22.0
    ),
    val botPausedByVix: Boolean = false
)

class AlchemistViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    private val dao = db.tradingDao()
    private val prefs = UserPreferences(application)
    val vault = SecureVault(application)
    private val brokerApi = BrokerApiService()
    private val whatsApp = WhatsAppService()
    private val aiService = AlchemistAiService()
    private val notifier = NotificationHelper(application)

    private val _snapshots = MutableStateFlow(AlchemistQuantEngine.initialSnapshots())
    val snapshots: StateFlow<Map<UnderlyingIndex, MarketSnapshot>> = _snapshots.asStateFlow()

    private val _aiLoading = MutableStateFlow(false)
    val aiLoading: StateFlow<Boolean> = _aiLoading.asStateFlow()

    private val _aiError = MutableStateFlow<String?>(null)
    val aiError: StateFlow<String?> = _aiError.asStateFlow()

    private val _eodLoading = MutableStateFlow(false)
    val eodLoading: StateFlow<Boolean> = _eodLoading.asStateFlow()

    private val _eodError = MutableStateFlow<String?>(null)
    val eodError: StateFlow<String?> = _eodError.asStateFlow()

    private val _chainAiInsight = MutableStateFlow<OptionChainAiInsight?>(null)
    val chainAiInsight: StateFlow<OptionChainAiInsight?> = _chainAiInsight.asStateFlow()

    private val _chainAiLoading = MutableStateFlow(false)
    val chainAiLoading: StateFlow<Boolean> = _chainAiLoading.asStateFlow()

    private val _chainAiError = MutableStateFlow<String?>(null)
    val chainAiError: StateFlow<String?> = _chainAiError.asStateFlow()

    private val _brokerTesting = MutableStateFlow(false)
    val brokerTesting: StateFlow<Boolean> = _brokerTesting.asStateFlow()

    private val _brokerFeedback = MutableStateFlow<String?>(null)
    val brokerFeedback: StateFlow<String?> = _brokerFeedback.asStateFlow()

    private val _whatsAppTesting = MutableStateFlow(false)
    val whatsAppTesting: StateFlow<Boolean> = _whatsAppTesting.asStateFlow()

    private val _autoPilotStatus = MutableStateFlow(AutoPilotStatus())
    val autoPilotStatus: StateFlow<AutoPilotStatus> = _autoPilotStatus.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    private var botTickCounter = 0
    private val sessionOpenVix = 13.42
    private val _pausedByVix = MutableStateFlow(false)

    val uiState: StateFlow<MainUiState> = combine(
        prefs.settingsFlow,
        dao.observeAllOrders(),
        dao.observeSignals(),
        dao.observeWhatsAppLogs(),
        dao.observeEodReports(),
    ) { settings, orders, signals, waLogs, reports ->
        Quint(settings, orders, signals, waLogs, reports)
    }.combine(
        combine(dao.observeBrokerConfigs(), _snapshots) { configs, snaps -> configs to snaps }
    ) { q, (configs, snaps) ->
        val today = FormatUtils.todayKey()
        val todayOrders = q.orders.filter { it.dateKey == today }
        val openOrders = q.orders.filter { it.status == "OPEN" }
        val realizedToday = todayOrders.filter { it.status == "CLOSED" }.sumOf { it.netPnl }
        val unrealized = openOrders.sumOf { it.netPnl }
        val usedMargin = openOrders.sumOf { order ->
            if (order.side == "BUY") order.entryPrice * order.quantity
            else max(order.entryPrice * order.quantity * 3.5, 45000.0 * order.lots)
        }
        val available = (q.settings.allocatedCapital - usedMargin + realizedToday).coerceAtLeast(0.0)
        val totalToday = realizedToday + unrealized
        val lossLimit = q.settings.allocatedCapital * (q.settings.maxDailyLossPct / 100.0)
        val profitTarget = q.settings.allocatedCapital * (q.settings.maxDailyProfitPct / 100.0)

        val killReason = when {
            totalToday <= -lossLimit -> "Daily max loss (${FormatUtils.formatInr(lossLimit)}) breached"
            totalToday >= profitTarget -> "Daily profit lock (${FormatUtils.formatInr(profitTarget)}) reached"
            else -> null
        }

        // Compute equity curve from closed trades today
        var runningEquity = q.settings.allocatedCapital
        val curve = mutableListOf(runningEquity)
        todayOrders
            .filter { it.status == "CLOSED" }
            .sortedBy { it.closedAt ?: it.createdAt }
            .forEach {
                runningEquity += it.netPnl
                curve.add(runningEquity)
            }
        if (openOrders.isNotEmpty()) {
            curve.add(runningEquity + unrealized)
        }

        val preferredSnap = snaps[q.settings.preferredIndex] ?: snaps.values.first()
        val volStatus = VolatilityRegimeEvaluator.evaluate(
            currentVix = preferredSnap.indiaVix,
            sessionOpenVix = sessionOpenVix,
            filterEnabled = q.settings.vixFilterEnabled,
            cautionThreshold = q.settings.vixCautionThreshold,
            extremeThreshold = q.settings.vixExtremeThreshold,
            spikeJumpLimitPct = q.settings.vixSpikeJumpPct,
            wasPausedByVix = _pausedByVix.value
        )

        MainUiState(
            settings = q.settings,
            orders = q.orders,
            signals = q.signals,
            whatsappLogs = q.waLogs,
            eodReports = q.reports,
            brokerConfigs = configs,
            snapshots = snaps,
            equityCurve = curve,
            riskStatus = RiskStatus(
                allocatedCapital = q.settings.allocatedCapital,
                availableCapital = available,
                usedMargin = usedMargin,
                realizedPnlToday = realizedToday,
                unrealizedPnl = unrealized,
                totalPnlToday = totalToday,
                dailyLossLimit = lossLimit,
                dailyProfitTarget = profitTarget,
                openCount = openOrders.size,
                maxOpenPositions = q.settings.maxOpenPositions,
                killSwitchTriggered = killReason != null,
                killSwitchReason = killReason
            ),
            volatilityStatus = volStatus,
            botPausedByVix = _pausedByVix.value
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState()
    )

    init {
        seedBrokerCatalogIfNeeded()
        attemptAutoConnectOnLaunch()
        startMarketAndBotLoop()
    }

    private fun attemptAutoConnectOnLaunch() {
        viewModelScope.launch {
            val settings = prefs.settingsFlow.first()
            if (!settings.isLoggedIn || !settings.autoConnectOnApi) return@launch
            val savedApiKey = vault.getSecret(SecureVault.KEY_BROKER_API_KEY)
            val savedToken = vault.getSecret(SecureVault.KEY_BROKER_ACCESS_TOKEN)
            val savedCfg = dao.getBrokerConfig(settings.activeBrokerType.name)
            val baseUrl = savedCfg?.baseUrl?.ifBlank { settings.activeBrokerType.defaultBaseUrl }
                ?: settings.activeBrokerType.defaultBaseUrl
            val clientCode = savedCfg?.clientCode.orEmpty()

            if (AutoPilotCoordinator.hasMinimumCredentials(
                    brokerType = settings.activeBrokerType,
                    baseUrl = baseUrl,
                    clientCode = clientCode,
                    apiKey = savedApiKey,
                    accessToken = savedToken
                )
            ) {
                selectAndTestBroker(
                    brokerType = settings.activeBrokerType,
                    baseUrl = baseUrl,
                    clientCode = clientCode,
                    apiKey = "",
                    apiSecret = "",
                    accessToken = "",
                    autoTriggered = true
                )
            }
        }
    }

    private fun seedBrokerCatalogIfNeeded() {
        viewModelScope.launch {
            BrokerType.entries.forEach { type ->
                if (dao.getBrokerConfig(type.name) == null) {
                    dao.upsertBrokerConfig(
                        BrokerConfigEntity(
                            brokerType = type.name,
                            displayName = type.displayName,
                            baseUrl = type.defaultBaseUrl,
                            lastStatusMessage = "Not connected yet"
                        )
                    )
                }
            }
        }
    }

    private fun startMarketAndBotLoop() {
        viewModelScope.launch {
            while (true) {
                delay(2500L)
                val updated = _snapshots.value.mapValues { (_, snap) ->
                    AlchemistQuantEngine.tickSnapshot(snap)
                }
                _snapshots.value = updated

                val currentState = uiState.value
                if (currentState.settings.isLoggedIn) {
                    updateOpenPaperPositions(updated, currentState.settings)

                    // Automated India VIX volatility regime guard
                    val vixNow = updated[currentState.settings.preferredIndex]?.indiaVix ?: sessionOpenVix
                    val volCheck = VolatilityRegimeEvaluator.evaluate(
                        currentVix = vixNow,
                        sessionOpenVix = sessionOpenVix,
                        filterEnabled = currentState.settings.vixFilterEnabled,
                        cautionThreshold = currentState.settings.vixCautionThreshold,
                        extremeThreshold = currentState.settings.vixExtremeThreshold,
                        spikeJumpLimitPct = currentState.settings.vixSpikeJumpPct,
                        wasPausedByVix = _pausedByVix.value
                    )

                    if (volCheck.pausedByFilter && currentState.settings.botAutoTradeEnabled) {
                        _pausedByVix.value = true
                        prefs.setBotRunning(false)
                        val alertText = whatsApp.formatRiskAlert("VIX SPIKE PAUSE", volCheck.reason)
                        if (currentState.settings.alertOnRisk) {
                            dispatchWhatsApp("RISK_ALERT", alertText, currentState.settings)
                        }
                        notifier.showAlert("India VIX Spike Guard", volCheck.reason)
                        _snackbarEvents.tryEmit("Paused by VIX Filter: ${volCheck.reason}")
                    } else if (!volCheck.pausedByFilter && _pausedByVix.value) {
                        _pausedByVix.value = false
                        if (currentState.settings.vixAutoResumeEnabled && !currentState.riskStatus.killSwitchTriggered) {
                            prefs.setBotRunning(true)
                            val resumeMsg = "India VIX cooled to ${String.format("%.2f", vixNow)}. Algo Bot auto-resumed."
                            if (currentState.settings.alertOnRisk) {
                                dispatchWhatsApp("RISK_ALERT", whatsApp.formatRiskAlert("VIX COOLDOWN RESUME", resumeMsg), currentState.settings)
                            }
                            notifier.showAlert("Alchemist Bot Resumed", resumeMsg)
                            _snackbarEvents.tryEmit(resumeMsg)
                        }
                    }

                    if (currentState.settings.botAutoTradeEnabled && !volCheck.pausedByFilter) {
                        botTickCounter++
                        if (currentState.riskStatus.killSwitchTriggered) {
                            prefs.setBotRunning(false)
                            val reason = currentState.riskStatus.killSwitchReason ?: "Risk rule triggered"
                            val alertText = whatsApp.formatRiskAlert("AUTO-BOT PAUSED", reason)
                            dispatchWhatsApp("RISK_ALERT", alertText, currentState.settings)
                            notifier.showAlert("Alchemist Risk Guard", reason)
                            _snackbarEvents.tryEmit("Risk Guard paused bot: $reason")
                        } else if (botTickCounter % 7 == 0 &&
                            currentState.riskStatus.openCount < currentState.settings.maxOpenPositions
                        ) {
                            val snap = updated[currentState.settings.preferredIndex] ?: continue
                            val suggestion = AlchemistQuantEngine.generateAlchemistRuleSignal(
                                snap,
                                currentState.settings.enabledStrategies
                            )
                            executeTradeSuggestion(suggestion, currentState, autoTriggered = true)
                        }
                    }
                }
            }
        }
    }

    private suspend fun updateOpenPaperPositions(
        latestSnapshots: Map<UnderlyingIndex, MarketSnapshot>,
        settings: UserSettings
    ) {
        val openOrders = dao.getOpenOrdersOnce().filter { it.mode == TradeMode.PAPER.name }
        for (order in openOrders) {
            val snap = latestSnapshots[UnderlyingIndex.fromSymbol(order.underlying)]
            val stepBias = when {
                snap == null -> 0.0
                order.optionType == "CE" -> snap.changePct * 0.008
                order.optionType == "PE" -> -snap.changePct * 0.008
                else -> 0.002 // theta decay bias on credit spreads
            }
            val movePct = Random.nextDouble(-0.032, 0.036) + stepBias
            val nextPrice = (order.currentPrice * (1.0 + movePct)).coerceAtLeast(1.0).let {
                (it * 20).roundToInt() / 20.0
            }

            val direction = if (order.side == OptionSide.BUY.name) 1.0 else -1.0
            val gross = (nextPrice - order.entryPrice) * order.quantity * direction
            val estCharges = AlchemistQuantEngine.calculateIndianOptionCharges(
                buyPrice = if (order.side == OptionSide.BUY.name) order.entryPrice else nextPrice,
                sellPrice = if (order.side == OptionSide.BUY.name) nextPrice else order.entryPrice,
                quantity = order.quantity
            ).total
            val net = gross - estCharges

            // 3-stage monotonic trailing stop-loss ratchet for active option leg
            val sideEnum = if (order.side == OptionSide.SELL.name) OptionSide.SELL else OptionSide.BUY
            val prevStage = TrailingStage.entries.firstOrNull { it.name == order.trailingStage }
                ?: TrailingStage.WAITING
            val trailUpdate = TrailingStopEngine.evaluate(
                side = sideEnum,
                entryPrice = order.entryPrice,
                currentPrice = nextPrice,
                currentStopLoss = order.stopLoss,
                previousPeakPrice = order.peakPrice,
                previousStage = prevStage,
                quantity = order.quantity,
                config = TrailingStopConfig(
                    enabled = settings.trailingSlEnabled && order.trailingEnabled,
                    activationPct = settings.trailActivationPct,
                    trailDistancePct = settings.trailDistancePct,
                    stepPct = settings.trailStepPct,
                    momentumTightenEnabled = settings.trailMomentumTighten
                )
            )
            val newSl = trailUpdate.newStopLoss

            val hitSl = if (sideEnum == OptionSide.BUY) nextPrice <= newSl else nextPrice >= newSl
            val hitTarget = if (sideEnum == OptionSide.BUY) nextPrice >= order.targetPrice else nextPrice <= order.targetPrice

            if (trailUpdate.crossedBreakevenNow && !hitSl && !hitTarget) {
                val msg = "${order.symbol}: Trailing SL locked above breakeven at ₹${FormatUtils.formatPrice(newSl)} (Locked ${FormatUtils.formatInr(trailUpdate.lockedProfitInr, true)})"
                notifier.showAlert("Breakeven Shield Locked", msg)
                if (settings.alertOnRisk) {
                    dispatchWhatsApp("RISK_ALERT", whatsApp.formatRiskAlert("TRAILING SL LOCKED", msg), settings)
                }
                _snackbarEvents.tryEmit(msg)
            }

            if (hitSl || hitTarget) {
                val baseSl = if (order.initialStopLoss > 0.0) order.initialStopLoss else order.stopLoss
                val trailedMoved = if (sideEnum == OptionSide.BUY) newSl > baseSl + 0.05 else newSl < baseSl - 0.05
                val reason = when {
                    hitTarget -> "Target Hit"
                    trailedMoved && trailUpdate.stage == TrailingStage.MOMENTUM_LOCK -> "Momentum Lock TSL Hit"
                    trailedMoved -> "Trailing SL Hit"
                    else -> "Stop Loss Hit"
                }
                val closed = order.copy(
                    currentPrice = nextPrice,
                    exitPrice = nextPrice,
                    stopLoss = newSl,
                    peakPrice = trailUpdate.newPeakPrice,
                    trailingStage = trailUpdate.stage.name,
                    grossPnl = gross,
                    charges = estCharges,
                    netPnl = net,
                    status = "CLOSED",
                    closedAt = System.currentTimeMillis()
                )
                dao.updateOrder(closed)
                if (settings.alertOnExit) {
                    val msg = whatsApp.formatTradeClosedAlert(closed, reason)
                    dispatchWhatsApp(if (hitSl) "STOP_LOSS" else "TRADE_CLOSED", msg, settings)
                }
                notifier.showAlert("${closed.symbol} Closed", "$reason · ${FormatUtils.formatInr(closed.netPnl, true)}")
            } else {
                dao.updateOrder(
                    order.copy(
                        currentPrice = nextPrice,
                        stopLoss = newSl,
                        peakPrice = trailUpdate.newPeakPrice,
                        trailingStage = trailUpdate.stage.name,
                        grossPnl = gross,
                        charges = estCharges,
                        netPnl = net
                    )
                )
            }
        }
    }

    // --- Auth (Contact Number Only) ---

    fun completePhoneLogin(countryCode: String, rawNumber: String, traderName: String): Boolean {
        val digits = FormatUtils.sanitizePhoneDigits(countryCode, rawNumber)
        if (!FormatUtils.isValidIndianOrGlobalPhone(digits)) {
            _snackbarEvents.tryEmit("Enter a valid mobile number (10–13 digits).")
            return false
        }
        val formatted = "+$digits"
        viewModelScope.launch {
            prefs.savePhoneLogin(formatted, traderName)
            _snackbarEvents.tryEmit("Welcome! Desk linked to $formatted")
        }
        return true
    }

    fun logout() {
        viewModelScope.launch {
            prefs.logout()
            _snackbarEvents.tryEmit("Signed out safely.")
        }
    }

    // --- Preferences & Risk Controls ---

    fun setPreferredIndex(index: UnderlyingIndex) {
        viewModelScope.launch { prefs.setPreferredIndex(index) }
    }

    fun toggleStrategy(strategyId: String) {
        viewModelScope.launch { prefs.toggleStrategy(strategyId) }
    }

    fun toggleBotAutoTrade(enable: Boolean) {
        val state = uiState.value
        if (enable && state.riskStatus.killSwitchTriggered) {
            _snackbarEvents.tryEmit("Reset risk limit or capital before restarting: ${state.riskStatus.killSwitchReason}")
            return
        }
        if (enable && state.volatilityStatus.pausedByFilter) {
            _snackbarEvents.tryEmit("Blocked by VIX Filter: ${state.volatilityStatus.reason}")
            return
        }
        if (enable && state.settings.tradeMode == TradeMode.LIVE) {
            val activeBroker = state.brokerConfigs.firstOrNull { it.brokerType == state.settings.activeBrokerType.name }
            if (activeBroker == null || !activeBroker.isConnected) {
                _snackbarEvents.tryEmit("Connect & verify your broker API first before enabling Live Auto-Trade.")
                return
            }
        }
        viewModelScope.launch {
            if (!enable) _pausedByVix.value = false
            prefs.setBotRunning(enable)
            val statusMsg = if (enable) {
                "Alchemist Bot ACTIVE (${state.settings.tradeMode.name} mode · ${state.settings.preferredIndex.symbol})"
            } else {
                "Alchemist Bot PAUSED safely."
            }
            _snackbarEvents.tryEmit(statusMsg)
            notifier.showAlert("Alchemist Bot", statusMsg)
        }
    }

    fun setTradeMode(mode: TradeMode) {
        val state = uiState.value
        if (mode == TradeMode.LIVE) {
            val cfg = state.brokerConfigs.firstOrNull { it.brokerType == state.settings.activeBrokerType.name }
            if (cfg == null || !cfg.isConnected) {
                _snackbarEvents.tryEmit("Verify broker API connection in Connect tab before switching to Live Mode.")
                return
            }
        }
        viewModelScope.launch {
            prefs.setTradeMode(mode)
            _snackbarEvents.tryEmit(
                if (mode == TradeMode.LIVE) "Live Broker Mode enabled. Orders will route to ${state.settings.activeBrokerType.displayName}."
                else "Paper Simulation Mode enabled. No real capital at risk."
            )
        }
    }

    fun saveFundAndRisk(
        allocatedCapital: Double,
        maxRiskPct: Double,
        maxDailyLossPct: Double,
        maxDailyProfitPct: Double,
        maxOpenPositions: Int,
        trailingSl: Boolean,
        eodTime: String
    ) {
        viewModelScope.launch {
            prefs.updateFundAndRisk(
                allocatedCapital = allocatedCapital,
                maxRiskPerTradePct = maxRiskPct,
                maxDailyLossPct = maxDailyLossPct,
                maxDailyProfitPct = maxDailyProfitPct,
                maxOpenPositions = maxOpenPositions,
                trailingSlEnabled = trailingSl,
                eodReportTime = eodTime
            )
            _snackbarEvents.tryEmit("Fund & risk guard rules saved.")
        }
    }

    fun saveVixFilter(
        enabled: Boolean,
        cautionThreshold: Double,
        extremeThreshold: Double,
        spikeJumpPct: Double,
        autoResumeEnabled: Boolean
    ) {
        viewModelScope.launch {
            prefs.updateVixFilter(
                enabled = enabled,
                cautionThreshold = cautionThreshold,
                extremeThreshold = extremeThreshold,
                spikeJumpPct = spikeJumpPct,
                autoResumeEnabled = autoResumeEnabled
            )
            _snackbarEvents.tryEmit(
                if (enabled) "VIX Filter saved (Caution ≥ ${String.format("%.1f", cautionThreshold)}, Pause ≥ ${String.format("%.1f", extremeThreshold)})."
                else "India VIX Filter disabled."
            )
        }
    }

    /**
     * Paper-mode diagnostic trigger allowing traders to verify automated VIX pause & alert flow safely.
     */
    fun simulateVixSpikePaper() {
        val state = uiState.value
        if (state.settings.tradeMode != TradeMode.PAPER) {
            _snackbarEvents.tryEmit("Spike simulation is restricted to Paper Mode.")
            return
        }
        val spikeLevel = state.settings.vixExtremeThreshold + 2.4
        _snapshots.value = _snapshots.value.mapValues { (_, snap) ->
            snap.copy(indiaVix = spikeLevel)
        }
        if (state.settings.vixFilterEnabled) {
            _pausedByVix.value = true
            viewModelScope.launch {
                val msg = "Simulated VIX spike to ${String.format("%.2f", spikeLevel)}. Auto-trading paused."
                if (state.settings.botAutoTradeEnabled) {
                    prefs.setBotRunning(false)
                }
                if (state.settings.alertOnRisk) {
                    dispatchWhatsApp("RISK_ALERT", whatsApp.formatRiskAlert("VIX SPIKE PAUSE", msg), state.settings)
                }
                notifier.showAlert("India VIX Spike Guard", msg)
                _snackbarEvents.tryEmit(msg)
            }
        } else {
            _snackbarEvents.tryEmit("VIX set to ${String.format("%.2f", spikeLevel)} (filter disabled).")
        }
    }

    fun coolVixPaper() {
        val state = uiState.value
        if (state.settings.tradeMode != TradeMode.PAPER) return
        val calmLevel = (state.settings.vixCautionThreshold - 3.6).coerceIn(11.5, 16.0)
        _snapshots.value = _snapshots.value.mapValues { (_, snap) ->
            snap.copy(indiaVix = calmLevel)
        }
        _snackbarEvents.tryEmit("Paper VIX cooled to ${String.format("%.2f", calmLevel)}.")
    }

    fun clearPaperLedger() {
        viewModelScope.launch {
            dao.clearPaperOrders()
            _snackbarEvents.tryEmit("Paper trading history cleared.")
        }
    }

    // --- AI Analysis (Firebase AI Logic Gemini) ---

    fun runAlchemistAiAnalysis(
        index: UnderlyingIndex,
        strategy: AlchemistStrategy,
        userNote: String = ""
    ) {
        val state = uiState.value
        val snapshot = state.snapshots[index] ?: return
        viewModelScope.launch {
            _aiLoading.value = true
            _aiError.value = null
            try {
                val signal = aiService.analyzeMarket(
                    snapshot = snapshot,
                    strategy = strategy,
                    allocatedCapital = state.settings.allocatedCapital,
                    maxRiskPct = state.settings.maxRiskPerTradePct,
                    userContextNote = userNote
                )
                dao.insertSignal(signal)
                _snackbarEvents.tryEmit("AI signal ready: ${signal.contractSymbol} (${signal.confidence}%)")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI analysis failed", e)
                val msg = e.localizedMessage ?: "AI analysis failed. Check connection or Firebase App Check."
                _aiError.value = msg
                _snackbarEvents.tryEmit("AI Error: $msg")
            } finally {
                _aiLoading.value = false
            }
        }
    }

    fun runOptionChainAiScan(
        index: UnderlyingIndex,
        strategy: AlchemistStrategy = AlchemistStrategy.VWAP_CPR_MOMENTUM,
        manualCycle: ExpiryCycle? = null
    ) {
        val snapshot = uiState.value.snapshots[index] ?: return
        val decision = ExpirySelectorEngine.selectOptimalExpiry(snapshot, strategy)
        val chosenExpiry = manualCycle?.let { c ->
            decision.candidates.firstOrNull { it.candidate.cycle == c }?.candidate
        } ?: decision.selected
        val chain = OptionChainEngine.buildLiveChain(snapshot, expiryOverride = chosenExpiry)
        viewModelScope.launch {
            _chainAiLoading.value = true
            _chainAiError.value = null
            try {
                val insight = aiService.analyzeOptionChain(chain, decision)
                _chainAiInsight.value = insight
                _snackbarEvents.tryEmit(
                    "Chain scan (${chosenExpiry.displayLabel}): ${insight.headlineBias} (${insight.confidence}%)"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Option chain AI scan failed", e)
                val msg = e.localizedMessage ?: "Option chain AI scan failed."
                _chainAiError.value = msg
                _snackbarEvents.tryEmit("Chain AI Error: $msg")
            } finally {
                _chainAiLoading.value = false
            }
        }
    }

    fun executeSignal(signal: AlchemistSignalEntity) {
        val state = uiState.value
        val suggestion = TradeOrderSuggestion(
            contractSymbol = signal.contractSymbol,
            optionType = signal.optionType,
            strike = signal.strike,
            side = if (signal.side == "SELL") OptionSide.SELL else OptionSide.BUY,
            entryPrice = signal.entryPrice,
            stopLoss = signal.stopLoss,
            targetPrice = signal.targetPrice,
            strategy = AlchemistStrategy.fromId(signal.strategyId),
            confidence = signal.confidence,
            rationale = signal.rationale
        )
        viewModelScope.launch {
            executeTradeSuggestion(suggestion, state, autoTriggered = false, signalId = signal.id)
        }
    }

    private suspend fun executeTradeSuggestion(
        suggestion: TradeOrderSuggestion,
        state: MainUiState,
        autoTriggered: Boolean,
        signalId: Long? = null
    ) {
        if (state.riskStatus.killSwitchTriggered) {
            _snackbarEvents.tryEmit("Blocked by Risk Guard: ${state.riskStatus.killSwitchReason}")
            return
        }
        if (state.volatilityStatus.pausedByFilter) {
            if (!autoTriggered) {
                _snackbarEvents.tryEmit("Blocked by India VIX Filter: ${state.volatilityStatus.reason}")
            }
            return
        }
        if (autoTriggered && !state.volatilityStatus.allowShortVolStrategies && suggestion.side == OptionSide.SELL) {
            return
        }
        if (state.riskStatus.openCount >= state.settings.maxOpenPositions) {
            _snackbarEvents.tryEmit("Max open positions (${state.settings.maxOpenPositions}) reached.")
            return
        }

        val index = UnderlyingIndex.entries.firstOrNull {
            suggestion.contractSymbol.startsWith(it.symbol)
        } ?: state.settings.preferredIndex

        // Scale down risk sizing automatically during elevated volatility regime
        val adjustedRiskPct = state.settings.maxRiskPerTradePct * state.volatilityStatus.sizeMultiplier

        val sizing = AlchemistQuantEngine.computePositionSize(
            allocatedCapital = state.settings.allocatedCapital,
            availableCapital = state.riskStatus.availableCapital,
            maxRiskPerTradePct = adjustedRiskPct,
            entryPrice = suggestion.entryPrice,
            stopLossPrice = suggestion.stopLoss,
            targetPrice = suggestion.targetPrice,
            side = suggestion.side,
            underlying = index
        )

        if (!sizing.allowedByRisk || sizing.recommendedLots <= 0) {
            if (!autoTriggered) {
                _snackbarEvents.tryEmit("Risk Guard blocked trade: ${sizing.reason}")
            }
            return
        }

        val isLive = state.settings.tradeMode == TradeMode.LIVE
        var status = "OPEN"
        var brokerOrderId = "PAPER-${System.currentTimeMillis() % 1_000_000}"
        var brokerDisplay = "Alchemist Paper Engine"
        var extraReason = ""

        if (isLive) {
            val brokerType = state.settings.activeBrokerType
            brokerDisplay = brokerType.displayName
            val cfg = dao.getBrokerConfig(brokerType.name)
            val creds = BrokerCredentials(
                brokerType = brokerType,
                baseUrl = cfg?.baseUrl ?: brokerType.defaultBaseUrl,
                clientCode = cfg?.clientCode.orEmpty(),
                apiKey = vault.getSecret(SecureVault.KEY_BROKER_API_KEY),
                apiSecret = vault.getSecret(SecureVault.KEY_BROKER_API_SECRET),
                accessToken = vault.getSecret(SecureVault.KEY_BROKER_ACCESS_TOKEN)
            )
            val apiResult = brokerApi.placeOptionOrder(
                creds = creds,
                symbol = suggestion.contractSymbol,
                exchange = index.exchange,
                side = suggestion.side,
                quantity = sizing.quantity,
                limitPrice = suggestion.entryPrice
            )
            if (apiResult.success) {
                brokerOrderId = apiResult.orderId ?: "LIVE-${apiResult.httpCode}"
                status = "OPEN"
                extraReason = " | ${apiResult.message}"
            } else {
                brokerOrderId = "REJ-${apiResult.httpCode}"
                status = "REJECTED"
                extraReason = " | ${apiResult.message}"
                _snackbarEvents.tryEmit(apiResult.message)
            }
        }

        val order = TradeOrderEntity(
            dateKey = FormatUtils.todayKey(),
            symbol = suggestion.contractSymbol,
            underlying = index.symbol,
            exchange = index.exchange,
            optionType = suggestion.optionType,
            strike = suggestion.strike,
            side = suggestion.side.name,
            strategyName = suggestion.strategy.title,
            lots = sizing.recommendedLots,
            lotSize = index.lotSize,
            quantity = sizing.quantity,
            entryPrice = suggestion.entryPrice,
            currentPrice = suggestion.entryPrice,
            stopLoss = suggestion.stopLoss,
            initialStopLoss = suggestion.stopLoss,
            peakPrice = suggestion.entryPrice,
            trailingStage = if (state.settings.trailingSlEnabled) TrailingStage.WAITING.name else TrailingStage.DISABLED.name,
            trailingEnabled = state.settings.trailingSlEnabled,
            targetPrice = suggestion.targetPrice,
            mode = state.settings.tradeMode.name,
            brokerName = brokerDisplay,
            brokerOrderId = brokerOrderId,
            status = status,
            reasoning = suggestion.rationale + extraReason
        )
        dao.insertOrder(order)
        if (signalId != null) dao.markSignalExecuted(signalId)

        if (status == "OPEN") {
            if (state.settings.alertOnOrder) {
                dispatchWhatsApp("ORDER_PLACED", whatsApp.formatOrderPlacedAlert(order), state.settings)
            }
            val title = if (autoTriggered) "Auto-Order Placed" else "Order Executed"
            notifier.showAlert(title, "${order.side} ${order.symbol} (${order.lots} lot · ${order.mode})")
            _snackbarEvents.tryEmit("$title: ${order.symbol} (${order.mode})")
        }
    }

    fun toggleOrderTrailing(order: TradeOrderEntity) {
        if (order.status != "OPEN") return
        val next = !order.trailingEnabled
        viewModelScope.launch {
            dao.updateOrder(
                order.copy(
                    trailingEnabled = next,
                    trailingStage = if (!next) TrailingStage.DISABLED.name else if (order.trailingStage == TrailingStage.DISABLED.name) TrailingStage.WAITING.name else order.trailingStage
                )
            )
            _snackbarEvents.tryEmit(
                if (next) "Trailing SL enabled for ${order.symbol}" else "Trailing SL paused for ${order.symbol}"
            )
        }
    }

    fun saveTrailingSlConfig(
        enabled: Boolean,
        activationPct: Double,
        distancePct: Double,
        stepPct: Double,
        momentumTighten: Boolean
    ) {
        viewModelScope.launch {
            prefs.updateTrailingSlConfig(
                enabled = enabled,
                activationPct = activationPct,
                distancePct = distancePct,
                stepPct = stepPct,
                momentumTighten = momentumTighten
            )
            _snackbarEvents.tryEmit(
                if (enabled) "Trailing SL saved (Activate +${activationPct.toInt()}%, Trail ${distancePct.toInt()}%)."
                else "Global Trailing SL disabled."
            )
        }
    }

    fun closeOrderManually(order: TradeOrderEntity) {
        if (order.status != "OPEN") return
        viewModelScope.launch {
            val state = uiState.value
            val exitPrice = order.currentPrice
            val direction = if (order.side == OptionSide.BUY.name) 1.0 else -1.0
            val gross = (exitPrice - order.entryPrice) * order.quantity * direction
            val charges = AlchemistQuantEngine.calculateIndianOptionCharges(
                buyPrice = if (order.side == OptionSide.BUY.name) order.entryPrice else exitPrice,
                sellPrice = if (order.side == OptionSide.BUY.name) exitPrice else order.entryPrice,
                quantity = order.quantity
            ).total
            val net = gross - charges

            val closed = order.copy(
                exitPrice = exitPrice,
                grossPnl = gross,
                charges = charges,
                netPnl = net,
                status = "CLOSED",
                closedAt = System.currentTimeMillis()
            )
            dao.updateOrder(closed)
            if (state.settings.alertOnExit) {
                dispatchWhatsApp("TRADE_CLOSED", whatsApp.formatTradeClosedAlert(closed, "Manual Exit"), state.settings)
            }
            _snackbarEvents.tryEmit("Closed ${order.symbol}: ${FormatUtils.formatInr(net, true)}")
        }
    }

    fun squareOffAllOpen() {
        viewModelScope.launch {
            val open = dao.getOpenOrdersOnce()
            if (open.isEmpty()) {
                _snackbarEvents.tryEmit("No open positions to square off.")
                return@launch
            }
            open.forEach { closeOrderManually(it) }
            prefs.setBotRunning(false)
            _snackbarEvents.tryEmit("Squaring off ${open.size} open position(s) & paused bot.")
        }
    }

    // --- End-of-Day P&L Report ---

    fun generateEodReport() {
        viewModelScope.launch {
            _eodLoading.value = true
            _eodError.value = null
            try {
                val state = uiState.value
                val today = FormatUtils.todayKey()
                val ordersToday = dao.getOrdersForDateOnce(today)
                val closedToday = ordersToday.filter { it.status == "CLOSED" }
                val winCount = closedToday.count { it.netPnl >= 0 }
                val lossCount = closedToday.count { it.netPnl < 0 }
                val gross = ordersToday.filter { it.status != "REJECTED" }.sumOf { it.grossPnl }
                val charges = ordersToday.filter { it.status != "REJECTED" }.sumOf { it.charges }
                val net = gross - charges
                val winRate = if (closedToday.isNotEmpty()) (winCount * 100.0) / closedToday.size else 0.0

                // Compute max drawdown from intraday equity curve
                var peak = state.settings.allocatedCapital
                var maxDdPct = 0.0
                var running = state.settings.allocatedCapital
                closedToday.sortedBy { it.closedAt ?: it.createdAt }.forEach {
                    running += it.netPnl
                    if (running > peak) peak = running
                    val dd = if (peak > 0) ((peak - running) / peak) * 100.0 else 0.0
                    if (dd > maxDdPct) maxDdPct = dd
                }

                val commentary = aiService.generateEodCommentary(
                    dateKey = today,
                    orders = ordersToday,
                    capitalStart = state.settings.allocatedCapital,
                    netPnl = net,
                    totalCharges = charges,
                    winRatePct = winRate,
                    maxDrawdownPct = maxDdPct
                )

                val report = EodReportEntity(
                    dateKey = today,
                    totalTrades = ordersToday.count { it.status != "REJECTED" },
                    winCount = winCount,
                    lossCount = lossCount,
                    grossPnl = gross,
                    totalCharges = charges,
                    netPnl = net,
                    capitalStart = state.settings.allocatedCapital,
                    capitalEnd = state.settings.allocatedCapital + net,
                    winRatePct = winRate,
                    maxDrawdownPct = maxDdPct,
                    aiCommentary = commentary
                )
                val reportId = dao.insertEodReport(report)

                if (state.settings.alertOnEod) {
                    val waMsg = whatsApp.formatEodReportMessage(report, state.settings.phoneNumber)
                    val sent = dispatchWhatsApp("EOD_REPORT", waMsg, state.settings)
                    if (sent) dao.markReportWhatsAppSent(reportId)
                }
                notifier.showAlert("EOD P&L Report Ready", "Net P&L: ${FormatUtils.formatInr(net, true)}")
                _snackbarEvents.tryEmit("End-of-Day report generated.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "EOD report AI commentary failed", e)
                val msg = e.localizedMessage ?: "Failed to generate AI EOD commentary."
                _eodError.value = msg
                _snackbarEvents.tryEmit("EOD AI Error: $msg")
            } finally {
                _eodLoading.value = false
            }
        }
    }

    // --- Broker API Connection ---

    fun updateAutoPilotSettings(autoConnectOnApi: Boolean, autoTakeoverControl: Boolean) {
        viewModelScope.launch {
            prefs.updateAutoPilotPrefs(autoConnectOnApi, autoTakeoverControl)
            _snackbarEvents.tryEmit(
                "Autopilot updated: Auto-Connect ${if (autoConnectOnApi) "ON" else "OFF"} · Full Takeover ${if (autoTakeoverControl) "ON" else "OFF"}"
            )
        }
    }

    fun disarmAutopilot() {
        viewModelScope.launch {
            val settings = prefs.settingsFlow.first()
            prefs.setBotRunning(false)
            prefs.setTradeMode(TradeMode.PAPER)
            _pausedByVix.value = false
            _autoPilotStatus.value = _autoPilotStatus.value.copy(
                stage = AutoPilotStage.DISARMED,
                message = "Manual override engaged. Auto-Bot paused and switched to Paper Safe Mode."
            )
            _snackbarEvents.tryEmit("Autopilot disarmed — Manual override active.")
            if (settings.alertOnRisk) {
                dispatchWhatsApp(
                    category = "RISK_ALERT",
                    message = "ALCHEMIST ALGO · MANUAL OVERRIDE\nAutopilot disarmed. Bot paused & switched to Paper Safe Mode.",
                    settings = settings
                )
            }
        }
    }

    fun selectAndTestBroker(
        brokerType: BrokerType,
        baseUrl: String,
        clientCode: String,
        apiKey: String,
        apiSecret: String,
        accessToken: String,
        autoTriggered: Boolean = false
    ) {
        if (_brokerTesting.value) return
        viewModelScope.launch {
            _brokerTesting.value = true
            _brokerFeedback.value = null
            _autoPilotStatus.value = AutoPilotStatus(
                stage = AutoPilotStage.CONNECTING,
                brokerName = brokerType.displayName,
                message = if (autoTriggered) {
                    "API detected — auto-connecting to ${brokerType.displayName}…"
                } else {
                    "Connecting securely to ${brokerType.displayName}…"
                }
            )

            prefs.setActiveBroker(brokerType)
            if (apiKey.isNotBlank()) vault.putSecret(SecureVault.KEY_BROKER_API_KEY, apiKey.trim())
            if (apiSecret.isNotBlank()) vault.putSecret(SecureVault.KEY_BROKER_API_SECRET, apiSecret.trim())
            if (accessToken.isNotBlank()) vault.putSecret(SecureVault.KEY_BROKER_ACCESS_TOKEN, accessToken.trim())

            val creds = BrokerCredentials(
                brokerType = brokerType,
                baseUrl = baseUrl.ifBlank { brokerType.defaultBaseUrl },
                clientCode = clientCode.trim(),
                apiKey = vault.getSecret(SecureVault.KEY_BROKER_API_KEY),
                apiSecret = vault.getSecret(SecureVault.KEY_BROKER_API_SECRET),
                accessToken = vault.getSecret(SecureVault.KEY_BROKER_ACCESS_TOKEN)
            )

            val result = brokerApi.testConnection(creds)
            if (!result.success) {
                dao.upsertBrokerConfig(
                    BrokerConfigEntity(
                        brokerType = brokerType.name,
                        displayName = brokerType.displayName,
                        baseUrl = creds.baseUrl,
                        clientCode = creds.clientCode,
                        isConnected = false,
                        liveModeEnabled = false,
                        lastStatusMessage = result.message,
                        lastCheckedAt = System.currentTimeMillis()
                    )
                )
                _autoPilotStatus.value = AutoPilotStatus(
                    stage = AutoPilotStage.FAILED,
                    brokerName = brokerType.displayName,
                    message = result.message
                )
                _brokerFeedback.value = result.message
                _brokerTesting.value = false
                if (!autoTriggered) {
                    _snackbarEvents.tryEmit(result.message)
                }
                return@launch
            }

            // Stage 2: Sync available trading margin directly from broker
            _autoPilotStatus.value = AutoPilotStatus(
                stage = AutoPilotStage.SYNCING_FUNDS,
                brokerName = brokerType.displayName,
                message = "Broker verified! Syncing available margin & funds…"
            )
            val fundsRes = brokerApi.fetchAvailableFunds(creds)
            val syncedMargin = fundsRes.availableMarginInr
            if (syncedMargin != null && syncedMargin >= 10_000.0) {
                prefs.setAllocatedCapitalFromBroker(syncedMargin)
            }

            val currentSettings = prefs.settingsFlow.first()
            val takeoverActive = currentSettings.autoTakeoverControl
            val now = System.currentTimeMillis()

            dao.upsertBrokerConfig(
                BrokerConfigEntity(
                    brokerType = brokerType.name,
                    displayName = brokerType.displayName,
                    baseUrl = creds.baseUrl,
                    clientCode = creds.clientCode,
                    isConnected = true,
                    liveModeEnabled = takeoverActive,
                    lastStatusMessage = "${result.message} ${fundsRes.message}".trim(),
                    lastCheckedAt = now
                )
            )

            // Stage 3: Take full autonomous control right after verified broker handshake
            if (takeoverActive) {
                val riskBlocked = uiState.value.riskStatus.killSwitchTriggered
                val vixBlocked = uiState.value.volatilityStatus.pausedByFilter
                prefs.setTradeMode(TradeMode.LIVE)
                val botArmed = !riskBlocked && !vixBlocked
                prefs.setBotRunning(botArmed)

                val summary = buildString {
                    append("Autopilot engaged on ${brokerType.displayName}.")
                    if (syncedMargin != null) append(" Margin: ${FormatUtils.formatInrCompact(syncedMargin)}.")
                    if (!botArmed) {
                        append(" Execution paused by safety guard until risk/VIX clears.")
                    } else {
                        append(" Auto-Expiry, Trailing SL, VIX Filter & WhatsApp active.")
                    }
                }
                _autoPilotStatus.value = AutoPilotStatus(
                    stage = AutoPilotStage.ACTIVE_AUTOPILOT,
                    brokerName = brokerType.displayName,
                    syncedMarginInr = syncedMargin,
                    lastConnectedAt = now,
                    message = summary
                )
                _brokerFeedback.value = summary
                notifier.showAlert("Autopilot Active", summary)
                if (currentSettings.alertOnOrder || currentSettings.alertOnRisk) {
                    dispatchWhatsApp(
                        category = "AUTOPILOT_TAKEOVER",
                        message = "ALCHEMIST ALGO · AUTOPILOT LIVE\nBroker: ${brokerType.displayName}\n" +
                            (if (syncedMargin != null) "Synced Margin: ${FormatUtils.formatInr(syncedMargin)}\n" else "") +
                            "Status: ${if (botArmed) "Full autonomous control engaged (Auto-Expiry + Trailing SL + VIX Guard)" else "Connected — waiting for risk/VIX guard to clear"}",
                        settings = currentSettings
                    )
                }
                _snackbarEvents.tryEmit(summary)
            } else {
                val standbyMsg = "${result.message} ${fundsRes.message} Ready for manual activation.".trim()
                _autoPilotStatus.value = AutoPilotStatus(
                    stage = AutoPilotStage.VERIFIED_STANDBY,
                    brokerName = brokerType.displayName,
                    syncedMarginInr = syncedMargin,
                    lastConnectedAt = now,
                    message = standbyMsg
                )
                _brokerFeedback.value = standbyMsg
                _snackbarEvents.tryEmit(standbyMsg)
            }
            _brokerTesting.value = false
        }
    }

    // --- WhatsApp Bridge ---

    fun saveWhatsAppConfig(
        recipientPhone: String,
        phoneNumberId: String,
        cloudToken: String,
        cloudEnabled: Boolean,
        alwaysOn: Boolean,
        alertOnOrder: Boolean,
        alertOnExit: Boolean,
        alertOnRisk: Boolean,
        alertOnEod: Boolean
    ) {
        viewModelScope.launch {
            if (cloudToken.isNotBlank()) {
                vault.putSecret(SecureVault.KEY_WHATSAPP_TOKEN, cloudToken.trim())
            }
            prefs.updateWhatsAppSettings(
                recipientPhone = recipientPhone,
                phoneNumberId = phoneNumberId,
                cloudEnabled = cloudEnabled,
                alwaysOn = alwaysOn,
                alertOnOrder = alertOnOrder,
                alertOnExit = alertOnExit,
                alertOnRisk = alertOnRisk,
                alertOnEod = alertOnEod
            )
            _snackbarEvents.tryEmit("WhatsApp bridge settings saved.")
        }
    }

    fun sendTestWhatsApp() {
        viewModelScope.launch {
            _whatsAppTesting.value = true
            val state = uiState.value
            val msg = buildString {
                appendLine("ALCHEMIST ALGO · CONNECTION TEST")
                appendLine("Trader: ${state.settings.traderName.ifBlank { state.settings.phoneNumber }}")
                appendLine("Mode: ${state.settings.tradeMode.name} | Bot: ${if (state.settings.botAutoTradeEnabled) "ACTIVE" else "PAUSED"}")
                appendLine("Capital: ${FormatUtils.formatInr(state.settings.allocatedCapital)}")
                appendLine("Time: ${FormatUtils.formatDateTime(System.currentTimeMillis())}")
            }
            val ok = dispatchWhatsApp("TEST", msg, state.settings)
            _whatsAppTesting.value = false
            if (ok) {
                _snackbarEvents.tryEmit("Test alert sent to WhatsApp Cloud API!")
            } else {
                _snackbarEvents.tryEmit("Logged alert. Use 'Open WhatsApp' for instant direct send.")
            }
        }
    }

    fun shareTextToWhatsAppApp(text: String, category: String = "MANUAL_SHARE") {
        val state = uiState.value
        val phone = state.settings.whatsappNumber.ifBlank { state.settings.phoneNumber }
        val opened = whatsApp.openDirectWhatsApp(getApplication(), phone, text)
        viewModelScope.launch {
            dao.insertWhatsAppLog(
                WhatsAppLogEntity(
                    category = category,
                    recipientPhone = phone,
                    messageBody = text,
                    channel = "WHATSAPP_APP",
                    status = if (opened) "SENT" else "FAILED",
                    detail = if (opened) "Opened in WhatsApp app" else "WhatsApp or browser not available"
                )
            )
        }
        if (!opened) {
            _snackbarEvents.tryEmit("Could not open WhatsApp app on this device.")
        }
    }

    fun formatOrderAlert(order: TradeOrderEntity): String =
        if (order.status == "CLOSED") whatsApp.formatTradeClosedAlert(order, "Trade Summary")
        else whatsApp.formatOrderPlacedAlert(order)

    fun formatReportAlert(report: EodReportEntity): String =
        whatsApp.formatEodReportMessage(report, uiState.value.settings.phoneNumber)

    fun clearWhatsAppLogs() {
        viewModelScope.launch {
            dao.clearWhatsAppLogs()
            _snackbarEvents.tryEmit("WhatsApp log cleared.")
        }
    }

    private suspend fun dispatchWhatsApp(
        category: String,
        message: String,
        settings: UserSettings
    ): Boolean {
        if (!settings.whatsappAlwaysOn) return false
        val phone = settings.whatsappNumber.ifBlank { settings.phoneNumber }
        val token = vault.getSecret(SecureVault.KEY_WHATSAPP_TOKEN)

        return if (settings.whatsappCloudEnabled && settings.whatsappPhoneNumberId.isNotBlank() && token.isNotBlank()) {
            val res = whatsApp.sendCloudMessage(phone, settings.whatsappPhoneNumberId, token, message)
            dao.insertWhatsAppLog(
                WhatsAppLogEntity(
                    category = category,
                    recipientPhone = phone,
                    messageBody = message,
                    channel = res.channel,
                    status = res.status,
                    detail = res.detail
                )
            )
            res.success
        } else {
            dao.insertWhatsAppLog(
                WhatsAppLogEntity(
                    category = category,
                    recipientPhone = phone,
                    messageBody = message,
                    channel = "WHATSAPP_APP",
                    status = "READY_TO_SHARE",
                    detail = "Tap Share to send via WhatsApp app (or add Meta Cloud API credentials for auto-push)."
                )
            )
            false
        }
    }

    private data class Quint<A, B, C, D, E>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D,
        val fifth: E
    ) {
        val settings: A get() = first
        val orders: B get() = second
        val signals: C get() = third
        val waLogs: D get() = fourth
        val reports: E get() = fifth
    }
}
