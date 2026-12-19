package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.ExpiryCycle
import com.example.domain.ExpirySelectionDecision
import com.example.domain.FormatUtils
import com.example.domain.OiBuildup
import com.example.domain.OptionChainAiInsight
import com.example.domain.OptionChainRow
import com.example.domain.OptionChainSnapshot
import com.example.domain.OptionChainEngine
import com.example.ui.theme.AlchemistGold
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralLoss
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanInfo
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.GoldContainer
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

private fun buildupColor(buildup: OiBuildup): Color = when (buildup) {
    OiBuildup.LONG_BUILDUP -> EmeraldProfit
    OiBuildup.SHORT_COVERING -> CyanInfo
    OiBuildup.SHORT_BUILDUP -> CoralLoss
    OiBuildup.LONG_UNWINDING -> AlchemistGold
    OiBuildup.NEUTRAL -> TextMuted
}

@Composable
fun OptionChainAnalyzerCard(
    chain: OptionChainSnapshot,
    insight: OptionChainAiInsight?,
    isScanning: Boolean,
    scanError: String?,
    onScanWithAi: () -> Unit,
    onShareInsightWhatsApp: (OptionChainAiInsight) -> Unit,
    expiryDecision: ExpirySelectionDecision? = null,
    selectedExpiryCycle: ExpiryCycle? = null,
    onSelectExpiryCycle: (ExpiryCycle?) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var viewMode by remember { mutableIntStateOf(0) } // 0 = OI Matrix, 1 = Max Pain Curve
    var expandedStrike by remember(chain.underlying) { mutableStateOf<Int?>(chain.atmStrike) }
    var showExpiryCompare by remember { mutableStateOf(false) }

    val sentimentColor = when {
        chain.sentimentLabel.contains("BULLISH") -> EmeraldProfit
        chain.sentimentLabel.contains("BEARISH") -> CoralLoss
        else -> AlchemistGold
    }
    val maxOi = remember(chain.rows) {
        chain.rows.maxOfOrNull { maxOf(it.call.oi, it.put.oi) }?.coerceAtLeast(1L) ?: 1L
    }
    val totalOi = (chain.totalCallOi + chain.totalPutOi).coerceAtLeast(1L)
    val putRatio = (chain.totalPutOi.toDouble() / totalOi.toDouble()).toFloat().coerceIn(0.1f, 0.9f)

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        borderColor = CyanInfo.copy(alpha = 0.35f)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Option Chain OI Analyzer",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "${chain.underlying.symbol} · ${chain.expiryLabel} · ${if (chain.isSimulated) "Simulated Real-Time" else "Live Feed"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                StatusPill(label = chain.sentimentLabel, color = sentimentColor, showDot = true)
            }

            // Autonomous Expiry Selector Strip & Rationale
            if (expiryDecision != null) {
                val isAuto = selectedExpiryCycle == null
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SlateElevated.copy(alpha = 0.85f))
                        .border(
                            width = 1.dp,
                            color = if (expiryDecision.rollOverTriggered) AlchemistGold.copy(alpha = 0.5f) else EmeraldProfit.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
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
                            StatusPill(
                                label = if (isAuto) "AUTO EXPIRY" else "MANUAL",
                                color = if (isAuto) EmeraldProfit else CyanInfo
                            )
                            if (expiryDecision.rollOverTriggered && isAuto) {
                                StatusPill(label = "ROLLED OUT", color = AlchemistGold)
                            }
                        }
                        TextButton(
                            onClick = { showExpiryCompare = !showExpiryCompare },
                            modifier = Modifier.testTag("toggle_expiry_compare_button")
                        ) {
                            Text(
                                text = if (showExpiryCompare) "Hide" else "Compare",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanInfo
                            )
                            Icon(
                                imageVector = if (showExpiryCompare) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = "Toggle expiry comparison",
                                tint = CyanInfo,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = isAuto,
                                onClick = { onSelectExpiryCycle(null) },
                                label = { Text("AUTO", style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = EmeraldContainer,
                                    selectedLabelColor = EmeraldProfit
                                ),
                                modifier = Modifier.testTag("expiry_chip_AUTO")
                            )
                        }
                        items(expiryDecision.candidates) { item ->
                            val c = item.candidate
                            val pickedByAlgo = c.cycle == expiryDecision.selected.cycle
                            val chipSelected = (!isAuto && selectedExpiryCycle == c.cycle) || (isAuto && pickedByAlgo)
                            FilterChip(
                                selected = chipSelected,
                                onClick = { onSelectExpiryCycle(c.cycle) },
                                label = {
                                    Text(
                                        text = "${c.cycle.shortCode} · ${c.displayLabel} (${c.daysToExpiry}d)",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = if (pickedByAlgo && isAuto) GoldContainer else CyanContainer,
                                    selectedLabelColor = if (pickedByAlgo && isAuto) AlchemistGold else CyanInfo
                                ),
                                modifier = Modifier.testTag("expiry_chip_${c.cycle.shortCode}")
                            )
                        }
                    }

                    Text(
                        text = expiryDecision.rationale,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary
                    )

                    AnimatedVisibility(visible = showExpiryCompare) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            expiryDecision.candidates.forEach { entry ->
                                val c = entry.candidate
                                val isWinner = c.cycle == expiryDecision.selected.cycle
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(SlateHighest)
                                        .border(
                                            1.dp,
                                            if (isWinner) EmeraldProfit.copy(alpha = 0.55f) else SlateOutline.copy(alpha = 0.5f),
                                            RoundedCornerShape(8.dp)
                                        )
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${c.cycle.label} · ${c.displayLabel} (${c.daysToExpiry} DTE)",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (isWinner) EmeraldProfit else TextPrimary
                                        )
                                        Text(
                                            text = "Score ${entry.totalScore}/100",
                                            style = NumericSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (isWinner) EmeraldProfit else TextSecondary
                                        )
                                    }
                                    Text(
                                        text = "IV ${c.estimatedAtmIv}% · PCR ${c.pcrOi} · Θ ${c.thetaPerDayPct}%/d · Γ risk ${c.gammaRiskScore} · Liq ${c.liquidityScore}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                    Text(
                                        text = entry.rejectedReason ?: entry.reasons.joinToString(" · "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (entry.rejectedReason != null) CoralLoss else TextMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // PCR + Max Pain Telemetry Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SlateElevated)
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricStatBlock(
                    label = "PCR (OI)",
                    value = String.format(Locale.US, "%.2f", chain.pcrOi),
                    valueColor = if (chain.pcrOi >= 1.05) EmeraldProfit else if (chain.pcrOi <= 0.9) CoralLoss else AlchemistGold
                )
                MetricStatBlock(
                    label = "PCR (VOL)",
                    value = String.format(Locale.US, "%.2f", chain.pcrVolume),
                    valueColor = CyanInfo
                )
                MetricStatBlock(
                    label = "PCR (ΔOI)",
                    value = String.format(Locale.US, "%.2f", chain.pcrChangeOi),
                    valueColor = if (chain.pcrChangeOi >= 1.0) EmeraldProfit else CoralLoss
                )
                MetricStatBlock(
                    label = "MAX PAIN",
                    value = "${chain.maxPainStrike}",
                    valueColor = AlchemistGold
                )
            }

            // Total Call vs Put OI Wall Balance Bar
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Call OI ${OptionChainEngine.formatCompactOi(chain.totalCallOi)} · Wall ${chain.callWallStrike}",
                        style = MaterialTheme.typography.labelSmall,
                        color = CoralLoss
                    )
                    Text(
                        text = "Put OI ${OptionChainEngine.formatCompactOi(chain.totalPutOi)} · Wall ${chain.putWallStrike}",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldProfit
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f - putRatio)
                            .fillMaxHeight()
                            .background(CoralLoss.copy(alpha = 0.85f))
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Box(
                        modifier = Modifier
                            .weight(putRatio)
                            .fillMaxHeight()
                            .background(EmeraldProfit.copy(alpha = 0.85f))
                    )
                }
                Text(
                    text = "Max Pain Distance: ${if (chain.maxPainDistancePts >= 0) "+" else ""}${chain.maxPainDistancePts} pts from spot ₹${FormatUtils.formatPrice(chain.spot)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }

            // View Toggle: OI Matrix vs Max Pain Curve
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = viewMode == 0,
                    onClick = { viewMode = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    modifier = Modifier.testTag("chain_view_matrix")
                ) {
                    Text("OI & Buildup", style = MaterialTheme.typography.labelMedium)
                }
                SegmentedButton(
                    selected = viewMode == 1,
                    onClick = { viewMode = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    modifier = Modifier.testTag("chain_view_maxpain")
                ) {
                    Text("Max Pain Curve", style = MaterialTheme.typography.labelMedium)
                }
            }

            if (viewMode == 0) {
                // Column Headers
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("CALL OI · Δ%", style = MaterialTheme.typography.labelSmall, color = CoralLoss, modifier = Modifier.weight(1f))
                    Text("STRIKE", style = MaterialTheme.typography.labelSmall, color = TextSecondary, textAlign = TextAlign.Center, modifier = Modifier.width(78.dp))
                    Text("Δ% · PUT OI", style = MaterialTheme.typography.labelSmall, color = EmeraldProfit, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                }

                // Strike Rows
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    chain.rows.forEach { row ->
                        OptionChainStrikeRow(
                            row = row,
                            maxOi = maxOi,
                            expanded = expandedStrike == row.strike,
                            onClick = {
                                expandedStrike = if (expandedStrike == row.strike) null else row.strike
                            }
                        )
                    }
                }

                // Compact Legend for Buildup Tags
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    BuildupLegendChip("LB", "Long", EmeraldProfit)
                    BuildupLegendChip("SC", "Cover", CyanInfo)
                    BuildupLegendChip("SB", "Short", CoralLoss)
                    BuildupLegendChip("LU", "Unwind", AlchemistGold)
                }
            } else {
                MaxPainCurveChart(chain = chain)
            }

            HorizontalDivider(color = SlateOutline.copy(alpha = 0.6f))

            // AI Option Chain Scan Button
            Button(
                onClick = onScanWithAi,
                enabled = !isScanning,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyanInfo,
                    contentColor = ObsidianVoid
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("scan_option_chain_ai_button")
            ) {
                if (isScanning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.2.dp,
                        color = ObsidianVoid
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Scanning ${chain.underlying.symbol} Chain with Gemini AI…")
                } else {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("AI Scan OI, PCR & Max Pain", style = MaterialTheme.typography.titleSmall)
                }
            }

            AnimatedVisibility(visible = scanError != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CoralContainer, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = CoralLoss, modifier = Modifier.size(18.dp))
                    Text(scanError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = CoralLoss)
                }
            }

            // AI Scan Result Card
            AnimatedVisibility(visible = insight != null && insight.underlying == chain.underlying.symbol) {
                if (insight != null && insight.underlying == chain.underlying.symbol) {
                    OptionChainInsightPanel(
                        insight = insight,
                        onShareWhatsApp = { onShareInsightWhatsApp(insight) }
                    )
                }
            }
        }
    }
}

@Composable
private fun OptionChainStrikeRow(
    row: OptionChainRow,
    maxOi: Long,
    expanded: Boolean,
    onClick: () -> Unit
) {
    val callFrac = (row.call.oi.toFloat() / maxOi.toFloat()).coerceIn(0.03f, 1f)
    val putFrac = (row.put.oi.toFloat() / maxOi.toFloat()).coerceIn(0.03f, 1f)

    val borderCol = when {
        row.isAtm -> CyanInfo.copy(alpha = 0.7f)
        row.isMaxPain -> AlchemistGold.copy(alpha = 0.55f)
        expanded -> SlateOutline
        else -> Color.Transparent
    }
    val rowBg = when {
        row.isAtm -> CyanContainer.copy(alpha = 0.35f)
        row.isMaxPain -> GoldContainer.copy(alpha = 0.25f)
        else -> SlateElevated.copy(alpha = 0.55f)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(rowBg)
            .border(1.dp, borderCol, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp)
            .testTag("chain_strike_row_${row.strike}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // CALL side bar (grows right-to-left from center)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.CenterEnd
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(callFrac)
                        .height(22.dp)
                        .clip(RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp))
                        .background(CoralLoss.copy(alpha = if (row.isCallWall) 0.42f else 0.20f))
                )
                Row(
                    modifier = Modifier.padding(end = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = row.call.buildup.shortTag,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = buildupColor(row.call.buildup)
                    )
                    Text(
                        text = OptionChainEngine.formatCompactOi(row.call.oi),
                        style = NumericSmall,
                        color = TextPrimary
                    )
                }
            }

            // Center Strike & Wall/MP Badges
            Column(
                modifier = Modifier.width(78.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "${row.strike}",
                    style = NumericSmall.copy(fontWeight = if (row.isAtm || row.isMaxPain) FontWeight.Bold else FontWeight.Medium),
                    color = when {
                        row.isAtm -> CyanInfo
                        row.isMaxPain -> AlchemistGold
                        else -> TextPrimary
                    }
                )
                val badge = buildString {
                    if (row.isAtm) append("ATM ")
                    if (row.isMaxPain) append("MP ")
                    if (row.isCallWall) append("CW ")
                    if (row.isPutWall) append("PW")
                }.trim()
                if (badge.isNotEmpty()) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            row.isMaxPain -> AlchemistGold
                            row.isCallWall -> CoralLoss
                            row.isPutWall -> EmeraldProfit
                            else -> CyanInfo
                        }
                    )
                }
            }

            // PUT side bar (grows left-to-right from center)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(putFrac)
                        .height(22.dp)
                        .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                        .background(EmeraldProfit.copy(alpha = if (row.isPutWall) 0.42f else 0.20f))
                )
                Row(
                    modifier = Modifier.padding(start = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = OptionChainEngine.formatCompactOi(row.put.oi),
                        style = NumericSmall,
                        color = TextPrimary
                    )
                    Text(
                        text = row.put.buildup.shortTag,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = buildupColor(row.put.buildup)
                    )
                }
            }
        }

        AnimatedVisibility(visible = expanded) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(SlateHighest)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "CE ₹${FormatUtils.formatPrice(row.call.ltp)} · Δ ${row.call.delta}",
                        style = NumericSmall,
                        color = CoralLoss
                    )
                    Text(
                        text = "ΔOI ${FormatUtils.formatPct(row.call.oiChangePct)} · IV ${row.call.iv}% · ${row.call.buildup.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text(
                        text = "PE ₹${FormatUtils.formatPrice(row.put.ltp)} · Δ ${row.put.delta}",
                        style = NumericSmall,
                        color = EmeraldProfit
                    )
                    Text(
                        text = "ΔOI ${FormatUtils.formatPct(row.put.oiChangePct)} · IV ${row.put.iv}% · ${row.put.buildup.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun MaxPainCurveChart(chain: OptionChainSnapshot) {
    val rows = chain.rows
    if (rows.isEmpty()) return
    val maxPainVal = rows.maxOf { it.painPayoutValue }.coerceAtLeast(1.0)
    val barDefault = SlateOutline
    val maxPainBar = AlchemistGold
    val spotLine = CyanInfo

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SlateElevated)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("TOTAL OPTION WRITER PAYOUT BY STRIKE", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text("Min: ${chain.maxPainStrike}", style = MaterialTheme.typography.labelSmall, color = AlchemistGold)
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .testTag("max_pain_curve_canvas")
        ) {
            val slotW = size.width / rows.size.coerceAtLeast(1)
            val barW = (slotW * 0.68f).coerceIn(6.dp.toPx(), 24.dp.toPx())
            val maxH = size.height - 12.dp.toPx()

            rows.forEachIndexed { idx, row ->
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

            // Spot marker line
            val minStrike = rows.first().strike.toDouble()
            val maxStrike = rows.last().strike.toDouble().coerceAtLeast(minStrike + 1.0)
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
            Text("${rows.first().strike}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Text("Gold = Max Pain (${chain.maxPainStrike}) · Cyan = Spot", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text("${rows.last().strike}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
        }
    }
}

@Composable
private fun OptionChainInsightPanel(
    insight: OptionChainAiInsight,
    onShareWhatsApp: () -> Unit
) {
    val biasColor = when (insight.headlineBias.uppercase(Locale.US)) {
        "BULLISH" -> EmeraldProfit
        "BEARISH" -> CoralLoss
        else -> AlchemistGold
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SlateHighest)
            .border(1.dp, biasColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusPill(label = insight.headlineBias, color = biasColor, showDot = true)
                Text("${insight.confidence}% conf", style = NumericSmall, color = TextSecondary)
            }
            Text("GEMINI OI BRIEF", style = MaterialTheme.typography.labelSmall, color = CyanInfo)
        }

        InsightField("OI Buildup", insight.oiBuildupSummary, TextPrimary)
        InsightField("Max Pain Magnet", insight.maxPainMagnetNote, AlchemistGold)
        InsightField("PCR Signal", insight.pcrInterpretation, CyanInfo)
        InsightField("Key Levels", insight.keyLevels, TextPrimary)
        InsightField("Actionable Setup", insight.actionableSetup, EmeraldProfit)
        InsightField("Risk Caveat", insight.riskNote, CoralLoss)

        OutlinedButton(
            onClick = onShareWhatsApp,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("share_chain_insight_whatsapp")
        ) {
            Icon(Icons.Default.Share, contentDescription = null, tint = WhatsAppGreen, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Share OI Brief on WhatsApp", color = WhatsAppGreen)
        }
    }
}

@Composable
private fun InsightField(label: String, body: String, accent: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label.uppercase(Locale.US), style = MaterialTheme.typography.labelSmall, color = accent)
        Text(body, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
    }
}

@Composable
private fun BuildupLegendChip(tag: String, meaning: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(tag, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = color)
        Text(meaning, style = MaterialTheme.typography.labelSmall, color = TextMuted)
    }
}
