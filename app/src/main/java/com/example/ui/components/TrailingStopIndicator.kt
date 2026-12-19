package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.TradeOrderEntity
import com.example.domain.FormatUtils
import com.example.domain.TrailingStage
import com.example.ui.theme.AlchemistGold
import com.example.ui.theme.CoralLoss
import com.example.ui.theme.CyanInfo
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.NumericSmall
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.abs

fun resolveTrailingStage(stageName: String, enabled: Boolean): TrailingStage {
    if (!enabled) return TrailingStage.DISABLED
    return TrailingStage.entries.firstOrNull { it.name == stageName } ?: TrailingStage.WAITING
}

fun trailingStageAccent(stage: TrailingStage): Color = when (stage) {
    TrailingStage.DISABLED -> TextMuted
    TrailingStage.WAITING -> CyanInfo
    TrailingStage.BREAKEVEN -> AlchemistGold
    TrailingStage.TRAILING -> EmeraldProfit
    TrailingStage.MOMENTUM_LOCK -> EmeraldProfit
}

fun computeOrderLockedProfit(order: TradeOrderEntity): Double {
    val dir = if (order.side == "BUY") 1.0 else -1.0
    return (order.stopLoss - order.entryPrice) * order.quantity * dir
}

/**
 * Compact horizontal ratchet gauge showing how the automated trailing stop-loss
 * protects an active option leg from Initial SL -> Entry -> Current SL -> Peak -> Target.
 * Always normalized so favorable direction runs left-to-right for both BUY and SELL legs.
 */
@Composable
fun TrailingStopGauge(
    order: TradeOrderEntity,
    onToggleTrailing: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isBuy = order.side == "BUY"
    val stage = resolveTrailingStage(order.trailingStage, order.trailingEnabled)
    val accent = trailingStageAccent(stage)
    val lockedPnl = computeOrderLockedProfit(order)
    val profitLocked = order.trailingEnabled && lockedPnl > 0.0

    val initSl = if (order.initialStopLoss > 0.0) {
        order.initialStopLoss
    } else if (isBuy) {
        order.entryPrice * 0.78
    } else {
        order.entryPrice * 1.25
    }
    val peak = if (order.peakPrice > 0.0) order.peakPrice else order.entryPrice

    val stageIcon = when (stage) {
        TrailingStage.MOMENTUM_LOCK -> Icons.Default.Bolt
        TrailingStage.TRAILING -> Icons.Default.TrendingUp
        TrailingStage.BREAKEVEN -> Icons.Default.Lock
        TrailingStage.WAITING -> Icons.Default.Shield
        TrailingStage.DISABLED -> Icons.Outlined.Shield
    }

    // Track colors captured outside Canvas
    val trackBg = SlateOutline
    val entryTickColor = TextSecondary
    val riskBandColor = CoralLoss.copy(alpha = 0.55f)
    val lockBandColor = accent.copy(alpha = 0.85f)
    val peakColor = AlchemistGold
    val ltpColor = TextPrimary
    val targetColor = EmeraldProfit
    val slHandleColor = if (profitLocked) accent else CoralLoss

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SlateElevated.copy(alpha = 0.7f))
            .border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Header row: Stage pill + Locked profit readout + per-leg toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = stageIcon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(14.dp)
                )
                StatusPill(label = stage.label, color = accent)
                if (profitLocked) {
                    Text(
                        text = "Locked ${FormatUtils.formatInr(lockedPnl, showSign = true)}",
                        style = NumericSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = EmeraldProfit
                    )
                } else {
                    Text(
                        text = "Peak ₹${FormatUtils.formatPrice(peak)}",
                        style = NumericSmall,
                        color = TextSecondary
                    )
                }
            }

            // Accessible per-leg toggle chip (48.dp touch target)
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (order.trailingEnabled) accent.copy(alpha = 0.16f) else SlateOutline.copy(alpha = 0.35f))
                    .border(
                        width = 1.dp,
                        color = if (order.trailingEnabled) accent.copy(alpha = 0.55f) else SlateOutline,
                        shape = RoundedCornerShape(8.dp)
                    )
                    .clickable(onClick = onToggleTrailing)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("toggle_tsl_${order.id}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (order.trailingEnabled) "TSL ON" else "TSL OFF",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (order.trailingEnabled) accent else TextMuted
                )
            }
        }

        // Normalized horizontal ratchet range bar (Init SL -> Entry -> Target)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
        ) {
            val padX = 8.dp.toPx()
            val barW = (size.width - padX * 2f).coerceAtLeast(1f)
            val centerY = size.height / 2f
            val trackH = 6.dp.toPx()

            // Convert price to signed favorable distance relative to initSl
            fun fav(price: Double): Double = if (isBuy) price - initSl else initSl - price
            val maxFav = maxOf(
                abs(fav(order.targetPrice)),
                abs(fav(peak)),
                abs(fav(order.currentPrice)),
                abs(fav(order.entryPrice)) * 1.4,
                1.0
            )
            fun xOf(price: Double): Float {
                val frac = (fav(price) / maxFav).toFloat().coerceIn(0f, 1f)
                return padX + frac * barW
            }

            val entryX = xOf(order.entryPrice)
            val slX = xOf(order.stopLoss)
            val peakX = xOf(peak)
            val ltpX = xOf(order.currentPrice)
            val targetX = xOf(order.targetPrice)

            // Base rail
            drawRoundRect(
                color = trackBg,
                topLeft = Offset(padX, centerY - trackH / 2f),
                size = Size(barW, trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
            )

            // Active SL zone: red if below entry, accent if locked past entry
            if (slX < entryX) {
                drawRoundRect(
                    color = riskBandColor,
                    topLeft = Offset(slX, centerY - trackH / 2f),
                    size = Size((entryX - slX).coerceAtLeast(2f), trackH),
                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                )
            } else if (slX > entryX) {
                drawRoundRect(
                    color = lockBandColor,
                    topLeft = Offset(entryX, centerY - trackH / 2f),
                    size = Size((slX - entryX).coerceAtLeast(2f), trackH),
                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                )
            }

            // Target endpoint ring
            drawCircle(
                color = targetColor,
                radius = 4.dp.toPx(),
                center = Offset(targetX, centerY),
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Entry tick
            drawLine(
                color = entryTickColor,
                start = Offset(entryX, centerY - 7.dp.toPx()),
                end = Offset(entryX, centerY + 7.dp.toPx()),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Peak marker dot (gold)
            drawCircle(
                color = peakColor,
                radius = 3.5.dp.toPx(),
                center = Offset(peakX, centerY - 6.dp.toPx())
            )

            // Active Trailing SL notch
            drawLine(
                color = slHandleColor,
                start = Offset(slX, centerY - 8.5.dp.toPx()),
                end = Offset(slX, centerY + 8.5.dp.toPx()),
                strokeWidth = 2.6.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Current LTP indicator dot
            drawCircle(
                color = ltpColor,
                radius = 4.5.dp.toPx(),
                center = Offset(ltpX, centerY)
            )
            drawCircle(
                color = slHandleColor,
                radius = 2.dp.toPx(),
                center = Offset(ltpX, centerY)
            )
        }

        // Bottom legend row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Init ₹${FormatUtils.formatPrice(initSl)}",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
            Text(
                text = "SL ₹${FormatUtils.formatPrice(order.stopLoss)}",
                style = MaterialTheme.typography.labelSmall,
                color = if (profitLocked) accent else CoralLoss
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(AlchemistGold)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Peak ₹${FormatUtils.formatPrice(peak)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
            Text(
                text = "Tgt ₹${FormatUtils.formatPrice(order.targetPrice)}",
                style = MaterialTheme.typography.labelSmall,
                color = EmeraldProfit
            )
        }
    }
}
