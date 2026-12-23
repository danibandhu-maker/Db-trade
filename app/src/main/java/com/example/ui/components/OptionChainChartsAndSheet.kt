package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.FormatUtils
import com.example.domain.IvSkewMetrics
import com.example.domain.OptionChainEngine
import com.example.domain.OptionChainRow
import com.example.domain.OptionChainSnapshot
import com.example.domain.OptionLegQuote
import com.example.domain.OptionSide
import com.example.ui.theme.AlchemistGold
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralLoss
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanInfo
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.NumericMedium
import com.example.ui.theme.NumericSmall
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateHighest
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WhatsAppGreen
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Interactive IV Smile & Put-Call Skew curve across all strikes in the live option chain.
 */
@Composable
fun IvSmileCurveChart(
    rows: List<OptionChainRow>,
    atmStrike: Int,
    skew: IvSkewMetrics,
    modifier: Modifier = Modifier
) {
    if (rows.size < 2) return
    val sorted = remember(rows) { rows.sortedBy { it.strike } }
    val minIv = remember(sorted) { (sorted.minOf { minOf(it.call.iv, it.put.iv) } - 0.8).coerceAtLeast(1.0) }
    val maxIv = remember(sorted) { (sorted.maxOf { maxOf(it.call.iv, it.put.iv) } + 0.8).coerceAtLeast(minIv + 1.0) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SlateElevated)
            .border(1.dp, SlateOutline.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "IV SMILE & PUT-CALL SKEW",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Text(
                    text = "ATM IV ${skew.avgAtmIv}% · 25Δ Skew ${if (skew.putCallSkew25d >= 0) "+" else ""}${skew.putCallSkew25d}%",
                    style = NumericSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (skew.putCallSkew25d > 0) AlchemistGold else CyanInfo
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LegendDotLabel("CE IV", CoralLoss)
                LegendDotLabel("PE IV", EmeraldProfit)
            }
        }

        val gridColor = SlateOutline.copy(alpha = 0.55f)
        val atmColor = CyanInfo
        val ceColor = CoralLoss
        val peColor = EmeraldProfit

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .testTag("iv_smile_curve_canvas")
        ) {
            val padTop = 10.dp.toPx()
            val padBottom = 10.dp.toPx()
            val drawH = (size.height - padTop - padBottom).coerceAtLeast(1f)
            val ivRange = (maxIv - minIv).coerceAtLeast(0.5)
            val stepX = size.width / (sorted.size - 1).coerceAtLeast(1)

            // Horizontal reference lines
            repeat(3) { i ->
                val y = padTop + drawH * (i / 2f)
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 0.8.dp.toPx()
                )
            }

            // ATM dashed vertical line
            val atmIdx = sorted.indexOfFirst { it.strike == atmStrike }
            if (atmIdx >= 0) {
                val ax = atmIdx * stepX
                drawLine(
                    color = atmColor.copy(alpha = 0.75f),
                    start = Offset(ax, 0f),
                    end = Offset(ax, size.height),
                    strokeWidth = 1.4.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)
                )
            }

            val cePath = Path()
            val pePath = Path()

            sorted.forEachIndexed { idx, row ->
                val x = idx * stepX
                val ceY = padTop + drawH * (1f - ((row.call.iv - minIv) / ivRange).toFloat().coerceIn(0f, 1f))
                val peY = padTop + drawH * (1f - ((row.put.iv - minIv) / ivRange).toFloat().coerceIn(0f, 1f))
                if (idx == 0) {
                    cePath.moveTo(x, ceY)
                    pePath.moveTo(x, peY)
                } else {
                    cePath.lineTo(x, ceY)
                    pePath.lineTo(x, peY)
                }
                drawCircle(color = ceColor, radius = 2.6.dp.toPx(), center = Offset(x, ceY))
                drawCircle(color = peColor, radius = 2.6.dp.toPx(), center = Offset(x, peY))
            }

            drawPath(
                path = cePath,
                color = ceColor,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = pePath,
                color = peColor,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("${sorted.first().strike}", style = NumericSmall, color = TextMuted)
            Text(
                text = "Range ${String.format(Locale.US, "%.1f", skew.minIv)}% – ${String.format(Locale.US, "%.1f", skew.maxIv)}%",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            Text("${sorted.last().strike}", style = NumericSmall, color = TextMuted)
        }
    }
}

/**
 * Full-width Max Pain writer payout chart for the dedicated Options Chain viewer.
 */
@Composable
fun MaxPainCurveFullChart(
    chain: OptionChainSnapshot,
    rows: List<OptionChainRow>,
    modifier: Modifier = Modifier
) {
    if (rows.isEmpty()) return
    val sorted = remember(rows) { rows.sortedBy { it.strike } }
    val maxPainVal = sorted.maxOf { it.painPayoutValue }.coerceAtLeast(1.0)
    val barDefault = SlateOutline
    val maxPainBar = AlchemistGold
    val spotLine = CyanInfo

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SlateElevated)
            .border(1.dp, SlateOutline.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "MAX PAIN WRITER PAYOUT CURVE",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            StatusPill(label = "MP ${chain.maxPainStrike}", color = AlchemistGold)
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(156.dp)
                .testTag("full_max_pain_canvas")
        ) {
            val slotW = size.width / sorted.size.coerceAtLeast(1)
            val barW = (slotW * 0.68f).coerceIn(5.dp.toPx(), 24.dp.toPx())
            val maxH = size.height - 14.dp.toPx()

            sorted.forEachIndexed { idx, row ->
                val frac = (row.painPayoutValue / maxPainVal).toFloat().coerceIn(0.06f, 1f)
                val h = frac * maxH
                val x = idx * slotW + (slotW - barW) / 2f
                val color = when {
                    row.isMaxPain -> maxPainBar
                    row.isAtm -> spotLine.copy(alpha = 0.85f)
                    else -> barDefault.copy(alpha = 0.85f)
                }
                drawRoundRect(
                    color = color,
                    topLeft = Offset(x, size.height - h),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                )
            }

            val minStrike = sorted.first().strike.toDouble()
            val maxStrike = sorted.last().strike.toDouble().coerceAtLeast(minStrike + 1.0)
            val spotFrac = ((chain.spot - minStrike) / (maxStrike - minStrike)).toFloat().coerceIn(0f, 1f)
            val sx = spotFrac * size.width
            drawLine(
                color = spotLine,
                start = Offset(sx, 0f),
                end = Offset(sx, size.height),
                strokeWidth = 1.6.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("${sorted.first().strike}", style = NumericSmall, color = TextMuted)
            Text(
                text = "Distance ${if (chain.maxPainDistancePts >= 0) "+" else ""}${chain.maxPainDistancePts} pts",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            Text("${sorted.last().strike}", style = NumericSmall, color = TextMuted)
        }
    }
}

/**
 * Interactive ModalBottomSheet showing complete Black-Scholes Greeks, IV, Intrinsic/Time value,
 * a live What-If calculator (Spot / IV / DTE sliders), and direct Buy/Sell trade execution.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StrikeGreeksDetailSheet(
    chain: OptionChainSnapshot,
    row: OptionChainRow,
    isLiveMode: Boolean,
    onDismiss: () -> Unit,
    onExecuteLeg: (OptionLegQuote, OptionSide) -> Unit,
    onShareLegWhatsApp: (OptionLegQuote) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val maxSpotShift = remember(chain.spot) { (chain.spot * 0.03).roundToInt().coerceAtLeast(chain.underlying.strikeStep * 2).toFloat() }
    var spotShiftPts by remember(row.strike) { mutableFloatStateOf(0f) }
    var ivShiftPct by remember(row.strike) { mutableFloatStateOf(0f) }
    var dteOverride by remember(row.strike, chain.daysToExpiry) { mutableFloatStateOf(chain.daysToExpiry.toFloat().coerceIn(0.5f, 30f)) }

    val simSpot = (chain.spot + spotShiftPts).coerceAtLeast(100.0)
    val simCallIv = (row.call.iv + ivShiftPct).coerceIn(5.0, 90.0)
    val simPutIv = (row.put.iv + ivShiftPct).coerceIn(5.0, 90.0)
    val simDte = dteOverride.toDouble().coerceAtLeast(0.5)

    val simCall = remember(simSpot, row.strike, simDte, simCallIv) {
        OptionChainEngine.calculateTheoreticalOption(simSpot, row.strike.toDouble(), simDte, simCallIv, isCall = true)
    }
    val simPut = remember(simSpot, row.strike, simDte, simPutIv) {
        OptionChainEngine.calculateTheoreticalOption(simSpot, row.strike.toDouble(), simDte, simPutIv, isCall = false)
    }
    val solvedCallIv = remember(simCall.price, simSpot, row.strike, simDte) {
        OptionChainEngine.solveImpliedVolatility(simCall.price, simSpot, row.strike.toDouble(), simDte, true, initialIvPercent = simCallIv)
    }
    val solvedPutIv = remember(simPut.price, simSpot, row.strike, simDte) {
        OptionChainEngine.solveImpliedVolatility(simPut.price, simSpot, row.strike.toDouble(), simDte, false, initialIvPercent = simPutIv)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SlateSurface,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Sheet Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "${chain.underlying.symbol} ${row.strike}",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "${chain.expiryLabel} · Spot ₹${FormatUtils.formatPrice(chain.spot)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (row.isAtm) StatusPill("ATM", CyanInfo)
                    if (row.isMaxPain) StatusPill("MP", AlchemistGold)
                    if (row.isCallWall) StatusPill("CW", CoralLoss)
                    if (row.isPutWall) StatusPill("PW", EmeraldProfit)
                }
            }

            // Live CE vs PE Full Readout
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LegSnapshotCard(
                    title = "CALL (${row.call.moneyness.label})",
                    leg = row.call,
                    accent = CoralLoss,
                    container = CoralContainer.copy(alpha = 0.42f),
                    onBuy = { onExecuteLeg(row.call, OptionSide.BUY) },
                    onSell = { onExecuteLeg(row.call, OptionSide.SELL) },
                    onShare = { onShareLegWhatsApp(row.call) },
                    isLiveMode = isLiveMode,
                    modifier = Modifier.weight(1f)
                )
                LegSnapshotCard(
                    title = "PUT (${row.put.moneyness.label})",
                    leg = row.put,
                    accent = EmeraldProfit,
                    container = EmeraldContainer.copy(alpha = 0.42f),
                    onBuy = { onExecuteLeg(row.put, OptionSide.BUY) },
                    onSell = { onExecuteLeg(row.put, OptionSide.SELL) },
                    onShare = { onShareLegWhatsApp(row.put) },
                    isLiveMode = isLiveMode,
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(color = SlateOutline.copy(alpha = 0.65f))

            // Interactive Black-Scholes What-If IV & Delta Calculator
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(SlateElevated)
                    .border(1.dp, CyanInfo.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Calculate, contentDescription = null, tint = CyanInfo, modifier = Modifier.size(18.dp))
                        Text("Live IV & Delta Simulator", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    }
                    TextButton(
                        onClick = {
                            spotShiftPts = 0f
                            ivShiftPct = 0f
                            dteOverride = chain.daysToExpiry.toFloat().coerceIn(0.5f, 30f)
                        },
                        modifier = Modifier.testTag("reset_greek_sim_button")
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = "Reset simulator", tint = CyanInfo, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset", style = MaterialTheme.typography.labelSmall, color = CyanInfo)
                    }
                }

                // Simulated Output Comparison
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(SlateHighest)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("SIM CE (₹${FormatUtils.formatPrice(simCall.price)})", style = MaterialTheme.typography.labelSmall, color = CoralLoss)
                        Text(
                            text = "IV $solvedCallIv% · Δ ${String.format(Locale.US, "%.3f", simCall.greeks.delta)}",
                            style = NumericSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = TextPrimary
                        )
                        Text(
                            text = "Γ ${simCall.greeks.gamma} · Θ ${simCall.greeks.theta} · ν ${simCall.greeks.vega}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                        Text("SIM PE (₹${FormatUtils.formatPrice(simPut.price)})", style = MaterialTheme.typography.labelSmall, color = EmeraldProfit)
                        Text(
                            text = "IV $solvedPutIv% · Δ ${String.format(Locale.US, "%.3f", simPut.greeks.delta)}",
                            style = NumericSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = TextPrimary
                        )
                        Text(
                            text = "Γ ${simPut.greeks.gamma} · Θ ${simPut.greeks.theta} · ν ${simPut.greeks.vega}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }

                // Sliders
                SimSliderRow(
                    label = "Spot Shift",
                    valueText = "₹${FormatUtils.formatPrice(simSpot)} (${if (spotShiftPts >= 0) "+" else ""}${spotShiftPts.roundToInt()} pts)",
                    value = spotShiftPts,
                    range = -maxSpotShift..maxSpotShift,
                    accent = CyanInfo,
                    onValueChange = { spotShiftPts = it },
                    tag = "sim_spot_slider"
                )
                SimSliderRow(
                    label = "IV Shift",
                    valueText = "${if (ivShiftPct >= 0) "+" else ""}${String.format(Locale.US, "%.1f", ivShiftPct)}%",
                    value = ivShiftPct,
                    range = -10f..15f,
                    accent = AlchemistGold,
                    onValueChange = { ivShiftPct = it },
                    tag = "sim_iv_slider"
                )
                SimSliderRow(
                    label = "Time to Expiry",
                    valueText = "${String.format(Locale.US, "%.1f", dteOverride)} DTE",
                    value = dteOverride,
                    range = 0.5f..30f,
                    accent = EmeraldProfit,
                    onValueChange = { dteOverride = it },
                    tag = "sim_dte_slider"
                )
            }
        }
    }
}

@Composable
private fun LegSnapshotCard(
    title: String,
    leg: OptionLegQuote,
    accent: Color,
    container: Color,
    onBuy: () -> Unit,
    onSell: () -> Unit,
    onShare: () -> Unit,
    isLiveMode: Boolean,
    modifier: Modifier = Modifier
) {
    val sideTag = if (leg.isCall) "ce" else "pe"
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(container)
            .border(1.dp, accent.copy(alpha = 0.42f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = accent)
            Text(leg.buildup.shortTag, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = TextPrimary)
        }
        Text("₹${FormatUtils.formatPrice(leg.ltp)}", style = NumericMedium.copy(fontWeight = FontWeight.Bold), color = TextPrimary)
        Text(
            text = "${FormatUtils.formatPct(leg.changePct)} · OI ${OptionChainEngine.formatCompactOi(leg.oi)}",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
        HorizontalDivider(color = accent.copy(alpha = 0.22f))
        GreekMiniLine("IV", "${leg.iv}%", accent)
        GreekMiniLine("Delta (Δ)", String.format(Locale.US, "%.3f", leg.delta), TextPrimary)
        GreekMiniLine("Gamma (Γ)", String.format(Locale.US, "%.4f", leg.gamma), TextPrimary)
        GreekMiniLine("Theta (Θ)", String.format(Locale.US, "%.2f/d", leg.theta), CoralLoss)
        GreekMiniLine("Vega (ν)", String.format(Locale.US, "%.2f", leg.vega), CyanInfo)
        GreekMiniLine("Intrinsic", "₹${FormatUtils.formatPrice(leg.intrinsicValue)}", TextSecondary)
        GreekMiniLine("Time Val", "₹${FormatUtils.formatPrice(leg.timeValue)}", TextSecondary)

        Spacer(modifier = Modifier.height(2.dp))
        Button(
            onClick = onBuy,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ObsidianVoid),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("chain_buy_${sideTag}_${leg.strike}")
        ) {
            Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(if (isLiveMode) "Buy Live" else "Buy Paper", style = MaterialTheme.typography.labelMedium)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(
                onClick = onSell,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("chain_sell_${sideTag}_${leg.strike}")
            ) {
                Text("Sell", style = MaterialTheme.typography.labelMedium, color = accent, maxLines = 1)
            }
            OutlinedButton(
                onClick = onShare,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier
                    .width(52.dp)
                    .height(48.dp)
                    .testTag("chain_share_${sideTag}_${leg.strike}")
            ) {
                Icon(Icons.Default.Share, contentDescription = "Share on WhatsApp", tint = WhatsAppGreen, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun GreekMiniLine(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Text(value, style = NumericSmall, color = valueColor)
    }
}

@Composable
private fun SimSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onValueChange: (Float) -> Unit,
    tag: String
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text(valueText, style = NumericSmall, color = accent)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = SlateOutline
            ),
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
private fun LegendDotLabel(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}
