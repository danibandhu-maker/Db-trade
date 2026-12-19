package com.example.domain

enum class BacktestPeriod(val label: String, val sessions: Int) {
    ONE_MONTH("1M", 21),
    THREE_MONTHS("3M", 63),
    SIX_MONTHS("6M", 126),
    ONE_YEAR("1Y", 240)
}

data class HistoricalBar(
    val dateKey: String,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val indiaVix: Double,
    val pcr: Double
)

data class BacktestConfig(
    val underlying: UnderlyingIndex = UnderlyingIndex.NIFTY,
    val strategy: AlchemistStrategy = AlchemistStrategy.IRON_CONDOR,
    val period: BacktestPeriod = BacktestPeriod.SIX_MONTHS,
    val startingCapital: Double = 250000.0,
    val riskPerTradePct: Double = 1.5,
    val stopLossPct: Double = 24.0,
    val targetPct: Double = 46.0,
    val slippagePct: Double = 0.4,
    val trailingSlEnabled: Boolean = true,
    val vixFilterEnabled: Boolean = true,
    val vixExtremeThreshold: Double = 22.0,
    val useCustomCsv: Boolean = false
)

data class BacktestTrade(
    val index: Int,
    val dateKey: String,
    val symbol: String,
    val side: OptionSide,
    val lots: Int,
    val quantity: Int,
    val entryPrice: Double,
    val exitPrice: Double,
    val exitReason: String, // TARGET, STOP_LOSS, TRAILING_SL, TIME_EXIT
    val grossPnl: Double,
    val charges: Double,
    val netPnl: Double,
    val returnPct: Double,
    val equityAfter: Double
)

data class MonthlyReturn(
    val monthLabel: String, // e.g. "Jan", "Feb"
    val yearMonthKey: String, // e.g. "2026-01"
    val netPnl: Double,
    val tradeCount: Int
)

data class BacktestResult(
    val config: BacktestConfig,
    val dataSourceLabel: String,
    val fromDate: String,
    val toDate: String,
    val barsAnalyzed: Int,
    val totalTrades: Int,
    val winCount: Int,
    val lossCount: Int,
    val winRatePct: Double,
    val grossPnl: Double,
    val totalCharges: Double,
    val netPnl: Double,
    val endingCapital: Double,
    val totalReturnPct: Double,
    val cagrPct: Double,
    val profitFactor: Double,
    val maxDrawdownInr: Double,
    val maxDrawdownPct: Double,
    val sharpeRatio: Double,
    val expectancyInr: Double,
    val avgWinInr: Double,
    val avgLossInr: Double,
    val bestTradeInr: Double,
    val worstTradeInr: Double,
    val maxWinStreak: Int,
    val maxLossStreak: Int,
    val vixSkippedSessions: Int = 0,
    val equityCurve: List<Double>,
    val drawdownCurve: List<Double>,
    val monthlyReturns: List<MonthlyReturn>,
    val trades: List<BacktestTrade>,
    val completedAt: Long = System.currentTimeMillis()
)
