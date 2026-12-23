package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.AlchemistSignalEntity
import com.example.domain.AlchemistQuantEngine
import com.example.domain.AlchemistStrategy
import com.example.domain.ExpiryCycle
import com.example.domain.ExpirySelectorEngine
import com.example.domain.FormatUtils
import com.example.domain.OptionChainAiInsight
import com.example.domain.OptionChainEngine
import com.example.domain.TradeMode
import com.example.domain.UnderlyingIndex
import com.example.ui.MainUiState
import com.example.ui.components.ConfidenceArcGauge
import com.example.ui.components.GlassCard
import com.example.ui.components.MetricStatBlock
import com.example.ui.components.OptionChainAnalyzerCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.AlchemistGold
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralLoss
import com.example.ui.theme.CyanInfo
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.NumericMedium
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WhatsAppGreen

@Composable
fun AlchemistAiScreen(
    state: MainUiState,
    isLoading: Boolean,
    aiError: String?,
    onSelectIndex: (UnderlyingIndex) -> Unit,
    onToggleStrategy: (String) -> Unit,
    onRunAiAnalysis: (UnderlyingIndex, AlchemistStrategy, String) -> Unit,
    onExecuteSignal: (AlchemistSignalEntity) -> Unit,
    onShareSignalWhatsApp: (AlchemistSignalEntity) -> Unit,
    chainInsight: OptionChainAiInsight? = null,
    chainScanning: Boolean = false,
    chainScanError: String? = null,
    onScanOptionChain: (UnderlyingIndex, AlchemistStrategy, ExpiryCycle?) -> Unit = { _, _, _ -> },
    onShareChainInsightWhatsApp: (String) -> Unit = {},
    onOpenFullOptionChain: () -> Unit = {}
) {
    val selectedIndex = state.settings.preferredIndex
    var chosenStrategy by remember { mutableStateOf(AlchemistStrategy.VWAP_CPR_MOMENTUM) }
    var manualExpiryCycle by remember(selectedIndex) { mutableStateOf<ExpiryCycle?>(null) }
    var contextNote by remember { mutableStateOf("") }

    val snapshot = state.snapshots[selectedIndex] ?: AlchemistQuantEngine.initialSnapshots()[selectedIndex]!!
    val expiryDecision = remember(snapshot, chosenStrategy) {
        ExpirySelectorEngine.selectOptimalExpiry(snapshot, chosenStrategy)
    }
    val activeExpiry = remember(expiryDecision, manualExpiryCycle) {
        manualExpiryCycle?.let { c ->
            expiryDecision.candidates.firstOrNull { it.candidate.cycle == c }?.candidate
        } ?: expiryDecision.selected
    }
    val liveChain = remember(snapshot, activeExpiry) {
        OptionChainEngine.buildLiveChain(snapshot, strikesEachSide = 5, expiryOverride = activeExpiry)
    }
    val callGreeks = remember(snapshot.spot, snapshot.atmStrike, activeExpiry) {
        AlchemistQuantEngine.calculateGreeks(
            spot = snapshot.spot,
            strike = snapshot.atmStrike.toDouble(),
            daysToExpiry = activeExpiry.daysToExpiry.toDouble().coerceAtLeast(0.65),
            ivPercent = activeExpiry.estimatedAtmIv,
            isCall = true
        )
    }
    val putGreeks = remember(snapshot.spot, snapshot.atmStrike, activeExpiry) {
        AlchemistQuantEngine.calculateGreeks(
            spot = snapshot.spot,
            strike = snapshot.atmStrike.toDouble(),
            daysToExpiry = activeExpiry.daysToExpiry.toDouble().coerceAtLeast(0.65),
            ivPercent = activeExpiry.estimatedAtmIv,
            isCall = false
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Alchemist AI Lab", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    Text("Options chain intelligence powered by Gemini", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
                StatusPill(
                    label = if (state.settings.tradeMode == TradeMode.LIVE) "LIVE" else "PAPER",
                    color = if (state.settings.tradeMode == TradeMode.LIVE) CoralLoss else AlchemistGold,
                    showDot = true
                )
            }
        }

        // Underlying Index Selector
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(UnderlyingIndex.entries) { idx ->
                    FilterChip(
                        selected = idx == selectedIndex,
                        onClick = { onSelectIndex(idx) },
                        label = { Text(idx.symbol, style = MaterialTheme.typography.labelLarge) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldContainer,
                            selectedLabelColor = EmeraldProfit
                        ),
                        modifier = Modifier.testTag("ai_index_chip_${idx.symbol}")
                    )
                }
            }
        }

        // Live ATM Chain & Black-Scholes Greeks Card
        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), backgroundColor = SlateSurface) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${selectedIndex.symbol} · ATM ${snapshot.atmStrike}",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Lot ${selectedIndex.lotSize} · ${selectedIndex.expiryLabel} · ${if (snapshot.isSimulated) "Simulated Chain" else "Live Feed"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Text(
                            text = "₹${FormatUtils.formatPrice(snapshot.spot)}",
                            style = NumericMedium,
                            color = if (snapshot.changePct >= 0) EmeraldProfit else CoralLoss
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricStatBlock("PCR", String.format("%.2f", snapshot.pcr), if (snapshot.pcr >= 1.0) EmeraldProfit else CoralLoss)
                        MetricStatBlock("VIX", String.format("%.2f", snapshot.indiaVix), AlchemistGold)
                        MetricStatBlock("VWAP", FormatUtils.formatPrice(snapshot.vwap), CyanInfo)
                        MetricStatBlock("IV RANK", "${snapshot.ivRank.toInt()}%", TextPrimary)
                    }

                    HorizontalDivider(color = SlateOutline.copy(alpha = 0.6f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .background(EmeraldContainer.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                .padding(10.dp)
                        ) {
                            Text("ATM ${snapshot.atmStrike} CE GREEKS", style = MaterialTheme.typography.labelSmall, color = EmeraldProfit)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Δ ${callGreeks.delta}  Γ ${callGreeks.gamma}\nΘ ${callGreeks.theta}  ν ${callGreeks.vega}",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .background(CoralContainer.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                .padding(10.dp)
                        ) {
                            Text("ATM ${snapshot.atmStrike} PE GREEKS", style = MaterialTheme.typography.labelSmall, color = CoralLoss)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Δ ${putGreeks.delta}  Γ ${putGreeks.gamma}\nΘ ${putGreeks.theta}  ν ${putGreeks.vega}",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }
        }

        // Live AI Option Chain Analyzer (OI Buildup, PCR & Max Pain)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onOpenFullOptionChain,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("open_full_option_chain_button")
                ) {
                    Icon(Icons.Default.Bolt, contentDescription = null, tint = CyanInfo, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open Full Live Option Chain (IV · Δ · Filters)", color = CyanInfo, style = MaterialTheme.typography.titleSmall)
                }
                OptionChainAnalyzerCard(
                    chain = liveChain,
                    insight = chainInsight,
                    isScanning = chainScanning,
                    scanError = chainScanError,
                    onScanWithAi = { onScanOptionChain(selectedIndex, chosenStrategy, manualExpiryCycle) },
                    onShareInsightWhatsApp = { insight ->
                        onShareChainInsightWhatsApp(OptionChainEngine.formatInsightForWhatsApp(insight, liveChain))
                    },
                    expiryDecision = expiryDecision,
                    selectedExpiryCycle = manualExpiryCycle,
                    onSelectExpiryCycle = { manualExpiryCycle = it }
                )
            }
        }

        // Strategy Matrix
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Alchemist Strategy Matrix", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(
                    text = "Tap a strategy to analyze. Enabled strategies also run in Auto-Bot mode.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(AlchemistStrategy.entries) { strategy ->
                        val selected = chosenStrategy == strategy
                        val botEnabled = state.settings.enabledStrategies.contains(strategy.id)
                        GlassCard(
                            modifier = Modifier
                                .width(205.dp)
                                .clickable { chosenStrategy = strategy }
                                .testTag("strategy_card_${strategy.id}"),
                            borderColor = if (selected) AlchemistGold else SlateOutline,
                            backgroundColor = if (selected) SlateElevated else SlateSurface
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StatusPill(
                                        label = strategy.shortTag,
                                        color = if (selected) AlchemistGold else CyanInfo
                                    )
                                    Text(
                                        text = if (botEnabled) "BOT ON" else "MANUAL",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (botEnabled) EmeraldProfit else TextMuted,
                                        modifier = Modifier.clickable { onToggleStrategy(strategy.id) }
                                    )
                                }
                                Text(strategy.title, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1)
                                Text(strategy.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 2)
                                Text(strategy.preferredRegime, style = MaterialTheme.typography.labelSmall, color = AlchemistGold)
                            }
                        }
                    }
                }
            }
        }

        // Run AI Analysis Prompt Card
        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = EmeraldProfit.copy(alpha = 0.4f)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = contextNote,
                        onValueChange = { contextNote = it.take(180) },
                        label = { Text("Optional Market Note (e.g. RBI policy, expiry theta)") },
                        placeholder = { Text("Leave blank for pure quantitative scan") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmeraldProfit,
                            unfocusedBorderColor = SlateOutline,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedLabelColor = EmeraldProfit,
                            unfocusedLabelColor = TextSecondary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_context_note_input")
                    )

                    Button(
                        onClick = { onRunAiAnalysis(selectedIndex, chosenStrategy, contextNote) },
                        enabled = !isLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("run_ai_analysis_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldProfit,
                            contentColor = ObsidianVoid
                        )
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.5.dp,
                                color = ObsidianVoid
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Analyzing ${selectedIndex.symbol} with Gemini AI…", style = MaterialTheme.typography.labelLarge)
                        } else {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Analyze with Alchemist AI", style = MaterialTheme.typography.titleMedium)
                        }
                    }

                    AnimatedVisibility(visible = aiError != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(CoralContainer, RoundedCornerShape(10.dp))
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = CoralLoss, modifier = Modifier.size(18.dp))
                            Text(aiError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = CoralLoss)
                        }
                    }
                }
            }
        }

        // Generated Signals List
        item {
            Text(
                text = "AI Trade Signals (${state.signals.size})",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
        }

        if (state.signals.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = AlchemistGold, modifier = Modifier.size(28.dp))
                        Text("No AI Signals Yet", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text(
                            text = "Tap 'Analyze with Alchemist AI' to generate a structured Indian options trade setup with strikes, stop-loss, target, and risk caveat.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        } else {
            items(state.signals, key = { it.id }) { signal ->
                SignalDetailCard(
                    signal = signal,
                    onExecute = { onExecuteSignal(signal) },
                    onShareWhatsApp = { onShareSignalWhatsApp(signal) }
                )
            }
        }
    }
}

@Composable
private fun SignalDetailCard(
    signal: AlchemistSignalEntity,
    onExecute: () -> Unit,
    onShareWhatsApp: () -> Unit
) {
    val biasColor = when (signal.bias) {
        "BULLISH" -> EmeraldProfit
        "BEARISH" -> CoralLoss
        else -> AlchemistGold
    }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = biasColor.copy(alpha = 0.42f),
        backgroundColor = SlateSurface
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(biasColor.copy(alpha = 0.08f), SlateSurface)
                    )
                )
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusPill(label = signal.bias, color = biasColor, showDot = true)
                            StatusPill(label = signal.side, color = if (signal.side == "BUY") CyanInfo else AlchemistGold)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(signal.contractSymbol, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                        Text(
                            text = "${signal.strategyTitle} · ${signal.marketRegime}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    ConfidenceArcGauge(confidencePct = signal.confidence, size = 72.dp)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MetricStatBlock("ENTRY", "₹${FormatUtils.formatPrice(signal.entryPrice)}", TextPrimary)
                    MetricStatBlock("STOP LOSS", "₹${FormatUtils.formatPrice(signal.stopLoss)}", CoralLoss)
                    MetricStatBlock("TARGET", "₹${FormatUtils.formatPrice(signal.targetPrice)}", EmeraldProfit)
                    MetricStatBlock("PCR", String.format("%.2f", signal.pcr), TextSecondary)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SlateElevated, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("LEGS & LEVELS", style = MaterialTheme.typography.labelSmall, color = AlchemistGold)
                    Text(signal.legsSummary, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                    Text(signal.keyLevels, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }

                Text(signal.rationale, style = MaterialTheme.typography.bodySmall, color = TextSecondary)

                Text(
                    text = "Risk Note: ${signal.riskWarning}",
                    style = MaterialTheme.typography.bodySmall,
                    color = CoralLoss.copy(alpha = 0.9f)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onExecute,
                        enabled = !signal.isExecuted,
                        modifier = Modifier
                            .weight(1.3f)
                            .height(48.dp)
                            .testTag("execute_signal_${signal.id}"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (signal.isExecuted) SlateElevated else EmeraldProfit,
                            contentColor = if (signal.isExecuted) TextSecondary else ObsidianVoid
                        )
                    ) {
                        Icon(
                            imageVector = if (signal.isExecuted) Icons.Default.CheckCircle else Icons.Default.Bolt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (signal.isExecuted) "Executed" else "Execute Trade")
                    }

                    OutlinedButton(
                        onClick = onShareWhatsApp,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("share_signal_${signal.id}"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = null,
                            tint = WhatsAppGreen,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("WhatsApp", color = WhatsAppGreen)
                    }
                }
            }
        }
    }
}
