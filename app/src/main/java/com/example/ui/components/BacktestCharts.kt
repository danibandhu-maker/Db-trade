package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.unit.dp
import com.example.domain.FormatUtils
import com.example.domain.MonthlyReturn
import com.example.ui.theme.AlchemistGold
import com.example.ui.theme.CoralLoss
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import kotlin.math.abs

@Composable
fun EquityCurveChart(
    equityCurve: List<Double>,
    startingCapital: Double,
    modifier: Modifier = Modifier
) {
    val ending = equityCurve.lastOrNull() ?: startingCapital
    val minVal = (equityCurve.minOrNull() ?: startingCapital).coerceAtMost(startingCapital)
    val maxVal = (equityCurve.maxOrNull() ?: startingCapital).coerceAtLeast(startingCapital)
    val lineColor = if (ending >= startingCapital) EmeraldProfit else CoralLoss

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("EQUITY CURVE", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text(
                text = "Peak ${FormatUtils.formatInrCompact(maxVal)}",
                style = MaterialTheme.typography.labelSmall,
                color = AlchemistGold
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
        ) {
            if (equityCurve.size < 2) return@Canvas
            val range = (maxVal - minVal).coerceAtLeast(100.0)
            val padY = 10.dp.toPx()
            val drawH = size.height - padY * 2
            val stepX = size.width / (equityCurve.size - 1)

            // Faint horizontal gridlines
            for (g in 0..3) {
                val y = padY + (drawH / 3f) * g
                drawLine(
                    color = SlateOutline.copy(alpha = 0.45f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            // Starting capital dashed baseline
            val baseNorm = ((startingCapital - minVal) / range).toFloat().coerceIn(0f, 1f)
            val baseY = padY + drawH * (1f - baseNorm)
            drawLine(
                color = AlchemistGold.copy(alpha = 0.65f),
                start = Offset(0f, baseY),
                end = Offset(size.width, baseY),
                strokeWidth = 1.2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            )

            val linePath = Path()
            val fillPath = Path()
            equityCurve.forEachIndexed { idx, value ->
                val x = idx * stepX
                val norm = ((value - minVal) / range).toFloat().coerceIn(0f, 1f)
                val y = padY + drawH * (1f - norm)
                if (idx == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, size.height)
                    fillPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(size.width, size.height)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(lineColor.copy(alpha = 0.30f), Color.Transparent)
                )
            )
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Final point marker
            val lastNorm = ((ending - minVal) / range).toFloat().coerceIn(0f, 1f)
            val lastY = padY + drawH * (1f - lastNorm)
            drawCircle(color = lineColor.copy(alpha = 0.28f), radius = 8.dp.toPx(), center = Offset(size.width, lastY))
            drawCircle(color = lineColor, radius = 4.dp.toPx(), center = Offset(size.width, lastY))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Start ${FormatUtils.formatInrCompact(startingCapital)}",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
            Text(
                text = "Low ${FormatUtils.formatInrCompact(minVal)}",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
            Text(
                text = "End ${FormatUtils.formatInrCompact(ending)}",
                style = MaterialTheme.typography.labelSmall,
                color = lineColor
            )
        }
    }
}

@Composable
fun DrawdownCurveChart(
    drawdownCurve: List<Double>,
    maxDrawdownPct: Double,
    modifier: Modifier = Modifier
) {
    val worst = (drawdownCurve.minOrNull() ?: 0.0).coerceAtMost(-0.5)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("UNDERWATER DRAWDOWN", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text(
                text = "Max -${String.format("%.2f", maxDrawdownPct)}%",
                style = MaterialTheme.typography.labelSmall,
                color = CoralLoss
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
        ) {
            if (drawdownCurve.size < 2) return@Canvas
            val stepX = size.width / (drawdownCurve.size - 1)
            val linePath = Path()
            val fillPath = Path()

            drawLine(
                color = SlateOutline,
                start = Offset(0f, 0f),
                end = Offset(size.width, 0f),
                strokeWidth = 1.dp.toPx()
            )

            drawdownCurve.forEachIndexed { idx, dd ->
                val x = idx * stepX
                val ratio = (dd / worst).toFloat().coerceIn(0f, 1f)
                val y = ratio * (size.height - 4.dp.toPx())
                if (idx == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, 0f)
                    fillPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(size.width, 0f)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(CoralLoss.copy(alpha = 0.06f), CoralLoss.copy(alpha = 0.34f))
                )
            )
            drawPath(
                path = linePath,
                color = CoralLoss,
                style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

@Composable
fun MonthlyReturnsBarChart(
    monthlyReturns: List<MonthlyReturn>,
    modifier: Modifier = Modifier
) {
    if (monthlyReturns.isEmpty()) return
    val maxAbs = monthlyReturns.maxOf { abs(it.netPnl) }.coerceAtLeast(100.0)

    Column(modifier = modifier.fillMaxWidth()) {
        Text("MONTHLY P&L BREAKDOWN", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Spacer(modifier = Modifier.height(10.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
        ) {
            val midY = size.height / 2f
            val maxBarH = midY - 6.dp.toPx()
            val slotW = size.width / monthlyReturns.size.coerceAtLeast(1)
            val barW = (slotW * 0.62f).coerceIn(6.dp.toPx(), 28.dp.toPx())

            drawLine(
                color = SlateOutline,
                start = Offset(0f, midY),
                end = Offset(size.width, midY),
                strokeWidth = 1.dp.toPx()
            )

            monthlyReturns.forEachIndexed { idx, mr ->
                val centerX = idx * slotW + slotW / 2f
                val h = ((abs(mr.netPnl) / maxAbs) * maxBarH).toFloat().coerceAtLeast(3.dp.toPx())
                val positive = mr.netPnl >= 0
                val topY = if (positive) midY - h else midY
                drawRoundRect(
                    color = if (positive) EmeraldProfit else CoralLoss,
                    topLeft = Offset(centerX - barW / 2f, topY),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val shown = if (monthlyReturns.size <= 6) monthlyReturns
            else listOf(monthlyReturns.first(), monthlyReturns[monthlyReturns.size / 2], monthlyReturns.last())
            shown.forEach { m ->
                Text(
                    text = m.monthLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }
    }
}
