package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.TradeOrderEntity
import com.example.domain.AutoPilotStage
import com.example.domain.AutoPilotStatus
import com.example.domain.DrawdownIndexFilter
import com.example.domain.DrawdownTimeframe
import com.example.domain.FormatUtils
import com.example.domain.GlobalMarketsFormatter
import com.example.domain.GlobalMarketsState
import com.example.domain.MarketSnapshot
import com.example.domain.PerformanceDrawdownAnalyzer
import com.example.domain.PnlDataSource
import com.example.domain.TradeMode
import com.example.domain.UnderlyingIndex
import com.example.ui.MainUiState
import com.example.ui.components.DashboardDrawdownCard
import com.example.ui.components.GlassCard
import com.example.ui.components.MetricStatBlock
import com.example.ui.components.RiskProgressMeter
import com.example.ui.components.SparklineChart
import com.example.ui.components.StatusPill
import com.example.ui.components.TrailingStopGauge
import com.example.ui.components.VixRegimeCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.ui.theme.AlchemistGold
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralLoss
import com.example.ui.theme.CyanInfo
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.NumericHero
import com.example.ui.theme.NumericLarge
import com.example.ui.theme.NumericMedium
import com.example.ui.theme.NumericSmall
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WhatsAppContainer
import com.example.ui.theme.WhatsAppGreen
import kotlin.math.abs

@Composable
fun DashboardScreen(
    state: MainUiState,
    onToggleBot: (Boolean) -> Unit,
    onSelectIndex: (UnderlyingIndex) -> Unit,
    onCloseOrder: (TradeOrderEntity) -> Unit,
    onSquareOffAll: () -> Unit,
    onShareOrderWhatsApp: (TradeOrderEntity) -> Unit,
    onNavigateToAlchemist: () -> Unit,
    onNavigateToConnect: () -> Unit,
    onNavigateToReports: () -> Unit,
    onSimulateVixSpike: () -> Unit,
    onCoolVix: () -> Unit,
    onToggleOrderTrailing: (TradeOrderEntity) -> Unit,
    autoPilotStatus: AutoPilotStatus = AutoPilotStatus(),
    onDisarmAutopilot: () -> Unit = {},
    onNavigateToPnlCharts: () -> Unit = {},
    onNavigateToOptionChain: () -> Unit = {},
    onSyncLiveNow: () -> Unit = {},
    onRunAutoAnalysisNow: () -> Unit = {},
    globalMarketsState: GlobalMarketsState = GlobalMarketsState(),
    onNavigateToGlobalMarkets: () -> Unit = {},
    onNavigateToLiveCharts: () -> Unit = {}
) {
    val openOrders = state.orders.filter { it.status == "OPEN" }
    val risk = state.riskStatus
    val totalPositive = risk.totalPnlToday >= 0
    val isLive = state.settings.tradeMode == TradeMode.LIVE

    var ddSource by remember { mutableStateOf(PnlDataSource.LEDGER) }
    var ddTimeframe by remember { mutableStateOf(DrawdownTimeframe.THREE_MONTHS) }
    var ddIndexFilter by remember { mutableStateOf(DrawdownIndexFilter.ALL) }
    var ddShowHwm by remember { mutableStateOf(true) }

    val drawdownReport by produceState(
        initialValue = PerformanceDrawdownAnalyzer.analyzeLedger(
            orders = state.orders,
            startingCapital = state.settings.allocatedCapital,
            timeframe = ddTimeframe,
            indexFilter = ddIndexFilter
        ),
        state.orders,
        state.settings.allocatedCapital,
        state.settings.maxRiskPerTradePct,
        state.settings.vixFilterEnabled,
        state.settings.vixExtremeThreshold,
        ddSource,
        ddTimeframe,
        ddIndexFilter
    ) {
        value = withContext(Dispatchers.Default) {
            if (ddSource == PnlDataSource.LEDGER) {
                PerformanceDrawdownAnalyzer.analyzeLedger(
                    orders = state.orders,
                    startingCapital = state.settings.allocatedCapital,
                    timeframe = ddTimeframe,
                    indexFilter = ddIndexFilter
                )
            } else {
                PerformanceDrawdownAnalyzer.analyzeBenchmarkReplay(
                    startingCapital = state.settings.allocatedCapital,
                    riskPerTradePct = state.settings.maxRiskPerTradePct,
                    vixFilterEnabled = state.settings.vixFilterEnabled,
                    vixExtremeThreshold = state.settings.vixExtremeThreshold,
                    timeframe = ddTimeframe,
                    indexFilter = ddIndexFilter
                )
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (state.settings.traderName.isNotBlank()) {
                            "${state.settings.traderName} · Desk"
                        } else {
                            "Alchemist Desk"
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = state.settings.phoneNumber.ifBlank { "NSE / BSE Options" },
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill(
                        label = if (isLive) "LIVE API" else "PAPER SAFE",
                        color = if (isLive) CoralLoss else AlchemistGold,
                        showDot = true
                    )
                    StatusPill(
                        label = if (state.settings.botAutoTradeEnabled) "BOT ON" else "PAUSED",
                        color = if (state.settings.botAutoTradeEnabled) EmeraldProfit else TextMuted,
                        showDot = state.settings.botAutoTradeEnabled
                    )
                }
            }
        }

        if (autoPilotStatus.stage == AutoPilotStage.ACTIVE_AUTOPILOT) {
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = EmeraldProfit.copy(alpha = 0.55f),
                    backgroundColor = EmeraldContainer.copy(alpha = 0.35f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "AUTOPILOT ACTIVE · ${autoPilotStatus.brokerName}",
                                style = MaterialTheme.typography.labelLarge,
                                color = EmeraldProfit
                            )
                            Text(
                                text = autoPilotStatus.syncedMarginInr?.let {
                                    "Synced margin ${FormatUtils.formatInrCompact(it)} · Full algo control"
                                } ?: "Full autonomous control engaged",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        OutlinedButton(
                            onClick = onDisarmAutopilot,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("dashboard_disarm_autopilot")
                        ) {
                            Text("Disarm", color = CoralLoss)
                        }
                    }
                }
            }
        }

        // Live Internet Market Feed & Autonomous Bot Analysis Card
        item {
            val feedColor = when (state.liveFeedStatus) {
                com.example.data.remote.LiveFeedStatus.LIVE_NSE_CHAIN -> EmeraldProfit
                com.example.data.remote.LiveFeedStatus.LIVE_YAHOO_SPOT -> AlchemistGold
                com.example.data.remote.LiveFeedStatus.PARTIAL_LIVE -> CyanInfo
                com.example.data.remote.LiveFeedStatus.OFFLINE_STALE -> CoralLoss
            }
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = feedColor.copy(alpha = 0.42f),
                backgroundColor = SlateElevated
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(
                                label = if (state.isLiveSyncing) "SYNCING…" else state.liveFeedStatus.label,
                                color = feedColor,
                                showDot = true
                            )
                            StatusPill(
                                label = if (state.notificationsEnabled) "ALERTS ON" else "ALERTS OFF",
                                color = if (state.notificationsEnabled) EmeraldProfit else AlchemistGold
                            )
                        }
                        TextButton(
                            onClick = onSyncLiveNow,
                            enabled = !state.isLiveSyncing,
                            modifier = Modifier.testTag("dashboard_sync_live_button")
                        ) {
                            Text(
                                text = "Sync",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = CyanInfo
                            )
                        }
                    }

                    Text(
                        text = buildString {
                            append(state.liveFeedSourceDetail)
                            if (state.lastLiveSyncMs > 0L) {
                                append(" · Updated ${FormatUtils.formatShortTime(state.lastLiveSyncMs)}")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )

                    HorizontalDivider(color = SlateOutline.copy(alpha = 0.55f))

                    val verdict = state.latestBotVerdict
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (verdict != null) {
                                    "Auto-Bot: ${verdict.underlying.symbol} ${verdict.bias} (${verdict.confidence}%)"
                                } else {
                                    "Auto-Bot Analysis Ready"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = when (verdict?.bias) {
                                    "BULLISH" -> EmeraldProfit
                                    "BEARISH" -> CoralLoss
                                    else -> AlchemistGold
                                }
                            )
                            Text(
                                text = verdict?.let {
                                    "${it.suggestion.contractSymbol} · ${it.decisionReason}"
                                } ?: "Continuously analyzes live spot, VWAP, PCR, Max Pain & IV skew and auto-notifies on every trade.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 2
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = onRunAutoAnalysisNow,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("dashboard_run_auto_analysis_button")
                        ) {
                            Text("Analyze", style = MaterialTheme.typography.labelMedium, color = EmeraldProfit)
                        }
                    }
                }
            }
        }

        // Hero P&L & Fund Vault Card
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = if (totalPositive) EmeraldProfit.copy(alpha = 0.4f) else CoralLoss.copy(alpha = 0.4f),
                backgroundColor = SlateSurface
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    (if (totalPositive) EmeraldProfit else CoralLoss).copy(alpha = 0.12f),
                                    SlateSurface
                                )
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column {
                                Text(
                                    text = "TODAY'S NET P&L",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = FormatUtils.formatInr(risk.totalPnlToday, showSign = true),
                                    style = NumericHero,
                                    color = if (totalPositive) EmeraldProfit else CoralLoss
                                )
                                val returnPct = if (risk.allocatedCapital > 0) {
                                    (risk.totalPnlToday / risk.allocatedCapital) * 100.0
                                } else 0.0
                                Text(
                                    text = "${FormatUtils.formatPct(returnPct)} on allocated fund",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (totalPositive) EmeraldProfit.copy(alpha = 0.85f) else CoralLoss.copy(alpha = 0.85f)
                                )
                            }
                            if (state.equityCurve.size >= 2) {
                                SparklineChart(
                                    data = state.equityCurve,
                                    positive = totalPositive,
                                    modifier = Modifier
                                        .width(108.dp)
                                        .height(52.dp)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(SlateElevated)
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = "Flat Book",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = SlateOutline.copy(alpha = 0.6f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MetricStatBlock(
                                label = "ALLOCATED",
                                value = FormatUtils.formatInrCompact(risk.allocatedCapital)
                            )
                            MetricStatBlock(
                                label = "AVAILABLE",
                                value = FormatUtils.formatInrCompact(risk.availableCapital),
                                valueColor = EmeraldProfit
                            )
                            MetricStatBlock(
                                label = "USED MARGIN",
                                value = FormatUtils.formatInrCompact(risk.usedMargin),
                                valueColor = AlchemistGold
                            )
                            MetricStatBlock(
                                label = "UNREALIZED",
                                value = FormatUtils.formatInrCompact(risk.unrealizedPnl),
                                valueColor = if (risk.unrealizedPnl >= 0) EmeraldProfit else CoralLoss
                            )
                        }
                    }
                }
            }
        }

        // Kill-Switch / Algo Bot Control Card
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Alchemist Auto-Bot",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary
                                )
                                StatusPill(
                                    label = state.settings.preferredIndex.symbol,
                                    color = CyanInfo
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (risk.killSwitchTriggered) {
                                    risk.killSwitchReason ?: "Risk Guard triggered"
                                } else if (state.settings.botAutoTradeEnabled) {
                                    "Scanning ${state.settings.preferredIndex.symbol} chain with ${state.settings.enabledStrategies.size} active strategies"
                                } else {
                                    "Ready to deploy using automated fund & risk sizing"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (risk.killSwitchTriggered) CoralLoss else TextSecondary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onToggleBot(!state.settings.botAutoTradeEnabled) },
                            modifier = Modifier
                                .weight(1.4f)
                                .height(48.dp)
                                .testTag("toggle_bot_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.settings.botAutoTradeEnabled) CoralLoss else EmeraldProfit,
                                contentColor = ObsidianVoid
                            )
                        ) {
                            Icon(
                                imageVector = if (state.settings.botAutoTradeEnabled) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (state.settings.botAutoTradeEnabled) "Pause Bot" else "Start Algo Bot",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        OutlinedButton(
                            onClick = onSquareOffAll,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("square_off_all_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = AlchemistGold,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Exit All",
                                style = MaterialTheme.typography.labelLarge,
                                color = AlchemistGold
                            )
                        }
                    }
                }
            }
        }

        // Automated India VIX Volatility Regime Filter Card
        item {
            VixRegimeCard(
                status = state.volatilityStatus,
                isPaperMode = !isLive,
                onSimulateSpike = onSimulateVixSpike,
                onClearSpike = onCoolVix,
                onConfigure = onNavigateToConnect
            )
        }

        // Interactive Historical P&L & Underwater Drawdown Analytics Chart
        item {
            DashboardDrawdownCard(
                report = drawdownReport,
                source = ddSource,
                timeframe = ddTimeframe,
                indexFilter = ddIndexFilter,
                showHighWaterMark = ddShowHwm,
                onSelectSource = { ddSource = it },
                onSelectTimeframe = { ddTimeframe = it },
                onSelectIndexFilter = { ddIndexFilter = it },
                onToggleHighWaterMark = { ddShowHwm = !ddShowHwm },
                onOpenFullPnlCharts = onNavigateToPnlCharts
            )
        }

        // NSE / BSE Market Ticker Strip (Explicitly Labeled Simulated Paper Feed)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Indian Index Watch",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                StatusPill(
                    label = if (isLive) "LIVE BROKER" else state.liveFeedStatus.label,
                    color = when {
                        isLive -> EmeraldProfit
                        state.liveFeedStatus == com.example.data.remote.LiveFeedStatus.LIVE_NSE_CHAIN -> EmeraldProfit
                        state.liveFeedStatus == com.example.data.remote.LiveFeedStatus.LIVE_YAHOO_SPOT -> AlchemistGold
                        state.liveFeedStatus == com.example.data.remote.LiveFeedStatus.PARTIAL_LIVE -> CyanInfo
                        else -> CoralLoss
                    }
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(UnderlyingIndex.entries) { idx ->
                    val snap = state.snapshots[idx] ?: return@items
                    IndexTickerCard(
                        snapshot = snap,
                        selected = state.settings.preferredIndex == idx,
                        onClick = { onSelectIndex(idx) }
                    )
                }
            }
        }

        // Quick Actions Strip (AI Analysis + WhatsApp Bridge + EOD Report)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassCard(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onNavigateToAlchemist)
                        .testTag("quick_ai_analysis_card"),
                    borderColor = EmeraldProfit.copy(alpha = 0.35f),
                    backgroundColor = EmeraldContainer.copy(alpha = 0.65f)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(EmeraldProfit.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = EmeraldProfit, modifier = Modifier.size(18.dp))
                        }
                        Column {
                            Text("Run AI", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text("Gemini Signal", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                }

                GlassCard(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onNavigateToReports)
                        .testTag("quick_eod_report_card"),
                    borderColor = AlchemistGold.copy(alpha = 0.35f),
                    backgroundColor = SlateElevated
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(AlchemistGold.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.TrendingUp, contentDescription = null, tint = AlchemistGold, modifier = Modifier.size(18.dp))
                        }
                        Column {
                            Text("EOD Report", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text(state.settings.eodReportTime, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onNavigateToOptionChain)
                    .testTag("quick_option_chain_card"),
                borderColor = CyanInfo.copy(alpha = 0.4f),
                backgroundColor = SlateElevated
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(CyanInfo.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.TrendingUp, contentDescription = null, tint = CyanInfo, modifier = Modifier.size(18.dp))
                        }
                        Column {
                            Text("Live Option Chain", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text(
                                text = "${state.settings.preferredIndex.symbol} · Strike filters, IV smile, Δ/Γ/Θ/ν calculator",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                    StatusPill(label = "OPEN", color = CyanInfo)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            val gmStatusColor = when (globalMarketsState.statusLabel) {
                "LIVE ALL", "LIVE FEED" -> EmeraldProfit
                "PARTIAL LIVE" -> AlchemistGold
                "CONNECTING" -> CyanInfo
                else -> CoralLoss
            }
            val usdInrQuote = globalMarketsState.assets.firstOrNull { it.id == "FX_USDINR" }
            val goldQuote = globalMarketsState.assets.firstOrNull { it.id == "CM_GOLD" }
            val btcQuote = globalMarketsState.assets.firstOrNull { it.id == "CR_BTC" }
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onNavigateToGlobalMarkets)
                    .testTag("quick_global_markets_card"),
                borderColor = AlchemistGold.copy(alpha = 0.42f),
                backgroundColor = SlateElevated
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(AlchemistGold.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CurrencyExchange,
                                    contentDescription = "Global Markets",
                                    tint = AlchemistGold,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column {
                                Text("Global Markets", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Text(
                                    text = "MCX INR, Forex & Crypto · Official exchange & live feeds",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                        StatusPill(
                            label = globalMarketsState.statusLabel,
                            color = gmStatusColor,
                            showDot = globalMarketsState.liveCount > 0
                        )
                    }
                    if (usdInrQuote != null || goldQuote != null || btcQuote != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOfNotNull(usdInrQuote, goldQuote, btcQuote).forEach { q ->
                                val pctColor = if (q.changePct >= 0) EmeraldProfit else CoralLoss
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SlateSurface)
                                        .border(1.dp, SlateOutline.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = if (q.id == "CR_BTC") "BTC" else q.symbol,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = GlobalMarketsFormatter.formatAssetPrice(q),
                                        style = NumericSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = TextPrimary,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = FormatUtils.formatPct(q.changePct),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = pctColor,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onNavigateToLiveCharts)
                    .testTag("quick_live_charts_card"),
                borderColor = EmeraldProfit.copy(alpha = 0.42f),
                backgroundColor = SlateElevated
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(EmeraldProfit.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CandlestickChart,
                                contentDescription = "Live Candlestick Charts",
                                tint = EmeraldProfit,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column {
                            Text("Live Candle Charts", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text(
                                text = "MPAndroidChart · RSI, MACD, Supertrend & EMA live",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                    StatusPill(label = "CHART", color = EmeraldProfit, showDot = true)
                }
            }
        }

        // WhatsApp Always-On Bridge Card
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onNavigateToConnect)
                    .testTag("whatsapp_status_card"),
                borderColor = WhatsAppGreen.copy(alpha = 0.35f),
                backgroundColor = WhatsAppContainer.copy(alpha = 0.55f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(WhatsAppGreen.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = null, tint = WhatsAppGreen, modifier = Modifier.size(20.dp))
                        }
                        Column {
                            Text(
                                text = "WhatsApp Alert Bridge",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            val waMode = if (state.settings.whatsappCloudEnabled) {
                                "Cloud API Auto-Push · ${state.settings.whatsappNumber}"
                            } else {
                                "Direct Share Ready · ${state.settings.whatsappNumber.ifBlank { "Set number" }}"
                            }
                            Text(waMode, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                    StatusPill(
                        label = if (state.settings.whatsappAlwaysOn) "LINKED" else "OFF",
                        color = if (state.settings.whatsappAlwaysOn) WhatsAppGreen else TextMuted,
                        showDot = state.settings.whatsappAlwaysOn
                    )
                }
            }
        }

        // Automated Fund & Risk Guard Status
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = AlchemistGold, modifier = Modifier.size(18.dp))
                            Text("Fund & Risk Guard", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        }
                        TextButton(onClick = onNavigateToConnect, modifier = Modifier.testTag("edit_risk_button")) {
                            Text("Configure", color = EmeraldProfit)
                        }
                    }

                    val lossUsed = abs(risk.totalPnlToday.coerceAtMost(0.0))
                    val profitHit = risk.totalPnlToday.coerceAtLeast(0.0)
                    RiskProgressMeter(
                        label = "Daily Loss Shield (${state.settings.maxDailyLossPct}%)",
                        currentLabel = FormatUtils.formatInrCompact(lossUsed),
                        limitLabel = FormatUtils.formatInrCompact(risk.dailyLossLimit),
                        fraction = if (risk.dailyLossLimit > 0) (lossUsed / risk.dailyLossLimit).toFloat() else 0f,
                        color = if (lossUsed / risk.dailyLossLimit.coerceAtLeast(1.0) > 0.7) CoralLoss else AlchemistGold
                    )
                    RiskProgressMeter(
                        label = "Daily Profit Lock (${state.settings.maxDailyProfitPct}%)",
                        currentLabel = FormatUtils.formatInrCompact(profitHit),
                        limitLabel = FormatUtils.formatInrCompact(risk.dailyProfitTarget),
                        fraction = if (risk.dailyProfitTarget > 0) (profitHit / risk.dailyProfitTarget).toFloat() else 0f,
                        color = EmeraldProfit
                    )
                    RiskProgressMeter(
                        label = "Active Position Slots",
                        currentLabel = "${risk.openCount}",
                        limitLabel = "${risk.maxOpenPositions}",
                        fraction = (risk.openCount.toFloat() / risk.maxOpenPositions.coerceAtLeast(1)),
                        color = CyanInfo
                    )
                }
            }
        }

        // Open Positions Section
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Open Positions (${openOrders.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                if (openOrders.isNotEmpty()) {
                    Text(
                        text = "Live MTM",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldProfit
                    )
                }
            }
        }

        if (openOrders.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "No Open Option Positions",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Start the Alchemist Auto-Bot or ask Gemini AI for a structured options setup on ${state.settings.preferredIndex.symbol}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = onNavigateToAlchemist,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldProfit,
                                contentColor = ObsidianVoid
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("empty_positions_ai_button")
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open Alchemist AI")
                        }
                    }
                }
            }
        } else {
            items(openOrders, key = { it.id }) { order ->
                OpenPositionCard(
                    order = order,
                    onClose = { onCloseOrder(order) },
                    onShareWhatsApp = { onShareOrderWhatsApp(order) },
                    onToggleTrailing = { onToggleOrderTrailing(order) }
                )
            }
        }
    }
}

@Composable
private fun IndexTickerCard(
    snapshot: MarketSnapshot,
    selected: Boolean,
    onClick: () -> Unit
) {
    val positive = snapshot.changePct >= 0
    val sourceLabel = when {
        snapshot.exchangeSource == "NSE" -> "NSE"
        snapshot.exchangeSource == "BSE" -> "BSE"
        snapshot.exchangeSource.contains("YAHOO") -> "BACKUP"
        snapshot.isSimulated -> "OFFLINE"
        else -> "CACHED"
    }
    val sourceColor = when (sourceLabel) {
        "NSE", "BSE" -> EmeraldProfit
        "BACKUP" -> AlchemistGold
        else -> CoralLoss
    }
    GlassCard(
        modifier = Modifier
            .width(164.dp)
            .clickable(onClick = onClick)
            .testTag("ticker_${snapshot.underlying.symbol}"),
        borderColor = if (selected) EmeraldProfit.copy(alpha = 0.65f) else SlateOutline,
        backgroundColor = if (selected) EmeraldContainer.copy(alpha = 0.35f) else SlateElevated
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = snapshot.underlying.symbol,
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                    maxLines = 1
                )
                StatusPill(label = sourceLabel, color = sourceColor)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = if (snapshot.isSimulated) "--" else FormatUtils.formatPrice(snapshot.spot),
                    style = NumericMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (snapshot.isSimulated) TextMuted else TextPrimary,
                    maxLines = 1
                )
                Text(
                    text = if (snapshot.isSimulated) "--" else FormatUtils.formatPct(snapshot.changePct),
                    style = NumericSmall,
                    color = if (snapshot.isSimulated) TextMuted else if (positive) EmeraldProfit else CoralLoss,
                    maxLines = 1
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            SparklineChart(
                data = snapshot.sparkline,
                positive = positive,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp),
                strokeWidth = 1.6.dp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("PCR ${String.format("%.2f", snapshot.pcr)}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Text("VIX ${String.format("%.1f", snapshot.indiaVix)}", style = MaterialTheme.typography.labelSmall, color = AlchemistGold)
            }
        }
    }
}

@Composable
private fun OpenPositionCard(
    order: TradeOrderEntity,
    onClose: () -> Unit,
    onShareWhatsApp: () -> Unit,
    onToggleTrailing: () -> Unit
) {
    val positive = order.netPnl >= 0
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = if (positive) EmeraldProfit.copy(alpha = 0.3f) else CoralLoss.copy(alpha = 0.3f)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            label = order.side,
                            color = if (order.side == "BUY") EmeraldProfit else AlchemistGold
                        )
                        StatusPill(
                            label = order.mode,
                            color = if (order.mode == "LIVE") CoralLoss else CyanInfo
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(order.symbol, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(
                        text = "${order.strategyName} · ${order.lots} lot (${order.quantity} qty)",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = FormatUtils.formatInr(order.netPnl, showSign = true),
                        style = NumericLarge,
                        color = if (positive) EmeraldProfit else CoralLoss
                    )
                    Text(
                        text = "LTP ₹${FormatUtils.formatPrice(order.currentPrice)}",
                        style = NumericSmall,
                        color = TextSecondary
                    )
                }
            }

            TrailingStopGauge(
                order = order,
                onToggleTrailing = onToggleTrailing
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MetricStatBlock("ENTRY", "₹${FormatUtils.formatPrice(order.entryPrice)}")
                MetricStatBlock("SL", "₹${FormatUtils.formatPrice(order.stopLoss)}", CoralLoss)
                MetricStatBlock("TARGET", "₹${FormatUtils.formatPrice(order.targetPrice)}", EmeraldProfit)
                Row {
                    IconButton(
                        onClick = onShareWhatsApp,
                        modifier = Modifier.testTag("share_open_order_${order.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Share trade on WhatsApp",
                            tint = WhatsAppGreen,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("close_open_order_${order.id}")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(CoralContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close position",
                                tint = CoralLoss,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
