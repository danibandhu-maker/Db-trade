package com.example.domain

import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Deterministic bar-by-bar Indian index options backtesting simulator.
 * Evaluates entry signals, risk-based lot sizing, option delta/theta payoff approximations,
 * slippage, trailing stop-loss, and full NSE/BSE brokerage + STT + GST charges.
 */
object BacktestEngine {

    private val inputMonthFmt = SimpleDateFormat("yyyy-MM", Locale.US)
    private val displayMonthFmt = SimpleDateFormat("MMM yy", Locale.US)

    fun runBacktest(
        config: BacktestConfig,
        bars: List<HistoricalBar>,
        dataSourceLabel: String
    ): BacktestResult {
        require(bars.size >= 10) { "At least 10 historical sessions are required to run a backtest." }

        val index = config.underlying
        var equity = config.startingCapital
        var peakEquity = equity
        var maxDdInr = 0.0
        var maxDdPct = 0.0

        val equityCurve = mutableListOf(round2(equity))
        val drawdownCurve = mutableListOf(0.0)
        val dailyReturnsPct = mutableListOf<Double>()
        val trades = mutableListOf<BacktestTrade>()
        val monthlyBuckets = linkedMapOf<String, Pair<Double, Int>>()

        var currentWinStreak = 0
        var currentLossStreak = 0
        var maxWinStreak = 0
        var maxLossStreak = 0
        var vixSkipped = 0

        for (i in 4 until bars.size) {
            val prevBars = bars.subList(i - 4, i)
            val bar = bars[i]
            val prevClose = prevBars.last().close
            val avgClose4 = prevBars.map { it.close }.average()
            val prevHigh = prevBars.maxOf { it.high }
            val prevLow = prevBars.minOf { it.low }
            val rangePct = ((bar.high - bar.low) / bar.open) * 100.0
            val closeChangePct = ((bar.close - bar.open) / bar.open) * 100.0
            val atrPct = prevBars.map { ((it.high - it.low) / it.open) * 100.0 }.average()

            if (config.vixFilterEnabled && bar.indiaVix >= config.vixExtremeThreshold) {
                vixSkipped++
                dailyReturnsPct.add(0.0)
                continue
            }

            val signal = evaluateEntrySignal(
                strategy = config.strategy,
                bar = bar,
                prevClose = prevClose,
                avgClose4 = avgClose4,
                prevHigh = prevHigh,
                prevLow = prevLow,
                atrPct = atrPct
            )

            if (signal == null) {
                dailyReturnsPct.add(0.0)
                continue
            }

            val atm = ((bar.open / index.strikeStep).roundToInt()) * index.strikeStep
            val isCreditStrategy = signal.side == OptionSide.SELL
            val entryPremium = estimateOptionPremium(bar.open, bar.indiaVix, isCreditStrategy)

            val slDist = entryPremium * (config.stopLossPct / 100.0)
            val targetDist = entryPremium * (config.targetPct / 100.0)
            val slPrice = if (isCreditStrategy) entryPremium + slDist else (entryPremium - slDist).coerceAtLeast(1.0)
            val targetPrice = if (isCreditStrategy) (entryPremium - targetDist).coerceAtLeast(1.0) else entryPremium + targetDist

            val sizing = AlchemistQuantEngine.computePositionSize(
                allocatedCapital = equity.coerceAtLeast(25000.0),
                availableCapital = equity.coerceAtLeast(25000.0),
                maxRiskPerTradePct = config.riskPerTradePct,
                entryPrice = entryPremium,
                stopLossPrice = slPrice,
                targetPrice = targetPrice,
                side = signal.side,
                underlying = index,
                maxCapitalAllocationPct = 40.0
            )
            if (sizing.recommendedLots <= 0 || sizing.quantity <= 0) {
                dailyReturnsPct.add(0.0)
                continue
            }

            // Simulate realistic intraday option premium extremes driven by underlying H/L + theta + VIX
            val maxFavMovePct = computeFavorableMovePct(bar, signal.optionType, isCreditStrategy, rangePct, bar.indiaVix)
            val maxAdvMovePct = computeAdverseMovePct(bar, signal.optionType, isCreditStrategy, rangePct, bar.indiaVix)
            val closeMovePct = computeCloseMovePct(closeChangePct, rangePct, signal.optionType, isCreditStrategy, bar.indiaVix)

            // Simulate intraday 3-stage trailing SL ratchet on peak favorable move
            val peakPremium = if (isCreditStrategy) {
                (entryPremium * (1.0 - maxFavMovePct / 100.0)).coerceAtLeast(1.0)
            } else {
                entryPremium * (1.0 + maxFavMovePct / 100.0)
            }
            val trailEval = TrailingStopEngine.evaluate(
                side = signal.side,
                entryPrice = entryPremium,
                currentPrice = peakPremium,
                currentStopLoss = slPrice,
                previousPeakPrice = entryPremium,
                previousStage = TrailingStage.WAITING,
                quantity = sizing.quantity,
                config = TrailingStopConfig(
                    enabled = config.trailingSlEnabled,
                    activationPct = 12.0,
                    trailDistancePct = 10.0,
                    stepPct = 2.0,
                    momentumTightenEnabled = true
                )
            )
            val trailReturnPct = if (isCreditStrategy) {
                ((entryPremium - trailEval.newStopLoss) / entryPremium) * 100.0
            } else {
                ((trailEval.newStopLoss - entryPremium) / entryPremium) * 100.0
            }

            val hitTarget = maxFavMovePct >= config.targetPct
            val hitSl = maxAdvMovePct >= config.stopLossPct
            val hitTrail = !hitTarget && !hitSl && config.trailingSlEnabled &&
                trailEval.stage != TrailingStage.WAITING && trailEval.stage != TrailingStage.DISABLED &&
                closeMovePct < trailReturnPct

            val (rawReturnPct, exitReason) = when {
                // Conservative tie-break: if range huge and both hit, assume SL unless trend closes strongly our way
                hitSl && hitTarget -> {
                    val favorsClose = if (isCreditStrategy) rangePct < atrPct * 1.15 else closeMovePct > 12.0
                    if (favorsClose) config.targetPct to "TARGET"
                    else -config.stopLossPct to "STOP_LOSS"
                }
                hitTarget -> config.targetPct to "TARGET"
                hitSl -> -config.stopLossPct to "STOP_LOSS"
                hitTrail -> trailReturnPct to "TRAILING_SL"
                else -> closeMovePct.coerceIn(-config.stopLossPct, config.targetPct) to "TIME_EXIT"
            }

            val slipAdjust = config.slippagePct
            val netPremiumMovePct = rawReturnPct - slipAdjust
            val exitPremium = if (isCreditStrategy) {
                (entryPremium * (1.0 - netPremiumMovePct / 100.0)).coerceAtLeast(1.0)
            } else {
                (entryPremium * (1.0 + netPremiumMovePct / 100.0)).coerceAtLeast(1.0)
            }

            val direction = if (isCreditStrategy) -1.0 else 1.0
            val grossPnl = (exitPremium - entryPremium) * sizing.quantity * direction
            val legsCount = if (config.strategy == AlchemistStrategy.IRON_CONDOR || config.strategy == AlchemistStrategy.HEDGED_STRANGLE) 4 else 2
            val charges = AlchemistQuantEngine.calculateIndianOptionCharges(
                buyPrice = if (isCreditStrategy) exitPremium else entryPremium,
                sellPrice = if (isCreditStrategy) entryPremium else exitPremium,
                quantity = sizing.quantity,
                ordersCount = legsCount
            ).total
            val netPnl = grossPnl - charges
            val equityBefore = equity
            equity = (equity + netPnl).coerceAtLeast(1000.0)
            val tradeRetPct = (netPnl / equityBefore.coerceAtLeast(1.0)) * 100.0

            if (equity > peakEquity) peakEquity = equity
            val ddInr = peakEquity - equity
            val ddPct = if (peakEquity > 0) (ddInr / peakEquity) * 100.0 else 0.0
            if (ddInr > maxDdInr) maxDdInr = ddInr
            if (ddPct > maxDdPct) maxDdPct = ddPct

            equityCurve.add(round2(equity))
            drawdownCurve.add(round2(-ddPct))
            dailyReturnsPct.add(tradeRetPct)

            if (netPnl >= 0) {
                currentWinStreak++
                currentLossStreak = 0
                maxWinStreak = max(maxWinStreak, currentWinStreak)
            } else {
                currentLossStreak++
                currentWinStreak = 0
                maxLossStreak = max(maxLossStreak, currentLossStreak)
            }

            val symbol = when (signal.optionType) {
                "IC" -> "${index.symbol} ${atm - index.strikeStep * 2}PE/${atm + index.strikeStep * 2}CE IC"
                "STRANGLE" -> "${index.symbol} ${atm - index.strikeStep * 3}PE/${atm + index.strikeStep * 3}CE STR"
                else -> "${index.symbol} $atm ${signal.optionType}"
            }

            trades.add(
                BacktestTrade(
                    index = trades.size + 1,
                    dateKey = bar.dateKey,
                    symbol = symbol,
                    side = signal.side,
                    lots = sizing.recommendedLots,
                    quantity = sizing.quantity,
                    entryPrice = round2(entryPremium),
                    exitPrice = round2(exitPremium),
                    exitReason = exitReason,
                    grossPnl = round2(grossPnl),
                    charges = round2(charges),
                    netPnl = round2(netPnl),
                    returnPct = round2((netPnl / (entryPremium * sizing.quantity).coerceAtLeast(1.0)) * 100.0),
                    equityAfter = round2(equity)
                )
            )

            val ym = bar.dateKey.take(7)
            val prevBucket = monthlyBuckets[ym] ?: (0.0 to 0)
            monthlyBuckets[ym] = (prevBucket.first + netPnl) to (prevBucket.second + 1)
        }

        val wins = trades.filter { it.netPnl >= 0 }
        val losses = trades.filter { it.netPnl < 0 }
        val grossSum = trades.sumOf { it.grossPnl }
        val chargesSum = trades.sumOf { it.charges }
        val netSum = trades.sumOf { it.netPnl }
        val totalReturnPct = ((equity - config.startingCapital) / config.startingCapital.coerceAtLeast(1.0)) * 100.0
        val years = max(bars.size / 252.0, 1.0 / 12.0)
        val cagrPct = if (equity > 0 && config.startingCapital > 0) {
            ((equity / config.startingCapital).pow(1.0 / years) - 1.0) * 100.0
        } else 0.0

        val grossWins = wins.sumOf { it.netPnl }
        val grossLossesAbs = abs(losses.sumOf { it.netPnl })
        val profitFactor = if (grossLossesAbs > 0.01) grossWins / grossLossesAbs else if (grossWins > 0) 9.99 else 0.0

        val meanRet = if (dailyReturnsPct.isNotEmpty()) dailyReturnsPct.average() else 0.0
        val variance = if (dailyReturnsPct.size > 1) {
            dailyReturnsPct.sumOf { (it - meanRet) * (it - meanRet) } / (dailyReturnsPct.size - 1)
        } else 0.0
        val stdDev = sqrt(variance)
        val sharpe = if (stdDev > 1e-6) (meanRet / stdDev) * sqrt(252.0) else 0.0

        val avgWin = if (wins.isNotEmpty()) wins.map { it.netPnl }.average() else 0.0
        val avgLoss = if (losses.isNotEmpty()) losses.map { it.netPnl }.average() else 0.0
        val winRate = if (trades.isNotEmpty()) (wins.size * 100.0) / trades.size else 0.0
        val expectancy = if (trades.isNotEmpty()) netSum / trades.size else 0.0

        val monthlyReturns = monthlyBuckets.map { (ym, pair) ->
            val label = try {
                val parsed = inputMonthFmt.parse(ym)
                if (parsed != null) displayMonthFmt.format(parsed) else ym
            } catch (_: Exception) {
                ym
            }
            MonthlyReturn(
                monthLabel = label,
                yearMonthKey = ym,
                netPnl = round2(pair.first),
                tradeCount = pair.second
            )
        }

        return BacktestResult(
            config = config,
            dataSourceLabel = dataSourceLabel,
            fromDate = bars.first().dateKey,
            toDate = bars.last().dateKey,
            barsAnalyzed = bars.size,
            totalTrades = trades.size,
            winCount = wins.size,
            lossCount = losses.size,
            winRatePct = round2(winRate),
            grossPnl = round2(grossSum),
            totalCharges = round2(chargesSum),
            netPnl = round2(netSum),
            endingCapital = round2(equity),
            totalReturnPct = round2(totalReturnPct),
            cagrPct = round2(cagrPct),
            profitFactor = round2(profitFactor.coerceAtMost(99.9)),
            maxDrawdownInr = round2(maxDdInr),
            maxDrawdownPct = round2(maxDdPct),
            sharpeRatio = round2(sharpe),
            expectancyInr = round2(expectancy),
            avgWinInr = round2(avgWin),
            avgLossInr = round2(avgLoss),
            bestTradeInr = round2(trades.maxOfOrNull { it.netPnl } ?: 0.0),
            worstTradeInr = round2(trades.minOfOrNull { it.netPnl } ?: 0.0),
            maxWinStreak = maxWinStreak,
            maxLossStreak = maxLossStreak,
            vixSkippedSessions = vixSkipped,
            equityCurve = equityCurve,
            drawdownCurve = drawdownCurve,
            monthlyReturns = monthlyReturns,
            trades = trades.reversed() // newest first for UI log
        )
    }

    private data class SignalDecision(val side: OptionSide, val optionType: String)

    private fun evaluateEntrySignal(
        strategy: AlchemistStrategy,
        bar: HistoricalBar,
        prevClose: Double,
        avgClose4: Double,
        prevHigh: Double,
        prevLow: Double,
        atrPct: Double
    ): SignalDecision? {
        return when (strategy) {
            AlchemistStrategy.IRON_CONDOR -> {
                // Enter rangebound Iron Condor on moderate VIX & calm open
                val gapPct = abs((bar.open - prevClose) / prevClose) * 100.0
                if (bar.indiaVix <= 22.0 && gapPct <= atrPct * 0.85) {
                    SignalDecision(OptionSide.SELL, "IC")
                } else null
            }
            AlchemistStrategy.HEDGED_STRANGLE -> {
                val gapPct = abs((bar.open - prevClose) / prevClose) * 100.0
                if (bar.indiaVix in 12.0..24.0 && gapPct <= atrPct * 0.75) {
                    SignalDecision(OptionSide.SELL, "STRANGLE")
                } else null
            }
            AlchemistStrategy.VWAP_CPR_MOMENTUM -> {
                when {
                    bar.open >= avgClose4 && bar.pcr >= 1.0 -> SignalDecision(OptionSide.BUY, "CE")
                    bar.open < avgClose4 && bar.pcr < 1.0 -> SignalDecision(OptionSide.BUY, "PE")
                    else -> null
                }
            }
            AlchemistStrategy.PCR_REVERSAL -> {
                when {
                    bar.pcr <= 0.86 -> SignalDecision(OptionSide.BUY, "CE")
                    bar.pcr >= 1.24 -> SignalDecision(OptionSide.BUY, "PE")
                    else -> null
                }
            }
            AlchemistStrategy.ORB_GAMMA_SCALP -> {
                when {
                    bar.high > prevHigh -> SignalDecision(OptionSide.BUY, "CE")
                    bar.low < prevLow -> SignalDecision(OptionSide.BUY, "PE")
                    else -> null
                }
            }
        }
    }

    private fun estimateOptionPremium(spot: Double, vix: Double, isCreditStructure: Boolean): Double {
        val base = spot * (vix / 100.0) * sqrt(4.0 / 252.0) * 0.42
        return if (isCreditStructure) (base * 0.65).coerceIn(55.0, 260.0)
        else base.coerceIn(75.0, 440.0)
    }

    private fun computeFavorableMovePct(
        bar: HistoricalBar,
        optionType: String,
        isCredit: Boolean,
        rangePct: Double,
        vix: Double
    ): Double {
        if (isCredit) {
            // Theta decay favors calm sessions
            return (38.0 - (rangePct * 16.0) + (vix * 0.6)).coerceIn(4.0, 62.0)
        }
        val upPct = ((bar.high - bar.open) / bar.open) * 100.0
        val dnPct = ((bar.open - bar.low) / bar.open) * 100.0
        val directionalPct = if (optionType == "CE") upPct else dnPct
        // Option leverage (~34x-45x intraday delta gamma multiplier)
        return (directionalPct * 42.0).coerceAtLeast(0.0)
    }

    private fun computeAdverseMovePct(
        bar: HistoricalBar,
        optionType: String,
        isCredit: Boolean,
        rangePct: Double,
        vix: Double
    ): Double {
        if (isCredit) {
            val spikeFactor = (rangePct - 0.85).coerceAtLeast(0.0) * 44.0
            return (spikeFactor + (vix - 17.0).coerceAtLeast(0.0) * 2.2).coerceAtLeast(0.0)
        }
        val upPct = ((bar.high - bar.open) / bar.open) * 100.0
        val dnPct = ((bar.open - bar.low) / bar.open) * 100.0
        val againstPct = if (optionType == "CE") dnPct else upPct
        return (againstPct * 40.0 + 4.0).coerceAtLeast(0.0) // +4% theta drag
    }

    private fun computeCloseMovePct(
        closeChangePct: Double,
        rangePct: Double,
        optionType: String,
        isCredit: Boolean,
        vix: Double
    ): Double {
        if (isCredit) {
            return (24.0 - rangePct * 14.0 + (vix - 12.0) * 0.7).coerceIn(-65.0, 48.0)
        }
        val directional = if (optionType == "CE") closeChangePct else -closeChangePct
        return (directional * 36.0 - 5.5).coerceIn(-80.0, 95.0) // -5.5% intraday theta bleed
    }

    fun formatWhatsAppSummary(result: BacktestResult): String = buildString {
        appendLine("ALCHEMIST ALGO · BACKTEST REPORT")
        appendLine("━━━━━━━━━━━━━━━━━━")
        appendLine("${result.config.underlying.symbol} · ${result.config.strategy.title}")
        appendLine("Period: ${result.fromDate} → ${result.toDate} (${result.barsAnalyzed} sessions)")
        appendLine("Data: ${result.dataSourceLabel}")
        appendLine("Capital: ${FormatUtils.formatInr(result.config.startingCapital)} → ${FormatUtils.formatInr(result.endingCapital)}")
        appendLine("Net P&L: ${FormatUtils.formatInr(result.netPnl, true)} (${FormatUtils.formatPct(result.totalReturnPct)})")
        appendLine("Win Rate: ${result.winRatePct}% (${result.winCount}W / ${result.lossCount}L)")
        appendLine("Profit Factor: ${result.profitFactor} | Sharpe: ${result.sharpeRatio}")
        appendLine("Max DD: -${result.maxDrawdownPct}% (${FormatUtils.formatInr(result.maxDrawdownInr)})")
        if (result.config.vixFilterEnabled) {
            appendLine("VIX Filter: ≤ ${result.config.vixExtremeThreshold} (${result.vixSkippedSessions} spike days skipped)")
        }
        appendLine("Charges/STT: ₹${FormatUtils.formatPrice(result.totalCharges)}")
    }

    private fun round2(v: Double): Double = (v * 100.0).roundToInt() / 100.0
}
