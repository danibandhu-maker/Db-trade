package com.example.domain

import com.example.data.local.TradeOrderEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

enum class PnlGranularity(val label: String) {
    WEEKLY("Weekly"),
    MONTHLY("Monthly")
}

enum class PnlChartMode(val label: String) {
    BAR("Bars"),
    CUMULATIVE("Area Curve")
}

enum class PnlDataSource(val label: String) {
    LEDGER("My Ledger"),
    BENCHMARK_REPLAY("1Y Replay")
}

data class IndexPnlBucket(
    val periodKey: String,
    val label: String,
    val byIndex: Map<String, Double>,
    val tradeCountByIndex: Map<String, Int>,
    val charges: Double,
    val cumulativeByIndex: Map<String, Double>,
    val cumulativeTotal: Double
) {
    fun totalPnl(activeIndices: Set<String>): Double =
        if (activeIndices.isEmpty()) byIndex.values.sum()
        else byIndex.filterKeys { it in activeIndices }.values.sum()

    fun totalTrades(activeIndices: Set<String>): Int =
        if (activeIndices.isEmpty()) tradeCountByIndex.values.sum()
        else tradeCountByIndex.filterKeys { it in activeIndices }.values.sum()

    fun cumulativeFor(activeIndices: Set<String>): Double =
        if (activeIndices.isEmpty()) cumulativeTotal
        else activeIndices.sumOf { cumulativeByIndex[it] ?: 0.0 }
}

data class IndexPerformanceSummary(
    val indexSymbol: String,
    val netPnl: Double,
    val trades: Int,
    val wins: Int,
    val winRatePct: Double,
    val charges: Double,
    val absSharePct: Double
)

data class HistoricalPnlReport(
    val granularity: PnlGranularity,
    val source: PnlDataSource,
    val sourceCaption: String,
    val buckets: List<IndexPnlBucket>,
    val availableIndices: List<String>,
    val summaries: List<IndexPerformanceSummary>,
    val totalNetPnl: Double,
    val totalTrades: Int,
    val totalCharges: Double,
    val bestPeriodLabel: String?,
    val bestPeriodPnl: Double,
    val worstPeriodLabel: String?,
    val worstPeriodPnl: Double,
    val profitablePeriodPct: Double
)

/**
 * Aggregates real ledger TradeOrderEntity rows or deterministic NIFTY/BANKNIFTY
 * HistoricalMarketData replay trades into weekly or monthly buckets broken down by index.
 */
object HistoricalPnlAggregator {

    private data class NormalizedTrade(
        val dateKey: String,
        val underlying: String,
        val netPnl: Double,
        val charges: Double
    )

    private val dateParser get() = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val monthDisplay get() = SimpleDateFormat("MMM yy", Locale.US)
    private val weekDisplay get() = SimpleDateFormat("dd MMM", Locale.US)

    fun aggregateOrders(
        orders: List<TradeOrderEntity>,
        granularity: PnlGranularity,
        selectedIndices: Set<String> = emptySet(),
        includeOpenOrders: Boolean = true
    ): HistoricalPnlReport {
        val eligible = orders.filter {
            it.status == "CLOSED" || (includeOpenOrders && it.status == "OPEN")
        }
        val normalized = eligible.map {
            NormalizedTrade(
                dateKey = it.dateKey.take(10),
                underlying = it.underlying.ifBlank { "NIFTY" }.uppercase(Locale.US),
                netPnl = it.netPnl,
                charges = it.charges
            )
        }
        return buildReport(
            trades = normalized,
            granularity = granularity,
            selectedIndices = selectedIndices,
            source = PnlDataSource.LEDGER,
            sourceCaption = if (includeOpenOrders) {
                "Actual closed & open orders from your desk ledger"
            } else {
                "Actual closed orders from your desk ledger"
            }
        )
    }

    fun buildBenchmarkReplayReport(
        startingCapital: Double,
        riskPerTradePct: Double,
        vixFilterEnabled: Boolean,
        vixExtremeThreshold: Double,
        granularity: PnlGranularity,
        selectedIndices: Set<String> = emptySet()
    ): HistoricalPnlReport {
        val normalized = mutableListOf<NormalizedTrade>()
        val benchmarkIndices = listOf(
            UnderlyingIndex.NIFTY to AlchemistStrategy.IRON_CONDOR,
            UnderlyingIndex.BANKNIFTY to AlchemistStrategy.VWAP_CPR_MOMENTUM
        )
        val perIndexCapital = (startingCapital / 2.0).coerceAtLeast(100000.0)

        benchmarkIndices.forEach { (idx, strategy) ->
            val bars = HistoricalMarketData.getHistoricalBars(idx, BacktestPeriod.ONE_YEAR.sessions)
            val cfg = BacktestConfig(
                underlying = idx,
                strategy = strategy,
                period = BacktestPeriod.ONE_YEAR,
                startingCapital = perIndexCapital,
                riskPerTradePct = riskPerTradePct.coerceIn(0.5, 4.0),
                trailingSlEnabled = true,
                vixFilterEnabled = vixFilterEnabled,
                vixExtremeThreshold = vixExtremeThreshold
            )
            val res = BacktestEngine.runBacktest(cfg, bars, "1Y Replay ${idx.symbol}")
            res.trades.forEach { t ->
                normalized.add(
                    NormalizedTrade(
                        dateKey = t.dateKey.take(10),
                        underlying = idx.symbol,
                        netPnl = t.netPnl,
                        charges = t.charges
                    )
                )
            }
        }

        return buildReport(
            trades = normalized,
            granularity = granularity,
            selectedIndices = selectedIndices,
            source = PnlDataSource.BENCHMARK_REPLAY,
            sourceCaption = "Deterministic 1Y replay (NIFTY Iron Condor + BANKNIFTY VWAP) · Simulated"
        )
    }

    fun aggregateRawTrades(
        tradesByIndex: Map<String, List<BacktestTrade>>,
        granularity: PnlGranularity,
        selectedIndices: Set<String> = emptySet(),
        caption: String = "Historical Replay"
    ): HistoricalPnlReport {
        val normalized = tradesByIndex.flatMap { (idx, list) ->
            list.map {
                NormalizedTrade(
                    dateKey = it.dateKey.take(10),
                    underlying = idx.uppercase(Locale.US),
                    netPnl = it.netPnl,
                    charges = it.charges
                )
            }
        }
        return buildReport(
            trades = normalized,
            granularity = granularity,
            selectedIndices = selectedIndices,
            source = PnlDataSource.BENCHMARK_REPLAY,
            sourceCaption = caption
        )
    }

    private fun buildReport(
        trades: List<NormalizedTrade>,
        granularity: PnlGranularity,
        selectedIndices: Set<String>,
        source: PnlDataSource,
        sourceCaption: String
    ): HistoricalPnlReport {
        val availableIndices = trades
            .map { it.underlying }
            .distinct()
            .sortedBy { indexSortOrder(it) }

        val activeFilter = selectedIndices.filter { it in availableIndices }.toSet()
        val scopedTrades = if (activeFilter.isEmpty()) trades else trades.filter { it.underlying in activeFilter }

        if (scopedTrades.isEmpty()) {
            return HistoricalPnlReport(
                granularity = granularity,
                source = source,
                sourceCaption = sourceCaption,
                buckets = emptyList(),
                availableIndices = availableIndices,
                summaries = emptyList(),
                totalNetPnl = 0.0,
                totalTrades = 0,
                totalCharges = 0.0,
                bestPeriodLabel = null,
                bestPeriodPnl = 0.0,
                worstPeriodLabel = null,
                worstPeriodPnl = 0.0,
                profitablePeriodPct = 0.0
            )
        }

        // Bucket trades chronologically
        data class MutableBucket(
            val label: String,
            val byIndex: MutableMap<String, Double> = linkedMapOf(),
            val counts: MutableMap<String, Int> = linkedMapOf(),
            var charges: Double = 0.0
        )

        val bucketMap = sortedMapOf<String, MutableBucket>()
        scopedTrades.forEach { t ->
            val (key, label) = bucketKeyAndLabel(t.dateKey, granularity)
            val b = bucketMap.getOrPut(key) { MutableBucket(label = label) }
            b.byIndex[t.underlying] = (b.byIndex[t.underlying] ?: 0.0) + t.netPnl
            b.counts[t.underlying] = (b.counts[t.underlying] ?: 0) + 1
            b.charges += t.charges
        }

        val runningByIndex = mutableMapOf<String, Double>()
        var runningTotal = 0.0
        val buckets = bucketMap.map { (key, raw) ->
            raw.byIndex.forEach { (idx, pnl) ->
                runningByIndex[idx] = (runningByIndex[idx] ?: 0.0) + pnl
            }
            runningTotal += raw.byIndex.values.sum()
            IndexPnlBucket(
                periodKey = key,
                label = raw.label,
                byIndex = raw.byIndex.toMap(),
                tradeCountByIndex = raw.counts.toMap(),
                charges = raw.charges,
                cumulativeByIndex = runningByIndex.toMap(),
                cumulativeTotal = runningTotal
            )
        }

        // For weekly charts with > 16 weeks, show latest 16 for legible bars while summaries reflect full span
        val displayBuckets = if (granularity == PnlGranularity.WEEKLY && buckets.size > 16) {
            buckets.takeLast(16)
        } else {
            buckets
        }

        val periodTotals = displayBuckets.map { it.label to it.totalPnl(activeFilter) }
        val best = periodTotals.maxByOrNull { it.second }
        val worst = periodTotals.minByOrNull { it.second }
        val positiveCount = periodTotals.count { it.second > 0.0 }
        val profitablePct = if (periodTotals.isNotEmpty()) (positiveCount * 100.0) / periodTotals.size else 0.0

        val totalAbsPnl = trades
            .groupBy { it.underlying }
            .values
            .sumOf { list -> abs(list.sumOf { it.netPnl }) }
            .coerceAtLeast(1.0)

        val summaries = availableIndices.map { idx ->
            val group = trades.filter { it.underlying == idx }
            val net = group.sumOf { it.netPnl }
            val wins = group.count { it.netPnl > 0.0 }
            val charges = group.sumOf { it.charges }
            IndexPerformanceSummary(
                indexSymbol = idx,
                netPnl = net,
                trades = group.size,
                wins = wins,
                winRatePct = if (group.isNotEmpty()) (wins * 100.0) / group.size else 0.0,
                charges = charges,
                absSharePct = (abs(net) / totalAbsPnl) * 100.0
            )
        }

        return HistoricalPnlReport(
            granularity = granularity,
            source = source,
            sourceCaption = sourceCaption,
            buckets = displayBuckets,
            availableIndices = availableIndices,
            summaries = summaries,
            totalNetPnl = scopedTrades.sumOf { it.netPnl },
            totalTrades = scopedTrades.size,
            totalCharges = scopedTrades.sumOf { it.charges },
            bestPeriodLabel = best?.first,
            bestPeriodPnl = best?.second ?: 0.0,
            worstPeriodLabel = worst?.first,
            worstPeriodPnl = worst?.second ?: 0.0,
            profitablePeriodPct = profitablePct
        )
    }

    private fun bucketKeyAndLabel(dateKey: String, granularity: PnlGranularity): Pair<String, String> {
        val parsed = runCatching { dateParser.parse(dateKey) }.getOrNull()
        if (parsed == null) {
            return dateKey.take(7) to dateKey.take(7)
        }
        val cal = Calendar.getInstance(Locale.US).apply {
            firstDayOfWeek = Calendar.MONDAY
            minimalDaysInFirstWeek = 4
            time = parsed
        }
        return when (granularity) {
            PnlGranularity.MONTHLY -> {
                val ym = String.format(Locale.US, "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
                val lbl = monthDisplay.format(parsed)
                ym to lbl
            }
            PnlGranularity.WEEKLY -> {
                // Compute ISO Monday start of week for accurate chronological keys
                val weekCal = (cal.clone() as Calendar).apply {
                    val dow = get(Calendar.DAY_OF_WEEK)
                    val offset = if (dow == Calendar.SUNDAY) -6 else Calendar.MONDAY - dow
                    add(Calendar.DAY_OF_MONTH, offset)
                }
                val mondayKey = String.format(
                    Locale.US,
                    "%04d-%02d-%02d",
                    weekCal.get(Calendar.YEAR),
                    weekCal.get(Calendar.MONTH) + 1,
                    weekCal.get(Calendar.DAY_OF_MONTH)
                )
                val lbl = weekDisplay.format(weekCal.time)
                mondayKey to lbl
            }
        }
    }

    private fun indexSortOrder(symbol: String): Int = when (symbol) {
        "NIFTY" -> 0
        "BANKNIFTY" -> 1
        "FINNIFTY" -> 2
        "MIDCPNIFTY" -> 3
        "SENSEX" -> 4
        else -> 10
    }

    fun formatShareSummary(report: HistoricalPnlReport): String {
        val sb = StringBuilder()
        sb.append("ALCHEMIST ALGO · ${report.granularity.label.uppercase(Locale.US)} P&L BY INDEX\n")
        sb.append("Source: ${if (report.source == PnlDataSource.LEDGER) "Actual Desk Ledger" else "1Y Historical Replay (Simulated)"}\n")
        sb.append("Net P&L: ${FormatUtils.formatInr(report.totalNetPnl, true)} (${report.totalTrades} trades)\n")
        if (report.bestPeriodLabel != null) {
            sb.append("Best ${report.granularity.label}: ${report.bestPeriodLabel} (${FormatUtils.formatInr(report.bestPeriodPnl, true)})\n")
        }
        sb.append("Index Breakdown:\n")
        report.summaries.forEach { s ->
            sb.append("• ${s.indexSymbol}: ${FormatUtils.formatInr(s.netPnl, true)} | ${s.trades}T | ${String.format(Locale.US, "%.1f", s.winRatePct)}% WR\n")
        }
        return sb.toString().trim()
    }
}
