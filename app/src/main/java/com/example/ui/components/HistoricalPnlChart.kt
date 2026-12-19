package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.FormatUtils
import com.example.domain.HistoricalPnlReport
import com.example.domain.IndexPerformanceSummary
import com.example.domain.IndexPnlBucket
import com.example.domain.PnlChartMode
import com.example.domain.PnlDataSource
import com.example.domain.PnlGranularity
import com.example.ui.theme.AlchemistGold
import com.example.ui.theme.CoralLoss
import com.example.ui.theme.CyanInfo
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.NumericLarge
import com.example.ui.theme.NumericMedium
import com.example.ui.theme.NumericSmall
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateHighest
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WhatsAppGreen
import java.util.Locale
import kotlin.math.abs

fun indexSeriesColor(symbol: String): Color = when (symbol.uppercase(Locale.US)) {
    "NIFTY" -> EmeraldProfit
    "BANKNIFTY" -> AlchemistGold
    "FINNIFTY" -> CyanInfo
    "MIDCPNIFTY" -> CoralLoss
    "SENSEX" -> WhatsAppGreen
    else -> TextSecondary
}

@Composable
fun HistoricalPnlAnalyticsPanel(
    report: HistoricalPnlReport,
    source: PnlDataSource,
    granularity: PnlGranularity,
    chartMode: PnlChartMode,
    selectedIndices: Set<String>,
    onSelectSource: (PnlDataSource) -> Unit,
    onSelectGranularity: (PnlGranularity) -> Unit,
    onSelectChartMode: (PnlChartMode) -> Unit,
    onToggleIndex: (String?) -> Unit,
    onShareWhatsApp: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeBucketIdx by remember(report.buckets, granularity, source, selectedIndices) {
        mutableStateOf<Int?>(report.buckets.lastIndex.takeIf { it >= 0 })
    }

    val animTarget = if (report.buckets.isEmpty()) 0f else 1f
    var revealKey by remember(granularity, source, chartMode, selectedIndices) { mutableStateOf(0f) }
    LaunchedEffect(granularity, source, chartMode, selectedIndices, report.buckets.size) {
        revealKey = 0f
        revealKey = animTarget
    }
    val progress by animateFloatAsState(
        targetValue = revealKey,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "pnlChartReveal"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Controls Card
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = EmeraldProfit.copy(alpha = 0.30f)
        ) {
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
                        Text(
                            text = "Historical P&L by Index",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = report.sourceCaption,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                    StatusPill(
                        label = if (source == PnlDataSource.LEDGER) "ACTUAL" else "REPLAY",
                        color = if (source == PnlDataSource.LEDGER) EmeraldProfit else AlchemistGold
                    )
                }

                // Data source segmented switch
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    PnlDataSource.entries.forEachIndexed { idx, s ->
                        SegmentedButton(
                            selected = source == s,
                            onClick = { onSelectSource(s) },
                            shape = SegmentedButtonDefaults.itemShape(idx, PnlDataSource.entries.size),
                            modifier = Modifier.testTag("pnl_source_${s.name.lowercase(Locale.US)}")
                        ) {
                            Text(s.label, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                // Granularity + Chart Style row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                        PnlGranularity.entries.forEachIndexed { idx, g ->
                            SegmentedButton(
                                selected = granularity == g,
                                onClick = { onSelectGranularity(g) },
                                shape = SegmentedButtonDefaults.itemShape(idx, PnlGranularity.entries.size),
                                modifier = Modifier.testTag("pnl_granularity_${g.name.lowercase(Locale.US)}")
                            ) {
                                Text(g.label, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(SlateElevated)
                            .border(1.dp, SlateOutline, RoundedCornerShape(10.dp))
                    ) {
                        IconButton(
                            onClick = { onSelectChartMode(PnlChartMode.BAR) },
                            modifier = Modifier
                                .background(if (chartMode == PnlChartMode.BAR) EmeraldContainer else Color.Transparent)
                                .testTag("pnl_mode_bar")
                        ) {
                            Icon(
                                imageVector = Icons.Default.BarChart,
                                contentDescription = "Stacked bar chart",
                                tint = if (chartMode == PnlChartMode.BAR) EmeraldProfit else TextMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { onSelectChartMode(PnlChartMode.CUMULATIVE) },
                            modifier = Modifier
                                .background(if (chartMode == PnlChartMode.CUMULATIVE) EmeraldContainer else Color.Transparent)
                                .testTag("pnl_mode_area")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ShowChart,
                                contentDescription = "Cumulative area curve",
                                tint = if (chartMode == PnlChartMode.CUMULATIVE) EmeraldProfit else TextMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Index Filter Chips
                if (report.availableIndices.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = selectedIndices.isEmpty(),
                                onClick = { onToggleIndex(null) },
                                label = { Text("ALL", style = MaterialTheme.typography.labelMedium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = EmeraldContainer,
                                    selectedLabelColor = EmeraldProfit
                                ),
                                modifier = Modifier.testTag("pnl_index_filter_ALL")
                            )
                        }
                        items(report.availableIndices) { idx ->
                            val dotColor = indexSeriesColor(idx)
                            val isSelected = idx in selectedIndices
                            FilterChip(
                                selected = isSelected,
                                onClick = { onToggleIndex(idx) },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                    )
                                },
                                label = { Text(idx, style = MaterialTheme.typography.labelMedium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = dotColor.copy(alpha = 0.16f),
                                    selectedLabelColor = dotColor
                                ),
                                modifier = Modifier.testTag("pnl_index_filter_$idx")
                            )
                        }
                    }
                }

                // Summary KPI strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SlateElevated)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val netPos = report.totalNetPnl >= 0
                    MetricStatBlock(
                        label = "NET P&L",
                        value = FormatUtils.formatInrCompact(report.totalNetPnl, showSign = true),
                        valueColor = if (netPos) EmeraldProfit else CoralLoss
                    )
                    MetricStatBlock(
                        label = "BEST ${if (granularity == PnlGranularity.WEEKLY) "WK" else "MO"}",
                        value = if (report.bestPeriodLabel != null) FormatUtils.formatInrCompact(report.bestPeriodPnl, true) else "—",
                        valueColor = EmeraldProfit
                    )
                    MetricStatBlock(
                        label = "WORST",
                        value = if (report.worstPeriodLabel != null) FormatUtils.formatInrCompact(report.worstPeriodPnl, true) else "—",
                        valueColor = if (report.worstPeriodPnl < 0) CoralLoss else TextSecondary
                    )
                    MetricStatBlock(
                        label = "WIN %",
                        value = if (report.buckets.isNotEmpty()) "${String.format(Locale.US, "%.0f", report.profitablePeriodPct)}%" else "—",
                        valueColor = AlchemistGold
                    )
                }

                // Chart area or empty state
                if (report.buckets.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SlateElevated.copy(alpha = 0.6f))
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.BarChart, contentDescription = null, tint = TextMuted, modifier = Modifier.size(30.dp))
                        Text("No Trades in Selected Filter", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text(
                            text = if (source == PnlDataSource.LEDGER) {
                                "Execute trades in Paper or Live mode to plot your actual history, or switch to '1Y Replay' to explore multi-index historical curves."
                            } else {
                                "Try selecting 'ALL' indices to inspect the historical benchmark."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                } else {
                    // Interactive Scrub / Tap Tooltip Header
                    val activeBucket = activeBucketIdx?.let { report.buckets.getOrNull(it) }
                    AnimatedVisibility(visible = activeBucket != null) {
                        if (activeBucket != null) {
                            InteractiveTooltipCard(
                                bucket = activeBucket,
                                activeIndices = selectedIndices,
                                granularity = granularity,
                                onDismiss = { activeBucketIdx = null }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.TouchApp, contentDescription = null, tint = TextMuted, modifier = Modifier.size(14.dp))
                            Text(
                                text = "Tap or drag across chart to inspect ${granularity.label.lowercase(Locale.US)} breakdown",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                        Text(
                            text = "${report.buckets.size} ${if (granularity == PnlGranularity.WEEKLY) "wks" else "mos"}",
                            style = NumericSmall,
                            color = TextSecondary
                        )
                    }

                    if (chartMode == PnlChartMode.BAR) {
                        StackedIndexBarChart(
                            buckets = report.buckets,
                            seriesIndices = if (selectedIndices.isEmpty()) report.availableIndices else selectedIndices.toList(),
                            activeIndex = activeBucketIdx,
                            revealProgress = progress,
                            onSelectBucket = { activeBucketIdx = it }
                        )
                    } else {
                        MultiIndexAreaChart(
                            buckets = report.buckets,
                            seriesIndices = if (selectedIndices.isEmpty()) report.availableIndices else selectedIndices.toList(),
                            activeIndex = activeBucketIdx,
                            revealProgress = progress,
                            onSelectBucket = { activeBucketIdx = it }
                        )
                    }

                    // Legend strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val legendItems = if (selectedIndices.isEmpty()) report.availableIndices else selectedIndices.toList()
                        legendItems.forEach { idx ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(indexSeriesColor(idx))
                                )
                                Text(idx, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                        }
                        if (chartMode == PnlChartMode.CUMULATIVE && legendItems.size > 1) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(12.dp)
                                        .height(2.5.dp)
                                        .background(TextPrimary)
                                )
                                Text("TOTAL", style = MaterialTheme.typography.labelSmall, color = TextPrimary)
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onShareWhatsApp,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("share_pnl_analytics_whatsapp")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, tint = WhatsAppGreen, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share ${granularity.label} P&L Breakdown on WhatsApp", color = WhatsAppGreen)
                    }
                }
            }
        }

        // Index Breakdown Table Card
        if (report.summaries.isNotEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Performance Breakdown by Index",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    report.summaries.forEachIndexed { idx, summary ->
                        if (idx > 0) {
                            HorizontalDivider(color = SlateOutline.copy(alpha = 0.55f))
                        }
                        IndexSummaryRow(
                            summary = summary,
                            highlighted = selectedIndices.isEmpty() || summary.indexSymbol in selectedIndices,
                            onClick = { onToggleIndex(summary.indexSymbol) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InteractiveTooltipCard(
    bucket: IndexPnlBucket,
    activeIndices: Set<String>,
    granularity: PnlGranularity,
    onDismiss: () -> Unit
) {
    val total = bucket.totalPnl(activeIndices)
    val positive = total >= 0
    val shownEntries = if (activeIndices.isEmpty()) bucket.byIndex.entries.toList()
    else bucket.byIndex.entries.filter { it.key in activeIndices }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SlateHighest)
            .border(1.dp, (if (positive) EmeraldProfit else CoralLoss).copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${if (granularity == PnlGranularity.WEEKLY) "Week of" else "Month"} ${bucket.label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                Text(
                    text = "${FormatUtils.formatInr(total, showSign = true)}  ·  ${bucket.totalTrades(activeIndices)} trades",
                    style = NumericMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (positive) EmeraldProfit else CoralLoss
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dismiss_pnl_tooltip")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Clear tooltip selection",
                    tint = TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        if (shownEntries.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                shownEntries.forEach { (idx, pnl) ->
                    val count = bucket.tradeCountByIndex[idx] ?: 0
                    val dotColor = indexSeriesColor(idx)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Text(
                            text = "$idx ${FormatUtils.formatInrCompact(pnl, true)} (${count}T)",
                            style = NumericSmall,
                            color = if (pnl >= 0) TextPrimary else CoralLoss
                        )
                    }
                }
            }
        }
        Text(
            text = "Charges/STT: ₹${FormatUtils.formatPrice(bucket.charges)} · Cumul: ${FormatUtils.formatInrCompact(bucket.cumulativeFor(activeIndices), true)}",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )
    }
}

@Composable
private fun StackedIndexBarChart(
    buckets: List<IndexPnlBucket>,
    seriesIndices: List<String>,
    activeIndex: Int?,
    revealProgress: Float,
    onSelectBucket: (Int) -> Unit
) {
    val activeSet = seriesIndices.toSet()
    val maxPos = buckets.maxOfOrNull { b ->
        b.byIndex.filterKeys { it in activeSet }.values.filter { it > 0 }.sum()
    }?.coerceAtLeast(0.0) ?: 0.0
    val maxNeg = buckets.maxOfOrNull { b ->
        b.byIndex.filterKeys { it in activeSet }.values.filter { it < 0 }.sumOf { abs(it) }
    }?.coerceAtLeast(0.0) ?: 0.0
    val scaleMax = maxOf(maxPos, maxNeg, 500.0)

    val gridColor = SlateOutline.copy(alpha = 0.5f)
    val zeroColor = TextMuted.copy(alpha = 0.7f)
    val highlightBand = CyanInfo.copy(alpha = 0.11f)
    val cursorColor = CyanInfo.copy(alpha = 0.6f)

    Column(modifier = Modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(196.dp)
                .testTag("pnl_stacked_bar_canvas")
                .pointerInput(buckets.size) {
                    detectTapGestures { offset ->
                        if (buckets.isNotEmpty()) {
                            val idx = ((offset.x / size.width) * buckets.size).toInt().coerceIn(0, buckets.lastIndex)
                            onSelectBucket(idx)
                        }
                    }
                }
                .pointerInput(buckets.size) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        if (buckets.isNotEmpty()) {
                            val idx = ((change.position.x / size.width) * buckets.size).toInt().coerceIn(0, buckets.lastIndex)
                            onSelectBucket(idx)
                        }
                    }
                }
        ) {
            if (buckets.isEmpty()) return@Canvas
            val padY = 12.dp.toPx()
            val usableH = size.height - padY * 2f
            val posFrac = if (maxPos + maxNeg <= 0.0) 0.5f else (scaleMax / (scaleMax * 2.0)).toFloat()
            val zeroY = padY + usableH * posFrac
            val maxBarH = (usableH / 2f) - 4.dp.toPx()

            // Horizontal dashed gridlines
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            for (step in listOf(-1f, -0.5f, 0.5f, 1f)) {
                val y = zeroY - step * maxBarH
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dash
                )
            }

            // Active reference band
            val slotW = size.width / buckets.size.coerceAtLeast(1)
            if (activeIndex != null && activeIndex in buckets.indices) {
                val left = activeIndex * slotW
                drawRect(
                    color = highlightBand,
                    topLeft = Offset(left, 0f),
                    size = Size(slotW, size.height)
                )
                val cx = left + slotW / 2f
                drawLine(
                    color = cursorColor,
                    start = Offset(cx, 0f),
                    end = Offset(cx, size.height),
                    strokeWidth = 1.2.dp.toPx(),
                    pathEffect = dash
                )
            }

            // Zero baseline
            drawLine(
                color = zeroColor,
                start = Offset(0f, zeroY),
                end = Offset(size.width, zeroY),
                strokeWidth = 1.4.dp.toPx()
            )

            // Draw stacked positive & negative bars per bucket
            val barW = (slotW * 0.62f).coerceIn(6.dp.toPx(), 30.dp.toPx())
            buckets.forEachIndexed { idx, bucket ->
                val centerX = idx * slotW + slotW / 2f
                val alpha = if (activeIndex == null || activeIndex == idx) 1f else 0.42f
                var posCursor = zeroY
                var negCursor = zeroY

                seriesIndices.forEach { sym ->
                    val v = bucket.byIndex[sym] ?: 0.0
                    if (abs(v) < 0.01) return@forEach
                    val h = ((abs(v) / scaleMax) * maxBarH * revealProgress).toFloat().coerceAtLeast(2.dp.toPx())
                    val color = indexSeriesColor(sym).copy(alpha = alpha)
                    if (v > 0) {
                        val top = posCursor - h
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(centerX - barW / 2f, top),
                            size = Size(barW, h),
                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                        )
                        posCursor = top - 1.5.dp.toPx()
                    } else {
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(centerX - barW / 2f, negCursor),
                            size = Size(barW, h),
                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                        )
                        negCursor += h + 1.5.dp.toPx()
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        XAxisLabelsRow(buckets = buckets)
    }
}

@Composable
private fun MultiIndexAreaChart(
    buckets: List<IndexPnlBucket>,
    seriesIndices: List<String>,
    activeIndex: Int?,
    revealProgress: Float,
    onSelectBucket: (Int) -> Unit
) {
    val activeSet = seriesIndices.toSet()
    val totalSeries = buckets.map { it.cumulativeFor(activeSet) }
    val allVals = buildList {
        add(0.0)
        addAll(totalSeries)
        seriesIndices.forEach { sym ->
            buckets.forEach { b -> add(b.cumulativeByIndex[sym] ?: 0.0) }
        }
    }
    val minVal = allVals.minOrNull() ?: 0.0
    val maxVal = allVals.maxOrNull() ?: 100.0
    val range = (maxVal - minVal).coerceAtLeast(500.0)
    val endingTotal = totalSeries.lastOrNull() ?: 0.0
    val totalColor = if (endingTotal >= 0) EmeraldProfit else CoralLoss

    val gridColor = SlateOutline.copy(alpha = 0.5f)
    val zeroColor = AlchemistGold.copy(alpha = 0.65f)
    val cursorColor = CyanInfo.copy(alpha = 0.8f)

    Column(modifier = Modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(196.dp)
                .testTag("pnl_area_canvas")
                .pointerInput(buckets.size) {
                    detectTapGestures { offset ->
                        if (buckets.isNotEmpty()) {
                            val idx = if (buckets.size == 1) 0
                            else ((offset.x / size.width) * (buckets.size - 1) + 0.5f).toInt().coerceIn(0, buckets.lastIndex)
                            onSelectBucket(idx)
                        }
                    }
                }
                .pointerInput(buckets.size) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        if (buckets.isNotEmpty()) {
                            val idx = if (buckets.size == 1) 0
                            else ((change.position.x / size.width) * (buckets.size - 1) + 0.5f).toInt().coerceIn(0, buckets.lastIndex)
                            onSelectBucket(idx)
                        }
                    }
                }
        ) {
            if (buckets.isEmpty()) return@Canvas
            val padY = 14.dp.toPx()
            val drawH = size.height - padY * 2f
            fun yOf(value: Double): Float {
                val norm = ((value - minVal) / range).toFloat().coerceIn(0f, 1f)
                return padY + drawH * (1f - norm)
            }
            fun xOf(idx: Int): Float = if (buckets.size == 1) size.width / 2f else (idx.toFloat() / (buckets.lastIndex)) * size.width

            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            for (g in 0..3) {
                val y = padY + (drawH / 3f) * g
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dash
                )
            }

            // ₹0 dashed reference line
            val zeroY = yOf(0.0)
            drawLine(
                color = zeroColor,
                start = Offset(0f, zeroY),
                end = Offset(size.width, zeroY),
                strokeWidth = 1.2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            )

            val visibleCount = ((buckets.size - 1) * revealProgress).toInt().coerceIn(0, buckets.lastIndex)

            // Total portfolio area fill & line (when >1 index or single)
            val totalLine = Path()
            val totalFill = Path()
            for (i in 0..visibleCount) {
                val x = xOf(i)
                val y = yOf(totalSeries[i])
                if (i == 0) {
                    totalLine.moveTo(x, y)
                    totalFill.moveTo(x, zeroY)
                    totalFill.lineTo(x, y)
                } else {
                    totalLine.lineTo(x, y)
                    totalFill.lineTo(x, y)
                }
            }
            if (visibleCount >= 1) {
                totalFill.lineTo(xOf(visibleCount), zeroY)
                totalFill.close()
                drawPath(
                    path = totalFill,
                    brush = Brush.verticalGradient(
                        colors = listOf(totalColor.copy(alpha = 0.24f), Color.Transparent)
                    )
                )
            }

            // Individual index lines
            if (seriesIndices.size > 1) {
                seriesIndices.forEach { sym ->
                    val symColor = indexSeriesColor(sym)
                    val path = Path()
                    for (i in 0..visibleCount) {
                        val x = xOf(i)
                        val y = yOf(buckets[i].cumulativeByIndex[sym] ?: 0.0)
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    if (visibleCount >= 1) {
                        drawPath(
                            path = path,
                            color = symColor.copy(alpha = 0.85f),
                            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    } else {
                        drawCircle(color = symColor, radius = 4.dp.toPx(), center = Offset(xOf(0), yOf(buckets[0].cumulativeByIndex[sym] ?: 0.0)))
                    }
                }
            }

            // Main total line on top
            if (visibleCount >= 1) {
                drawPath(
                    path = totalLine,
                    color = if (seriesIndices.size > 1) TextPrimary else totalColor,
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            } else {
                drawCircle(color = totalColor, radius = 5.dp.toPx(), center = Offset(xOf(0), yOf(totalSeries[0])))
            }

            // Active scrub crosshair & glowing dots
            if (activeIndex != null && activeIndex in buckets.indices) {
                val ax = xOf(activeIndex)
                drawLine(
                    color = cursorColor,
                    start = Offset(ax, 0f),
                    end = Offset(ax, size.height),
                    strokeWidth = 1.3.dp.toPx(),
                    pathEffect = dash
                )
                if (seriesIndices.size > 1) {
                    seriesIndices.forEach { sym ->
                        val ay = yOf(buckets[activeIndex].cumulativeByIndex[sym] ?: 0.0)
                        drawCircle(color = indexSeriesColor(sym), radius = 4.dp.toPx(), center = Offset(ax, ay))
                    }
                }
                val totalAy = yOf(totalSeries[activeIndex])
                drawCircle(color = totalColor.copy(alpha = 0.28f), radius = 9.dp.toPx(), center = Offset(ax, totalAy))
                drawCircle(color = totalColor, radius = 4.5.dp.toPx(), center = Offset(ax, totalAy))
                drawCircle(color = ObsidianVoid, radius = 2.dp.toPx(), center = Offset(ax, totalAy))
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        XAxisLabelsRow(buckets = buckets)
    }
}

@Composable
private fun XAxisLabelsRow(buckets: List<IndexPnlBucket>) {
    val shown = when {
        buckets.size <= 5 -> buckets
        buckets.size <= 8 -> listOf(buckets.first(), buckets[buckets.size / 3], buckets[(buckets.size * 2) / 3], buckets.last())
        else -> listOf(buckets.first(), buckets[buckets.size / 3], buckets[(buckets.size * 2) / 3], buckets.last())
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        shown.forEach { b ->
            Text(
                text = b.label,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }
    }
}

@Composable
private fun IndexSummaryRow(
    summary: IndexPerformanceSummary,
    highlighted: Boolean,
    onClick: () -> Unit
) {
    val accent = indexSeriesColor(summary.indexSymbol)
    val positive = summary.netPnl >= 0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp)
            .testTag("pnl_summary_row_${summary.indexSymbol}"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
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
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = if (highlighted) 1f else 0.35f))
                )
                Column {
                    Text(
                        text = summary.indexSymbol,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (highlighted) TextPrimary else TextMuted
                    )
                    Text(
                        text = "${summary.trades} trades · ${String.format(Locale.US, "%.1f", summary.winRatePct)}% win rate · Chg ₹${FormatUtils.formatPrice(summary.charges)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }
            Text(
                text = FormatUtils.formatInr(summary.netPnl, showSign = true),
                style = NumericLarge,
                color = (if (positive) EmeraldProfit else CoralLoss).copy(alpha = if (highlighted) 1f else 0.45f)
            )
        }
        // Contribution bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(SlateOutline.copy(alpha = 0.4f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth((summary.absSharePct / 100.0).toFloat().coerceIn(0.03f, 1f))
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(accent.copy(alpha = if (highlighted) 0.9f else 0.3f))
            )
        }
    }
}
