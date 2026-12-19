package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.EodReportEntity
import com.example.data.local.TradeOrderEntity
import com.example.domain.FormatUtils
import com.example.domain.HistoricalPnlAggregator
import com.example.domain.PnlChartMode
import com.example.domain.PnlDataSource
import com.example.domain.PnlGranularity
import com.example.ui.MainUiState
import com.example.ui.components.GlassCard
import com.example.ui.components.HistoricalPnlAnalyticsPanel
import com.example.ui.components.MetricStatBlock
import com.example.ui.components.StatusPill
import com.example.ui.components.computeOrderLockedProfit
import com.example.ui.components.resolveTrailingStage
import com.example.ui.components.trailingStageAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.ui.theme.AlchemistGold
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralLoss
import com.example.ui.theme.CyanInfo
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.NumericLarge
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WhatsAppGreen

@Composable
fun OrdersReportsScreen(
    state: MainUiState,
    initialTab: Int = 0,
    eodLoading: Boolean,
    eodError: String?,
    onCloseOrder: (TradeOrderEntity) -> Unit,
    onShareOrderWhatsApp: (TradeOrderEntity) -> Unit,
    onGenerateEodReport: () -> Unit,
    onShareReportWhatsApp: (EodReportEntity) -> Unit,
    onShareAnalyticsWhatsApp: (String) -> Unit
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var orderFilter by remember { mutableStateOf("ALL") }

    // Interactive Historical P&L Charts state
    var pnlSource by remember {
        mutableStateOf(
            if (state.orders.size >= 4) PnlDataSource.LEDGER else PnlDataSource.BENCHMARK_REPLAY
        )
    }
    var pnlGranularity by remember { mutableStateOf(PnlGranularity.MONTHLY) }
    var pnlChartMode by remember { mutableStateOf(PnlChartMode.BAR) }
    var pnlSelectedIndices by remember(pnlSource) { mutableStateOf<Set<String>>(emptySet()) }

    val pnlReport by produceState(
        initialValue = HistoricalPnlAggregator.aggregateOrders(
            orders = state.orders,
            granularity = pnlGranularity,
            selectedIndices = pnlSelectedIndices
        ),
        state.orders,
        pnlSource,
        pnlGranularity,
        pnlSelectedIndices,
        state.settings.allocatedCapital,
        state.settings.maxRiskPerTradePct,
        state.settings.vixFilterEnabled,
        state.settings.vixExtremeThreshold
    ) {
        value = withContext(Dispatchers.Default) {
            if (pnlSource == PnlDataSource.LEDGER) {
                HistoricalPnlAggregator.aggregateOrders(
                    orders = state.orders,
                    granularity = pnlGranularity,
                    selectedIndices = pnlSelectedIndices
                )
            } else {
                HistoricalPnlAggregator.buildBenchmarkReplayReport(
                    startingCapital = state.settings.allocatedCapital,
                    riskPerTradePct = state.settings.maxRiskPerTradePct,
                    vixFilterEnabled = state.settings.vixFilterEnabled,
                    vixExtremeThreshold = state.settings.vixExtremeThreshold,
                    granularity = pnlGranularity,
                    selectedIndices = pnlSelectedIndices
                )
            }
        }
    }

    val filteredOrders = remember(state.orders, orderFilter) {
        when (orderFilter) {
            "OPEN" -> state.orders.filter { it.status == "OPEN" }
            "CLOSED" -> state.orders.filter { it.status == "CLOSED" }
            "PAPER" -> state.orders.filter { it.mode == "PAPER" }
            "LIVE" -> state.orders.filter { it.mode == "LIVE" }
            else -> state.orders
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text("Ledger & EOD Reports", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                Text("Every executed order, brokerage/STT drag, and daily P&L report", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }

        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 3),
                    modifier = Modifier.testTag("tab_orders")
                ) {
                    Text("Orders", style = MaterialTheme.typography.labelMedium)
                }
                SegmentedButton(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 3),
                    modifier = Modifier.testTag("tab_eod_reports")
                ) {
                    Text("EOD", style = MaterialTheme.typography.labelMedium)
                }
                SegmentedButton(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    shape = SegmentedButtonDefaults.itemShape(2, 3),
                    modifier = Modifier.testTag("tab_pnl_charts")
                ) {
                    Text("P&L Charts", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        if (selectedTab == 0) {
            item {
                val filters = listOf("ALL", "OPEN", "CLOSED", "PAPER", "LIVE")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filters) { f ->
                        FilterChip(
                            selected = orderFilter == f,
                            onClick = { orderFilter = f },
                            label = { Text(f, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldContainer,
                                selectedLabelColor = EmeraldProfit
                            ),
                            modifier = Modifier.testTag("order_filter_$f")
                        )
                    }
                }
            }

            if (filteredOrders.isEmpty()) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(26.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(30.dp))
                            Text("No Orders Recorded", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(
                                text = "Orders placed by the Alchemist Auto-Bot or AI signals appear here with live charges and WhatsApp sharing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            } else {
                items(filteredOrders, key = { it.id }) { order ->
                    LedgerOrderCard(
                        order = order,
                        onClose = { onCloseOrder(order) },
                        onShareWhatsApp = { onShareOrderWhatsApp(order) }
                    )
                }
            }
        } else if (selectedTab == 1) {
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = AlchemistGold.copy(alpha = 0.4f)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Assessment, contentDescription = null, tint = AlchemistGold, modifier = Modifier.size(20.dp))
                            Text("Daily Closing P&L Report", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        }
                        Text(
                            text = "Compiles today's actual trades, gross vs net P&L, brokerage/STT, win rate, drawdown, and Gemini AI desk commentary — ready to push straight to WhatsApp. Scheduled window: ${state.settings.eodReportTime}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Button(
                            onClick = onGenerateEodReport,
                            enabled = !eodLoading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("generate_eod_report_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AlchemistGold,
                                contentColor = ObsidianVoid
                            )
                        ) {
                            if (eodLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.5.dp,
                                    color = ObsidianVoid
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Generating AI EOD Report…")
                            } else {
                                Text("Generate Today's EOD Report", style = MaterialTheme.typography.titleMedium)
                            }
                        }

                        AnimatedVisibility(visible = eodError != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(CoralContainer, RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = CoralLoss, modifier = Modifier.size(18.dp))
                                Text(eodError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = CoralLoss)
                            }
                        }
                    }
                }
            }

            if (state.eodReports.isEmpty()) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(26.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("No EOD Reports Yet", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(
                                text = "Tap 'Generate Today's EOD Report' after trading (or even on a flat day) to save a complete report and share it on WhatsApp.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            } else {
                items(state.eodReports, key = { it.id }) { report ->
                    EodReportCard(
                        report = report,
                        onShareWhatsApp = { onShareReportWhatsApp(report) }
                    )
                }
            }
        } else {
            item {
                HistoricalPnlAnalyticsPanel(
                    report = pnlReport,
                    source = pnlSource,
                    granularity = pnlGranularity,
                    chartMode = pnlChartMode,
                    selectedIndices = pnlSelectedIndices,
                    onSelectSource = { pnlSource = it },
                    onSelectGranularity = { pnlGranularity = it },
                    onSelectChartMode = { pnlChartMode = it },
                    onToggleIndex = { sym ->
                        pnlSelectedIndices = if (sym == null) {
                            emptySet()
                        } else if (sym in pnlSelectedIndices) {
                            pnlSelectedIndices - sym
                        } else {
                            pnlSelectedIndices + sym
                        }
                    },
                    onShareWhatsApp = {
                        onShareAnalyticsWhatsApp(HistoricalPnlAggregator.formatShareSummary(pnlReport))
                    }
                )
            }
        }
    }
}

@Composable
private fun LedgerOrderCard(
    order: TradeOrderEntity,
    onClose: () -> Unit,
    onShareWhatsApp: () -> Unit
) {
    val positive = order.netPnl >= 0
    val statusColor = when (order.status) {
        "OPEN" -> CyanInfo
        "CLOSED" -> if (positive) EmeraldProfit else CoralLoss
        "REJECTED" -> CoralLoss
        else -> AlchemistGold
    }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill(label = order.status, color = statusColor)
                        StatusPill(label = order.mode, color = if (order.mode == "LIVE") CoralLoss else AlchemistGold)
                        StatusPill(label = order.side, color = if (order.side == "BUY") EmeraldProfit else CyanInfo)
                    }
                    if (order.status == "OPEN") {
                        Spacer(modifier = Modifier.height(5.dp))
                        val stage = resolveTrailingStage(order.trailingStage, order.trailingEnabled)
                        val locked = computeOrderLockedProfit(order)
                        val pillLabel = if (order.trailingEnabled && locked > 0.0) {
                            "${stage.label} · Locked ${FormatUtils.formatInr(locked, showSign = true)}"
                        } else {
                            stage.label
                        }
                        StatusPill(label = pillLabel, color = trailingStageAccent(stage))
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(order.symbol, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(
                        text = "${order.strategyName} · ${FormatUtils.formatDateTime(order.createdAt)}",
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
                        text = "Charges ₹${FormatUtils.formatPrice(order.charges)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricStatBlock("QTY", "${order.quantity} (${order.lots}L)")
                MetricStatBlock("ENTRY", "₹${FormatUtils.formatPrice(order.entryPrice)}")
                MetricStatBlock(
                    label = if (order.exitPrice != null) "EXIT" else "LTP",
                    value = "₹${FormatUtils.formatPrice(order.exitPrice ?: order.currentPrice)}"
                )
                MetricStatBlock("ID", order.brokerOrderId.take(10), TextSecondary)
            }

            HorizontalDivider(color = SlateOutline.copy(alpha = 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = order.brokerName,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (order.status == "OPEN") {
                        OutlinedButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("ledger_close_${order.id}"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = null, tint = CoralLoss, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Exit", color = CoralLoss)
                        }
                    }
                    OutlinedButton(
                        onClick = onShareWhatsApp,
                        modifier = Modifier.testTag("ledger_share_${order.id}"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, tint = WhatsAppGreen, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("WhatsApp", color = WhatsAppGreen)
                    }
                }
            }
        }
    }
}

@Composable
private fun EodReportCard(
    report: EodReportEntity,
    onShareWhatsApp: () -> Unit
) {
    val positive = report.netPnl >= 0
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = (if (positive) EmeraldProfit else CoralLoss).copy(alpha = 0.4f)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("EOD Report · ${report.dateKey}", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(
                        text = "${report.totalTrades} trades (${report.winCount}W / ${report.lossCount}L) · ${String.format("%.1f", report.winRatePct)}% win rate",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Text(
                    text = FormatUtils.formatInr(report.netPnl, showSign = true),
                    style = NumericLarge,
                    color = if (positive) EmeraldProfit else CoralLoss
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricStatBlock("GROSS", FormatUtils.formatInr(report.grossPnl, true))
                MetricStatBlock("TAXES/BROK", "₹${FormatUtils.formatPrice(report.totalCharges)}", AlchemistGold)
                MetricStatBlock("MAX DD", "${String.format("%.2f", report.maxDrawdownPct)}%", CoralLoss)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SlateElevated, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("AI DESK REVIEW", style = MaterialTheme.typography.labelSmall, color = EmeraldProfit)
                Text(report.aiCommentary, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(
                    label = if (report.whatsappSent) "SENT TO WHATSAPP" else "READY TO SHARE",
                    color = if (report.whatsappSent) WhatsAppGreen else AlchemistGold
                )
                OutlinedButton(
                    onClick = onShareWhatsApp,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("share_eod_${report.id}")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = WhatsAppGreen, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Send Report", color = WhatsAppGreen)
                }
            }
        }
    }
}
