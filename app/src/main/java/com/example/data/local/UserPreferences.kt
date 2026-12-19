package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.AlchemistStrategy
import com.example.domain.BrokerType
import com.example.domain.TradeMode
import com.example.domain.UnderlyingIndex
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "alchemist_prefs")

data class UserSettings(
    val isLoggedIn: Boolean = false,
    val phoneNumber: String = "",
    val traderName: String = "",
    val whatsappNumber: String = "",
    val whatsappPhoneNumberId: String = "",
    val whatsappCloudEnabled: Boolean = false,
    val whatsappAlwaysOn: Boolean = true,
    val alertOnOrder: Boolean = true,
    val alertOnExit: Boolean = true,
    val alertOnRisk: Boolean = true,
    val alertOnEod: Boolean = true,
    val eodReportTime: String = "15:35 IST",
    val allocatedCapital: Double = 250000.0,
    val maxRiskPerTradePct: Double = 1.5,
    val maxDailyLossPct: Double = 3.0,
    val maxDailyProfitPct: Double = 6.0,
    val maxOpenPositions: Int = 3,
    val trailingSlEnabled: Boolean = true,
    val trailActivationPct: Double = 12.0,
    val trailDistancePct: Double = 10.0,
    val trailStepPct: Double = 3.0,
    val trailMomentumTighten: Boolean = true,
    val vixFilterEnabled: Boolean = true,
    val vixCautionThreshold: Double = 18.0,
    val vixExtremeThreshold: Double = 22.0,
    val vixSpikeJumpPct: Double = 18.0,
    val vixAutoResumeEnabled: Boolean = true,
    val botAutoTradeEnabled: Boolean = false,
    val tradeMode: TradeMode = TradeMode.PAPER,
    val activeBrokerType: BrokerType = BrokerType.ZERODHA,
    val autoConnectOnApi: Boolean = true,
    val autoTakeoverControl: Boolean = true,
    val preferredIndex: UnderlyingIndex = UnderlyingIndex.NIFTY,
    val enabledStrategies: Set<String> = AlchemistStrategy.entries.map { it.id }.toSet()
)

class UserPreferences(private val context: Context) {

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            isLoggedIn = prefs[KEY_IS_LOGGED_IN] ?: false,
            phoneNumber = prefs[KEY_PHONE] ?: "",
            traderName = prefs[KEY_NAME] ?: "",
            whatsappNumber = prefs[KEY_WHATSAPP_NUMBER] ?: (prefs[KEY_PHONE] ?: ""),
            whatsappPhoneNumberId = prefs[KEY_WHATSAPP_PHONE_ID] ?: "",
            whatsappCloudEnabled = prefs[KEY_WHATSAPP_CLOUD_ENABLED] ?: false,
            whatsappAlwaysOn = prefs[KEY_WHATSAPP_ALWAYS_ON] ?: true,
            alertOnOrder = prefs[KEY_ALERT_ORDER] ?: true,
            alertOnExit = prefs[KEY_ALERT_EXIT] ?: true,
            alertOnRisk = prefs[KEY_ALERT_RISK] ?: true,
            alertOnEod = prefs[KEY_ALERT_EOD] ?: true,
            eodReportTime = prefs[KEY_EOD_TIME] ?: "15:35 IST",
            allocatedCapital = prefs[KEY_ALLOCATED_CAPITAL] ?: 250000.0,
            maxRiskPerTradePct = prefs[KEY_MAX_RISK_PCT] ?: 1.5,
            maxDailyLossPct = prefs[KEY_MAX_DAILY_LOSS_PCT] ?: 3.0,
            maxDailyProfitPct = prefs[KEY_MAX_DAILY_PROFIT_PCT] ?: 6.0,
            maxOpenPositions = prefs[KEY_MAX_OPEN_POS] ?: 3,
            trailingSlEnabled = prefs[KEY_TRAILING_SL] ?: true,
            trailActivationPct = prefs[KEY_TRAIL_ACTIVATION] ?: 12.0,
            trailDistancePct = prefs[KEY_TRAIL_DISTANCE] ?: 10.0,
            trailStepPct = prefs[KEY_TRAIL_STEP] ?: 3.0,
            trailMomentumTighten = prefs[KEY_TRAIL_MOMENTUM] ?: true,
            vixFilterEnabled = prefs[KEY_VIX_FILTER_ENABLED] ?: true,
            vixCautionThreshold = prefs[KEY_VIX_CAUTION] ?: 18.0,
            vixExtremeThreshold = prefs[KEY_VIX_EXTREME] ?: 22.0,
            vixSpikeJumpPct = prefs[KEY_VIX_SPIKE_PCT] ?: 18.0,
            vixAutoResumeEnabled = prefs[KEY_VIX_AUTO_RESUME] ?: true,
            botAutoTradeEnabled = prefs[KEY_BOT_RUNNING] ?: false,
            tradeMode = if (prefs[KEY_TRADE_MODE] == TradeMode.LIVE.name) TradeMode.LIVE else TradeMode.PAPER,
            activeBrokerType = BrokerType.fromName(prefs[KEY_ACTIVE_BROKER] ?: BrokerType.ZERODHA.name),
            autoConnectOnApi = prefs[KEY_AUTO_CONNECT_ON_API] ?: true,
            autoTakeoverControl = prefs[KEY_AUTO_TAKEOVER] ?: true,
            preferredIndex = UnderlyingIndex.fromSymbol(prefs[KEY_PREFERRED_INDEX] ?: UnderlyingIndex.NIFTY.symbol),
            enabledStrategies = prefs[KEY_STRATEGIES] ?: AlchemistStrategy.entries.map { it.id }.toSet()
        )
    }

    suspend fun savePhoneLogin(phone: String, name: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_IS_LOGGED_IN] = true
            prefs[KEY_PHONE] = phone
            prefs[KEY_NAME] = name.trim()
            if (prefs[KEY_WHATSAPP_NUMBER].isNullOrBlank()) {
                prefs[KEY_WHATSAPP_NUMBER] = phone
            }
        }
    }

    suspend fun logout() {
        context.dataStore.edit { prefs ->
            prefs[KEY_IS_LOGGED_IN] = false
            prefs[KEY_BOT_RUNNING] = false
        }
    }

    suspend fun updateFundAndRisk(
        allocatedCapital: Double,
        maxRiskPerTradePct: Double,
        maxDailyLossPct: Double,
        maxDailyProfitPct: Double,
        maxOpenPositions: Int,
        trailingSlEnabled: Boolean,
        eodReportTime: String
    ) {
        context.dataStore.edit { prefs ->
            prefs[KEY_ALLOCATED_CAPITAL] = allocatedCapital.coerceIn(10000.0, 50_000_000.0)
            prefs[KEY_MAX_RISK_PCT] = maxRiskPerTradePct.coerceIn(0.25, 10.0)
            prefs[KEY_MAX_DAILY_LOSS_PCT] = maxDailyLossPct.coerceIn(0.5, 20.0)
            prefs[KEY_MAX_DAILY_PROFIT_PCT] = maxDailyProfitPct.coerceIn(1.0, 50.0)
            prefs[KEY_MAX_OPEN_POS] = maxOpenPositions.coerceIn(1, 12)
            prefs[KEY_TRAILING_SL] = trailingSlEnabled
            prefs[KEY_EOD_TIME] = eodReportTime
        }
    }

    suspend fun updateVixFilter(
        enabled: Boolean,
        cautionThreshold: Double,
        extremeThreshold: Double,
        spikeJumpPct: Double,
        autoResumeEnabled: Boolean
    ) {
        val safeCaution = cautionThreshold.coerceIn(13.0, 26.0)
        val safeExtreme = extremeThreshold.coerceAtLeast(safeCaution + 2.0).coerceIn(16.0, 40.0)
        context.dataStore.edit { prefs ->
            prefs[KEY_VIX_FILTER_ENABLED] = enabled
            prefs[KEY_VIX_CAUTION] = safeCaution
            prefs[KEY_VIX_EXTREME] = safeExtreme
            prefs[KEY_VIX_SPIKE_PCT] = spikeJumpPct.coerceIn(8.0, 40.0)
            prefs[KEY_VIX_AUTO_RESUME] = autoResumeEnabled
        }
    }

    suspend fun updateTrailingSlConfig(
        enabled: Boolean,
        activationPct: Double,
        distancePct: Double,
        stepPct: Double,
        momentumTighten: Boolean
    ) {
        context.dataStore.edit { prefs ->
            prefs[KEY_TRAILING_SL] = enabled
            prefs[KEY_TRAIL_ACTIVATION] = activationPct.coerceIn(4.0, 45.0)
            prefs[KEY_TRAIL_DISTANCE] = distancePct.coerceIn(3.0, 30.0)
            prefs[KEY_TRAIL_STEP] = stepPct.coerceIn(0.5, 12.0)
            prefs[KEY_TRAIL_MOMENTUM] = momentumTighten
        }
    }

    suspend fun updateWhatsAppSettings(
        recipientPhone: String,
        phoneNumberId: String,
        cloudEnabled: Boolean,
        alwaysOn: Boolean,
        alertOnOrder: Boolean,
        alertOnExit: Boolean,
        alertOnRisk: Boolean,
        alertOnEod: Boolean
    ) {
        context.dataStore.edit { prefs ->
            prefs[KEY_WHATSAPP_NUMBER] = recipientPhone.trim()
            prefs[KEY_WHATSAPP_PHONE_ID] = phoneNumberId.trim()
            prefs[KEY_WHATSAPP_CLOUD_ENABLED] = cloudEnabled
            prefs[KEY_WHATSAPP_ALWAYS_ON] = alwaysOn
            prefs[KEY_ALERT_ORDER] = alertOnOrder
            prefs[KEY_ALERT_EXIT] = alertOnExit
            prefs[KEY_ALERT_RISK] = alertOnRisk
            prefs[KEY_ALERT_EOD] = alertOnEod
        }
    }

    suspend fun setBotRunning(running: Boolean) {
        context.dataStore.edit { prefs -> prefs[KEY_BOT_RUNNING] = running }
    }

    suspend fun setTradeMode(mode: TradeMode) {
        context.dataStore.edit { prefs -> prefs[KEY_TRADE_MODE] = mode.name }
    }

    suspend fun setActiveBroker(broker: BrokerType) {
        context.dataStore.edit { prefs -> prefs[KEY_ACTIVE_BROKER] = broker.name }
    }

    suspend fun updateAutoPilotPrefs(autoConnectOnApi: Boolean, autoTakeoverControl: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[KEY_AUTO_CONNECT_ON_API] = autoConnectOnApi
            prefs[KEY_AUTO_TAKEOVER] = autoTakeoverControl
        }
    }

    suspend fun setAllocatedCapitalFromBroker(amount: Double) {
        context.dataStore.edit { prefs ->
            prefs[KEY_ALLOCATED_CAPITAL] = amount.coerceIn(10000.0, 50_000_000.0)
        }
    }

    suspend fun setPreferredIndex(index: UnderlyingIndex) {
        context.dataStore.edit { prefs -> prefs[KEY_PREFERRED_INDEX] = index.symbol }
    }

    suspend fun toggleStrategy(strategyId: String) {
        context.dataStore.edit { prefs ->
            val current = (prefs[KEY_STRATEGIES] ?: AlchemistStrategy.entries.map { it.id }.toSet()).toMutableSet()
            if (current.contains(strategyId)) {
                if (current.size > 1) current.remove(strategyId)
            } else {
                current.add(strategyId)
            }
            prefs[KEY_STRATEGIES] = current
        }
    }

    companion object {
        private val KEY_IS_LOGGED_IN = booleanPreferencesKey("is_logged_in")
        private val KEY_PHONE = stringPreferencesKey("phone_number")
        private val KEY_NAME = stringPreferencesKey("trader_name")
        private val KEY_WHATSAPP_NUMBER = stringPreferencesKey("whatsapp_number")
        private val KEY_WHATSAPP_PHONE_ID = stringPreferencesKey("whatsapp_phone_id")
        private val KEY_WHATSAPP_CLOUD_ENABLED = booleanPreferencesKey("whatsapp_cloud_enabled")
        private val KEY_WHATSAPP_ALWAYS_ON = booleanPreferencesKey("whatsapp_always_on")
        private val KEY_ALERT_ORDER = booleanPreferencesKey("alert_on_order")
        private val KEY_ALERT_EXIT = booleanPreferencesKey("alert_on_exit")
        private val KEY_ALERT_RISK = booleanPreferencesKey("alert_on_risk")
        private val KEY_ALERT_EOD = booleanPreferencesKey("alert_on_eod")
        private val KEY_EOD_TIME = stringPreferencesKey("eod_report_time")
        private val KEY_ALLOCATED_CAPITAL = doublePreferencesKey("allocated_capital")
        private val KEY_MAX_RISK_PCT = doublePreferencesKey("max_risk_per_trade_pct")
        private val KEY_MAX_DAILY_LOSS_PCT = doublePreferencesKey("max_daily_loss_pct")
        private val KEY_MAX_DAILY_PROFIT_PCT = doublePreferencesKey("max_daily_profit_pct")
        private val KEY_MAX_OPEN_POS = intPreferencesKey("max_open_positions")
        private val KEY_TRAILING_SL = booleanPreferencesKey("trailing_sl_enabled")
        private val KEY_TRAIL_ACTIVATION = doublePreferencesKey("trail_activation_pct")
        private val KEY_TRAIL_DISTANCE = doublePreferencesKey("trail_distance_pct")
        private val KEY_TRAIL_STEP = doublePreferencesKey("trail_step_pct")
        private val KEY_TRAIL_MOMENTUM = booleanPreferencesKey("trail_momentum_tighten")
        private val KEY_VIX_FILTER_ENABLED = booleanPreferencesKey("vix_filter_enabled")
        private val KEY_VIX_CAUTION = doublePreferencesKey("vix_caution_threshold")
        private val KEY_VIX_EXTREME = doublePreferencesKey("vix_extreme_threshold")
        private val KEY_VIX_SPIKE_PCT = doublePreferencesKey("vix_spike_jump_pct")
        private val KEY_VIX_AUTO_RESUME = booleanPreferencesKey("vix_auto_resume_enabled")
        private val KEY_BOT_RUNNING = booleanPreferencesKey("bot_running")
        private val KEY_TRADE_MODE = stringPreferencesKey("trade_mode")
        private val KEY_ACTIVE_BROKER = stringPreferencesKey("active_broker")
        private val KEY_AUTO_CONNECT_ON_API = booleanPreferencesKey("auto_connect_on_api")
        private val KEY_AUTO_TAKEOVER = booleanPreferencesKey("auto_takeover_control")
        private val KEY_PREFERRED_INDEX = stringPreferencesKey("preferred_index")
        private val KEY_STRATEGIES = stringSetPreferencesKey("enabled_strategies")
    }
}
