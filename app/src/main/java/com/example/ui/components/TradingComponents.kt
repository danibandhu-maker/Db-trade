package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AlchemistGold
import com.example.ui.theme.CoralLoss
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.NumericMedium
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.TextSecondary

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    borderColor: Color = SlateOutline,
    backgroundColor: Color = SlateElevated,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = backgroundColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 2.dp
    ) {
        content()
    }
}

@Composable
fun StatusPill(
    label: String,
    color: Color,
    containerColor: Color = color.copy(alpha = 0.14f),
    showDot: Boolean = false
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(100.dp))
            .background(containerColor)
            .border(0.75.dp, color.copy(alpha = 0.35f), RoundedCornerShape(100.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (showDot) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp
            ),
            color = color,
            maxLines = 1
        )
    }
}

@Composable
fun SparklineChart(
    data: List<Double>,
    positive: Boolean,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 2.dp
) {
    val lineColor = if (positive) EmeraldProfit else CoralLoss
    Canvas(modifier = modifier) {
        if (data.size < 2) return@Canvas
        val minVal = data.minOrNull() ?: return@Canvas
        val maxVal = data.maxOrNull() ?: return@Canvas
        val range = (maxVal - minVal).coerceAtLeast(1e-6)
        val stepX = size.width / (data.size - 1)
        val padY = size.height * 0.12f
        val drawH = size.height - padY * 2

        val linePath = Path()
        val fillPath = Path()

        data.forEachIndexed { idx, value ->
            val x = idx * stepX
            val normalized = ((value - minVal) / range).toFloat()
            val y = padY + drawH * (1f - normalized)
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
                colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent)
            )
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun ConfidenceArcGauge(
    confidencePct: Int,
    modifier: Modifier = Modifier,
    size: Dp = 76.dp
) {
    val animatedSweep by animateFloatAsState(
        targetValue = (confidencePct.coerceIn(0, 100) / 100f) * 240f,
        animationSpec = tween(durationMillis = 600),
        label = "confidence_sweep"
    )
    val arcColor = when {
        confidencePct >= 78 -> EmeraldProfit
        confidencePct >= 62 -> AlchemistGold
        else -> CoralLoss
    }

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val stroke = 7.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(
                color = SlateOutline,
                startAngle = 150f,
                sweepAngle = 240f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            drawArc(
                color = arcColor,
                startAngle = 150f,
                sweepAngle = animatedSweep,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$confidencePct%",
                style = NumericMedium.copy(fontWeight = FontWeight.Bold),
                color = arcColor
            )
            Text(
                text = "CONF",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }
    }
}

@Composable
fun MetricStatBlock(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = NumericMedium,
            color = valueColor,
            maxLines = 1
        )
    }
}

@Composable
fun RiskProgressMeter(
    label: String,
    currentLabel: String,
    limitLabel: String,
    fraction: Float,
    color: Color
) {
    val animatedFraction by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = tween(450),
        label = "risk_meter"
    )
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(currentLabel, style = MaterialTheme.typography.labelMedium, color = color)
                Spacer(modifier = Modifier.width(4.dp))
                Text("/ $limitLabel", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(100.dp))
                .background(SlateOutline)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedFraction)
                    .height(6.dp)
                    .clip(RoundedCornerShape(100.dp))
                    .background(color)
            )
        }
    }
}
