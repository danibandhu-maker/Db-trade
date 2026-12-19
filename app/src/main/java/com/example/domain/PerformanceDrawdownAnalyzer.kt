package com.example.domain

import com.example.data.local.TradeOrderEntity
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

enum class DrawdownTimeframe(val label: String, val sessions: Int) {
    ONE_MONTH("1M", 22),
    THREE_MONTHS("3M", 63),
    SIX_MONTHS("6M", 126),
    ONE_YEAR("1Y", 252)
}

enum class DrawdownIndexFilter(val label: String, val symbol: String?) {
    ALL("ALL", null),
    NIFTY("NIFTY", "NIFTY"),
    BANKNIFTY("BANKNIFTY", "BANKNIFTY")
}

data class EquityDrawdownPoint(
    val index: Int,
    val dateKey: String,
    val label: String,
    val periodPnl: Double,
    val cumulativePnl: Double,
    val highWaterMarkPnl: Double,
    val equityValue: Double,
    val peakEquity: Double,
    val drawdownInr: Double,
    val drawdownPct: Double,
    val tradeCount: Int
)

data class DrawdownAnalysisReport(
    val source: PnlDataSource,
    val timeframe: DrawdownTimeframe,
    val indexFilter: DrawdownIndexFilter,
    val startingCapital: Double,
    val points: List<EquityDrawdownPoint>,
    val netPnl: Double,
    val returnPct: Double,
    val peakPnl: Double,
    val maxDrawdownInr: Double,
    val maxDrawdownPct: Double,
    val maxDrawdownPointIndex: Int?,
    val currentDrawdownInr: Double,
    val currentDrawdownPct: Double,
    val maxUnderwaterPeriods: Int,
    val recoveryFactor: Double,
    val profitFactor: Double,
    val sharpeProxy: Double,
    val totalTrades: Int,
    val winPeriodPct: Double,
    val bestPeriodPnl: Double,
    val worstPeriodPnl: Double,
    val isSimulated: Boolean,
    val caption: String
)

/**
 * Pure Kotlin analytics engine computing synchronized cumulative P&L, high-water mark,
 * underwater drawdown (% and INR), duration, recovery factor, and risk ratios for
 * both real desk ledger orders and deterministic historical replay series.
 */
object PerformanceDrawdownAnalyzer {

    private data class DailyFlow(
        val dateKey: String,
        val pnl: Double,
        val trades: Int
    )

    private val inputDateFormat get() = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val shortLabelFormat get() = SimpleDateFormat("dd MMM", Locale.US)

    fun analyzeLedger(
        orders: List<TradeOrderEntity>,
        startingCapital: Double,
        timeframe: DrawdownTimeframe,
        indexFilter: DrawdownIndexFilter,
        includeOpenOrders: Boolean = true
    ): DrawdownAnalysisReport {
        val capital = startingCapital.coerceAtLeast(10000.0)
        val filtered = orders.filter { order ->
            val statusOk = order.status == "CLOSED" || (includeOpenOrders && order.status == "OPEN")
            val indexOk = indexFilter.symbol == null ||
                order.underlying.equals(indexFilter.symbol, ignoreCase = true)
            statusOk && indexOk
        }

        if (filtered.isEmpty()) {
            return emptyReport(
                source = PnlDataSource.LEDGER,
                timeframe = timeframe,
                indexFilter = indexFilter,
                startingCapital = capital,
                isSimulated = false,
                caption = "No ${indexFilter.label.takeIf { it != "ALL" } ?: "ledger"} orders recorded yet"
            )
        }

        val daily = filtered
            .groupBy { it.dateKey.take(10) }
            .toSortedMap()
            .map { (dateKey, dayOrders) ->
                DailyFlow(
                    dateKey = dateKey,
                    pnl = dayOrders.sumOf { it.netPnl },
                    trades = dayOrders.size
                )
            }
            .takeLast(timeframe.sessions)

        return buildReport(
            flows = daily,
            source = PnlDataSource.LEDGER,
            timeframe = timeframe,
            indexFilter = indexFilter,
            startingCapital = capital,
            isSimulated = false,
            caption = "Actual desk orders (${daily.size} active sessions)"
        )
    }

    fun analyzeBenchmarkReplay(
        startingCapital: Double,
        riskPerTradePct: Double,
        vixFilterEnabled: Boolean,
        vixExtremeThreshold: Double,
        timeframe: DrawdownTimeframe,
        indexFilter: DrawdownIndexFilter
    ): DrawdownAnalysisReport {
        val capital = startingCapital.coerceAtLeast(50000.0)
        val pairs = when (indexFilter) {
            DrawdownIndexFilter.ALL -> listOf(
                UnderlyingIndex.NIFTY to AlchemistStrategy.IRON_CONDOR,
                UnderlyingIndex.BANKNIFTY to AlchemistStrategy.VWAP_CPR_MOMENTUM
            )
            DrawdownIndexFilter.NIFTY -> listOf(UnderlyingIndex.NIFTY to AlchemistStrategy.IRON_CONDOR)
            DrawdownIndexFilter.BANKNIFTY -> listOf(UnderlyingIndex.BANKNIFTY to AlchemistStrategy.VWAP_CPR_MOMENTUM)
        }

        val perLegCap = (capital / pairs.size).coerceAtLeast(50000.0)
        val period = when (timeframe) {
            DrawdownTimeframe.ONE_MONTH -> BacktestPeriod.THREE_MONTHS
            DrawdownTimeframe.THREE_MONTHS -> BacktestPeriod.THREE_MONTHS
            DrawdownTimeframe.SIX_MONTHS -> BacktestPeriod.SIX_MONTHS
            DrawdownTimeframe.ONE_YEAR -> BacktestPeriod.ONE_YEAR
        }

        val allTrades = mutableListOf<BacktestTrade>()
        pairs.forEach { (idx, strategy) ->
            val bars = HistoricalMarketData.getHistoricalBars(idx, BacktestPeriod.ONE_YEAR.sessions)
            val cfg = BacktestConfig(
                underlying = idx,
                strategy = strategy,
                period = period,
                startingCapital = perLegCap,
                riskPerTradePct = riskPerTradePct.coerceIn(0.5, 4.0),
                trailingSlEnabled = true,
                vixFilterEnabled = vixFilterEnabled,
                vixExtremeThreshold = vixExtremeThreshold
            )
            val slicedBars = bars.takeLast(timeframe.sessions)
            val res = BacktestEngine.runBacktest(cfg, slicedBars, "Replay ${idx.symbol}")
            allTrades.addAll(res.trades)
        }

        val daily = allTrades
            .groupBy { it.dateKey.take(10) }
            .toSortedMap()
            .map { (dateKey, dayTrades) ->
                DailyFlow(
                    dateKey = dateKey,
                    pnl = dayTrades.sumOf { it.netPnl },
                    trades = dayTrades.size
                )
            }

        val scopeLabel = when (indexFilter) {
            DrawdownIndexFilter.ALL -> "NIFTY + BANKNIFTY"
            DrawdownIndexFilter.NIFTY -> "NIFTY Iron Condor"
            DrawdownIndexFilter.BANKNIFTY -> "BANKNIFTY VWAP"
        }

        return buildReport(
            flows = daily,
            source = PnlDataSource.BENCHMARK_REPLAY,
            timeframe = timeframe,
            indexFilter = indexFilter,
            startingCapital = capital,
            isSimulated = true,
            caption = "Simulated ${timeframe.label} replay · $scopeLabel"
        )
    }

    /**
     * Pure deterministic calculation exposed for unit testing with synthetic daily cashflows.
     */
    fun computeFromDailyPnl(
        dailyPnl: List<Pair<String, Double>>,
        startingCapital: Double,
        source: PnlDataSource = PnlDataSource.LEDGER,
        timeframe: DrawdownTimeframe = DrawdownTimeframe.THREE_MONTHS,
        indexFilter: DrawdownIndexFilter = DrawdownIndexFilter.ALL,
        isSimulated: Boolean = false
    ): DrawdownAnalysisReport {
        val flows = dailyPnl.map { (date, pnl) -> DailyFlow(date, pnl, 1) }
        return buildReport(
            flows = flows,
            source = source,
            timeframe = timeframe,
            indexFilter = indexFilter,
            startingCapital = startingCapital.coerceAtLeast(10000.0),
            isSimulated = isSimulated,
            caption = "Computed series"
        )
    }

    private fun buildReport(
        flows: List<DailyFlow>,
        source: PnlDataSource,
        timeframe: DrawdownTimeframe,
        indexFilter: DrawdownIndexFilter,
        startingCapital: Double,
        isSimulated: Boolean,
        caption: String
    ): DrawdownAnalysisReport {
        if (flows.isEmpty()) {
            return emptyReport(source, timeframe, indexFilter, startingCapital, isSimulated, caption)
        }

        // Seed an origin anchor at 0 so single-day ledgers still render a meaningful curve
        val points = mutableListOf<EquityDrawdownPoint>()
        var cumPnl = 0.0
        var hwmPnl = 0.0
        var peakEquity = startingCapital
        var maxDdInr = 0.0
        var maxDdPct = 0.0
        var maxDdIdx: Int? = null
        var currentUnderwater = 0
        var maxUnderwater = 0

        if (flows.size == 1) {
            points.add(
                EquityDrawdownPoint(
                    index = 0,
                    dateKey = flows.first().dateKey,
                    label = "Start",
                    periodPnl = 0.0,
                    cumulativePnl = 0.0,
                    highWaterMarkPnl = 0.0,
                    equityValue = startingCapital,
                    peakEquity = startingCapital,
                    drawdownInr = 0.0,
                    drawdownPct = 0.0,
                    tradeCount = 0
                )
            )
        }

        flows.forEach { flow ->
            cumPnl += flow.pnl
            val equity = startingCapital + cumPnl
            if (cumPnl > hwmPnl) {
                hwmPnl = cumPnl
                peakEquity = startingCapital + hwmPnl
            }
            val ddInr = cumPnl - hwmPnl // <= 0
            val ddPct = if (peakEquity > 0.0) (ddInr / peakEquity) * 100.0 else 0.0

            val ptIndex = points.size
            if (ddInr < maxDdInr) {
                maxDdInr = ddInr
                maxDdPct = ddPct
                maxDdIdx = ptIndex
            }

            if (ddInr < -0.01) {
                currentUnderwater++
                maxUnderwater = max(maxUnderwater, currentUnderwater)
            } else {
                currentUnderwater = 0
            }

            points.add(
                EquityDrawdownPoint(
                    index = ptIndex,
                    dateKey = flow.dateKey,
                    label = formatDateLabel(flow.dateKey),
                    periodPnl = flow.pnl,
                    cumulativePnl = cumPnl,
                    highWaterMarkPnl = hwmPnl,
                    equityValue = equity,
                    peakEquity = peakEquity,
                    drawdownInr = ddInr,
                    drawdownPct = ddPct,
                    tradeCount = flow.trades
                )
            )
        }

        val pnls = flows.map { it.pnl }
        val grossWin = pnls.filter { it > 0.0 }.sum()
        val grossLoss = abs(pnls.filter { it < 0.0 }.sum())
        val profitFactor = when {
            grossLoss > 0.0 -> grossWin / grossLoss
            grossWin > 0.0 -> 9.99
            else -> 0.0
        }

        val recoveryFactor = if (abs(maxDdInr) > 0.01) cumPnl / abs(maxDdInr) else if (cumPnl > 0.0) 9.99 else 0.0

        val sharpeProxy = computeSharpeProxy(pnls, startingCapital)
        val winPeriods = pnls.count { it > 0.0 }
        val lastPt = points.last()

        return DrawdownAnalysisReport(
            source = source,
            timeframe = timeframe,
            indexFilter = indexFilter,
            startingCapital = startingCapital,
            points = points,
            netPnl = cumPnl,
            returnPct = (cumPnl / startingCapital) * 100.0,
            peakPnl = hwmPnl,
            maxDrawdownInr = maxDdInr,
            maxDrawdownPct = maxDdPct,
            maxDrawdownPointIndex = maxDdIdx,
            currentDrawdownInr = lastPt.drawdownInr,
            currentDrawdownPct = lastPt.drawdownPct,
            maxUnderwaterPeriods = maxUnderwater,
            recoveryFactor = recoveryFactor,
            profitFactor = profitFactor,
            sharpeProxy = sharpeProxy,
            totalTrades = flows.sumOf { it.trades },
            winPeriodPct = if (pnls.isNotEmpty()) (winPeriods * 100.0) / pnls.size else 0.0,
            bestPeriodPnl = pnls.maxOrNull() ?: 0.0,
            worstPeriodPnl = pnls.minOrNull() ?: 0.0,
            isSimulated = isSimulated,
            caption = caption
        )
    }

    private fun computeSharpeProxy(periodPnls: List<Double>, capital: Double): Double {
        if (periodPnls.size < 2 || capital <= 0.0) return 0.0
        val returns = periodPnls.map { it / capital }
        val mean = returns.average()
        val variance = returns.map { (it - mean) * (it - mean) }.average()
        val std = sqrt(variance)
        if (std <= 1e-9) return 0.0
        return (mean / std) * sqrt(252.0)
    }

    private fun emptyReport(
        source: PnlDataSource,
        timeframe: DrawdownTimeframe,
        indexFilter: DrawdownIndexFilter,
        startingCapital: Double,
        isSimulated: Boolean,
        caption: String
    ) = DrawdownAnalysisReport(
        source = source,
        timeframe = timeframe,
        indexFilter = indexFilter,
        startingCapital = startingCapital,
        points = emptyList(),
        netPnl = 0.0,
        returnPct = 0.0,
        peakPnl = 0.0,
        maxDrawdownInr = 0.0,
        maxDrawdownPct = 0.0,
        maxDrawdownPointIndex = null,
        currentDrawdownInr = 0.0,
        currentDrawdownPct = 0.0,
        maxUnderwaterPeriods = 0,
        recoveryFactor = 0.0,
        profitFactor = 0.0,
        sharpeProxy = 0.0,
        totalTrades = 0,
        winPeriodPct = 0.0,
        bestPeriodPnl = 0.0,
        worstPeriodPnl = 0.0,
        isSimulated = isSimulated,
        caption = caption
    )

    private fun formatDateLabel(dateKey: String): String {
        val parsed = runCatching { inputDateFormat.parse(dateKey) }.getOrNull()
        return if (parsed != null) shortLabelFormat.format(parsed) else dateKey.takeLast(5)
    }
}
