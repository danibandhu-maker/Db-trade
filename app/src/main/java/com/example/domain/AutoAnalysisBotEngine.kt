package com.example.domain

import com.example.data.local.AlchemistSignalEntity
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

data class BotAnalysisVerdict(
    val underlying: UnderlyingIndex,
    val bias: String, // BULLISH, BEARISH, RANGEBOUND
    val confidence: Int, // 0..95
    val marketRegime: String,
    val strategy: AlchemistStrategy,
    val suggestion: TradeOrderSuggestion,
    val signalEntity: AlchemistSignalEntity,
    val shouldExecute: Boolean,
    val decisionReason: String,
    val analyzedAtMs: Long = System.currentTimeMillis()
)

/**
 * Autonomous on-device multi-factor quantitative analysis engine.
 * Evaluates live market spot vs VWAP, intraday momentum, PCR (OI & ΔOI),
 * Max Pain distance, OI walls, IV skew, Black-Scholes Greeks, and India VIX
 * without requiring any external LLM key — powering real-time self-directed bot trades.
 */
object AutoAnalysisBotEngine {

    const val DEFAULT_MIN_CONVICTION = 68

    fun analyzeLiveMarket(
        snapshot: MarketSnapshot,
        chain: OptionChainSnapshot,
        enabledStrategies: Set<String>,
        volatilityStatus: VolatilityRegimeStatus,
        minConviction: Int = DEFAULT_MIN_CONVICTION
    ): BotAnalysisVerdict {
        val idx = snapshot.underlying
        val vwapDiffPct = if (snapshot.vwap > 0.0) ((snapshot.spot - snapshot.vwap) / snapshot.vwap) * 100.0 else 0.0
        val skew = OptionChainEngine.computeIvSkewMetrics(chain)

        // Multi-factor directional score (-100 = strongly bearish, +100 = strongly bullish)
        var score = 0.0
        val drivers = mutableListOf<String>()

        // 1. Price vs Intraday VWAP alignment
        when {
            vwapDiffPct >= 0.12 -> {
                score += 24.0
                drivers.add("Spot +${String.format(Locale.US, "%.2f", vwapDiffPct)}% above VWAP")
            }
            vwapDiffPct <= -0.12 -> {
                score -= 24.0
                drivers.add("Spot ${String.format(Locale.US, "%.2f", vwapDiffPct)}% below VWAP")
            }
            else -> drivers.add("Spot hugging VWAP")
        }

        // 2. Intraday momentum (% change from previous close)
        when {
            snapshot.changePct >= 0.35 -> {
                score += 18.0
                drivers.add("Momentum ${FormatUtils.formatPct(snapshot.changePct)}")
            }
            snapshot.changePct <= -0.35 -> {
                score -= 18.0
                drivers.add("Momentum ${FormatUtils.formatPct(snapshot.changePct)}")
            }
            else -> score += snapshot.changePct * 20.0
        }

        // 3. Put-Call Ratio (OI) positioning
        when {
            chain.pcrOi >= 1.22 -> {
                score += 22.0
                drivers.add("Strong Put writing PCR ${chain.pcrOi}")
            }
            chain.pcrOi >= 1.06 -> {
                score += 12.0
                drivers.add("Mild bullish PCR ${chain.pcrOi}")
            }
            chain.pcrOi <= 0.78 -> {
                score -= 22.0
                drivers.add("Heavy Call writing PCR ${chain.pcrOi}")
            }
            chain.pcrOi <= 0.94 -> {
                score -= 12.0
                drivers.add("Mild bearish PCR ${chain.pcrOi}")
            }
            else -> drivers.add("Balanced PCR ${chain.pcrOi}")
        }

        // 4. Fresh OI buildup delta confirmation
        when {
            chain.pcrChangeOi >= 1.25 -> score += 12.0
            chain.pcrChangeOi <= 0.80 -> score -= 12.0
        }

        // 5. Max Pain pull bias (gentle mean-reversion signal if stretched)
        val mpDistPct = if (snapshot.spot > 0.0) (chain.maxPainDistancePts / snapshot.spot) * 100.0 else 0.0
        if (abs(mpDistPct) >= 0.65) {
            score += if (mpDistPct > 0) -6.0 else 6.0
        }

        val clampedScore = score.coerceIn(-100.0, 100.0)
        val bias = when {
            clampedScore >= 18.0 -> "BULLISH"
            clampedScore <= -18.0 -> "BEARISH"
            else -> "RANGEBOUND"
        }

        val regime = when {
            volatilityStatus.pausedByFilter -> "VIX Extreme Pause"
            volatilityStatus.regime == VolatilityRegime.ELEVATED_CAUTION -> "Elevated VIX Caution"
            abs(clampedScore) >= 48.0 -> "Trending ${if (clampedScore > 0) "Breakout" else "Breakdown"}"
            bias == "RANGEBOUND" -> "Theta Compression"
            else -> "Measured Intraday Drift"
        }

        val confidence = (52.0 + abs(clampedScore) * 0.42).roundToInt().coerceIn(50, 94)

        val chosenStrategy = when {
            bias == "RANGEBOUND" && enabledStrategies.contains(AlchemistStrategy.IRON_CONDOR.id) ->
                AlchemistStrategy.IRON_CONDOR
            bias == "RANGEBOUND" && enabledStrategies.contains(AlchemistStrategy.HEDGED_STRANGLE.id) ->
                AlchemistStrategy.HEDGED_STRANGLE
            bias != "RANGEBOUND" && abs(snapshot.changePct) >= 0.55 && enabledStrategies.contains(AlchemistStrategy.ORB_GAMMA_SCALP.id) ->
                AlchemistStrategy.ORB_GAMMA_SCALP
            (chain.pcrOi <= 0.72 || chain.pcrOi >= 1.38) && enabledStrategies.contains(AlchemistStrategy.PCR_REVERSAL.id) ->
                AlchemistStrategy.PCR_REVERSAL
            enabledStrategies.contains(AlchemistStrategy.VWAP_CPR_MOMENTUM.id) ->
                AlchemistStrategy.VWAP_CPR_MOMENTUM
            else -> AlchemistStrategy.fromId(enabledStrategies.firstOrNull() ?: AlchemistStrategy.VWAP_CPR_MOMENTUM.id)
        }

        val atmRow = chain.rows.firstOrNull { it.isAtm } ?: chain.rows[chain.rows.size / 2]
        val isCredit = chosenStrategy == AlchemistStrategy.IRON_CONDOR || chosenStrategy == AlchemistStrategy.HEDGED_STRANGLE
        val expiryDecision = ExpirySelectorEngine.selectOptimalExpiry(snapshot, chosenStrategy)
        val expiryShort = expiryDecision.selected.displayLabel

        val pickedLeg: OptionLegQuote
        val side: OptionSide
        val optType: String
        val contractSymbol: String
        val legsSummary: String

        if (isCredit) {
            side = OptionSide.SELL
            optType = if (chosenStrategy == AlchemistStrategy.IRON_CONDOR) "IC" else "STRANGLE"
            val shortPeStrike = chain.putWallStrike
            val shortCeStrike = chain.callWallStrike
            pickedLeg = atmRow.call
            contractSymbol = "${idx.symbol} $expiryShort ${shortPeStrike}PE/${shortCeStrike}CE $optType"
            legsSummary = "Sell ${shortPeStrike} PE & ${shortCeStrike} CE with protective outer wings (${expiryShort})."
        } else {
            val buyCall = bias != "BEARISH"
            side = OptionSide.BUY
            optType = if (buyCall) "CE" else "PE"
            // Pick highest-probability ATM/slightly-ITM liquid leg
            pickedLeg = if (buyCall) atmRow.call else atmRow.put
            contractSymbol = "${idx.symbol} $expiryShort ${pickedLeg.strike} $optType"
            legsSummary = "Single leg ${side.name} ${pickedLeg.strike} $optType (IV ${pickedLeg.iv}%, Δ ${String.format(Locale.US, "%.2f", pickedLeg.delta)})."
        }

        val entry = roundTick(
            if (isCredit) ((atmRow.call.ltp + atmRow.put.ltp) * 0.42).coerceAtLeast(12.0)
            else pickedLeg.ltp.coerceAtLeast(5.0)
        )
        val sl = roundTick(if (side == OptionSide.BUY) (entry * 0.78).coerceAtLeast(1.0) else entry * 1.32)
        val target = roundTick(if (side == OptionSide.BUY) entry * 1.44 else (entry * 0.54).coerceAtLeast(1.0))

        val rationale = buildString {
            append("${drivers.take(3).joinToString(" · ")}. ")
            append("ATM IV ${skew.avgAtmIv}% (25Δ skew ${if (skew.putCallSkew25d >= 0) "+" else ""}${skew.putCallSkew25d}%), ")
            append("Max Pain ${chain.maxPainStrike}. ${expiryDecision.rationale}")
        }

        val blockedReason = when {
            volatilityStatus.pausedByFilter -> "Paused by India VIX filter: ${volatilityStatus.reason}"
            isCredit && !volatilityStatus.allowShortVolStrategies -> "Short-volatility strategies disabled during elevated VIX"
            confidence < minConviction -> "Conviction ${confidence}% below auto-trade threshold (${minConviction}%)"
            else -> null
        }

        val suggestion = TradeOrderSuggestion(
            contractSymbol = contractSymbol,
            optionType = optType,
            strike = pickedLeg.strike,
            side = side,
            entryPrice = entry,
            stopLoss = sl,
            targetPrice = target,
            strategy = chosenStrategy,
            confidence = confidence,
            rationale = rationale
        )

        val signal = AlchemistSignalEntity(
            underlying = idx.symbol,
            spotPrice = snapshot.spot,
            pcr = chain.pcrOi,
            indiaVix = snapshot.indiaVix,
            bias = bias,
            confidence = confidence,
            marketRegime = regime,
            strategyId = chosenStrategy.id,
            strategyTitle = chosenStrategy.title,
            contractSymbol = contractSymbol,
            optionType = optType,
            strike = pickedLeg.strike,
            side = side.name,
            entryPrice = entry,
            stopLoss = sl,
            targetPrice = target,
            legsSummary = legsSummary,
            keyLevels = "S: ${chain.putWallStrike} | MP: ${chain.maxPainStrike} | R: ${chain.callWallStrike}",
            rationale = rationale,
            riskWarning = if (snapshot.isSimulated) "Using last cached prices — verify live feed before live orders." else "Monitor India VIX (${String.format(Locale.US, "%.2f", snapshot.indiaVix)}) and strict SL ₹${FormatUtils.formatPrice(sl)}.",
            whatsappSummary = "${idx.symbol} $bias ($confidence%) · $contractSymbol\nEntry ₹${FormatUtils.formatPrice(entry)} | SL ₹${FormatUtils.formatPrice(sl)} | Target ₹${FormatUtils.formatPrice(target)}\n${drivers.take(2).joinToString(" · ")}",
            source = "QUANT_LIVE_BOT"
        )

        return BotAnalysisVerdict(
            underlying = idx,
            bias = bias,
            confidence = confidence,
            marketRegime = regime,
            strategy = chosenStrategy,
            suggestion = suggestion,
            signalEntity = signal,
            shouldExecute = blockedReason == null,
            decisionReason = blockedReason ?: "High-conviction setup ($confidence%) — ready for auto-execution"
        )
    }

    private fun roundTick(v: Double): Double = (v * 20.0).roundToInt() / 20.0
}
