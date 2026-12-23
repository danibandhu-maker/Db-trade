package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.ChainSideMode
import com.example.domain.ChainSortMode
import com.example.domain.DeltaBandFilter
import com.example.domain.IvBandFilter
import com.example.domain.OptionChainFilter
import com.example.domain.StrikeRangeFilter
import com.example.ui.theme.AlchemistGold
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanInfo
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.NumericSmall
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

/**
 * Strike price range, moneyness, IV %, |Delta| band, side focus, and sort controls
 * for the live Indian Options Chain Viewer.
 */
@Composable
fun OptionChainFilterBar(
    filter: OptionChainFilter,
    chainMinStrike: Int,
    chainMaxStrike: Int,
    strikeStep: Int,
    matchedCount: Int,
    totalCount: Int,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onUpdateFilter: (OptionChainFilter) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Quick Strike & Moneyness Chips
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(StrikeRangeFilter.entries) { range ->
                val selected = filter.rangeFilter == range
                FilterChip(
                    selected = selected,
                    onClick = { onUpdateFilter(filter.copy(rangeFilter = range)) },
                    label = { Text(range.label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldContainer,
                        selectedLabelColor = EmeraldProfit
                    ),
                    modifier = Modifier.testTag("chain_range_${range.name}")
                )
            }
        }

        // Filter drawer header + match count
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "$matchedCount / $totalCount strikes",
                    style = NumericSmall,
                    color = TextSecondary
                )
                if (filter.activeCount > 0) {
                    StatusPill(
                        label = "${filter.activeCount} ACTIVE",
                        color = AlchemistGold
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (filter.activeCount > 0) {
                    TextButton(
                        onClick = onReset,
                        modifier = Modifier.testTag("chain_reset_filters_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.RestartAlt,
                            contentDescription = "Reset filters",
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Reset", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                }
                TextButton(
                    onClick = onToggleExpanded,
                    modifier = Modifier.testTag("chain_toggle_adv_filters_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.FilterList,
                        contentDescription = "Toggle IV and Delta filters",
                        tint = CyanInfo,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (expanded) "Hide Filters" else "IV & Δ Filters",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = CyanInfo
                    )
                }
            }
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(SlateElevated)
                    .border(1.dp, SlateOutline, RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Exact Strike Price Range Slider
                if (chainMaxStrike > chainMinStrike) {
                    val activeLow = (filter.minStrike ?: chainMinStrike).coerceIn(chainMinStrike, chainMaxStrike)
                    val activeHigh = (filter.maxStrike ?: chainMaxStrike).coerceIn(activeLow, chainMaxStrike)
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("STRIKE PRICE RANGE", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Text(
                                text = "$activeLow – $activeHigh",
                                style = NumericSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = EmeraldProfit
                            )
                        }
                        RangeSlider(
                            value = activeLow.toFloat()..activeHigh.toFloat(),
                            onValueChange = { range ->
                                val stepF = strikeStep.coerceAtLeast(1).toFloat()
                                val snappedStart = ((range.start / stepF).roundToInt() * strikeStep).coerceIn(chainMinStrike, chainMaxStrike)
                                val snappedEnd = ((range.endInclusive / stepF).roundToInt() * strikeStep).coerceIn(snappedStart, chainMaxStrike)
                                onUpdateFilter(
                                    filter.copy(
                                        minStrike = if (snappedStart <= chainMinStrike) null else snappedStart,
                                        maxStrike = if (snappedEnd >= chainMaxStrike) null else snappedEnd
                                    )
                                )
                            },
                            valueRange = chainMinStrike.toFloat()..chainMaxStrike.toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = EmeraldProfit,
                                activeTrackColor = EmeraldProfit,
                                inactiveTrackColor = SlateOutline
                            ),
                            modifier = Modifier.testTag("chain_strike_range_slider")
                        )
                    }
                }

                HorizontalDivider(color = SlateOutline.copy(alpha = 0.5f))

                // Delta Band Filter
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("|DELTA| (Δ) BAND", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(DeltaBandFilter.entries) { band ->
                            FilterChip(
                                selected = filter.deltaBand == band,
                                onClick = { onUpdateFilter(filter.copy(deltaBand = band)) },
                                label = { Text(band.label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyanContainer,
                                    selectedLabelColor = CyanInfo
                                ),
                                modifier = Modifier.testTag("chain_delta_${band.name}")
                            )
                        }
                    }
                }

                // IV Band Filter
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("IMPLIED VOLATILITY (IV %)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(IvBandFilter.entries) { band ->
                            FilterChip(
                                selected = filter.ivBand == band,
                                onClick = { onUpdateFilter(filter.copy(ivBand = band)) },
                                label = { Text(band.label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GoldContainer,
                                    selectedLabelColor = AlchemistGold
                                ),
                                modifier = Modifier.testTag("chain_iv_${band.name}")
                            )
                        }
                    }
                }

                HorizontalDivider(color = SlateOutline.copy(alpha = 0.5f))

                // Side Focus & Sort Order
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("SIDE FOCUS", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ChainSideMode.entries.forEach { side ->
                            FilterChip(
                                selected = filter.sideMode == side,
                                onClick = { onUpdateFilter(filter.copy(sideMode = side)) },
                                label = { Text(side.label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = EmeraldContainer,
                                    selectedLabelColor = EmeraldProfit
                                ),
                                modifier = Modifier.testTag("chain_side_${side.name}")
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("SORT BY", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ChainSortMode.entries) { sort ->
                            FilterChip(
                                selected = filter.sortMode == sort,
                                onClick = { onUpdateFilter(filter.copy(sortMode = sort)) },
                                label = { Text(sort.label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyanContainer,
                                    selectedLabelColor = CyanInfo
                                ),
                                modifier = Modifier.testTag("chain_sort_${sort.name}")
                            )
                        }
                    }
                }

                Text(
                    text = "Tip: Tap any strike row to inspect full Black-Scholes Greeks, run the What-If IV/Delta simulator, or place an order.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }
        Spacer(modifier = Modifier.height(0.dp))
    }
}
