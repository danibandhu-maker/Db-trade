package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "trade_orders")
data class TradeOrderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateKey: String,
    val symbol: String,
    val underlying: String,
    val exchange: String,
    val optionType: String, // CE, PE, IC, STRANGLE
    val strike: Int,
    val side: String, // BUY or SELL
    val strategyName: String,
    val lots: Int,
    val lotSize: Int,
    val quantity: Int,
    val entryPrice: Double,
    val currentPrice: Double,
    val exitPrice: Double? = null,
    val stopLoss: Double,
    val initialStopLoss: Double = 0.0,
    val peakPrice: Double = 0.0,
    val trailingStage: String = "WAITING",
    val trailingEnabled: Boolean = true,
    val targetPrice: Double,
    val grossPnl: Double = 0.0,
    val charges: Double = 0.0,
    val netPnl: Double = 0.0,
    val mode: String, // PAPER or LIVE
    val brokerName: String,
    val brokerOrderId: String,
    val status: String, // OPEN, CLOSED, PENDING, REJECTED
    val reasoning: String,
    val createdAt: Long = System.currentTimeMillis(),
    val closedAt: Long? = null
)

@Entity(tableName = "alchemist_signals")
data class AlchemistSignalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val underlying: String,
    val spotPrice: Double,
    val pcr: Double,
    val indiaVix: Double,
    val bias: String, // BULLISH, BEARISH, RANGEBOUND
    val confidence: Int,
    val marketRegime: String,
    val strategyId: String,
    val strategyTitle: String,
    val contractSymbol: String,
    val optionType: String,
    val strike: Int,
    val side: String,
    val entryPrice: Double,
    val stopLoss: Double,
    val targetPrice: Double,
    val legsSummary: String,
    val keyLevels: String,
    val rationale: String,
    val riskWarning: String,
    val whatsappSummary: String,
    val isExecuted: Boolean = false,
    val source: String = "GEMINI_AI",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "whatsapp_logs")
data class WhatsAppLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String, // ORDER_PLACED, TRADE_CLOSED, STOP_LOSS, RISK_ALERT, EOD_REPORT, TEST
    val recipientPhone: String,
    val messageBody: String,
    val channel: String, // CLOUD_API, WHATSAPP_APP
    val status: String, // SENT, READY_TO_SHARE, FAILED
    val detail: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "eod_reports")
data class EodReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateKey: String,
    val totalTrades: Int,
    val winCount: Int,
    val lossCount: Int,
    val grossPnl: Double,
    val totalCharges: Double,
    val netPnl: Double,
    val capitalStart: Double,
    val capitalEnd: Double,
    val winRatePct: Double,
    val maxDrawdownPct: Double,
    val aiCommentary: String,
    val whatsappSent: Boolean = false,
    val generatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "broker_configs")
data class BrokerConfigEntity(
    @PrimaryKey val brokerType: String,
    val displayName: String,
    val baseUrl: String,
    val clientCode: String = "",
    val isConnected: Boolean = false,
    val liveModeEnabled: Boolean = false,
    val lastStatusMessage: String = "Not tested yet",
    val lastCheckedAt: Long? = null
)

@Entity(tableName = "backtest_runs")
data class BacktestRunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val underlying: String,
    val strategyId: String,
    val strategyTitle: String,
    val periodLabel: String,
    val dataSource: String,
    val fromDate: String,
    val toDate: String,
    val startingCapital: Double,
    val endingCapital: Double,
    val netPnl: Double,
    val totalReturnPct: Double,
    val winRatePct: Double,
    val profitFactor: Double,
    val maxDrawdownPct: Double,
    val sharpeRatio: Double,
    val totalTrades: Int,
    val totalCharges: Double,
    val createdAt: Long = System.currentTimeMillis()
)
