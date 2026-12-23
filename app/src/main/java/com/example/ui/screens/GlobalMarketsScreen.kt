package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import com.example.domain.ChartCatalog
import com.example.domain.FormatUtils
import com.example.domain.GlobalAssetQuote
import com.example.domain.GlobalMarketCategory
import com.example.domain.GlobalMarketsFormatter
import com.example.domain.GlobalMarketsState
import com.example.ui.components.GlassCard
import com.example.ui.components.MetricStatBlock
import com.example.ui.components.SparklineChart
import com.example.ui.components.StatusPill
import com.example.ui.theme.AlchemistGold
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

private fun categoryAccent(cat: GlobalMarketCategory): Color = when (cat) {
    GlobalMarketCategory.FOREX -> CyanInfo
    GlobalMarketCategory.COMMODITIES -> AlchemistGold
    GlobalMarketCategory.CRYPTO -> EmeraldProfit
}

/**
 * Full-screen live Global Markets terminal covering:
 * - Forex (USD/INR, EUR/INR, GBP/INR, JPY/INR, EUR/USD, GBP/USD, USD/JPY)
 * - Commodities (Gold, Silver, WTI Crude, Brent, Natural Gas, Copper + live INR units)
 * - Crypto (BTC, ETH, SOL, BNB, XRP, DOGE via Binance/CoinGecko/Yahoo failover)
 */
@Composable
fun GlobalMarketsScreen(
    globalState: GlobalMarketsState,
    onBack: () -> Unit,
    onRefreshNow: () -> Unit,
    onShareWhatsApp: (GlobalAssetQuote) -> Unit,
    onOpenChart: (GlobalAssetQuote) -> Unit = {}
) {
    var selectedCategory by remember { mutableStateOf<GlobalMarketCategory?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var frozen by remember { mutableStateOf(false) }
    var frozenSnapshot by remember { mutableStateOf<GlobalMarketsState?>(null) }
    var selectedAssetId by remember { mutableStateOf<String?>(null) }

    val displayState = if (frozen) frozenSnapshot ?: globalState else globalState
    val filteredAssets = remember(displayState.assets, selectedCategory, searchQuery) {
        GlobalMarketsFormatter.filterAssets(displayState.assets, selectedCategory, searchQuery)
    }

    val statusColor = when {
        frozen -> AlchemistGold
        displayState.statusLabel == "LIVE ALL" || displayState.statusLabel == "LIVE FEED" -> EmeraldProfit
        displayState.statusLabel == "PARTIAL LIVE" -> AlchemistGold
        displayState.statusLabel == "CONNECTING" -> CyanInfo
        else -> CoralLoss
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        // Sticky Top Header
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
                    modifier = Modifier.testTag("global_markets_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_navigate_back),
                        tint = TextPrimary
                    )
                }
                Column {
                    Text(
                        text = stringResource(R.string.global_markets_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        maxLines = 1
                    )
                    Text(
                        text = "Forex · Commodities · Crypto",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        if (!frozen) {
                            frozenSnapshot = globalState
                            frozen = true
                        } else {
                            frozen = false
                            frozenSnapshot = null
                        }
                    },
                    modifier = Modifier.testTag("global_markets_freeze_button")
                ) {
                    Icon(
                        imageVector = if (frozen) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = if (frozen) "Resume live quotes" else "Freeze quotes",
                        tint = if (frozen) AlchemistGold else EmeraldProfit
                    )
                }
                IconButton(
                    onClick = {
                        frozen = false
                        frozenSnapshot = null
                        onRefreshNow()
                    },
                    modifier = Modifier.testTag("global_markets_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh global quotes",
                        tint = CyanInfo
                    )
                }
            }
        }
        HorizontalDivider(color = SlateOutline.copy(alpha = 0.65f))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Live Feed Summary Hero Card
            item {
                val usdInr = displayState.assets.firstOrNull { it.id == "FX_USDINR" }
                val gold = displayState.assets.firstOrNull { it.id == "CM_GOLD" }
                val crude = displayState.assets.firstOrNull { it.id == "CM_CRUDE" }
                val btc = displayState.assets.firstOrNull { it.id == "CR_BTC" }

                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = statusColor.copy(alpha = 0.42f),
                    backgroundColor = SlateSurface
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(
                                label = when {
                                    frozen -> "FROZEN"
                                    displayState.isSyncing -> "SYNCING…"
                                    else -> displayState.statusLabel
                                },
                                color = statusColor,
                                showDot = true
                            )
                            if (displayState.lastSyncMs > 0L) {
                                Text(
                                    text = "Updated ${FormatUtils.formatShortTime(displayState.lastSyncMs)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }

                        Text(
                            text = displayState.sourceSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MetricStatBlock(
                                label = "USD/INR",
                                value = usdInr?.let { "₹${String.format(Locale.US, "%.2f", it.price)}" } ?: "--",
                                valueColor = CyanInfo
                            )
                            MetricStatBlock(
                                label = "GOLD",
                                value = gold?.let { "$${String.format(Locale.US, "%.0f", it.price)}" } ?: "--",
                                valueColor = AlchemistGold
                            )
                            MetricStatBlock(
                                label = "CRUDE",
                                value = crude?.let { "$${String.format(Locale.US, "%.1f", it.price)}" } ?: "--",
                                valueColor = TextPrimary
                            )
                            MetricStatBlock(
                                label = "BTC",
                                value = btc?.let { "$${String.format(Locale.US, "%.0f", it.price)}" } ?: "--",
                                valueColor = EmeraldProfit
                            )
                        }
                    }
                }
            }

            // Category Filter Chips
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = { selectedCategory = null },
                            label = { Text("All (${displayState.assets.size})", style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanContainer,
                                selectedLabelColor = CyanInfo
                            ),
                            modifier = Modifier.testTag("global_cat_ALL")
                        )
                    }
                    items(GlobalMarketCategory.entries) { cat ->
                        val count = displayState.assets.count { it.category == cat }
                        val accent = categoryAccent(cat)
                        val container = when (cat) {
                            GlobalMarketCategory.FOREX -> CyanContainer
                            GlobalMarketCategory.COMMODITIES -> GoldContainer
                            GlobalMarketCategory.CRYPTO -> EmeraldContainer
                        }
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text("${cat.label} ($count)", style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = container,
                                selectedLabelColor = accent
                            ),
                            modifier = Modifier.testTag("global_cat_${cat.name}")
                        )
                    }
                }
            }

            // Search Box
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.search_global_hint), color = TextMuted) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextSecondary) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search", tint = TextSecondary)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanInfo,
                        unfocusedBorderColor = SlateOutline,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = SlateElevated,
                        unfocusedContainerColor = SlateElevated
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("global_markets_search_input")
                )
            }

            // Empty Search State
            if (filteredAssets.isEmpty()) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.CurrencyExchange, contentDescription = null, tint = CyanInfo, modifier = Modifier.size(28.dp))
                            Text("No Matching Instruments", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(
                                text = "Try clearing the search query or switching category.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(filteredAssets, key = { it.id }) { asset ->
                    GlobalAssetCard(
                        asset = asset,
                        onClick = { selectedAssetId = asset.id }
                    )
                }
            }
        }
    }

    val sheetAsset = selectedAssetId?.let { id -> displayState.assets.firstOrNull { it.id == id } }
    if (sheetAsset != null) {
        GlobalAssetDetailSheet(
            asset = sheetAsset,
            onDismiss = { selectedAssetId = null },
            onShareWhatsApp = { onShareWhatsApp(sheetAsset) },
            onOpenChart = if (ChartCatalog.instruments.any { it.id == sheetAsset.id }) {
                {
                    selectedAssetId = null
                    onOpenChart(sheetAsset)
                }
            } else null
        )
    }
}

@Composable
private fun GlobalAssetCard(
    asset: GlobalAssetQuote,
    onClick: () -> Unit
) {
    val positive = asset.changePct >= 0.0
    val catColor = categoryAccent(asset.category)
    val inrText = GlobalMarketsFormatter.formatInrEquivalent(asset)

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("global_asset_${asset.id}"),
        borderColor = if (asset.isLive) SlateOutline else CoralLoss.copy(alpha = 0.35f),
        backgroundColor = SlateSurface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1.2f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = asset.symbol,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                        maxLines = 1
                    )
                    Text(
                        text = asset.source,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (asset.isLive) catColor else CoralLoss,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background((if (asset.isLive) catColor else CoralLoss).copy(alpha = 0.14f))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
                Text(
                    text = asset.displayName,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1
                )
                if (inrText != null) {
                    Text(
                        text = "≈ $inrText",
                        style = NumericSmall,
                        color = AlchemistGold,
                        maxLines = 1
                    )
                }
            }

            SparklineChart(
                data = asset.sparkline,
                positive = positive,
                modifier = Modifier
                    .width(64.dp)
                    .height(34.dp),
                strokeWidth = 1.8.dp
            )

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = GlobalMarketsFormatter.formatAssetPrice(asset),
                    style = NumericMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    maxLines = 1
                )
                Text(
                    text = FormatUtils.formatPct(asset.changePct),
                    style = NumericSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (positive) EmeraldProfit else CoralLoss,
                    maxLines = 1
                )
                Text(
                    text = "per ${asset.unitLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    maxLines = 1
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GlobalAssetDetailSheet(
    asset: GlobalAssetQuote,
    onDismiss: () -> Unit,
    onShareWhatsApp: () -> Unit,
    onOpenChart: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val positive = asset.changePct >= 0.0
    val catColor = categoryAccent(asset.category)
    val inrText = GlobalMarketsFormatter.formatInrEquivalent(asset)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SlateSurface,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(asset.symbol, style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    Text(asset.displayName, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
                StatusPill(
                    label = if (asset.isLive) "LIVE · ${asset.source}" else "CACHED",
                    color = if (asset.isLive) catColor else CoralLoss,
                    showDot = true
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(SlateElevated)
                    .border(1.dp, SlateOutline, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Text("MARKET PRICE (${asset.priceCurrency} / ${asset.unitLabel})", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Text(
                            text = GlobalMarketsFormatter.formatAssetPrice(asset),
                            style = NumericLarge.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                    }
                    StatusPill(
                        label = FormatUtils.formatPct(asset.changePct),
                        color = if (positive) EmeraldProfit else CoralLoss
                    )
                }
                if (inrText != null) {
                    Text("Live INR Equivalent: $inrText", style = NumericSmall, color = AlchemistGold)
                }
                SparklineChart(
                    data = asset.sparkline,
                    positive = positive,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp),
                    strokeWidth = 2.2.dp
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SlateHighest)
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricStatBlock(
                    label = "DAY LOW",
                    value = asset.dayLow?.let { String.format(Locale.US, "%,.2f", it) } ?: "--",
                    valueColor = CoralLoss
                )
                MetricStatBlock(
                    label = "DAY HIGH",
                    value = asset.dayHigh?.let { String.format(Locale.US, "%,.2f", it) } ?: "--",
                    valueColor = EmeraldProfit
                )
                MetricStatBlock(
                    label = "UPDATED",
                    value = FormatUtils.formatShortTime(asset.updatedAtMs),
                    valueColor = TextSecondary
                )
            }

            if (onOpenChart != null) {
                Button(
                    onClick = onOpenChart,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CyanInfo, contentColor = ObsidianVoid),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("global_asset_open_chart")
                ) {
                    Icon(Icons.Default.CandlestickChart, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open Live Candlestick Chart", style = MaterialTheme.typography.titleSmall)
                }
            }

            Button(
                onClick = onShareWhatsApp,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = ObsidianVoid),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("global_asset_share_whatsapp")
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Share Quote on WhatsApp", style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}
