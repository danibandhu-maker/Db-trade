package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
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
import com.example.domain.ChartAssetGroup
import com.example.domain.ChartCatalog
import com.example.domain.ChartTimeframe
import com.example.domain.FormatUtils
import com.example.domain.IndicatorBundle
import com.example.domain.IndicatorSettings
import com.example.domain.LiveChartUiState
import com.example.domain.TechnicalIndicatorEngine
import com.example.ui.components.GlassCard
import com.example.ui.components.MacdMpChart
import com.example.ui.components.PriceSupertrendCandleChart
import com.example.ui.components.RsiMpChart
import com.example.ui.components.StatusPill
import com.example.ui.components.SyncedChartGroup
import com.example.ui.theme.AlchemistGold
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralLoss
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanInfo
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.NumericLarge
import com.example.ui.theme.NumericMedium
import com.example.ui.theme.NumericSmall
import com.example.ui.theme.ObsidianBg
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
import kotlin.math.roundToInt

/**
 * Full-screen interactive real-time Candlestick Chart terminal powered by MPAndroidChart.
 * Supports synchronized Supertrend, EMA 20/50, RSI, and MACD across Indian Indices, Forex,
 * Commodities, and Crypto using live Binance & Yahoo Finance feeds.
 */
@Composable
fun LiveChartScreen(
    chartState: LiveChartUiState,
    onBack: () -> Unit,
    onSetActive: (Boolean) -> Unit,
    onSetFrozen: (Boolean) -> Unit,
    onSelectInstrument: (String) -> Unit,
    onSelectTimeframe: (ChartTimeframe) -> Unit,
    onUpdateSettings: ((IndicatorSettings) -> IndicatorSettings) -> Unit,
    onRefreshNow: () -> Unit,
    onShareWhatsApp: (String) -> Unit
) {
    DisposableEffect(Unit) {
        onSetActive(true)
        onDispose { onSetActive(false) }
    }

    var frozen by remember { mutableStateOf(false) }
    var selectedGroup by remember(chartState.instrument.id) { mutableStateOf(chartState.instrument.group) }
    var inspectedBarIdx by remember(chartState.instrument.id, chartState.timeframe) { mutableStateOf<Int?>(null) }
    var showTuningSheet by remember { mutableStateOf(false) }
    val syncGroup = remember { SyncedChartGroup() }

    val bundle = chartState.bundle
    val instrument = chartState.instrument
    val settings = chartState.settings
    val groupInstruments = remember(selectedGroup) {
        ChartCatalog.instruments.filter { it.group == selectedGroup }
    }

    val statusColor = when {
        frozen -> AlchemistGold
        chartState.isLive -> EmeraldProfit
        chartState.sourceLabel.startsWith("CACHED") -> AlchemistGold
        chartState.sourceLabel == "CONNECTING" -> CyanInfo
        else -> CoralLoss
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        // Sticky Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SlateSurface)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("live_charts_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_navigate_back),
                        tint = TextPrimary
                    )
                }
                Column(modifier = Modifier.padding(start = 2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = instrument.symbol,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary,
                            maxLines = 1
                        )
                        StatusPill(
                            label = if (frozen) "FROZEN" else chartState.sourceLabel,
                            color = statusColor,
                            showDot = chartState.isLive && !frozen
                        )
                    }
                    Text(
                        text = "${instrument.displayName} · ${chartState.timeframe.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { showTuningSheet = true },
                    modifier = Modifier.testTag("live_charts_tune_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = stringResource(R.string.cd_tune_indicators),
                        tint = CyanInfo
                    )
                }
                IconButton(
                    onClick = {
                        frozen = !frozen
                        onSetFrozen(frozen)
                    },
                    modifier = Modifier.testTag("live_charts_freeze_button")
                ) {
                    Icon(
                        imageVector = if (frozen) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = stringResource(R.string.cd_freeze_chart),
                        tint = if (frozen) AlchemistGold else TextSecondary
                    )
                }
                IconButton(
                    onClick = onRefreshNow,
                    modifier = Modifier.testTag("live_charts_refresh_button")
                ) {
                    if (chartState.isRefreshing && bundle != null) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = EmeraldProfit,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.cd_refresh_chart),
                            tint = EmeraldProfit
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = SlateOutline.copy(alpha = 0.6f))

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Asset Group Chips
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ChartAssetGroup.entries) { group ->
                        val selected = selectedGroup == group
                        FilterChip(
                            selected = selected,
                            onClick = { selectedGroup = group },
                            label = { Text(group.label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldContainer,
                                selectedLabelColor = EmeraldProfit,
                                containerColor = SlateElevated,
                                labelColor = TextSecondary
                            ),
                            modifier = Modifier.testTag("chart_group_${group.name.lowercase(Locale.US)}")
                        )
                    }
                }
            }

            // Instrument Picker Chips
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(groupInstruments, key = { it.id }) { item ->
                        val selected = item.id == instrument.id
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectInstrument(item.id) },
                            label = { Text(item.symbol, style = NumericSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanContainer,
                                selectedLabelColor = CyanInfo,
                                containerColor = SlateSurface,
                                labelColor = TextSecondary
                            ),
                            modifier = Modifier.testTag("chart_inst_${item.id}")
                        )
                    }
                }
            }

            // Price & Overall Technical Signal Hero Strip
            item {
                PriceVerdictHeroCard(
                    chartState = chartState,
                    inspectedBarIdx = inspectedBarIdx,
                    onResetInspect = { inspectedBarIdx = null }
                )
            }

            // Timeframe & Indicator Toggle Controls
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ChartTimeframe.entries.forEach { tf ->
                                val selected = chartState.timeframe == tf
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectTimeframe(tf) },
                                    label = { Text(tf.label, style = NumericSmall) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = GoldContainer,
                                        selectedLabelColor = AlchemistGold,
                                        containerColor = SlateSurface,
                                        labelColor = TextSecondary
                                    ),
                                    modifier = Modifier.testTag("chart_tf_${tf.label}")
                                )
                            }
                        }
                        if (bundle != null && bundle.candles.isNotEmpty()) {
                            IconButton(
                                onClick = { syncGroup.resetViewport(bundle.candles.size, 48f) },
                                modifier = Modifier.testTag("chart_reset_zoom")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CenterFocusStrong,
                                    contentDescription = "Reset zoom to latest candles",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            IndicatorToggleChip(
                                label = "Supertrend (${settings.supertrendPeriod},${String.format(Locale.US, "%.1f", settings.supertrendMultiplier)})",
                                selected = settings.showSupertrend,
                                accent = EmeraldProfit,
                                tag = "toggle_supertrend",
                                onClick = { onUpdateSettings { it.copy(showSupertrend = !it.showSupertrend) } }
                            )
                        }
                        item {
                            IndicatorToggleChip(
                                label = "EMA 20/50",
                                selected = settings.showEma,
                                accent = AlchemistGold,
                                tag = "toggle_ema",
                                onClick = { onUpdateSettings { it.copy(showEma = !it.showEma) } }
                            )
                        }
                        item {
                            IndicatorToggleChip(
                                label = "RSI (${settings.rsiPeriod})",
                                selected = settings.showRsi,
                                accent = CyanInfo,
                                tag = "toggle_rsi",
                                onClick = { onUpdateSettings { it.copy(showRsi = !it.showRsi) } }
                            )
                        }
                        item {
                            IndicatorToggleChip(
                                label = "MACD (${settings.macdFast},${settings.macdSlow},${settings.macdSignal})",
                                selected = settings.showMacd,
                                accent = CyanInfo,
                                tag = "toggle_macd",
                                onClick = { onUpdateSettings { it.copy(showMacd = !it.showMacd) } }
                            )
                        }
                    }
                }
            }

            // Loading / Error / Chart Body
            if (chartState.isLoading && bundle == null) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth(), backgroundColor = SlateSurface) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(290.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator(color = EmeraldProfit, strokeWidth = 2.5.dp)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Fetching live ${instrument.symbol} (${chartState.timeframe.label}) candles…",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            } else if (bundle == null || bundle.candles.isEmpty()) {
                item {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = CoralLoss.copy(alpha = 0.45f),
                        backgroundColor = CoralContainer.copy(alpha = 0.4f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = chartState.errorMessage ?: "No live candle data available right now.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = onRefreshNow,
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit, contentColor = ObsidianVoid),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("chart_retry_button")
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Retry Live Feed")
                            }
                        }
                    }
                }
            } else {
                // Non-fatal stale warning banner if feed hiccupped while showing cached bars
                if (chartState.errorMessage != null && !chartState.isLive) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(GoldContainer.copy(alpha = 0.55f))
                                .border(1.dp, AlchemistGold.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Showing last cached bars · tap refresh to retry live feed",
                                style = MaterialTheme.typography.labelSmall,
                                color = AlchemistGold,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Main Candlestick + Supertrend + EMA Chart
                item {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = SlateOutline,
                        backgroundColor = ObsidianVoid
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "CANDLES · ${bundle.candles.size} BARS (PINCH/DRAG)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (settings.showSupertrend) LegendDot("ST", EmeraldProfit)
                                    if (settings.showEma) {
                                        LegendDot("EMA20", CyanInfo)
                                        LegendDot("EMA50", AlchemistGold)
                                    }
                                }
                            }
                            PriceSupertrendCandleChart(
                                instrument = instrument,
                                timeframe = chartState.timeframe,
                                bundle = bundle,
                                settings = settings,
                                syncGroup = syncGroup,
                                onBarSelected = { inspectedBarIdx = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(280.dp)
                                    .testTag("mp_candlestick_chart")
                            )
                        }
                    }
                }

                // RSI Sub-chart
                if (settings.showRsi) {
                    item {
                        val activeIdx = inspectedBarIdx?.takeIf { it in bundle.rsi.indices } ?: bundle.rsi.lastIndex
                        val rsiVal = bundle.rsi.getOrNull(activeIdx)
                        val rsiColor = when {
                            rsiVal == null -> TextMuted
                            rsiVal >= 70.0 -> CoralLoss
                            rsiVal <= 30.0 -> EmeraldProfit
                            else -> CyanInfo
                        }
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = SlateOutline,
                            backgroundColor = ObsidianVoid
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "RSI (${settings.rsiPeriod}) · OB 70 / OS 30",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                    Text(
                                        text = rsiVal?.let { String.format(Locale.US, "%.2f · %s", it, bundle.summary.rsiLabel) } ?: "--",
                                        style = NumericSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = rsiColor
                                    )
                                }
                                RsiMpChart(
                                    instrument = instrument,
                                    timeframe = chartState.timeframe,
                                    bundle = bundle,
                                    syncGroup = syncGroup,
                                    onBarSelected = { inspectedBarIdx = it },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(125.dp)
                                        .testTag("mp_rsi_chart")
                                )
                            }
                        }
                    }
                }

                // MACD Sub-chart
                if (settings.showMacd) {
                    item {
                        val activeIdx = inspectedBarIdx?.takeIf { it in bundle.macd.indices } ?: bundle.macd.lastIndex
                        val pt = bundle.macd.getOrNull(activeIdx)
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = SlateOutline,
                            backgroundColor = ObsidianVoid
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "MACD (${settings.macdFast},${settings.macdSlow},${settings.macdSignal})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                    Text(
                                        text = pt?.let {
                                            String.format(Locale.US, "M %.2f  S %.2f  H %.2f", it.macd, it.signal, it.histogram)
                                        } ?: "--",
                                        style = NumericSmall,
                                        color = if ((pt?.histogram ?: 0.0) >= 0.0) EmeraldProfit else CoralLoss
                                    )
                                }
                                MacdMpChart(
                                    instrument = instrument,
                                    timeframe = chartState.timeframe,
                                    bundle = bundle,
                                    syncGroup = syncGroup,
                                    onBarSelected = { inspectedBarIdx = it },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(135.dp)
                                        .testTag("mp_macd_chart")
                                )
                            }
                        }
                    }
                }

                // Indicator Analysis Matrix Card
                item {
                    IndicatorSummaryCard(bundle = bundle, instrumentSymbol = instrument.symbol, formatPrice = instrument::formatPrice)
                }

                // WhatsApp Share Button
                item {
                    Button(
                        onClick = {
                            onShareWhatsApp(
                                TechnicalIndicatorEngine.formatCandleSignalForWhatsApp(
                                    instrument = instrument,
                                    timeframe = chartState.timeframe,
                                    bundle = bundle,
                                    sourceLabel = chartState.sourceLabel
                                )
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = ObsidianVoid),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("live_chart_share_whatsapp")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Share Technical Analysis on WhatsApp", style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }

    if (showTuningSheet) {
        IndicatorTuningSheet(
            settings = settings,
            onDismiss = { showTuningSheet = false },
            onUpdate = onUpdateSettings
        )
    }
}

@Composable
private fun PriceVerdictHeroCard(
    chartState: LiveChartUiState,
    inspectedBarIdx: Int?,
    onResetInspect: () -> Unit
) {
    val bundle = chartState.bundle
    val inst = chartState.instrument
    val activeIdx = inspectedBarIdx?.takeIf { bundle != null && it in bundle.candles.indices }
        ?: bundle?.candles?.lastIndex
    val bar = activeIdx?.let { bundle?.candles?.getOrNull(it) }
    val changePct = if (bar != null && bar.open > 0.0) ((bar.close - bar.open) / bar.open) * 100.0 else 0.0
    val positive = changePct >= 0.0
    val summary = bundle?.summary

    val biasColor = when (summary?.overallBias) {
        "STRONG BUY", "BUY" -> EmeraldProfit
        "STRONG SELL", "SELL" -> CoralLoss
        else -> AlchemistGold
    }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = biasColor.copy(alpha = 0.35f),
        backgroundColor = SlateElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = bar?.let { inst.formatPrice(it.close) } ?: "--",
                            style = NumericLarge.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        if (bar != null) {
                            StatusPill(
                                label = FormatUtils.formatPct(changePct),
                                color = if (positive) EmeraldProfit else CoralLoss
                            )
                        }
                    }
                    val subtitle = if (inspectedBarIdx != null && bar != null) {
                        "Inspecting bar · ${TechnicalIndicatorEngine.formatAxisTime(bar.timestampMs, chartState.timeframe.isIntraday)} (tap Live to reset)"
                    } else if (chartState.lastSyncMs > 0L) {
                        "Updated ${FormatUtils.formatShortTime(chartState.lastSyncMs)} · Auto-refresh ${chartState.timeframe.refreshIntervalMs / 1000}s"
                    } else {
                        "Connecting to live OHLCV feed…"
                    }
                    Text(subtitle, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }

                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    StatusPill(
                        label = summary?.overallBias ?: "WAITING",
                        color = biasColor,
                        showDot = summary != null
                    )
                    if (inspectedBarIdx != null) {
                        OutlinedButton(
                            onClick = onResetInspect,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("chart_back_to_live")
                        ) {
                            Text("Latest Bar", style = MaterialTheme.typography.labelSmall, color = CyanInfo)
                        }
                    }
                }
            }

            if (bar != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(SlateSurface)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    OhlcMini("O", inst.formatPrice(bar.open), TextPrimary)
                    OhlcMini("H", inst.formatPrice(bar.high), EmeraldProfit)
                    OhlcMini("L", inst.formatPrice(bar.low), CoralLoss)
                    OhlcMini("C", inst.formatPrice(bar.close), if (positive) EmeraldProfit else CoralLoss)
                }
            }
        }
    }
}

@Composable
private fun IndicatorSummaryCard(
    bundle: IndicatorBundle,
    instrumentSymbol: String,
    formatPrice: (Double) -> String
) {
    val s = bundle.summary
    val stColor = when (s.supertrendBullish) {
        true -> EmeraldProfit
        false -> CoralLoss
        null -> TextMuted
    }
    val rsiColor = when {
        s.rsiValue == null -> TextMuted
        s.rsiValue >= 70.0 -> CoralLoss
        s.rsiValue <= 30.0 -> EmeraldProfit
        else -> CyanInfo
    }
    val macdColor = when {
        (s.macdHist ?: 0.0) > 0.0 -> EmeraldProfit
        (s.macdHist ?: 0.0) < 0.0 -> CoralLoss
        else -> TextMuted
    }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = SlateOutline,
        backgroundColor = SlateElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LIVE INDICATOR CONFLUENCE · $instrumentSymbol",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Text(
                    text = "SCORE ${if (s.score >= 0) "+${s.score}" else s.score}",
                    style = NumericSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (s.score >= 20) EmeraldProfit else if (s.score <= -20) CoralLoss else AlchemistGold
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IndicatorTile(
                    label = "SUPERTREND",
                    value = s.supertrendValue?.let { formatPrice(it) } ?: "--",
                    sub = s.supertrendLabel,
                    accent = stColor,
                    modifier = Modifier.weight(1f)
                )
                IndicatorTile(
                    label = "RSI",
                    value = s.rsiValue?.let { String.format(Locale.US, "%.1f", it) } ?: "--",
                    sub = s.rsiLabel,
                    accent = rsiColor,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IndicatorTile(
                    label = "MACD",
                    value = s.macdValue?.let { String.format(Locale.US, "%.3f", it) } ?: "--",
                    sub = s.macdLabel,
                    accent = macdColor,
                    modifier = Modifier.weight(1f)
                )
                IndicatorTile(
                    label = "EMA TREND",
                    value = s.emaTrendLabel,
                    sub = "20 / 50 Cross",
                    accent = AlchemistGold,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun IndicatorTile(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(SlateSurface)
            .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Text(value, style = NumericMedium.copy(fontWeight = FontWeight.Bold), color = TextPrimary, maxLines = 1)
        Text(sub, style = MaterialTheme.typography.labelSmall, color = accent, maxLines = 1)
    }
}

@Composable
private fun IndicatorToggleChip(
    label: String,
    selected: Boolean,
    accent: Color,
    tag: String,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = accent.copy(alpha = 0.18f),
            selectedLabelColor = accent,
            containerColor = SlateSurface,
            labelColor = TextMuted
        ),
        modifier = Modifier.testTag(tag)
    )
}

@Composable
private fun OhlcMini(label: String, value: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Text(value, style = NumericSmall, color = color, maxLines = 1)
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(color)
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IndicatorTuningSheet(
    settings: IndicatorSettings,
    onDismiss: () -> Unit,
    onUpdate: ((IndicatorSettings) -> IndicatorSettings) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SlateSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Indicator Parameters", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
            Text(
                "Changes recompute RSI, MACD & Supertrend immediately on live candles.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            TuningSliderRow(
                label = "RSI Period",
                valueText = "${settings.rsiPeriod}",
                value = settings.rsiPeriod.toFloat(),
                range = 5f..28f,
                accent = CyanInfo,
                onChange = { v -> onUpdate { it.copy(rsiPeriod = v.roundToInt()) } }
            )
            TuningSliderRow(
                label = "Supertrend ATR Period",
                valueText = "${settings.supertrendPeriod}",
                value = settings.supertrendPeriod.toFloat(),
                range = 5f..21f,
                accent = EmeraldProfit,
                onChange = { v -> onUpdate { it.copy(supertrendPeriod = v.roundToInt()) } }
            )
            TuningSliderRow(
                label = "Supertrend Multiplier",
                valueText = String.format(Locale.US, "%.1f×", settings.supertrendMultiplier),
                value = settings.supertrendMultiplier.toFloat(),
                range = 1.0f..5.0f,
                accent = EmeraldProfit,
                onChange = { v ->
                    val snapped = ((v * 2f).roundToInt() / 2.0)
                    onUpdate { it.copy(supertrendMultiplier = snapped) }
                }
            )
            TuningSliderRow(
                label = "MACD Fast / Slow / Sig",
                valueText = "${settings.macdFast} / ${settings.macdSlow} / ${settings.macdSignal}",
                value = settings.macdFast.toFloat(),
                range = 6f..18f,
                accent = AlchemistGold,
                onChange = { v -> onUpdate { it.copy(macdFast = v.roundToInt()) } }
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { onUpdate { IndicatorSettings() } },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("tuning_reset_defaults")
                ) {
                    Text("Reset Defaults", color = TextSecondary)
                }
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit, contentColor = ObsidianVoid),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("tuning_done_button")
                ) {
                    Text("Done")
                }
            }
        }
    }
}

@Composable
private fun TuningSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
            Text(valueText, style = NumericSmall.copy(fontWeight = FontWeight.Bold), color = accent)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = SlateHighest
            )
        )
    }
}
