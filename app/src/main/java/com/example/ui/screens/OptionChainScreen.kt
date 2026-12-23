package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FilterListOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.AlchemistQuantEngine
import com.example.domain.AlchemistStrategy
import com.example.domain.ChainSideMode
import com.example.domain.ExpiryCycle
import com.example.domain.ExpirySelectorEngine
import com.example.domain.FormatUtils
import com.example.domain.MarketSnapshot
import com.example.domain.OiBuildup
import com.example.domain.OptionChainEngine
import com.example.domain.OptionChainFilter
import com.example.domain.OptionChainRow
import com.example.domain.OptionChainSnapshot
import com.example.domain.OptionLegQuote
import com.example.domain.OptionSide
import com.example.domain.TradeMode
import com.example.domain.UnderlyingIndex
import com.example.ui.MainUiState
import com.example.ui.components.GlassCard
import com.example.ui.components.IvSmileCurveChart
import com.example.ui.components.MaxPainCurveFullChart
import com.example.ui.components.MetricStatBlock
import com.example.ui.components.OptionChainFilterBar
import com.example.ui.components.StatusPill
import com.example.ui.components.StrikeGreeksDetailSheet
import com.example.ui.theme.AlchemistGold
import com.example.ui.theme.CoralLoss
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanInfo
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.NumericLarge
import com.example.ui.theme.NumericSmall
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateHighest
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.abs

private fun oiBuildupColor(buildup: OiBuildup): Color = when (buildup) {
    OiBuildup.LONG_BUILDUP -> EmeraldProfit
    OiBuildup.SHORT_COVERING -> CyanInfo
    OiBuildup.SHORT_BUILDUP -> CoralLoss
    OiBuildup.LONG_UNWINDING -> AlchemistGold
    OiBuildup.NEUTRAL -> TextMuted
}

/**
 * Dedicated full-screen Live Indian Options Chain Viewer supporting:
 * - All NSE/BSE index underlyings (NIFTY, BANKNIFTY, FINNIFTY, MIDCPNIFTY, SENSEX)
 * - Autonomous & manual expiry cycle selection
 * - Real-time streaming ticks with Freeze/Live toggle & manual refresh
 * - Strike range, moneyness, exact strike slider, IV%, |Delta| band, side & sort filters
 * - 3 views: T-Chain Matrix (LTP, IV, Δ, OI), Greeks & IV Smile, and OI / Max Pain Curve
 * - Interactive strike detail ModalBottomSheet with live Black-Scholes IV/Delta simulator
 */
@Composable
fun OptionChainScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onSelectIndex: (UnderlyingIndex) -> Unit,
    onRefreshTick: () -> Unit,
    onExecuteChainLeg: (OptionChainSnapshot, OptionLegQuote, OptionSide) -> Unit,
    onShareChainLegWhatsApp: (OptionChainSnapshot, OptionLegQuote) -> Unit
) {
    val selectedIndex = state.settings.preferredIndex
    val isLiveMode = state.settings.tradeMode == TradeMode.LIVE
    val liveSnapshot = state.snapshots[selectedIndex] ?: AlchemistQuantEngine.initialSnapshots()[selectedIndex]!!

    var streamPaused by remember { mutableStateOf(false) }
    var frozenSnapshot by remember(selectedIndex) { mutableStateOf<MarketSnapshot?>(null) }
    val activeSnapshot = if (streamPaused) frozenSnapshot ?: liveSnapshot else liveSnapshot

    var manualExpiryCycle by remember(selectedIndex) { mutableStateOf<ExpiryCycle?>(null) }
    var filter by remember(selectedIndex) { mutableStateOf(OptionChainFilter()) }
    var showAdvFilters by remember { mutableStateOf(false) }
    var viewMode by remember { mutableIntStateOf(0) } // 0=Chain, 1=Greeks & IV, 2=OI & Max Pain
    var selectedStrikeForSheet by remember { mutableStateOf<Int?>(null) }

    val expiryDecision = remember(activeSnapshot) {
        ExpirySelectorEngine.selectOptimalExpiry(activeSnapshot, AlchemistStrategy.VWAP_CPR_MOMENTUM)
    }
    val chosenExpiry = remember(expiryDecision, manualExpiryCycle) {
        manualExpiryCycle?.let { c ->
            expiryDecision.candidates.firstOrNull { it.candidate.cycle == c }?.candidate
        } ?: expiryDecision.selected
    }

    val liveNseChain = state.liveNseChains[selectedIndex]
    val chain = remember(activeSnapshot, chosenExpiry, liveNseChain, manualExpiryCycle, streamPaused) {
        if (!streamPaused && manualExpiryCycle == null && liveNseChain != null) {
            liveNseChain
        } else {
            OptionChainEngine.buildLiveChain(
                snapshot = activeSnapshot,
                strikesEachSide = 10,
                expiryOverride = chosenExpiry
            )
        }
    }
    val isRealNseChain = !streamPaused && manualExpiryCycle == null && liveNseChain != null
    val skew = remember(chain) { OptionChainEngine.computeIvSkewMetrics(chain) }
    val filteredRows = remember(chain, filter) { OptionChainEngine.filterAndSortRows(chain, filter) }
    val maxOi = remember(chain.rows) {
        chain.rows.maxOfOrNull { maxOf(it.call.oi, it.put.oi) }?.coerceAtLeast(1L) ?: 1L
    }
    val chainMinStrike = chain.rows.minOfOrNull { it.strike } ?: chain.atmStrike
    val chainMaxStrike = chain.rows.maxOfOrNull { it.strike } ?: chain.atmStrike

    // Subtle flash color when live spot changes
    var previousSpot by remember(selectedIndex) { mutableStateOf(activeSnapshot.spot) }
    var tickFlash by remember { mutableStateOf(Color.Transparent) }
    LaunchedEffect(activeSnapshot.spot) {
        if (activeSnapshot.spot > previousSpot) {
            tickFlash = EmeraldProfit.copy(alpha = 0.22f)
        } else if (activeSnapshot.spot < previousSpot) {
            tickFlash = CoralLoss.copy(alpha = 0.22f)
        }
        previousSpot = activeSnapshot.spot
    }
    val spotCardGlow by animateColorAsState(
        targetValue = tickFlash,
        animationSpec = tween(durationMillis = 320),
        label = "spot_flash"
    )
    LaunchedEffect(tickFlash) {
        if (tickFlash != Color.Transparent) {
            kotlinx.coroutines.delay(360L)
            tickFlash = Color.Transparent
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        // Sticky Institutional Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SlateSurface)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("option_chain_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_navigate_back),
                        tint = TextPrimary
                    )
                }
                Column {
                    Text(
                        text = stringResource(R.string.option_chain_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        maxLines = 1
                    )
                    Text(
                        text = "${selectedIndex.symbol} · ${selectedIndex.exchange} · Lot ${selectedIndex.lotSize}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        if (!streamPaused) {
                            frozenSnapshot = liveSnapshot
                            streamPaused = true
                        } else {
                            streamPaused = false
                            frozenSnapshot = null
                        }
                    },
                    modifier = Modifier.testTag("option_chain_stream_toggle")
                ) {
                    Icon(
                        imageVector = if (streamPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = if (streamPaused) "Resume live stream" else "Freeze quotes",
                        tint = if (streamPaused) AlchemistGold else EmeraldProfit
                    )
                }
                IconButton(
                    onClick = {
                        streamPaused = false
                        frozenSnapshot = null
                        onRefreshTick()
                    },
                    modifier = Modifier.testTag("option_chain_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh quotes",
                        tint = CyanInfo
                    )
                }
            }
        }
        HorizontalDivider(color = SlateOutline.copy(alpha = 0.65f))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Underlying Index & Expiry Selector
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(UnderlyingIndex.entries) { idx ->
                            FilterChip(
                                selected = idx == selectedIndex,
                                onClick = { onSelectIndex(idx) },
                                label = { Text(idx.symbol, style = MaterialTheme.typography.labelMedium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = EmeraldContainer,
                                    selectedLabelColor = EmeraldProfit
                                ),
                                modifier = Modifier.testTag("chain_index_${idx.symbol}")
                            )
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = manualExpiryCycle == null,
                                onClick = { manualExpiryCycle = null },
                                label = { Text("AUTO · ${expiryDecision.selected.displayLabel}", style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GoldContainer,
                                    selectedLabelColor = AlchemistGold
                                ),
                                modifier = Modifier.testTag("chain_exp_AUTO")
                            )
                        }
                        items(expiryDecision.candidates) { item ->
                            val c = item.candidate
                            FilterChip(
                                selected = manualExpiryCycle == c.cycle,
                                onClick = { manualExpiryCycle = c.cycle },
                                label = { Text("${c.cycle.shortCode} ${c.displayLabel} (${c.daysToExpiry}d)", style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyanContainer,
                                    selectedLabelColor = CyanInfo
                                ),
                                modifier = Modifier.testTag("chain_exp_${c.cycle.shortCode}")
                            )
                        }
                    }
                }
            }

            // Live Spot, VIX, PCR, Max Pain & IV Skew Hero Strip
            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = if (streamPaused) AlchemistGold.copy(alpha = 0.45f) else CyanInfo.copy(alpha = 0.35f),
                    backgroundColor = SlateSurface
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(spotCardGlow)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "₹${FormatUtils.formatPrice(chain.spot)}",
                                        style = NumericLarge.copy(fontWeight = FontWeight.Bold),
                                        color = if (activeSnapshot.changePct >= 0) EmeraldProfit else CoralLoss
                                    )
                                    Text(
                                        text = FormatUtils.formatPct(activeSnapshot.changePct),
                                        style = NumericSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (activeSnapshot.changePct >= 0) EmeraldProfit else CoralLoss
                                    )
                                }
                                Text(
                                    text = "ATM ${chain.atmStrike} · ${chain.expiryLabel} · ${FormatUtils.formatShortTime(chain.updatedAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            StatusPill(
                                label = when {
                                    streamPaused -> "FROZEN"
                                    isRealNseChain -> "LIVE NSE CHAIN"
                                    !activeSnapshot.isSimulated && activeSnapshot.exchangeSource in setOf("NSE", "BSE") -> "${activeSnapshot.exchangeSource} SPOT · BS"
                                    !activeSnapshot.isSimulated -> "BACKUP SPOT · BS"
                                    else -> "OFFLINE · CACHED"
                                },
                                color = when {
                                    streamPaused -> AlchemistGold
                                    isRealNseChain -> EmeraldProfit
                                    !activeSnapshot.isSimulated && activeSnapshot.exchangeSource in setOf("NSE", "BSE") -> CyanInfo
                                    !activeSnapshot.isSimulated -> AlchemistGold
                                    else -> CoralLoss
                                },
                                showDot = true
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MetricStatBlock("PCR (OI)", String.format(Locale.US, "%.2f", chain.pcrOi), if (chain.pcrOi >= 1.0) EmeraldProfit else CoralLoss)
                            MetricStatBlock("MAX PAIN", "${chain.maxPainStrike}", AlchemistGold)
                            MetricStatBlock("ATM IV", "${skew.avgAtmIv}%", CyanInfo)
                            MetricStatBlock("25Δ SKEW", "${if (skew.putCallSkew25d >= 0) "+" else ""}${skew.putCallSkew25d}%", if (skew.putCallSkew25d > 0) AlchemistGold else EmeraldProfit)
                            MetricStatBlock("VIX", String.format(Locale.US, "%.2f", chain.indiaVix), TextPrimary)
                        }
                    }
                }
            }

            // Strike Price, IV & Delta Filter Bar
            item {
                OptionChainFilterBar(
                    filter = filter,
                    chainMinStrike = chainMinStrike,
                    chainMaxStrike = chainMaxStrike,
                    strikeStep = selectedIndex.strikeStep,
                    matchedCount = filteredRows.size,
                    totalCount = chain.rows.size,
                    expanded = showAdvFilters,
                    onToggleExpanded = { showAdvFilters = !showAdvFilters },
                    onUpdateFilter = { filter = it },
                    onReset = { filter = OptionChainFilter() }
                )
            }

            // View Mode Segmented Switcher
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = viewMode == 0,
                        onClick = { viewMode = 0 },
                        shape = SegmentedButtonDefaults.itemShape(0, 3),
                        modifier = Modifier.testTag("chain_tab_matrix")
                    ) {
                        Text("Chain", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                    SegmentedButton(
                        selected = viewMode == 1,
                        onClick = { viewMode = 1 },
                        shape = SegmentedButtonDefaults.itemShape(1, 3),
                        modifier = Modifier.testTag("chain_tab_greeks")
                    ) {
                        Text("IV & Greeks", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                    SegmentedButton(
                        selected = viewMode == 2,
                        onClick = { viewMode = 2 },
                        shape = SegmentedButtonDefaults.itemShape(2, 3),
                        modifier = Modifier.testTag("chain_tab_oi")
                    ) {
                        Text("OI & MP", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
            }

            // View-specific header / chart
            when (viewMode) {
                1 -> item {
                    IvSmileCurveChart(
                        rows = if (filteredRows.size >= 2) filteredRows else chain.rows,
                        atmStrike = chain.atmStrike,
                        skew = skew
                    )
                }

                2 -> item {
                    MaxPainCurveFullChart(
                        chain = chain,
                        rows = if (filteredRows.size >= 2) filteredRows else chain.rows
                    )
                }
            }

            // Column Header Row
            item {
                OptionChainColumnHeader(viewMode = viewMode, sideMode = filter.sideMode)
            }

            // Empty Filter State
            if (filteredRows.isEmpty()) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.FilterListOff, contentDescription = null, tint = AlchemistGold, modifier = Modifier.size(28.dp))
                            Text("No Strikes Match Filters", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(
                                text = "Widen the strike price range, IV %, or |Delta| band to view live contracts.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                textAlign = TextAlign.Center
                            )
                            OutlinedButton(
                                onClick = { filter = OptionChainFilter() },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Reset All Filters", color = EmeraldProfit)
                            }
                        }
                    }
                }
            } else {
                items(filteredRows, key = { it.strike }) { row ->
                    when (viewMode) {
                        0 -> LiveMatrixStrikeRow(
                            row = row,
                            sideMode = filter.sideMode,
                            maxOi = maxOi,
                            onClick = { selectedStrikeForSheet = row.strike }
                        )

                        1 -> GreeksAndIvStrikeRow(
                            row = row,
                            sideMode = filter.sideMode,
                            onClick = { selectedStrikeForSheet = row.strike }
                        )

                        else -> OiDistributionStrikeRow(
                            row = row,
                            maxOi = maxOi,
                            onClick = { selectedStrikeForSheet = row.strike }
                        )
                    }
                }
            }
        }
    }

    // Strike Detail + Interactive IV & Delta What-If Simulator Sheet
    val sheetRow = selectedStrikeForSheet?.let { k -> chain.rows.firstOrNull { it.strike == k } }
    if (sheetRow != null) {
        StrikeGreeksDetailSheet(
            chain = chain,
            row = sheetRow,
            isLiveMode = isLiveMode,
            onDismiss = { selectedStrikeForSheet = null },
            onExecuteLeg = { leg, side ->
                onExecuteChainLeg(chain, leg, side)
                selectedStrikeForSheet = null
            },
            onShareLegWhatsApp = { leg ->
                onShareChainLegWhatsApp(chain, leg)
            }
        )
    }
}

@Composable
private fun OptionChainColumnHeader(viewMode: Int, sideMode: ChainSideMode) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(SlateHighest)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        when {
            viewMode == 0 && sideMode == ChainSideMode.BOTH -> {
                Text("CE LTP · IV · Δ", style = MaterialTheme.typography.labelSmall, color = CoralLoss, modifier = Modifier.weight(1f))
                Text("STRIKE", style = MaterialTheme.typography.labelSmall, color = TextPrimary, textAlign = TextAlign.Center, modifier = Modifier.width(68.dp))
                Text("Δ · IV · PE LTP", style = MaterialTheme.typography.labelSmall, color = EmeraldProfit, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            }

            viewMode == 0 && sideMode == ChainSideMode.CALLS_ONLY -> {
                Text("STRIKE", style = MaterialTheme.typography.labelSmall, color = TextPrimary, modifier = Modifier.width(72.dp))
                Text("LTP / CHG%", style = MaterialTheme.typography.labelSmall, color = CoralLoss, modifier = Modifier.weight(1f))
                Text("IV / Δ", style = MaterialTheme.typography.labelSmall, color = CyanInfo, textAlign = TextAlign.Center, modifier = Modifier.width(86.dp))
                Text("OI", style = MaterialTheme.typography.labelSmall, color = CoralLoss, textAlign = TextAlign.End, modifier = Modifier.width(64.dp))
            }

            viewMode == 0 -> {
                Text("STRIKE", style = MaterialTheme.typography.labelSmall, color = TextPrimary, modifier = Modifier.width(72.dp))
                Text("LTP / CHG%", style = MaterialTheme.typography.labelSmall, color = EmeraldProfit, modifier = Modifier.weight(1f))
                Text("IV / Δ", style = MaterialTheme.typography.labelSmall, color = CyanInfo, textAlign = TextAlign.Center, modifier = Modifier.width(86.dp))
                Text("OI", style = MaterialTheme.typography.labelSmall, color = EmeraldProfit, textAlign = TextAlign.End, modifier = Modifier.width(64.dp))
            }

            viewMode == 1 -> {
                Text("CE IV · Δ · Θ", style = MaterialTheme.typography.labelSmall, color = CoralLoss, modifier = Modifier.weight(1f))
                Text("STRIKE", style = MaterialTheme.typography.labelSmall, color = TextPrimary, textAlign = TextAlign.Center, modifier = Modifier.width(68.dp))
                Text("Θ · Δ · PE IV", style = MaterialTheme.typography.labelSmall, color = EmeraldProfit, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            }

            else -> {
                Text("CALL OI · ΔOI%", style = MaterialTheme.typography.labelSmall, color = CoralLoss, modifier = Modifier.weight(1f))
                Text("STRIKE", style = MaterialTheme.typography.labelSmall, color = TextPrimary, textAlign = TextAlign.Center, modifier = Modifier.width(68.dp))
                Text("ΔOI% · PUT OI", style = MaterialTheme.typography.labelSmall, color = EmeraldProfit, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun LiveMatrixStrikeRow(
    row: OptionChainRow,
    sideMode: ChainSideMode,
    maxOi: Long,
    onClick: () -> Unit
) {
    val borderCol = when {
        row.isAtm -> CyanInfo.copy(alpha = 0.72f)
        row.isMaxPain -> AlchemistGold.copy(alpha = 0.48f)
        else -> SlateOutline.copy(alpha = 0.35f)
    }
    val callItmTint = if (row.call.moneyness.name == "ITM") AlchemistGold.copy(alpha = 0.08f) else Color.Transparent
    val putItmTint = if (row.put.moneyness.name == "ITM") AlchemistGold.copy(alpha = 0.08f) else Color.Transparent

    if (sideMode != ChainSideMode.BOTH) {
        val leg = if (sideMode == ChainSideMode.CALLS_ONLY) row.call else row.put
        val accent = if (sideMode == ChainSideMode.CALLS_ONLY) CoralLoss else EmeraldProfit
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(if (row.isAtm) CyanContainer.copy(alpha = 0.38f) else SlateSurface)
                .border(1.dp, borderCol, RoundedCornerShape(8.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 9.dp)
                .testTag("full_chain_row_${row.strike}"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StrikeBadgeCell(row = row, width = 72.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text("₹${FormatUtils.formatPrice(leg.ltp)}", style = NumericSmall.copy(fontWeight = FontWeight.SemiBold), color = TextPrimary)
                Text(
                    text = "${FormatUtils.formatPct(leg.changePct)} · ${leg.buildup.shortTag}",
                    style = MaterialTheme.typography.labelSmall,
                    color = oiBuildupColor(leg.buildup)
                )
            }
            Column(modifier = Modifier.width(86.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${leg.iv}%", style = NumericSmall, color = AlchemistGold)
                Text("Δ ${String.format(Locale.US, "%.2f", leg.delta)}", style = NumericSmall, color = CyanInfo)
            }
            Column(modifier = Modifier.width(64.dp), horizontalAlignment = Alignment.End) {
                Text(OptionChainEngine.formatCompactOi(leg.oi), style = NumericSmall, color = accent)
                Text(FormatUtils.formatPct(leg.oiChangePct), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
        }
        return
    }

    val callFrac = (row.call.oi.toFloat() / maxOi.toFloat()).coerceIn(0.03f, 1f)
    val putFrac = (row.put.oi.toFloat() / maxOi.toFloat()).coerceIn(0.03f, 1f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (row.isAtm) CyanContainer.copy(alpha = 0.34f) else SlateSurface)
            .border(1.dp, borderCol, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp, horizontal = 4.dp)
            .testTag("full_chain_row_${row.strike}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // CALL side cell with subtle OI depth bar
        Box(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(6.dp))
                .background(callItmTint)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            contentAlignment = Alignment.CenterEnd
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(callFrac)
                    .height(2.dp)
                    .align(Alignment.BottomEnd)
                    .background(CoralLoss.copy(alpha = if (row.isCallWall) 0.9f else 0.45f))
            )
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = row.call.buildup.shortTag,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = oiBuildupColor(row.call.buildup)
                    )
                    Text(
                        text = "₹${FormatUtils.formatPrice(row.call.ltp)}",
                        style = NumericSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPrimary
                    )
                }
                Text(
                    text = "${row.call.iv}% · Δ${String.format(Locale.US, "%.2f", row.call.delta)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1
                )
            }
        }

        StrikeBadgeCell(row = row, width = 68.dp)

        // PUT side cell with subtle OI depth bar
        Box(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(6.dp))
                .background(putItmTint)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(putFrac)
                    .height(2.dp)
                    .align(Alignment.BottomStart)
                    .background(EmeraldProfit.copy(alpha = if (row.isPutWall) 0.9f else 0.45f))
            )
            Column(horizontalAlignment = Alignment.Start, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "₹${FormatUtils.formatPrice(row.put.ltp)}",
                        style = NumericSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPrimary
                    )
                    Text(
                        text = row.put.buildup.shortTag,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = oiBuildupColor(row.put.buildup)
                    )
                }
                Text(
                    text = "Δ${String.format(Locale.US, "%.2f", row.put.delta)} · ${row.put.iv}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun GreeksAndIvStrikeRow(
    row: OptionChainRow,
    sideMode: ChainSideMode,
    onClick: () -> Unit
) {
    val borderCol = if (row.isAtm) CyanInfo.copy(alpha = 0.72f) else SlateOutline.copy(alpha = 0.35f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (row.isAtm) CyanContainer.copy(alpha = 0.34f) else SlateSurface)
            .border(1.dp, borderCol, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp)
            .testTag("greeks_chain_row_${row.strike}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (sideMode != ChainSideMode.PUTS_ONLY) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "IV ${row.call.iv}% · Δ ${String.format(Locale.US, "%.3f", row.call.delta)}",
                    style = NumericSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = CoralLoss
                )
                Text(
                    text = "Γ ${String.format(Locale.US, "%.4f", row.call.gamma)} · Θ ${String.format(Locale.US, "%.1f", row.call.theta)} · ν ${String.format(Locale.US, "%.1f", row.call.vega)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1
                )
            }
        }
        StrikeBadgeCell(row = row, width = 68.dp)
        if (sideMode != ChainSideMode.CALLS_ONLY) {
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text(
                    text = "Δ ${String.format(Locale.US, "%.3f", row.put.delta)} · IV ${row.put.iv}%",
                    style = NumericSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = EmeraldProfit
                )
                Text(
                    text = "ν ${String.format(Locale.US, "%.1f", row.put.vega)} · Θ ${String.format(Locale.US, "%.1f", row.put.theta)} · Γ ${String.format(Locale.US, "%.4f", row.put.gamma)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun OiDistributionStrikeRow(
    row: OptionChainRow,
    maxOi: Long,
    onClick: () -> Unit
) {
    val callFrac = (row.call.oi.toFloat() / maxOi.toFloat()).coerceIn(0.03f, 1f)
    val putFrac = (row.put.oi.toFloat() / maxOi.toFloat()).coerceIn(0.03f, 1f)
    val borderCol = when {
        row.isAtm -> CyanInfo.copy(alpha = 0.7f)
        row.isMaxPain -> AlchemistGold.copy(alpha = 0.55f)
        else -> SlateOutline.copy(alpha = 0.3f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (row.isAtm) CyanContainer.copy(alpha = 0.32f) else SlateSurface)
            .border(1.dp, borderCol, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 7.dp)
            .testTag("oi_chain_row_${row.strike}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(30.dp),
            contentAlignment = Alignment.CenterEnd
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(callFrac)
                    .fillMaxHeight(0.75f)
                    .clip(RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp))
                    .background(CoralLoss.copy(alpha = if (row.isCallWall) 0.42f else 0.20f))
            )
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(end = 4.dp)) {
                Text(OptionChainEngine.formatCompactOi(row.call.oi), style = NumericSmall, color = TextPrimary)
                Text(
                    text = "${row.call.buildup.shortTag} ${FormatUtils.formatPct(row.call.oiChangePct)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = oiBuildupColor(row.call.buildup)
                )
            }
        }

        StrikeBadgeCell(row = row, width = 68.dp)

        Box(
            modifier = Modifier
                .weight(1f)
                .height(30.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(putFrac)
                    .fillMaxHeight(0.75f)
                    .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp))
                    .background(EmeraldProfit.copy(alpha = if (row.isPutWall) 0.42f else 0.20f))
            )
            Column(horizontalAlignment = Alignment.Start, modifier = Modifier.padding(start = 4.dp)) {
                Text(OptionChainEngine.formatCompactOi(row.put.oi), style = NumericSmall, color = TextPrimary)
                Text(
                    text = "${FormatUtils.formatPct(row.put.oiChangePct)} ${row.put.buildup.shortTag}",
                    style = MaterialTheme.typography.labelSmall,
                    color = oiBuildupColor(row.put.buildup)
                )
            }
        }
    }
}

@Composable
private fun StrikeBadgeCell(row: OptionChainRow, width: androidx.compose.ui.unit.Dp) {
    Column(
        modifier = Modifier.width(width),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "${row.strike}",
            style = NumericSmall.copy(
                fontWeight = if (row.isAtm || row.isMaxPain) FontWeight.Bold else FontWeight.SemiBold
            ),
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
                },
                maxLines = 1
            )
        }
    }
}
