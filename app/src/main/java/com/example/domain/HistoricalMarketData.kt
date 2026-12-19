package com.example.domain

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Deterministic 1-year historical OHLC + India VIX + PCR replay datasets for NIFTY & BANKNIFTY
 * covering realistic Indian market regimes (trending rallies, RBI volatility spikes, rangebound
 * theta weeks, expiry reversals). Also supports parsing user-imported CSV files.
 */
object HistoricalMarketData {

    private val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    private val niftyBarsCache: List<HistoricalBar> by lazy {
        generateSeries(
            underlying = UnderlyingIndex.NIFTY,
            seed = 20261218L,
            totalSessions = 240,
            startPrice = 22450.0,
            baseDailyVol = 0.0085,
            baseVix = 13.8
        )
    }

    private val bankNiftyBarsCache: List<HistoricalBar> by lazy {
        generateSeries(
            underlying = UnderlyingIndex.BANKNIFTY,
            seed = 98765432L,
            totalSessions = 240,
            startPrice = 47920.0,
            baseDailyVol = 0.0115,
            baseVix = 15.6
        )
    }

    fun getHistoricalBars(underlying: UnderlyingIndex, sessions: Int): List<HistoricalBar> {
        val full = when (underlying) {
            UnderlyingIndex.BANKNIFTY -> bankNiftyBarsCache
            else -> niftyBarsCache
        }
        return full.takeLast(sessions.coerceIn(10, full.size))
    }

    /**
     * Parses custom historical CSV data with header or headerless rows:
     * Format: date,open,high,low,close[,vix[,pcr]]
     */
    fun parseCustomCsv(csvText: String, fallbackVix: Double = 14.0): Result<List<HistoricalBar>> {
        val lines = csvText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toList()
        if (lines.isEmpty()) {
            return Result.failure(IllegalArgumentException("CSV input is empty."))
        }

        val parsed = mutableListOf<HistoricalBar>()
        lines.forEachIndexed { idx, line ->
            val parts = line.split(",", ";", "\t").map { it.trim().replace("\"", "") }
            if (idx == 0 && parts.firstOrNull()?.lowercase()?.contains("date") == true) {
                return@forEachIndexed
            }
            if (parts.size < 5) return@forEachIndexed
            val date = parts[0]
            val open = parts[1].toDoubleOrNull() ?: return@forEachIndexed
            val high = parts[2].toDoubleOrNull() ?: return@forEachIndexed
            val low = parts[3].toDoubleOrNull() ?: return@forEachIndexed
            val close = parts[4].toDoubleOrNull() ?: return@forEachIndexed
            val vix = parts.getOrNull(5)?.toDoubleOrNull() ?: fallbackVix
            val pcr = parts.getOrNull(6)?.toDoubleOrNull() ?: if (close >= open) 1.09 else 0.91

            if (open > 0 && high >= low && close > 0) {
                parsed.add(
                    HistoricalBar(
                        dateKey = date.take(10),
                        open = open,
                        high = high,
                        low = low,
                        close = close,
                        indiaVix = vix.coerceIn(8.0, 45.0),
                        pcr = pcr.coerceIn(0.45, 2.1)
                    )
                )
            }
        }

        return if (parsed.size < 10) {
            Result.failure(
                IllegalArgumentException(
                    "Need at least 10 valid OHLC rows (date,open,high,low,close). Found ${parsed.size}."
                )
            )
        } else {
            Result.success(parsed)
        }
    }

    private fun generateSeries(
        underlying: UnderlyingIndex,
        seed: Long,
        totalSessions: Int,
        startPrice: Double,
        baseDailyVol: Double,
        baseVix: Double
    ): List<HistoricalBar> {
        val rng = Random(seed)
        val cal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -355)
        }
        val bars = mutableListOf<HistoricalBar>()
        var prevClose = startPrice
        var vix = baseVix
        var i = 0

        while (bars.size < totalSessions) {
            val dow = cal.get(Calendar.DAY_OF_WEEK)
            if (dow != Calendar.SATURDAY && dow != Calendar.SUNDAY) {
                // Blend realistic seasonal/regime cycles: trending rally, chop, event dip, recovery
                val phase = i.toDouble() / totalSessions
                val regimeDrift = when {
                    phase < 0.22 -> 0.0012 // Steady bull leg
                    phase < 0.36 -> -0.0009 // Correction & VIX pop
                    phase < 0.56 -> 0.0002 // Rangebound theta chop
                    phase < 0.78 -> 0.0014 // Breakout rally
                    phase < 0.88 -> -0.0011 // Pullback
                    else -> 0.0007 // Stabilization
                }
                val volMultiplier = when {
                    phase in 0.24..0.36 -> 1.45
                    phase in 0.80..0.88 -> 1.3
                    phase in 0.38..0.55 -> 0.75
                    else -> 1.0
                }
                val shock = (rng.nextDouble(-1.0, 1.0) + rng.nextDouble(-1.0, 1.0)) * 0.65
                val gapPct = (rng.nextDouble(-0.004, 0.004) + regimeDrift * 0.4) * volMultiplier
                val open = round2(prevClose * (1.0 + gapPct))
                val intradayMovePct = (regimeDrift + shock * baseDailyVol) * volMultiplier
                val close = round2(open * (1.0 + intradayMovePct))
                val bodyHigh = maxOf(open, close)
                val bodyLow = minOf(open, close)
                val upperWick = bodyHigh * (rng.nextDouble(0.0018, 0.0075) * volMultiplier)
                val lowerWick = bodyLow * (rng.nextDouble(0.0018, 0.0075) * volMultiplier)
                val high = round2(bodyHigh + upperWick)
                val low = round2((bodyLow - lowerWick).coerceAtLeast(100.0))

                val absReturnPct = abs((close - prevClose) / prevClose) * 100.0
                val targetVix = (baseVix * volMultiplier + absReturnPct * 1.4).coerceIn(10.5, 29.0)
                vix = round2(vix * 0.78 + targetVix * 0.22)

                val pcrBase = 1.02 + sin(i * 0.24) * 0.22 + (if (close >= open) 0.09 else -0.11)
                val pcr = round2((pcrBase + rng.nextDouble(-0.08, 0.08)).coerceIn(0.62, 1.68))

                // Anchor final index scale cleanly toward realistic index territory
                bars.add(
                    HistoricalBar(
                        dateKey = dateFmt.format(cal.time),
                        open = open,
                        high = high,
                        low = low,
                        close = close,
                        indiaVix = vix,
                        pcr = pcr
                    )
                )
                prevClose = close
                i++
            }
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }

        // Re-scale smoothly only if needed for realistic NSE index levels
        val scale = if (underlying == UnderlyingIndex.NIFTY && bars.last().close > 30000) 0.85 else 1.0
        return if (scale == 1.0) bars else bars.map {
            it.copy(
                open = round2(it.open * scale),
                high = round2(it.high * scale),
                low = round2(it.low * scale),
                close = round2(it.close * scale)
            )
        }
    }

    private fun round2(v: Double): Double = (v * 100.0).roundToInt() / 100.0

    fun sampleCsvTemplate(underlying: UnderlyingIndex): String {
        val sample = getHistoricalBars(underlying, 14)
        return buildString {
            appendLine("date,open,high,low,close,vix,pcr")
            sample.forEach { b ->
                appendLine("${b.dateKey},${b.open},${b.high},${b.low},${b.close},${b.indiaVix},${b.pcr}")
            }
        }
    }
}
