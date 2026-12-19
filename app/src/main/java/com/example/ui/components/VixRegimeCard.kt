package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.FormatUtils
import com.example.domain.VolatilityRegime
import com.example.domain.VolatilityRegimeStatus
import com.example.ui.theme.AlchemistGold
import com.example.ui.theme.CoralLoss
import com.example.ui.theme.CyanInfo
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.NumericLarge
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun VixRegimeCard(
    status: VolatilityRegimeStatus,
    isPaperMode: Boolean,
    onSimulateSpike: (() -> Unit)? = null,
    onClearSpike: (() -> Unit)? = null,
    onConfigure: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val accentColor = when (status.regime) {
        VolatilityRegime.LOW_CALM -> CyanInfo
        VolatilityRegime.NORMAL_BALANCED -> EmeraldProfit
        VolatilityRegime.ELEVATED_CAUTION -> AlchemistGold
        VolatilityRegime.EXTREME_SPIKE -> CoralLoss
    }

    val vixMin = 10f
    val vixMax = (status.extremeThreshold + 6.0).toFloat().coerceAtLeast(30f)
    val needleTarget = ((status.currentVix.toFloat() - vixMin) / (vixMax - vixMin)).coerceIn(0f, 1f)
    val needlePos by animateFloatAsState(
        targetValue = needleTarget,
        animationSpec = tween(450),
        label = "vix_needle"
    )

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        borderColor = accentColor.copy(alpha = if (status.pausedByFilter) 0.65f else 0.35f),
        backgroundColor = SlateSurface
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = when (status.regime) {
                            VolatilityRegime.EXTREME_SPIKE -> Icons.Default.PauseCircle
                            VolatilityRegime.ELEVATED_CAUTION -> Icons.Default.WarningAmber
                            else -> Icons.Default.Shield
                        },
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text("India VIX Regime Filter", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text(
                            text = if (status.filterEnabled) status.regime.label else "Filter Disabled",
                            style = MaterialTheme.typography.labelSmall,
                            color = accentColor
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = String.format("%.2f", status.currentVix),
                        style = NumericLarge,
                        color = accentColor
                    )
                    Text(
                        text = FormatUtils.formatPct(status.intradayChangePct),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (status.intradayChangePct >= 10.0) CoralLoss else TextSecondary
                    )
                }
            }

            // Segmented VIX Regime Spectrum Bar with Animated Needle
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
            ) {
                val barY = 7.dp.toPx()
                val barH = 8.dp.toPx()
                val range = (vixMax - vixMin).coerceAtLeast(1f)

                val calmEnd = ((12f - vixMin) / range).coerceIn(0.05f, 0.4f)
                val cautionStart = ((status.cautionThreshold.toFloat() - vixMin) / range).coerceIn(calmEnd + 0.05f, 0.8f)
                val extremeStart = ((status.extremeThreshold.toFloat() - vixMin) / range).coerceIn(cautionStart + 0.05f, 0.92f)

                val w = size.width
                drawRoundRect(
                    color = CyanInfo.copy(alpha = 0.65f),
                    topLeft = Offset(0f, barY),
                    size = Size(w * calmEnd, barH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
                drawRect(
                    color = EmeraldProfit.copy(alpha = 0.7f),
                    topLeft = Offset(w * calmEnd, barY),
                    size = Size(w * (cautionStart - calmEnd), barH)
                )
                drawRect(
                    color = AlchemistGold.copy(alpha = 0.78f),
                    topLeft = Offset(w * cautionStart, barY),
                    size = Size(w * (extremeStart - cautionStart), barH)
                )
                drawRoundRect(
                    color = CoralLoss.copy(alpha = 0.85f),
                    topLeft = Offset(w * extremeStart, barY),
                    size = Size(w * (1f - extremeStart), barH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )

                // Threshold tick dividers
                listOf(cautionStart, extremeStart).forEach { frac ->
                    drawLine(
                        color = ObsidianVoid,
                        start = Offset(w * frac, barY - 2.dp.toPx()),
                        end = Offset(w * frac, barY + barH + 2.dp.toPx()),
                        strokeWidth = 2.dp.toPx()
                    )
                }

                // Animated live VIX marker
                val nx = w * needlePos
                drawCircle(
                    color = ObsidianVoid,
                    radius = 7.dp.toPx(),
                    center = Offset(nx, barY + barH / 2f)
                )
                drawCircle(
                    color = accentColor,
                    radius = 5.dp.toPx(),
                    center = Offset(nx, barY + barH / 2f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("10", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text("Caution ${String.format("%.1f", status.cautionThreshold)}", style = MaterialTheme.typography.labelSmall, color = AlchemistGold)
                Text("Pause ${String.format("%.1f", status.extremeThreshold)}", style = MaterialTheme.typography.labelSmall, color = CoralLoss)
                Text("${vixMax.toInt()}+", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }

            Text(
                text = status.reason,
                style = MaterialTheme.typography.bodySmall,
                color = if (status.pausedByFilter) CoralLoss else TextSecondary
            )

            // Action strip: Paper-only Spike test + Configure link
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isPaperMode && onSimulateSpike != null && onClearSpike != null) {
                    if (status.regime == VolatilityRegime.EXTREME_SPIKE) {
                        TextButton(
                            onClick = onClearSpike,
                            modifier = Modifier.testTag("clear_vix_spike_button")
                        ) {
                            Text("Cool VIX (Paper Test)", color = EmeraldProfit)
                        }
                    } else {
                        TextButton(
                            onClick = onSimulateSpike,
                            modifier = Modifier.testTag("simulate_vix_spike_button")
                        ) {
                            Icon(Icons.Default.Bolt, contentDescription = null, tint = CoralLoss, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Test Spike (Paper)", color = CoralLoss)
                        }
                    }
                } else {
                    StatusPill(
                        label = if (status.allowAutoEntries) "SIZE ${(status.sizeMultiplier * 100).toInt()}%" else "HALTED",
                        color = accentColor
                    )
                }

                if (onConfigure != null) {
                    TextButton(
                        onClick = onConfigure,
                        modifier = Modifier.testTag("configure_vix_button")
                    ) {
                        Text("Thresholds", color = CyanInfo)
                    }
                }
            }
        }
    }
}
