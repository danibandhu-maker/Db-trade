package com.example.domain

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Single OHLCV candlestick bar used by MPAndroidChart and technical indicator calculations.
 */
data class CandleBar(
    val timestampMs: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double = 0.0
)

/**
 * Supported live chart timeframes mapped to both Yahoo Finance and Binance Klines intervals.
 */
enum class ChartTimeframe(
    val label: String,
    val yahooInterval: String,
    val yahooRange: String,
    val binanceInterval: String,
    val isIntraday: Boolean,
    val refreshIntervalMs: Long
) {
    M1("1m", "1m", "1d", "1m", isIntraday = true, refreshIntervalMs = 5_000L),
    M5("5m", "5m", "5d", "5m", isIntraday = true, refreshIntervalMs = 10_000L),
    M15("15m", "15m", "5d", "15m", isIntraday = true, refreshIntervalMs = 15_000L),
    H1("1h", "60m", "1mo", "1h", isIntraday = true, refreshIntervalMs = 30_000L),
    D1("1D", "1d", "6mo", "1d", isIntraday = false, refreshIntervalMs = 60_000L)
}

enum class ChartAssetGroup(val label: String) {
    INDICES("Indices"),
    FOREX("Forex"),
    COMMODITIES("Commodities"),
    CRYPTO("Crypto")
}

data class ChartInstrument(
    val id: String,
    val symbol: String,
    val displayName: String,
    val group: ChartAssetGroup,
    val yahooTicker: String,
    val binanceSymbol: String? = null,
    val pricePrefix: String = "$",
    val decimals: Int = 2
) {
    fun formatPrice(value: Double): String {
        val fmt = String.format(Locale.US, "%,.${decimals}f", value)
        return if (pricePrefix.isEmpty()) fmt else "$pricePrefix$fmt"
    }
}

object ChartCatalog {
    val instruments: List<ChartInstrument> = listOf(
        // Indian Indices
        ChartInstrument("IDX_NIFTY", "NIFTY", "NIFTY 50 Index", ChartAssetGroup.INDICES, "^NSEI", pricePrefix = "₹", decimals = 2),
        ChartInstrument("IDX_BANKNIFTY", "BANKNIFTY", "Nifty Bank Index", ChartAssetGroup.INDICES, "^NSEBANK", pricePrefix = "₹", decimals = 2),
        ChartInstrument("IDX_FINNIFTY", "FINNIFTY", "Nifty Financial Services", ChartAssetGroup.INDICES, "NIFTY_FIN_SERVICE.NS", pricePrefix = "₹", decimals = 2),
        ChartInstrument("IDX_MIDCPNIFTY", "MIDCPNIFTY", "Nifty Midcap Select", ChartAssetGroup.INDICES, "NIFTY_MID_SELECT.NS", pricePrefix = "₹", decimals = 2),
        ChartInstrument("IDX_SENSEX", "SENSEX", "BSE Sensex 30", ChartAssetGroup.INDICES, "^BSESN", pricePrefix = "₹", decimals = 2),

        // Forex
        ChartInstrument("FX_USDINR", "USD/INR", "US Dollar / Indian Rupee", ChartAssetGroup.FOREX, "USDINR=X", pricePrefix = "₹", decimals = 4),
        ChartInstrument("FX_EURINR", "EUR/INR", "Euro / Indian Rupee", ChartAssetGroup.FOREX, "EURINR=X", pricePrefix = "₹", decimals = 4),
        ChartInstrument("FX_GBPINR", "GBP/INR", "British Pound / Indian Rupee", ChartAssetGroup.FOREX, "GBPINR=X", pricePrefix = "₹", decimals = 4),
        ChartInstrument("FX_EURUSD", "EUR/USD", "Euro / US Dollar", ChartAssetGroup.FOREX, "EURUSD=X", pricePrefix = "", decimals = 4),
        ChartInstrument("FX_GBPUSD", "GBP/USD", "British Pound / US Dollar", ChartAssetGroup.FOREX, "GBPUSD=X", pricePrefix = "", decimals = 4),
        ChartInstrument("FX_USDJPY", "USD/JPY", "US Dollar / Japanese Yen", ChartAssetGroup.FOREX, "USDJPY=X", pricePrefix = "", decimals = 3),

        // Commodities
        ChartInstrument("CM_GOLD", "GOLD", "Gold Futures (COMEX)", ChartAssetGroup.COMMODITIES, "GC=F", pricePrefix = "$", decimals = 2),
        ChartInstrument("CM_SILVER", "SILVER", "Silver Futures (COMEX)", ChartAssetGroup.COMMODITIES, "SI=F", pricePrefix = "$", decimals = 3),
        ChartInstrument("CM_CRUDE", "WTI CRUDE", "WTI Crude Oil (NYMEX)", ChartAssetGroup.COMMODITIES, "CL=F", pricePrefix = "$", decimals = 2),
        ChartInstrument("CM_BRENT", "BRENT", "Brent Crude Oil (ICE)", ChartAssetGroup.COMMODITIES, "BZ=F", pricePrefix = "$", decimals = 2),
        ChartInstrument("CM_NATGAS", "NATURAL GAS", "Natural Gas (NYMEX)", ChartAssetGroup.COMMODITIES, "NG=F", pricePrefix = "$", decimals = 3),
        ChartInstrument("CM_COPPER", "COPPER", "Copper Futures (COMEX)", ChartAssetGroup.COMMODITIES, "HG=F", pricePrefix = "$", decimals = 3),

        // Crypto (Binance live Klines primary, Yahoo failover)
        ChartInstrument("CR_BTC", "BTC/USD", "Bitcoin", ChartAssetGroup.CRYPTO, "BTC-USD", "BTCUSDT", pricePrefix = "$", decimals = 2),
        ChartInstrument("CR_ETH", "ETH/USD", "Ethereum", ChartAssetGroup.CRYPTO, "ETH-USD", "ETHUSDT", pricePrefix = "$", decimals = 2),
        ChartInstrument("CR_SOL", "SOL/USD", "Solana", ChartAssetGroup.CRYPTO, "SOL-USD", "SOLUSDT", pricePrefix = "$", decimals = 2),
        ChartInstrument("CR_BNB", "BNB/USD", "BNB", ChartAssetGroup.CRYPTO, "BNB-USD", "BNBUSDT", pricePrefix = "$", decimals = 2),
        ChartInstrument("CR_XRP", "XRP/USD", "XRP", ChartAssetGroup.CRYPTO, "XRP-USD", "XRPUSDT", pricePrefix = "$", decimals = 4),
        ChartInstrument("CR_DOGE", "DOGE/USD", "Dogecoin", ChartAssetGroup.CRYPTO, "DOGE-USD", "DOGEUSDT", pricePrefix = "$", decimals = 4)
    )

    fun byId(id: String?): ChartInstrument =
        instruments.firstOrNull { it.id == id } ?: instruments.first()

    fun byIndexSymbol(symbol: String): ChartInstrument =
        instruments.firstOrNull { it.group == ChartAssetGroup.INDICES && it.symbol.equals(symbol, ignoreCase = true) }
            ?: instruments.first()
}

data class IndicatorSettings(
    val showSupertrend: Boolean = true,
    val showEma: Boolean = true,
    val showRsi: Boolean = true,
    val showMacd: Boolean = true,
    val rsiPeriod: Int = 14,
    val macdFast: Int = 12,
    val macdSlow: Int = 26,
    val macdSignal: Int = 9,
    val supertrendPeriod: Int = 10,
    val supertrendMultiplier: Double = 3.0
)

data class SupertrendPoint(
    val value: Double,
    val isBullish: Boolean
)

data class MacdPoint(
    val macd: Double,
    val signal: Double,
    val histogram: Double
)

data class TechnicalSignalSummary(
    val overallBias: String = "NEUTRAL",
    val score: Int = 0, // -100 to +100
    val rsiValue: Double? = null,
    val rsiLabel: String = "--",
    val macdValue: Double? = null,
    val macdSignal: Double? = null,
    val macdHist: Double? = null,
    val macdLabel: String = "--",
    val supertrendValue: Double? = null,
    val supertrendBullish: Boolean? = null,
    val supertrendLabel: String = "--",
    val emaTrendLabel: String = "--"
)

data class IndicatorBundle(
    val candles: List<CandleBar>,
    val rsi: List<Double?>,
    val macd: List<MacdPoint?>,
    val supertrend: List<SupertrendPoint?>,
    val ema20: List<Double?>,
    val ema50: List<Double?>,
    val summary: TechnicalSignalSummary
)

data class LiveChartUiState(
    val instrument: ChartInstrument = ChartCatalog.instruments.first(),
    val timeframe: ChartTimeframe = ChartTimeframe.M5,
    val settings: IndicatorSettings = IndicatorSettings(),
    val bundle: IndicatorBundle? = null,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val sourceLabel: String = "CONNECTING",
    val isLive: Boolean = false,
    val errorMessage: String? = null,
    val lastSyncMs: Long = 0L
)

/**
 * Pure Kotlin quantitative indicator engine implementing industry-standard formulas:
 * - RSI (Wilder's Smoothing)
 * - EMA (Exponential Moving Average)
 * - MACD (EMA fast - EMA slow, Signal EMA, Histogram)
 * - Supertrend (Wilder ATR + trailing final bands with exact trend flip semantics)
 */
object TechnicalIndicatorEngine {

    fun computeEma(values: List<Double>, period: Int): List<Double?> {
        val result = MutableList<Double?>(values.size) { null }
        if (period <= 0 || values.size < period) return result

        var sum = 0.0
        for (i in 0 until period) {
            sum += values[i]
        }
        var ema = sum / period
        result[period - 1] = ema

        val k = 2.0 / (period + 1.0)
        for (i in period until values.size) {
            ema = (values[i] - ema) * k + ema
            result[i] = ema
        }
        return result
    }

    /**
     * Computes RSI using Wilder's smoothing method.
     */
    fun computeRsi(closes: List<Double>, period: Int = 14): List<Double?> {
        val result = MutableList<Double?>(closes.size) { null }
        if (period <= 0 || closes.size <= period) return result

        var gainSum = 0.0
        var lossSum = 0.0
        for (i in 1..period) {
            val delta = closes[i] - closes[i - 1]
            if (delta > 0.0) gainSum += delta else lossSum += -delta
        }

        var avgGain = gainSum / period
        var avgLoss = lossSum / period
        result[period] = rsiFromAverages(avgGain, avgLoss)

        for (i in (period + 1) until closes.size) {
            val delta = closes[i] - closes[i - 1]
            val gain = if (delta > 0.0) delta else 0.0
            val loss = if (delta < 0.0) -delta else 0.0
            avgGain = ((avgGain * (period - 1)) + gain) / period
            avgLoss = ((avgLoss * (period - 1)) + loss) / period
            result[i] = rsiFromAverages(avgGain, avgLoss)
        }
        return result
    }

    private fun rsiFromAverages(avgGain: Double, avgLoss: Double): Double = when {
        avgLoss == 0.0 && avgGain == 0.0 -> 50.0
        avgLoss == 0.0 -> 100.0
        avgGain == 0.0 -> 0.0
        else -> {
            val rs = avgGain / avgLoss
            100.0 - (100.0 / (1.0 + rs))
        }
    }

    /**
     * Computes MACD line, Signal line, and Histogram aligned to the input close array.
     */
    fun computeMacd(
        closes: List<Double>,
        fastPeriod: Int = 12,
        slowPeriod: Int = 26,
        signalPeriod: Int = 9
    ): List<MacdPoint?> {
        val result = MutableList<MacdPoint?>(closes.size) { null }
        val fast = fastPeriod.coerceAtLeast(2)
        val slow = slowPeriod.coerceAtLeast(fast + 1)
        val sigP = signalPeriod.coerceAtLeast(2)
        if (closes.size < slow) return result

        val emaFast = computeEma(closes, fast)
        val emaSlow = computeEma(closes, slow)

        val macdSeries = mutableListOf<Double>()
        val macdIndices = mutableListOf<Int>()
        for (i in closes.indices) {
            val f = emaFast[i]
            val s = emaSlow[i]
            if (f != null && s != null) {
                macdSeries.add(f - s)
                macdIndices.add(i)
            }
        }
        if (macdSeries.size < sigP) {
            // Still populate raw MACD line with zero signal/histogram until enough bars arrive
            for (k in macdSeries.indices) {
                val m = macdSeries[k]
                result[macdIndices[k]] = MacdPoint(macd = m, signal = m, histogram = 0.0)
            }
            return result
        }

        val signalSeries = computeEma(macdSeries, sigP)
        for (k in macdSeries.indices) {
            val idx = macdIndices[k]
            val m = macdSeries[k]
            val s = signalSeries[k]
            if (s != null) {
                result[idx] = MacdPoint(macd = m, signal = s, histogram = m - s)
            } else {
                result[idx] = MacdPoint(macd = m, signal = m, histogram = 0.0)
            }
        }
        return result
    }

    /**
     * Computes Supertrend using Wilder's ATR and TradingView-compatible final band latching.
     */
    fun computeSupertrend(
        candles: List<CandleBar>,
        period: Int = 10,
        multiplier: Double = 3.0
    ): List<SupertrendPoint?> {
        val n = candles.size
        val result = MutableList<SupertrendPoint?>(n) { null }
        val atrPeriod = period.coerceAtLeast(2)
        if (n <= atrPeriod) return result

        // True Range
        val tr = DoubleArray(n)
        tr[0] = candles[0].high - candles[0].low
        for (i in 1 until n) {
            val h = candles[i].high
            val l = candles[i].low
            val prevClose = candles[i - 1].close
            tr[i] = max(h - l, max(abs(h - prevClose), abs(l - prevClose)))
        }

        // Wilder ATR
        val atr = DoubleArray(n) { Double.NaN }
        var trSum = 0.0
        for (i in 0 until atrPeriod) trSum += tr[i]
        atr[atrPeriod - 1] = trSum / atrPeriod
        for (i in atrPeriod until n) {
            atr[i] = ((atr[i - 1] * (atrPeriod - 1)) + tr[i]) / atrPeriod
        }

        val finalUpper = DoubleArray(n) { Double.NaN }
        val finalLower = DoubleArray(n) { Double.NaN }
        val bullish = BooleanArray(n)

        for (i in (atrPeriod - 1) until n) {
            val c = candles[i]
            val hl2 = (c.high + c.low) / 2.0
            val basicUpper = hl2 + multiplier * atr[i]
            val basicLower = hl2 - multiplier * atr[i]

            if (i == atrPeriod - 1) {
                finalUpper[i] = basicUpper
                finalLower[i] = basicLower
                bullish[i] = c.close >= hl2
            } else {
                val prevUpper = finalUpper[i - 1]
                val prevLower = finalLower[i - 1]
                val prevClose = candles[i - 1].close
                val prevBull = bullish[i - 1]

                finalUpper[i] = if (basicUpper < prevUpper || prevClose > prevUpper) basicUpper else prevUpper
                finalLower[i] = if (basicLower > prevLower || prevClose < prevLower) basicLower else prevLower

                bullish[i] = when {
                    prevBull && c.close < finalLower[i] -> false
                    !prevBull && c.close > finalUpper[i] -> true
                    else -> prevBull
                }
            }

            val value = if (bullish[i]) finalLower[i] else finalUpper[i]
            result[i] = SupertrendPoint(value = value, isBullish = bullish[i])
        }
        return result
    }

    /**
     * Computes all technical indicators and generates a composite real-time trading verdict.
     */
    fun analyze(
        candles: List<CandleBar>,
        settings: IndicatorSettings = IndicatorSettings()
    ): IndicatorBundle {
        val closes = candles.map { it.close }
        val rsi = computeRsi(closes, settings.rsiPeriod)
        val macd = computeMacd(closes, settings.macdFast, settings.macdSlow, settings.macdSignal)
        val supertrend = computeSupertrend(candles, settings.supertrendPeriod, settings.supertrendMultiplier)
        val ema20 = computeEma(closes, 20)
        val ema50 = computeEma(closes, 50)

        val summary = buildSummary(candles, rsi, macd, supertrend, ema20, ema50)
        return IndicatorBundle(
            candles = candles,
            rsi = rsi,
            macd = macd,
            supertrend = supertrend,
            ema20 = ema20,
            ema50 = ema50,
            summary = summary
        )
    }

    private fun buildSummary(
        candles: List<CandleBar>,
        rsi: List<Double?>,
        macd: List<MacdPoint?>,
        supertrend: List<SupertrendPoint?>,
        ema20: List<Double?>,
        ema50: List<Double?>
    ): TechnicalSignalSummary {
        if (candles.isEmpty()) return TechnicalSignalSummary()

        val lastIdx = candles.lastIndex
        val lastClose = candles[lastIdx].close

        var score = 0

        // RSI component
        val lastRsi = rsi.lastOrNull()
        val rsiLabel = when {
            lastRsi == null -> "Warming"
            lastRsi >= 70.0 -> { score -= 18; "Overbought" }
            lastRsi <= 30.0 -> { score += 18; "Oversold" }
            lastRsi >= 55.0 -> { score += 15; "Bullish" }
            lastRsi <= 45.0 -> { score -= 15; "Bearish" }
            else -> "Neutral"
        }

        // MACD component
        val lastMacd = macd.lastOrNull()
        val prevMacd = if (lastIdx > 0) macd[lastIdx - 1] else null
        val macdLabel = when {
            lastMacd == null -> "Warming"
            prevMacd != null && prevMacd.histogram <= 0.0 && lastMacd.histogram > 0.0 -> { score += 30; "Bullish Cross" }
            prevMacd != null && prevMacd.histogram >= 0.0 && lastMacd.histogram < 0.0 -> { score -= 30; "Bearish Cross" }
            lastMacd.histogram > 0.0 -> { score += 20; "Momentum ↑" }
            lastMacd.histogram < 0.0 -> { score -= 20; "Momentum ↓" }
            else -> "Flat"
        }

        // Supertrend component
        val lastSt = supertrend.lastOrNull()
        val prevSt = if (lastIdx > 0) supertrend[lastIdx - 1] else null
        val stLabel = when {
            lastSt == null -> "Warming"
            prevSt != null && !prevSt.isBullish && lastSt.isBullish -> { score += 35; "Flip Buy ↑" }
            prevSt != null && prevSt.isBullish && !lastSt.isBullish -> { score -= 35; "Flip Sell ↓" }
            lastSt.isBullish -> { score += 28; "Uptrend" }
            else -> { score -= 28; "Downtrend" }
        }

        // EMA 20/50 component
        val e20 = ema20.lastOrNull()
        val e50 = ema50.lastOrNull()
        val emaLabel = when {
            e20 == null || e50 == null -> if (e20 != null && lastClose > e20) { score += 10; "Above EMA20" } else if (e20 != null) { score -= 10; "Below EMA20" } else "Warming"
            lastClose > e20 && e20 > e50 -> { score += 20; "Bullish Stack" }
            lastClose < e20 && e20 < e50 -> { score -= 20; "Bearish Stack" }
            e20 > e50 -> { score += 10; "EMA20 > EMA50" }
            else -> { score -= 10; "EMA20 < EMA50" }
        }

        val clamped = score.coerceIn(-100, 100)
        val bias = when {
            clamped >= 55 -> "STRONG BUY"
            clamped >= 20 -> "BUY"
            clamped <= -55 -> "STRONG SELL"
            clamped <= -20 -> "SELL"
            else -> "NEUTRAL"
        }

        return TechnicalSignalSummary(
            overallBias = bias,
            score = clamped,
            rsiValue = lastRsi?.let { round2(it) },
            rsiLabel = rsiLabel,
            macdValue = lastMacd?.macd?.let { round4(it) },
            macdSignal = lastMacd?.signal?.let { round4(it) },
            macdHist = lastMacd?.histogram?.let { round4(it) },
            macdLabel = macdLabel,
            supertrendValue = lastSt?.value?.let { round4(it) },
            supertrendBullish = lastSt?.isBullish,
            supertrendLabel = stLabel,
            emaTrendLabel = emaLabel
        )
    }

    fun formatAxisTime(timestampMs: Long, isIntraday: Boolean): String {
        val pattern = if (isIntraday) "HH:mm" else "dd MMM"
        return SimpleDateFormat(pattern, Locale.US).format(Date(timestampMs))
    }

    fun formatCandleSignalForWhatsApp(
        instrument: ChartInstrument,
        timeframe: ChartTimeframe,
        bundle: IndicatorBundle,
        sourceLabel: String
    ): String {
        val last = bundle.candles.lastOrNull() ?: return "No candle data available for ${instrument.symbol}."
        val s = bundle.summary
        val changePct = if (last.open > 0) ((last.close - last.open) / last.open) * 100.0 else 0.0
        return buildString {
            appendLine("LIVE TECHNICAL CHART · ${instrument.symbol} (${timeframe.label})")
            appendLine("Close: ${instrument.formatPrice(last.close)} (${FormatUtils.formatPct(changePct)})")
            appendLine("Signal: ${s.overallBias} (Score ${if (s.score >= 0) "+${s.score}" else s.score})")
            appendLine("Supertrend: ${s.supertrendValue?.let { instrument.formatPrice(it) } ?: "--"} (${s.supertrendLabel})")
            appendLine("RSI: ${s.rsiValue?.let { String.format(Locale.US, "%.1f", it) } ?: "--"} (${s.rsiLabel})")
            appendLine("MACD: ${s.macdValue?.let { String.format(Locale.US, "%.3f", it) } ?: "--"} | Sig: ${s.macdSignal?.let { String.format(Locale.US, "%.3f", it) } ?: "--"} (${s.macdLabel})")
            append("Feed: $sourceLabel · ${FormatUtils.formatShortTime(last.timestampMs)}")
        }
    }

    private fun round2(v: Double): Double = (v * 100.0).roundToInt() / 100.0
    private fun round4(v: Double): Double = (v * 10000.0).roundToInt() / 10000.0
}
