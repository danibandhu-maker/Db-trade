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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.BacktestRunEntity
import com.example.domain.AlchemistStrategy
import com.example.domain.BacktestConfig
import com.example.domain.BacktestEngine
import com.example.domain.BacktestPeriod
import com.example.domain.BacktestResult
import com.example.domain.BacktestTrade
import com.example.domain.FormatUtils
import com.example.domain.HistoricalMarketData
import com.example.domain.UnderlyingIndex
import com.example.ui.components.DrawdownCurveChart
import com.example.ui.components.EquityCurveChart
import com.example.ui.components.GlassCard
import com.example.ui.components.MetricStatBlock
import com.example.ui.components.MonthlyReturnsBarChart
import com.example.ui.components.StatusPill
import com.example.ui.theme.AlchemistGold
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralLoss
import com.example.ui.theme.CyanInfo
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.NumericHero
import com.example.ui.theme.NumericLarge
import com.example.ui.theme.NumericSmall
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateOutline
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WhatsAppGreen
import kotlin.math.roundToInt

@Composable
fun BacktestScreen(
    defaultCapital: Double,
    defaultRiskPct: Double,
    defaultVixFilterEnabled: Boolean = true,
    defaultVixExtreme: Double = 22.0,
    result: BacktestResult?,
    savedRuns: List<BacktestRunEntity>,
    isRunning: Boolean,
    error: String?,
    onRunBacktest: (BacktestConfig, String) -> Unit,
    onDeleteSavedRun: (Long) -> Unit,
    onShareWhatsApp: (String) -> Unit
) {
    var selectedIndex by remember { mutableStateOf(UnderlyingIndex.NIFTY) }
    var selectedStrategy by remember { mutableStateOf(AlchemistStrategy.IRON_CONDOR) }
    var selectedPeriod by remember { mutableStateOf(BacktestPeriod.SIX_MONTHS) }
    var capitalText by remember(defaultCapital) { mutableStateOf(defaultCapital.toInt().toString()) }
    var riskPct by remember(defaultRiskPct) { mutableStateOf(defaultRiskPct.toFloat().coerceIn(0.5f, 5.0f)) }
    var stopLossPct by remember { mutableStateOf(24f) }
    var targetPct by remember { mutableStateOf(46f) }
    var slippagePct by remember { mutableStateOf(0.4f) }
    var trailingSl by remember { mutableStateOf(true) }
    var vixFilterEnabled by remember(defaultVixFilterEnabled) { mutableStateOf(defaultVixFilterEnabled) }
    var vixExtreme by remember(defaultVixExtreme) { mutableStateOf(defaultVixExtreme.toFloat().coerceIn(16f, 35f)) }
    var useCustomCsv by remember { mutableStateOf(false) }
    var customCsvText by remember { mutableStateOf("") }
    var tradeFilter by remember { mutableStateOf("ALL") }

    val supportedIndices = listOf(UnderlyingIndex.NIFTY, UnderlyingIndex.BANKNIFTY)

    val filteredTrades = remember(result, tradeFilter) {
        val list = result?.trades.orEmpty()
        when (tradeFilter) {
            "WINS" -> list.filter { it.netPnl >= 0 }
            "LOSSES" -> list.filter { it.netPnl < 0 }
            "SL" -> list.filter { it.exitReason == "STOP_LOSS" || it.exitReason == "TRAILING_SL" }
            "TARGET" -> list.filter { it.exitReason == "TARGET" }
            else -> list
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Backtest Simulator", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    Text(
                        "Test options algo strategies on NIFTY & BANKNIFTY",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                StatusPill(
                    label = if (useCustomCsv) "CUSTOM CSV" else "SIM HISTORY",
                    color = if (useCustomCsv) EmeraldProfit else CyanInfo,
                    showDot = true
                )
            }
        }

        // Config Card
        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), backgroundColor = SlateSurface) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // NIFTY / BANKNIFTY Segmented Picker
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        supportedIndices.forEachIndexed { idx, index ->
                            SegmentedButton(
                                selected = selectedIndex == index,
                                onClick = { selectedIndex = index },
                                shape = SegmentedButtonDefaults.itemShape(idx, supportedIndices.size),
                                modifier = Modifier.testTag("bt_index_${index.symbol}")
                            ) {
                                Text("${index.symbol} (Lot ${index.lotSize})")
                            }
                        }
                    }

                    // Strategy selector strip
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Strategy", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(AlchemistStrategy.entries) { strategy ->
                                val active = selectedStrategy == strategy
                                FilterChip(
                                    selected = active,
                                    onClick = { selectedStrategy = strategy },
                                    label = { Text(strategy.title, style = MaterialTheme.typography.labelMedium) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = EmeraldContainer,
                                        selectedLabelColor = EmeraldProfit
                                    ),
                                    modifier = Modifier.testTag("bt_strategy_${strategy.id}")
                                )
                            }
                        }
                        Text(
                            text = "${selectedStrategy.description} (${selectedStrategy.preferredRegime})",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }

                    // Period & Data Source
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Historical Window", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                        TextButton(
                            onClick = { useCustomCsv = !useCustomCsv },
                            modifier = Modifier.testTag("bt_toggle_csv")
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, tint = AlchemistGold, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (useCustomCsv) "Use Built-in" else "Custom CSV", color = AlchemistGold)
                        }
                    }

                    if (!useCustomCsv) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BacktestPeriod.entries.forEach { period ->
                                FilterChip(
                                    selected = selectedPeriod == period,
                                    onClick = { selectedPeriod = period },
                                    label = { Text("${period.label} (${period.sessions}d)") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = EmeraldContainer,
                                        selectedLabelColor = EmeraldProfit
                                    ),
                                    modifier = Modifier.testTag("bt_period_${period.label}")
                                )
                            }
                        }
                        Text(
                            text = "Built-in replay uses realistic synthetic OHLCV, India VIX & PCR regimes for instant offline testing. Use Custom CSV to test real NSE EOD exports.",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Format: date,open,high,low,close[,vix[,pcr]]", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                TextButton(onClick = { customCsvText = HistoricalMarketData.sampleCsvTemplate(selectedIndex) }) {
                                    Text("Load Sample", color = CyanInfo)
                                }
                            }
                            OutlinedTextField(
                                value = customCsvText,
                                onValueChange = { customCsvText = it },
                                placeholder = { Text("2026-06-01,24210,24380,24150,24320,13.4,1.12") },
                                minLines = 4,
                                maxLines = 6,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = EmeraldProfit,
                                    unfocusedBorderColor = SlateOutline,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("bt_csv_input")
                            )
                        }
                    }

                    HorizontalDivider(color = SlateOutline.copy(alpha = 0.6f))

                    // Capital & Risk Sliders
                    OutlinedTextField(
                        value = capitalText,
                        onValueChange = { capitalText = it.filter { c -> c.isDigit() } },
                        label = { Text("Starting Capital (INR)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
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
                            .testTag("bt_capital_input")
                    )

                    ParameterSliderRow(
                        label = "Risk per Trade",
                        valueText = "${String.format("%.1f", riskPct)}%",
                        value = riskPct,
                        range = 0.5f..5.0f,
                        onValueChange = { riskPct = (it * 2f).roundToInt() / 2f }
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            ParameterSliderRow(
                                label = "Stop-Loss",
                                valueText = "${stopLossPct.roundToInt()}%",
                                value = stopLossPct,
                                range = 10f..50f,
                                accentColor = CoralLoss,
                                onValueChange = { stopLossPct = it.roundToInt().toFloat() }
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            ParameterSliderRow(
                                label = "Target",
                                valueText = "${targetPct.roundToInt()}%",
                                value = targetPct,
                                range = 15f..100f,
                                accentColor = EmeraldProfit,
                                onValueChange = { targetPct = it.roundToInt().toFloat() }
                            )
                        }
                    }

                    ParameterSliderRow(
                        label = "Execution Slippage",
                        valueText = "${String.format("%.1f", slippagePct)}%",
                        value = slippagePct,
                        range = 0.0f..2.0f,
                        accentColor = AlchemistGold,
                        onValueChange = { slippagePct = (it * 10f).roundToInt() / 10f }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Trailing Stop-Loss", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            Text("Lock gains after 55% of target reached", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                        Switch(
                            checked = trailingSl,
                            onCheckedChange = { trailingSl = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = EmeraldProfit),
                            modifier = Modifier.testTag("bt_trailing_sl_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("India VIX Spike Filter", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            Text("Skip trading days where India VIX ≥ ${String.format("%.1f", vixExtreme)}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                        Switch(
                            checked = vixFilterEnabled,
                            onCheckedChange = { vixFilterEnabled = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianVoid, checkedTrackColor = CyanInfo),
                            modifier = Modifier.testTag("bt_vix_filter_switch")
                        )
                    }

                    if (vixFilterEnabled) {
                        ParameterSliderRow(
                            label = "Max VIX Threshold",
                            valueText = String.format("%.1f", vixExtreme),
                            value = vixExtreme,
                            range = 16f..32f,
                            accentColor = CyanInfo,
                            onValueChange = { vixExtreme = (it * 2f).roundToInt() / 2f }
                        )
                    }

                    AnimatedVisibility(visible = error != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(CoralContainer, RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = CoralLoss, modifier = Modifier.size(18.dp))
                            Text(error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = CoralLoss)
                        }
                    }

                    Button(
                        onClick = {
                            val cap = capitalText.toDoubleOrNull()?.coerceIn(25000.0, 50_000_000.0) ?: defaultCapital
                            onRunBacktest(
                                BacktestConfig(
                                    underlying = selectedIndex,
                                    strategy = selectedStrategy,
                                    period = selectedPeriod,
                                    startingCapital = cap,
                                    riskPerTradePct = riskPct.toDouble(),
                                    stopLossPct = stopLossPct.toDouble(),
                                    targetPct = targetPct.toDouble(),
                                    slippagePct = slippagePct.toDouble(),
                                    trailingSlEnabled = trailingSl,
                                    vixFilterEnabled = vixFilterEnabled,
                                    vixExtremeThreshold = vixExtreme.toDouble(),
                                    useCustomCsv = useCustomCsv
                                ),
                                customCsvText
                            )
                        },
                        enabled = !isRunning,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("run_backtest_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit, contentColor = ObsidianVoid)
                    ) {
                        if (isRunning) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.5.dp, color = ObsidianVoid)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Simulating ${selectedIndex.symbol}…")
                        } else {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Run Backtest Simulation", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }

        // Simulation Results
        if (result == null) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.ShowChart, contentDescription = null, tint = AlchemistGold, modifier = Modifier.size(30.dp))
                        Text("Ready to Simulate", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text(
                            text = "Pick NIFTY or BANKNIFTY, choose an Alchemist strategy and timeframe, then tap Run Backtest Simulation to inspect equity curve, drawdown, Sharpe ratio, charges, and trade log.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        } else {
            // Hero Performance + Equity + Drawdown Card
            item {
                val positive = result.netPnl >= 0
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = (if (positive) EmeraldProfit else CoralLoss).copy(alpha = 0.45f),
                    backgroundColor = SlateSurface
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        (if (positive) EmeraldProfit else CoralLoss).copy(alpha = 0.12f),
                                        SlateSurface
                                    )
                                )
                            )
                            .padding(18.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${result.config.underlying.symbol} · ${result.config.strategy.title}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "${result.fromDate} → ${result.toDate} (${result.barsAnalyzed} sessions)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                                StatusPill(
                                    label = if (positive) "PROFITABLE" else "NET LOSS",
                                    color = if (positive) EmeraldProfit else CoralLoss
                                )
                            }

                            Column {
                                Text(
                                    text = FormatUtils.formatInr(result.netPnl, showSign = true),
                                    style = NumericHero,
                                    color = if (positive) EmeraldProfit else CoralLoss
                                )
                                Text(
                                    text = "${FormatUtils.formatPct(result.totalReturnPct)} total · ${FormatUtils.formatPct(result.cagrPct)} annualized",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (positive) EmeraldProfit.copy(alpha = 0.85f) else CoralLoss.copy(alpha = 0.85f)
                                )
                            }

                            EquityCurveChart(
                                equityCurve = result.equityCurve,
                                startingCapital = result.config.startingCapital
                            )

                            DrawdownCurveChart(
                                drawdownCurve = result.drawdownCurve,
                                maxDrawdownPct = result.maxDrawdownPct
                            )

                            OutlinedButton(
                                onClick = { onShareWhatsApp(BacktestEngine.formatWhatsAppSummary(result)) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("bt_share_whatsapp_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, tint = WhatsAppGreen, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Share Backtest Summary on WhatsApp", color = WhatsAppGreen)
                            }
                        }
                    }
                }
            }

            // Institutional KPI Grid
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text("Performance Metrics", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            MetricStatBlock("WIN RATE", "${result.winRatePct}%", if (result.winRatePct >= 50) EmeraldProfit else CoralLoss)
                            MetricStatBlock("PROFIT FACTOR", "${result.profitFactor}", if (result.profitFactor >= 1.2) EmeraldProfit else AlchemistGold)
                            MetricStatBlock("SHARPE", "${result.sharpeRatio}", if (result.sharpeRatio >= 1.0) EmeraldProfit else CyanInfo)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            MetricStatBlock("TRADES", "${result.totalTrades} (${result.winCount}W/${result.lossCount}L)")
                            MetricStatBlock("EXPECTANCY", FormatUtils.formatInrCompact(result.expectancyInr), if (result.expectancyInr >= 0) EmeraldProfit else CoralLoss)
                            MetricStatBlock("CHARGES/STT", FormatUtils.formatInrCompact(result.totalCharges), AlchemistGold)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            MetricStatBlock("AVG WIN", FormatUtils.formatInrCompact(result.avgWinInr), EmeraldProfit)
                            MetricStatBlock("AVG LOSS", FormatUtils.formatInrCompact(result.avgLossInr), CoralLoss)
                            MetricStatBlock("STREAKS", "${result.maxWinStreak}W / ${result.maxLossStreak}L", TextSecondary)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            MetricStatBlock("BEST TRADE", FormatUtils.formatInrCompact(result.bestTradeInr), EmeraldProfit)
                            MetricStatBlock("WORST TRADE", FormatUtils.formatInrCompact(result.worstTradeInr), CoralLoss)
                            MetricStatBlock("MAX DD (₹)", FormatUtils.formatInrCompact(result.maxDrawdownInr), CoralLoss)
                        }
                        if (result.config.vixFilterEnabled) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                MetricStatBlock("VIX LIMIT", "≤ ${String.format("%.1f", result.config.vixExtremeThreshold)}", CyanInfo)
                                MetricStatBlock("VIX SKIPPED", "${result.vixSkippedSessions} days", AlchemistGold)
                                MetricStatBlock("FILTER", "ACTIVE", EmeraldProfit)
                            }
                        }
                    }
                }
            }

            // Monthly Returns Bar Chart
            if (result.monthlyReturns.isNotEmpty()) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            MonthlyReturnsBarChart(monthlyReturns = result.monthlyReturns)
                        }
                    }
                }
            }

            // Trade Log Header & Filter
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Simulated Trade Log (${filteredTrades.size})", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf("ALL", "WINS", "LOSSES", "TARGET", "SL")) { f ->
                            FilterChip(
                                selected = tradeFilter == f,
                                onClick = { tradeFilter = f },
                                label = { Text(f, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = EmeraldContainer,
                                    selectedLabelColor = EmeraldProfit
                                ),
                                modifier = Modifier.testTag("bt_trade_filter_$f")
                            )
                        }
                    }
                }
            }

            items(filteredTrades.take(40), key = { it.index }) { trade ->
                BacktestTradeRow(trade)
            }

            if (filteredTrades.size > 40) {
                item {
                    Text(
                        text = "Showing most recent 40 of ${filteredTrades.size} simulated trades.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }

        // Saved Backtest Runs Comparison List
        if (savedRuns.isNotEmpty()) {
            item {
                Text(
                    text = "Saved Backtest Runs (${savedRuns.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            }
            items(savedRuns, key = { it.id }) { run ->
                SavedRunCard(
                    run = run,
                    onDelete = { onDeleteSavedRun(run.id) },
                    onLoadConfig = {
                        selectedIndex = UnderlyingIndex.fromSymbol(run.underlying)
                        selectedStrategy = AlchemistStrategy.fromId(run.strategyId)
                        useCustomCsv = false
                        val p = BacktestPeriod.entries.firstOrNull { it.label == run.periodLabel } ?: BacktestPeriod.SIX_MONTHS
                        selectedPeriod = p
                        onRunBacktest(
                            BacktestConfig(
                                underlying = selectedIndex,
                                strategy = selectedStrategy,
                                period = p,
                                startingCapital = run.startingCapital,
                                riskPerTradePct = riskPct.toDouble(),
                                stopLossPct = stopLossPct.toDouble(),
                                targetPct = targetPct.toDouble(),
                                slippagePct = slippagePct.toDouble(),
                                trailingSlEnabled = trailingSl
                            ),
                            ""
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun ParameterSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accentColor: androidx.compose.ui.graphics.Color = EmeraldProfit,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = accentColor)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = SlateOutline
            )
        )
    }
}

@Composable
private fun BacktestTradeRow(trade: BacktestTrade) {
    val positive = trade.netPnl >= 0
    GlassCard(modifier = Modifier.fillMaxWidth(), backgroundColor = SlateElevated) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("#${trade.index}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    Text(trade.dateKey, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    StatusPill(
                        label = trade.exitReason.replace("_", " "),
                        color = when (trade.exitReason) {
                            "TARGET" -> EmeraldProfit
                            "TRAILING_SL" -> AlchemistGold
                            "STOP_LOSS" -> CoralLoss
                            else -> CyanInfo
                        }
                    )
                }
                Text(
                    text = FormatUtils.formatInr(trade.netPnl, showSign = true),
                    style = NumericLarge,
                    color = if (positive) EmeraldProfit else CoralLoss
                )
            }
            Text(trade.symbol, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${trade.side.name} ${trade.lots}L (${trade.quantity}) · ₹${FormatUtils.formatPrice(trade.entryPrice)} → ₹${FormatUtils.formatPrice(trade.exitPrice)}",
                    style = NumericSmall,
                    color = TextSecondary
                )
                Text(
                    text = "Tax ₹${FormatUtils.formatPrice(trade.charges)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }
    }
}

@Composable
private fun SavedRunCard(
    run: BacktestRunEntity,
    onLoadConfig: () -> Unit,
    onDelete: () -> Unit
) {
    val positive = run.netPnl >= 0
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onLoadConfig)
            .testTag("saved_run_${run.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(label = run.underlying, color = CyanInfo)
                    StatusPill(label = run.periodLabel, color = AlchemistGold)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(run.strategyTitle, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text(
                    text = "Win ${run.winRatePct}% · PF ${run.profitFactor} · DD -${run.maxDrawdownPct}% · ${run.totalTrades} trades",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = FormatUtils.formatInrCompact(run.netPnl),
                    style = NumericLarge,
                    color = if (positive) EmeraldProfit else CoralLoss
                )
                Text(
                    text = FormatUtils.formatPct(run.totalReturnPct),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (positive) EmeraldProfit else CoralLoss
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_saved_run_${run.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete saved backtest",
                    tint = TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
