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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Layers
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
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
import com.example.domain.DrawdownAnalysisReport
import com.example.domain.DrawdownIndexFilter
import com.example.domain.DrawdownTimeframe
import com.example.domain.EquityDrawdownPoint
import com.example.domain.FormatUtils
import com.example.domain.PnlDataSource
import com.example.ui.theme.AlchemistGold
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralLoss
import com.example.ui.theme.CyanInfo
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.NumericMedium
import com.example.ui.theme.NumericSmall
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateHighest
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.abs

/**
 * Native Compose dual-pane synchronized P&L and Underwater Drawdown analytics chart
 * with tap/drag crosshair scrubbing, high-water mark envelope, and shaded drawdown gaps.
 */
@Composable
fun DashboardDrawdownCard(
    report: DrawdownAnalysisReport,
    source: PnlDataSource,
    timeframe: DrawdownTimeframe,
    indexFilter: DrawdownIndexFilter,
    showHighWaterMark: Boolean,
    onSelectSource: (PnlDataSource) -> Unit,
    onSelectTimeframe: (DrawdownTimeframe) -> Unit,
    onSelectIndexFilter: (DrawdownIndexFilter) -> Unit,
    onToggleHighWaterMark: () -> Unit,
    onOpenFullPnlCharts: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeIdx by remember(report.points.size, source, timeframe, indexFilter) {
        mutableStateOf<Int?>(report.points.lastIndex.takeIf { it >= 0 })
    }

    var animTarget by remember(source, timeframe, indexFilter, report.points.size) { mutableStateOf(0f) }
    LaunchedEffect(source, timeframe, indexFilter, report.points.size) {
        animTarget = 0f
        animTarget = if (report.points.isEmpty()) 0f else 1f
    }
    val revealProgress by animateFloatAsState(
        targetValue = animTarget,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "dashboardDrawdownReveal"
    )

    val netPositive = report.netPnl >= 0.0
    val accentBorder = if (report.points.isEmpty()) {
        SlateOutline
    } else if (netPositive) {
        EmeraldProfit.copy(alpha = 0.32f)
    } else {
        CoralLoss.copy(alpha = 0.35f)
    }

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("dashboard_drawdown_card"),
        borderColor = accentBorder
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Title Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "P&L & Drawdown",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        StatusPill(
                            label = if (report.isSimulated) "SIMULATED" else "ACTUAL",
                            color = if (report.isSimulated) AlchemistGold else EmeraldProfit
                        )
                    }
                    Text(
                        text = report.caption,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                TextButton(
                    onClick = onOpenFullPnlCharts,
                    modifier = Modifier.testTag("open_full_pnl_charts_button")
                ) {
                    Text("Charts", color = CyanInfo, style = MaterialTheme.typography.labelLarge)
                }
            }

            // Data source switch
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                PnlDataSource.entries.forEachIndexed { idx, s ->
                    SegmentedButton(
                        selected = source == s,
                        onClick = { onSelectSource(s) },
                        shape = SegmentedButtonDefaults.itemShape(idx, PnlDataSource.entries.size),
                        modifier = Modifier.testTag("dash_dd_source_${s.name.lowercase(Locale.US)}")
                    ) {
                        Text(
                            text = if (s == PnlDataSource.LEDGER) "My Ledger" else "Hist. Replay",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            // Timeframe + Index filter chips + Peak HWM toggle
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(DrawdownTimeframe.entries) { tf ->
                    FilterChip(
                        selected = timeframe == tf,
                        onClick = { onSelectTimeframe(tf) },
                        label = { Text(tf.label, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldContainer,
                            selectedLabelColor = EmeraldProfit
                        ),
                        modifier = Modifier.testTag("dash_dd_tf_${tf.label}")
                    )
                }
                item {
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(22.dp)
                            .background(SlateOutline)
                    )
                }
                items(DrawdownIndexFilter.entries) { filter ->
                    val dotColor = when (filter) {
                        DrawdownIndexFilter.ALL -> CyanInfo
                        DrawdownIndexFilter.NIFTY -> EmeraldProfit
                        DrawdownIndexFilter.BANKNIFTY -> AlchemistGold
                    }
                    FilterChip(
                        selected = indexFilter == filter,
                        onClick = { onSelectIndexFilter(filter) },
                        leadingIcon = if (filter != DrawdownIndexFilter.ALL) {
                            {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                            }
                        } else null,
                        label = { Text(filter.label, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = dotColor.copy(alpha = 0.16f),
                            selectedLabelColor = dotColor
                        ),
                        modifier = Modifier.testTag("dash_dd_idx_${filter.label}")
                    )
                }
                item {
                    FilterChip(
                        selected = showHighWaterMark,
                        onClick = onToggleHighWaterMark,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Layers,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = if (showHighWaterMark) AlchemistGold else TextMuted
                            )
                        },
                        label = { Text("Peak", style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AlchemistGold.copy(alpha = 0.16f),
                            selectedLabelColor = AlchemistGold
                        ),
                        modifier = Modifier.testTag("dash_dd_toggle_hwm")
                    )
                }
            }

            if (report.points.size < 2) {
                EmptyDrawdownState(
                    source = source,
                    onSwitchToReplay = { onSelectSource(PnlDataSource.BENCHMARK_REPLAY) }
                )
            } else {
                // KPI Risk Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SlateElevated)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MetricStatBlock(
                        label = "NET P&L",
                        value = FormatUtils.formatInrCompact(report.netPnl, showSign = true),
                        valueColor = if (netPositive) EmeraldProfit else CoralLoss
                    )
                    MetricStatBlock(
                        label = "MAX DD",
                        value = String.format(Locale.US, "%.1f%%", report.maxDrawdownPct),
                        valueColor = if (report.maxDrawdownPct < -0.05) CoralLoss else TextSecondary
                    )
                    MetricStatBlock(
                        label = "CURR DD",
                        value = String.format(Locale.US, "%.1f%%", report.currentDrawdownPct),
                        valueColor = if (report.currentDrawdownPct < -0.05) AlchemistGold else EmeraldProfit
                    )
                    MetricStatBlock(
                        label = "RECOVERY",
                        value = String.format(Locale.US, "%.2fx", report.recoveryFactor),
                        valueColor = CyanInfo
                    )
                }

                // Active Crosshair Tooltip Banner
                val activePoint = activeIdx?.let { report.points.getOrNull(it) }
                AnimatedVisibility(visible = activePoint != null) {
                    if (activePoint != null) {
                        DrawdownScrubTooltip(
                            point = activePoint,
                            isSimulated = report.isSimulated,
                            onDismiss = { activeIdx = null }
                        )
                    }
                }

                // Interactive Dual-Pane Synchronized Charts
                SynchronizedPnlDrawdownCanvas(
                    points = report.points,
                    maxDrawdownPct = report.maxDrawdownPct,
                    maxDrawdownPointIndex = report.maxDrawdownPointIndex,
                    showHighWaterMark = showHighWaterMark,
                    activeIndex = activeIdx,
                    revealProgress = revealProgress,
                    onSelectIndex = { activeIdx = it }
                )

                // Footer Risk Ratios & Legend
                HorizontalDivider(color = SlateOutline.copy(alpha = 0.55f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LegendSwatch(
                            color = if (netPositive) EmeraldProfit else CoralLoss,
                            label = "P&L"
                        )
                        if (showHighWaterMark) {
                            LegendSwatch(color = AlchemistGold, label = "Peak")
                        }
                        LegendSwatch(color = CoralLoss, label = "DD %")
                    }
                    Text(
                        text = "PF ${String.format(Locale.US, "%.2f", report.profitFactor)} · SR ${String.format(Locale.US, "%.2f", report.sharpeProxy)} · UW ${report.maxUnderwaterPeriods}d",
                        style = NumericSmall,
                        color = TextSecondary
                    )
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
                        Icon(
                            imageVector = Icons.Default.TouchApp,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Tap or drag either pane for synchronized crosshair",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                    Text(
                        text = "${report.totalTrades} trades",
                        style = NumericSmall,
                        color = TextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyDrawdownState(
    source: PnlDataSource,
    onSwitchToReplay: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SlateElevated.copy(alpha = 0.65f))
            .border(1.dp, SlateOutline.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ShowChart,
            contentDescription = null,
            tint = TextMuted,
            modifier = Modifier.size(28.dp)
        )
        Text(
            text = if (source == PnlDataSource.LEDGER) {
                "No Ledger Curves Yet"
            } else {
                "Insufficient Sessions"
            },
            style = MaterialTheme.typography.titleSmall,
            color = TextPrimary
        )
        Text(
            text = if (source == PnlDataSource.LEDGER) {
                "Execute options trades to chart your real equity curve and underwater drawdown, or preview the simulated historical replay."
            } else {
                "Try expanding the timeframe window or selecting ALL indices."
            },
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
        if (source == PnlDataSource.LEDGER) {
            Spacer(modifier = Modifier.height(2.dp))
            OutlinedButton(
                onClick = onSwitchToReplay,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("empty_dd_preview_replay_button")
            ) {
                Text("Preview Simulated Replay", color = AlchemistGold)
            }
        }
    }
}

@Composable
private fun DrawdownScrubTooltip(
    point: EquityDrawdownPoint,
    isSimulated: Boolean,
    onDismiss: () -> Unit
) {
    val positive = point.cumulativePnl >= 0.0
    val periodPos = point.periodPnl >= 0.0
    val inDrawdown = point.drawdownInr < -0.01

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SlateHighest)
            .border(
                width = 1.dp,
                color = (if (inDrawdown) CoralLoss else EmeraldProfit).copy(alpha = 0.45f),
                shape = RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${point.dateKey} (${point.label})${if (isSimulated) " · Replay" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Text(
                    text = "${FormatUtils.formatInr(point.cumulativePnl, showSign = true)}  (${FormatUtils.formatInrCompact(point.periodPnl, true)} day)",
                    style = NumericMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (positive) EmeraldProfit else CoralLoss
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dismiss_dash_dd_tooltip")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Clear crosshair",
                    tint = TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Peak ${FormatUtils.formatInrCompact(point.highWaterMarkPnl, true)}",
                style = NumericSmall,
                color = AlchemistGold
            )
            Text(
                text = "DD ${String.format(Locale.US, "%.2f", point.drawdownPct)}% (${FormatUtils.formatInrCompact(point.drawdownInr, true)})",
                style = NumericSmall,
                color = if (inDrawdown) CoralLoss else EmeraldProfit
            )
            Text(
                text = "${point.tradeCount}T",
                style = NumericSmall,
                color = if (periodPos) TextSecondary else CoralLoss.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
private fun SynchronizedPnlDrawdownCanvas(
    points: List<EquityDrawdownPoint>,
    maxDrawdownPct: Double,
    maxDrawdownPointIndex: Int?,
    showHighWaterMark: Boolean,
    activeIndex: Int?,
    revealProgress: Float,
    onSelectIndex: (Int) -> Unit
) {
    val allEquity = buildList {
        add(0.0)
        points.forEach {
            add(it.cumulativePnl)
            if (showHighWaterMark) add(it.highWaterMarkPnl)
        }
    }
    val minPnl = allEquity.minOrNull() ?: 0.0
    val maxPnl = allEquity.maxOrNull() ?: 1000.0
    val pnlRange = (maxPnl - minPnl).coerceAtLeast(500.0)
    val endingPnl = points.lastOrNull()?.cumulativePnl ?: 0.0
    val lineColor = if (endingPnl >= 0.0) EmeraldProfit else CoralLoss
    val worstDd = minOf(maxDrawdownPct, -1.0)

    val gridColor = SlateOutline.copy(alpha = 0.45f)
    val zeroColor = AlchemistGold.copy(alpha = 0.65f)
    val cursorColor = CyanInfo.copy(alpha = 0.85f)
    val ddFillColor = CoralLoss.copy(alpha = 0.16f)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Upper Pane: Cumulative P&L & High-Water Mark
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(156.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Crisp Compose Y-axis labels
            Column(
                modifier = Modifier
                    .width(50.dp)
                    .fillMaxHeight()
                    .padding(vertical = 8.dp, horizontal = 2.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = FormatUtils.formatInrCompact(maxPnl),
                    style = NumericSmall,
                    color = TextMuted
                )
                Text(
                    text = FormatUtils.formatInrCompact((maxPnl + minPnl) / 2.0),
                    style = NumericSmall,
                    color = TextMuted
                )
                Text(
                    text = FormatUtils.formatInrCompact(minPnl),
                    style = NumericSmall,
                    color = TextMuted
                )
            }

            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("dash_pnl_curve_canvas")
                    .pointerInput(points.size) {
                        detectTapGestures { offset ->
                            val idx = if (points.size <= 1) 0
                            else ((offset.x / size.width) * (points.size - 1) + 0.5f)
                                .toInt()
                                .coerceIn(0, points.lastIndex)
                            onSelectIndex(idx)
                        }
                    }
                    .pointerInput(points.size) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            val idx = if (points.size <= 1) 0
                            else ((change.position.x / size.width) * (points.size - 1) + 0.5f)
                                .toInt()
                                .coerceIn(0, points.lastIndex)
                            onSelectIndex(idx)
                        }
                    }
            ) {
                if (points.size < 2) return@Canvas
                val padY = 12.dp.toPx()
                val drawH = size.height - padY * 2f
                fun xOf(i: Int): Float = (i.toFloat() / points.lastIndex) * size.width
                fun yOf(v: Double): Float {
                    val norm = ((v - minPnl) / pnlRange).toFloat().coerceIn(0f, 1f)
                    return padY + drawH * (1f - norm)
                }

                val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                for (g in 0..2) {
                    val y = padY + (drawH / 2f) * g
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dash
                    )
                }

                // ₹0 baseline
                val zeroY = yOf(0.0)
                drawLine(
                    color = zeroColor,
                    start = Offset(0f, zeroY),
                    end = Offset(size.width, zeroY),
                    strokeWidth = 1.2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f), 0f)
                )

                val visibleLast = ((points.size - 1) * revealProgress).toInt().coerceIn(1, points.lastIndex)

                val equityPath = Path()
                val equityFill = Path()
                val hwmPath = Path()
                val gapFill = Path()

                for (i in 0..visibleLast) {
                    val pt = points[i]
                    val x = xOf(i)
                    val yEq = yOf(pt.cumulativePnl)
                    val yHwm = yOf(pt.highWaterMarkPnl)
                    if (i == 0) {
                        equityPath.moveTo(x, yEq)
                        equityFill.moveTo(x, zeroY)
                        equityFill.lineTo(x, yEq)
                        hwmPath.moveTo(x, yHwm)
                        gapFill.moveTo(x, yHwm)
                    } else {
                        equityPath.lineTo(x, yEq)
                        equityFill.lineTo(x, yEq)
                        hwmPath.lineTo(x, yHwm)
                        gapFill.lineTo(x, yHwm)
                    }
                }
                equityFill.lineTo(xOf(visibleLast), zeroY)
                equityFill.close()

                // Close gap polygon back along equity curve to shade underwater loss vs peak
                if (showHighWaterMark) {
                    for (i in visibleLast downTo 0) {
                        gapFill.lineTo(xOf(i), yOf(points[i].cumulativePnl))
                    }
                    gapFill.close()
                    drawPath(path = gapFill, color = ddFillColor)
                }

                drawPath(
                    path = equityFill,
                    brush = Brush.verticalGradient(
                        colors = listOf(lineColor.copy(alpha = 0.25f), Color.Transparent)
                    )
                )

                if (showHighWaterMark) {
                    drawPath(
                        path = hwmPath,
                        color = AlchemistGold.copy(alpha = 0.8f),
                        style = Stroke(
                            width = 1.4.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
                            cap = StrokeCap.Round
                        )
                    )
                }

                drawPath(
                    path = equityPath,
                    color = lineColor,
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                // Max drawdown trough marker on upper pane
                if (maxDrawdownPointIndex != null && maxDrawdownPointIndex <= visibleLast) {
                    val mx = xOf(maxDrawdownPointIndex)
                    val my = yOf(points[maxDrawdownPointIndex].cumulativePnl)
                    drawCircle(color = CoralLoss.copy(alpha = 0.28f), radius = 6.dp.toPx(), center = Offset(mx, my))
                    drawCircle(color = CoralLoss, radius = 3.dp.toPx(), center = Offset(mx, my))
                }

                // Active crosshair
                if (activeIndex != null && activeIndex in points.indices) {
                    val ax = xOf(activeIndex)
                    val ay = yOf(points[activeIndex].cumulativePnl)
                    drawLine(
                        color = cursorColor,
                        start = Offset(ax, 0f),
                        end = Offset(ax, size.height),
                        strokeWidth = 1.2.dp.toPx(),
                        pathEffect = dash
                    )
                    drawCircle(color = lineColor.copy(alpha = 0.30f), radius = 9.dp.toPx(), center = Offset(ax, ay))
                    drawCircle(color = lineColor, radius = 4.5.dp.toPx(), center = Offset(ax, ay))
                    drawCircle(color = ObsidianVoid, radius = 2.dp.toPx(), center = Offset(ax, ay))
                }
            }
        }

        // Underwater Pane Label Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 52.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "UNDERWATER DRAWDOWN (%)",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
            Text(
                text = "Max ${String.format(Locale.US, "%.2f", maxDrawdownPct)}%",
                style = NumericSmall,
                color = CoralLoss
            )
        }

        // Lower Pane: Synchronized Underwater Drawdown %
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .width(50.dp)
                    .fillMaxHeight()
                    .padding(vertical = 2.dp, horizontal = 2.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text(text = "0%", style = NumericSmall, color = TextMuted)
                Text(
                    text = String.format(Locale.US, "%.1f%%", worstDd / 2.0),
                    style = NumericSmall,
                    color = TextMuted
                )
                Text(
                    text = String.format(Locale.US, "%.1f%%", worstDd),
                    style = NumericSmall,
                    color = CoralLoss.copy(alpha = 0.85f)
                )
            }

            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("dash_drawdown_underwater_canvas")
                    .pointerInput(points.size) {
                        detectTapGestures { offset ->
                            val idx = if (points.size <= 1) 0
                            else ((offset.x / size.width) * (points.size - 1) + 0.5f)
                                .toInt()
                                .coerceIn(0, points.lastIndex)
                            onSelectIndex(idx)
                        }
                    }
                    .pointerInput(points.size) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            val idx = if (points.size <= 1) 0
                            else ((change.position.x / size.width) * (points.size - 1) + 0.5f)
                                .toInt()
                                .coerceIn(0, points.lastIndex)
                            onSelectIndex(idx)
                        }
                    }
            ) {
                if (points.size < 2) return@Canvas
                val bottomPad = 6.dp.toPx()
                val usableH = size.height - bottomPad
                fun xOf(i: Int): Float = (i.toFloat() / points.lastIndex) * size.width
                fun yOfDd(ddPct: Double): Float {
                    val ratio = (ddPct / worstDd).toFloat().coerceIn(0f, 1f)
                    return ratio * usableH
                }

                val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                // 0% ceiling line
                drawLine(
                    color = SlateOutline,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 1.2.dp.toPx()
                )
                // 50% gridline
                val midY = usableH / 2f
                drawLine(
                    color = gridColor,
                    start = Offset(0f, midY),
                    end = Offset(size.width, midY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dash
                )
                // Max drawdown dashed floor line
                val maxDdY = yOfDd(maxDrawdownPct)
                if (maxDrawdownPct < -0.05) {
                    drawLine(
                        color = CoralLoss.copy(alpha = 0.55f),
                        start = Offset(0f, maxDdY),
                        end = Offset(size.width, maxDdY),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                    )
                }

                val visibleLast = ((points.size - 1) * revealProgress).toInt().coerceIn(1, points.lastIndex)
                val linePath = Path()
                val fillPath = Path()
                for (i in 0..visibleLast) {
                    val x = xOf(i)
                    val y = yOfDd(points[i].drawdownPct)
                    if (i == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, 0f)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                }
                fillPath.lineTo(xOf(visibleLast), 0f)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(CoralLoss.copy(alpha = 0.08f), CoralLoss.copy(alpha = 0.42f))
                    )
                )
                drawPath(
                    path = linePath,
                    color = CoralLoss,
                    style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                // Synchronized crosshair
                if (activeIndex != null && activeIndex in points.indices) {
                    val ax = xOf(activeIndex)
                    val ay = yOfDd(points[activeIndex].drawdownPct)
                    drawLine(
                        color = cursorColor,
                        start = Offset(ax, 0f),
                        end = Offset(ax, size.height),
                        strokeWidth = 1.2.dp.toPx(),
                        pathEffect = dash
                    )
                    drawCircle(color = CoralLoss.copy(alpha = 0.30f), radius = 7.dp.toPx(), center = Offset(ax, ay))
                    drawCircle(color = CoralLoss, radius = 3.8.dp.toPx(), center = Offset(ax, ay))
                    drawCircle(color = ObsidianVoid, radius = 1.6.dp.toPx(), center = Offset(ax, ay))
                }
            }
        }

        // Shared X-Axis Labels
        val shown = when {
            points.size <= 4 -> points
            else -> listOf(
                points.first(),
                points[points.size / 3],
                points[(points.size * 2) / 3],
                points.last()
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 52.dp, end = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            shown.forEach { pt ->
                Text(
                    text = pt.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }
    }
}

@Composable
private fun LegendSwatch(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
    }
}
