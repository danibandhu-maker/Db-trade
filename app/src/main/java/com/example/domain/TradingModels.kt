package com.example.domain

import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

enum class BrokerType(
    val displayName: String,
    val defaultBaseUrl: String,
    val profilePath: String,
    val orderPath: String,
    val fundsPath: String,
    val authHint: String
) {
    ZERODHA(
        displayName = "Zerodha Kite Connect",
        defaultBaseUrl = "https://api.kite.trade",
        profilePath = "/user/profile",
        orderPath = "/orders/regular",
        fundsPath = "/user/margins",
        authHint = "API Key + Access Token (Kite v3)"
    ),
    ANGEL_ONE(
        displayName = "Angel One SmartAPI",
        defaultBaseUrl = "https://apiconnect.angelbroking.com",
        profilePath = "/rest/secure/angelbroking/user/v1/getRMS",
        orderPath = "/rest/secure/angelbroking/order/v1/placeOrder",
        fundsPath = "/rest/secure/angelbroking/user/v1/getRMS",
        authHint = "JWT Token + Client Code + API Key"
    ),
    UPSTOX(
        displayName = "Upstox API v2",
        defaultBaseUrl = "https://api.upstox.com",
        profilePath = "/v2/user/profile",
        orderPath = "/v2/order/place",
        fundsPath = "/v2/user/get-funds-and-margin",
        authHint = "OAuth2 Bearer Access Token"
    ),
    DHAN(
        displayName = "Dhan HQ v2",
        defaultBaseUrl = "https://api.dhan.co",
        profilePath = "/v2/fundlimit",
        orderPath = "/v2/orders",
        fundsPath = "/v2/fundlimit",
        authHint = "Client ID + Access Token"
    ),
    FYERS(
        displayName = "Fyers API v3",
        defaultBaseUrl = "https://api-t1.fyers.in",
        profilePath = "/api/v3/profile",
        orderPath = "/api/v3/orders/sync",
        fundsPath = "/api/v3/funds",
        authHint = "App ID:Access Token"
    ),
    CUSTOM_REST(
        displayName = "Custom Broker HTTPS API",
        defaultBaseUrl = "https://",
        profilePath = "/profile",
        orderPath = "/orders",
        fundsPath = "/funds",
        authHint = "HTTPS endpoint accepting Bearer token JSON"
    );

    companion object {
        fun fromName(name: String): BrokerType =
            entries.firstOrNull { it.name == name } ?: ZERODHA
    }
}

enum class UnderlyingIndex(
    val symbol: String,
    val exchange: String,
    val lotSize: Int,
    val strikeStep: Int,
    val baseSpot: Double,
    val expiryLabel: String
) {
    NIFTY("NIFTY", "NFO", lotSize = 75, strikeStep = 50, baseSpot = 24785.0, expiryLabel = "Thu Weekly"),
    BANKNIFTY("BANKNIFTY", "NFO", lotSize = 30, strikeStep = 100, baseSpot = 52460.0, expiryLabel = "Monthly"),
    FINNIFTY("FINNIFTY", "NFO", lotSize = 65, strikeStep = 50, baseSpot = 23610.0, expiryLabel = "Tue Monthly"),
    MIDCPNIFTY("MIDCPNIFTY", "NFO", lotSize = 120, strikeStep = 25, baseSpot = 12640.0, expiryLabel = "Mon Monthly"),
    SENSEX("SENSEX", "BFO", lotSize = 20, strikeStep = 100, baseSpot = 81320.0, expiryLabel = "Fri Weekly");

    companion object {
        fun fromSymbol(symbol: String): UnderlyingIndex =
            entries.firstOrNull { it.symbol == symbol } ?: NIFTY
    }
}

enum class AlchemistStrategy(
    val id: String,
    val title: String,
    val shortTag: String,
    val description: String,
    val riskStyle: String,
    val preferredRegime: String
) {
    IRON_CONDOR(
        id = "IRON_CONDOR",
        title = "Alchemist Iron Condor",
        shortTag = "IC",
        description = "Defined-risk rangebound theta decay with hedged outer wings.",
        riskStyle = "Defined Risk",
        preferredRegime = "Rangebound / High IV"
    ),
    VWAP_CPR_MOMENTUM(
        id = "VWAP_CPR_MOMENTUM",
        title = "VWAP + CPR Momentum",
        shortTag = "VWAP",
        description = "Directional ATM/ITM option buying on institutional VWAP + narrow CPR breakouts.",
        riskStyle = "Strict SL 22%",
        preferredRegime = "Trending Breakout"
    ),
    PCR_REVERSAL(
        id = "PCR_REVERSAL",
        title = "PCR Extreme Reversal",
        shortTag = "PCR",
        description = "Contrarian intraday reversal when Put-Call Ratio & OI shift sharply at extremes.",
        riskStyle = "Quick Mean Reversion",
        preferredRegime = "Exhaustion / Extreme OI"
    ),
    ORB_GAMMA_SCALP(
        id = "ORB_GAMMA_SCALP",
        title = "ORB Gamma Breakout",
        shortTag = "ORB",
        description = "Opening Range Breakout scalp targeting fast delta expansion with trailing stop.",
        riskStyle = "High Velocity",
        preferredRegime = "Opening Volatility"
    ),
    HEDGED_STRANGLE(
        id = "HEDGED_STRANGLE",
        title = "Hedged Short Strangle",
        shortTag = "HSS",
        description = "Sells low-delta OTM call & put cushioned by far protective hedge legs.",
        riskStyle = "Margin Efficient",
        preferredRegime = "Sideways / Falling VIX"
    );

    companion object {
        fun fromId(id: String): AlchemistStrategy =
            entries.firstOrNull { it.id == id } ?: VWAP_CPR_MOMENTUM
    }
}

enum class OptionSide { BUY, SELL }

enum class TradeMode { PAPER, LIVE }

enum class OrderStatus { OPEN, CLOSED, PENDING, REJECTED }

data class MarketSnapshot(
    val underlying: UnderlyingIndex,
    val spot: Double,
    val changePct: Double,
    val vwap: Double,
    val pcr: Double,
    val ivRank: Double,
    val indiaVix: Double,
    val atmStrike: Int,
    val callOiChangePct: Double,
    val putOiChangePct: Double,
    val supportLevel: Double,
    val resistanceLevel: Double,
    val isSimulated: Boolean = true,
    val sparkline: List<Double> = emptyList(),
    val exchangeSource: String = "UNVERIFIED",
    val exchangeTimestamp: String = ""
)

data class OptionGreeks(
    val delta: Double,
    val gamma: Double,
    val theta: Double,
    val vega: Double
)

data class ChargesBreakdown(
    val brokerage: Double,
    val stt: Double,
    val exchangeTxn: Double,
    val gst: Double,
    val sebiAndStamp: Double
) {
    val total: Double get() = brokerage + stt + exchangeTxn + gst + sebiAndStamp
}

data class PositionSizeResult(
    val recommendedLots: Int,
    val quantity: Int,
    val capitalRequired: Double,
    val maxLossAtSl: Double,
    val targetProfit: Double,
    val riskRewardRatio: Double,
    val allowedByRisk: Boolean,
    val reason: String
)

data class RiskStatus(
    val allocatedCapital: Double,
    val availableCapital: Double,
    val usedMargin: Double,
    val realizedPnlToday: Double,
    val unrealizedPnl: Double,
    val totalPnlToday: Double,
    val dailyLossLimit: Double,
    val dailyProfitTarget: Double,
    val openCount: Int,
    val maxOpenPositions: Int,
    val killSwitchTriggered: Boolean,
    val killSwitchReason: String?
)

data class TradeOrderSuggestion(
    val contractSymbol: String,
    val optionType: String, // CE or PE or COMBO
    val strike: Int,
    val side: OptionSide,
    val entryPrice: Double,
    val stopLoss: Double,
    val targetPrice: Double,
    val strategy: AlchemistStrategy,
    val confidence: Int,
    val rationale: String
)

object FormatUtils {
    private val inrFormat = DecimalFormat("#,##0.00")
    private val inrWholeFormat = DecimalFormat("#,##0")
    private val dateKeyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val displayTimeFormat = SimpleDateFormat("dd MMM, hh:mm a", Locale.US)
    private val shortTimeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    fun formatInr(amount: Double, showSign: Boolean = false): String {
        val sign = when {
            amount < -0.005 -> "-"
            showSign && amount > 0.005 -> "+"
            else -> ""
        }
        return "$sign₹${formatIndianGrouping(abs(amount), decimals = true)}"
    }

    fun formatInrCompact(amount: Double, showSign: Boolean = false): String {
        val absVal = abs(amount)
        val sign = when {
            amount < -0.005 -> "-"
            showSign && amount > 0.005 -> "+"
            else -> ""
        }
        return when {
            absVal >= 10000000 -> "$sign₹${String.format(Locale.US, "%.2f", absVal / 10000000.0)}Cr"
            absVal >= 100000 -> "$sign₹${String.format(Locale.US, "%.2f", absVal / 100000.0)}L"
            absVal >= 1000 -> "$sign₹${String.format(Locale.US, "%.1f", absVal / 1000.0)}K"
            else -> "$sign₹${inrWholeFormat.format(absVal)}"
        }
    }

    private fun formatIndianGrouping(value: Double, decimals: Boolean): String {
        val parts = (if (decimals) String.format(Locale.US, "%.2f", value) else String.format(Locale.US, "%.0f", value)).split(".")
        val intPart = parts[0]
        val decPart = if (parts.size > 1) ".${parts[1]}" else ""
        if (intPart.length <= 3) return "$intPart$decPart"
        val lastThree = intPart.takeLast(3)
        val remaining = intPart.dropLast(3)
        val grouped = remaining.reversed().chunked(2).joinToString(",").reversed()
        return "$grouped,$lastThree$decPart"
    }

    fun formatPrice(price: Double): String = inrFormat.format(price)

    fun formatPct(pct: Double, showSign: Boolean = true): String {
        val sign = if (showSign && pct > 0) "+" else ""
        return "$sign${String.format(Locale.US, "%.2f", pct)}%"
    }

    fun todayKey(): String = dateKeyFormat.format(Date())

    fun formatDateTime(epochMs: Long): String = displayTimeFormat.format(Date(epochMs))

    fun formatShortTime(epochMs: Long): String = shortTimeFormat.format(Date(epochMs))

    fun isValidIndianOrGlobalPhone(digitsOnly: String): Boolean {
        return digitsOnly.length in 10..13 && digitsOnly.all { it.isDigit() }
    }

    fun sanitizePhoneDigits(countryCode: String, rawNumber: String): String {
        val cc = countryCode.filter { it.isDigit() }
        val num = rawNumber.filter { it.isDigit() }
        return if (num.startsWith(cc) && num.length > 10) num else "$cc$num"
    }
}
