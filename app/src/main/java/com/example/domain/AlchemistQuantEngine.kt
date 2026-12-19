package com.example.domain

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Deterministic quantitative engine for Indian F&O options:
 * - Black-Scholes Greeks approximation
 * - Authentic NSE/BSE options brokerage & tax breakdown
 * - Risk-based automated position sizing & fund protection
 * - Simulated live market chain ticks for safe paper trading
 */
object AlchemistQuantEngine {

    fun calculateGreeks(
        spot: Double,
        strike: Double,
        daysToExpiry: Double,
        ivPercent: Double,
        isCall: Boolean,
        riskFreeRate: Double = 0.068
    ): OptionGreeks {
        val t = max(daysToExpiry / 365.0, 1.0 / 365.0)
        val sigma = max(ivPercent / 100.0, 0.05)
        val sqrtT = sqrt(t)
        val d1 = (ln(spot / strike) + (riskFreeRate + 0.5 * sigma * sigma) * t) / (sigma * sqrtT)
        val d2 = d1 - sigma * sqrtT

        val nd1 = normCdf(d1)
        val pdfD1 = normPdf(d1)

        val delta = if (isCall) nd1 else nd1 - 1.0
        val gamma = pdfD1 / (spot * sigma * sqrtT)
        val thetaAnnual = if (isCall) {
            -(spot * pdfD1 * sigma) / (2 * sqrtT) - riskFreeRate * strike * exp(-riskFreeRate * t) * normCdf(d2)
        } else {
            -(spot * pdfD1 * sigma) / (2 * sqrtT) + riskFreeRate * strike * exp(-riskFreeRate * t) * normCdf(-d2)
        }
        val vega = (spot * pdfD1 * sqrtT) / 100.0

        return OptionGreeks(
            delta = (delta * 1000).roundToInt() / 1000.0,
            gamma = (gamma * 10000).roundToInt() / 10000.0,
            theta = (thetaAnnual / 365.0 * 100).roundToInt() / 100.0,
            vega = (vega * 100).roundToInt() / 100.0
        )
    }

    fun calculateIndianOptionCharges(
        buyPrice: Double,
        sellPrice: Double,
        quantity: Int,
        ordersCount: Int = 2
    ): ChargesBreakdown {
        val buyTurnover = buyPrice * quantity
        val sellTurnover = sellPrice * quantity
        val totalTurnover = buyTurnover + sellTurnover

        val brokerage = ordersCount * 20.0
        val stt = sellTurnover * 0.001 // 0.1% STT on sell side options
        val exchangeTxn = totalTurnover * 0.0003503 // NSE options txn
        val sebiCharges = (totalTurnover / 10_000_000.0) * 10.0
        val stampDuty = buyTurnover * 0.00003 // 0.003% buy side
        val gst = (brokerage + exchangeTxn + sebiCharges) * 0.18

        return ChargesBreakdown(
            brokerage = brokerage,
            stt = stt,
            exchangeTxn = exchangeTxn,
            gst = gst,
            sebiAndStamp = sebiCharges + stampDuty
        )
    }

    fun computePositionSize(
        allocatedCapital: Double,
        availableCapital: Double,
        maxRiskPerTradePct: Double,
        entryPrice: Double,
        stopLossPrice: Double,
        targetPrice: Double,
        side: OptionSide,
        underlying: UnderlyingIndex,
        maxCapitalAllocationPct: Double = 35.0
    ): PositionSizeResult {
        val lotSize = underlying.lotSize
        val riskPerUnit = max(abs(entryPrice - stopLossPrice), 1.0)
        val rewardPerUnit = max(abs(targetPrice - entryPrice), 1.0)
        val riskReward = rewardPerUnit / riskPerUnit

        val maxRupeeRisk = allocatedCapital * (maxRiskPerTradePct / 100.0)
        val perLotMargin = if (side == OptionSide.BUY) {
            entryPrice * lotSize
        } else {
            // Hedged short option margin estimate for Indian indices
            max(entryPrice * lotSize * 3.5, 45000.0)
        }

        val maxCapitalForTrade = min(availableCapital, allocatedCapital * (maxCapitalAllocationPct / 100.0))
        val lotsByRisk = (maxRupeeRisk / (riskPerUnit * lotSize)).toInt()
        val lotsByCapital = (maxCapitalForTrade / max(perLotMargin, 1.0)).toInt()

        val recommendedLots = min(lotsByRisk, lotsByCapital).coerceAtLeast(0)
        val safeLots = if (recommendedLots == 0 && perLotMargin <= availableCapital && riskPerUnit * lotSize <= maxRupeeRisk * 1.45) {
            1
        } else {
            recommendedLots
        }

        val finalQty = safeLots * lotSize
        val capitalReq = safeLots * perLotMargin
        val maxLoss = finalQty * riskPerUnit
        val targetProfit = finalQty * rewardPerUnit

        val allowed = safeLots >= 1 && capitalReq <= availableCapital
        val reason = when {
            availableCapital < perLotMargin -> "Insufficient available margin (needs ${FormatUtils.formatInr(perLotMargin)})"
            safeLots == 0 -> "Risk per lot (${FormatUtils.formatInr(riskPerUnit * lotSize)}) exceeds ${maxRiskPerTradePct}% cap"
            else -> "Sized to $safeLots lot(s) · Max risk ${FormatUtils.formatInr(maxLoss)}"
        }

        return PositionSizeResult(
            recommendedLots = safeLots,
            quantity = finalQty,
            capitalRequired = capitalReq,
            maxLossAtSl = maxLoss,
            targetProfit = targetProfit,
            riskRewardRatio = (riskReward * 100).roundToInt() / 100.0,
            allowedByRisk = allowed,
            reason = reason
        )
    }

    fun initialSnapshots(): Map<UnderlyingIndex, MarketSnapshot> {
        return UnderlyingIndex.entries.associateWith { index ->
            val changePct = when (index) {
                UnderlyingIndex.NIFTY -> 0.42
                UnderlyingIndex.BANKNIFTY -> 0.68
                UnderlyingIndex.FINNIFTY -> 0.31
                UnderlyingIndex.MIDCPNIFTY -> -0.24
                UnderlyingIndex.SENSEX -> 0.39
            }
            val spot = index.baseSpot
            val atm = ((spot / index.strikeStep).roundToInt()) * index.strikeStep
            val pcr = when (index) {
                UnderlyingIndex.NIFTY -> 1.18
                UnderlyingIndex.BANKNIFTY -> 1.24
                UnderlyingIndex.FINNIFTY -> 1.07
                UnderlyingIndex.MIDCPNIFTY -> 0.86
                UnderlyingIndex.SENSEX -> 1.12
            }
            val vix = 13.42
            val spark = buildSparkline(spot * (1 - changePct / 100.0), spot, 18)
            MarketSnapshot(
                underlying = index,
                spot = spot,
                changePct = changePct,
                vwap = spot * (1 - changePct * 0.004),
                pcr = pcr,
                ivRank = if (index == UnderlyingIndex.BANKNIFTY) 42.0 else 31.5,
                indiaVix = vix,
                atmStrike = atm,
                callOiChangePct = if (changePct >= 0) 6.4 else 14.2,
                putOiChangePct = if (changePct >= 0) 15.8 else 4.9,
                supportLevel = (atm - index.strikeStep * 3).toDouble(),
                resistanceLevel = (atm + index.strikeStep * 3).toDouble(),
                isSimulated = true,
                sparkline = spark
            )
        }
    }

    fun tickSnapshot(current: MarketSnapshot): MarketSnapshot {
        val driftPct = Random.nextDouble(-0.0009, 0.00095)
        val newSpot = (current.spot * (1.0 + driftPct)).let { (it * 100).roundToInt() / 100.0 }
        val base = current.underlying.baseSpot
        val newChangePct = (((newSpot - base) / base) * 100.0 * 100).roundToInt() / 100.0
        val newAtm = ((newSpot / current.underlying.strikeStep).roundToInt()) * current.underlying.strikeStep
        val newPcr = (current.pcr + Random.nextDouble(-0.02, 0.02)).coerceIn(0.60, 1.75)
        val newVwap = current.vwap * 0.92 + newSpot * 0.08
        val newVix = (current.indiaVix + Random.nextDouble(-0.08, 0.08)).coerceIn(10.5, 24.0)
        val updatedSpark = (current.sparkline.drop(1) + newSpot)

        return current.copy(
            spot = newSpot,
            changePct = newChangePct,
            vwap = (newVwap * 100).roundToInt() / 100.0,
            pcr = (newPcr * 100).roundToInt() / 100.0,
            indiaVix = (newVix * 100).roundToInt() / 100.0,
            atmStrike = newAtm,
            callOiChangePct = (current.callOiChangePct + Random.nextDouble(-0.4, 0.5)).coerceIn(-20.0, 45.0),
            putOiChangePct = (current.putOiChangePct + Random.nextDouble(-0.4, 0.5)).coerceIn(-20.0, 45.0),
            supportLevel = (newAtm - current.underlying.strikeStep * 3).toDouble(),
            resistanceLevel = (newAtm + current.underlying.strikeStep * 3).toDouble(),
            sparkline = updatedSpark
        )
    }

    fun generateAlchemistRuleSignal(
        snapshot: MarketSnapshot,
        enabledStrategies: Set<String>
    ): TradeOrderSuggestion {
        val bullish = snapshot.spot >= snapshot.vwap && snapshot.pcr >= 1.05
        val bearish = snapshot.spot < snapshot.vwap && snapshot.pcr <= 0.95
        val index = snapshot.underlying
        val atm = snapshot.atmStrike

        val chosen = when {
            !bullish && !bearish && enabledStrategies.contains(AlchemistStrategy.IRON_CONDOR.id) ->
                AlchemistStrategy.IRON_CONDOR
            bullish && snapshot.changePct > 0.35 && enabledStrategies.contains(AlchemistStrategy.ORB_GAMMA_SCALP.id) ->
                AlchemistStrategy.ORB_GAMMA_SCALP
            (bullish || bearish) && enabledStrategies.contains(AlchemistStrategy.VWAP_CPR_MOMENTUM.id) ->
                AlchemistStrategy.VWAP_CPR_MOMENTUM
            enabledStrategies.contains(AlchemistStrategy.PCR_REVERSAL.id) ->
                AlchemistStrategy.PCR_REVERSAL
            else -> AlchemistStrategy.VWAP_CPR_MOMENTUM
        }

        val isCall = when (chosen) {
            AlchemistStrategy.PCR_REVERSAL -> snapshot.pcr < 0.85 || snapshot.spot > snapshot.vwap
            else -> bullish || !bearish
        }
        val optType = if (chosen == AlchemistStrategy.IRON_CONDOR) "IC" else if (isCall) "CE" else "PE"
        val strike = if (optType == "IC") atm else if (isCall) atm else atm
        val side = if (chosen == AlchemistStrategy.IRON_CONDOR || chosen == AlchemistStrategy.HEDGED_STRANGLE) {
            OptionSide.SELL
        } else {
            OptionSide.BUY
        }

        val entry = when (index) {
            UnderlyingIndex.BANKNIFTY -> Random.nextDouble(280.0, 420.0)
            UnderlyingIndex.SENSEX -> Random.nextDouble(240.0, 390.0)
            UnderlyingIndex.FINNIFTY -> Random.nextDouble(110.0, 195.0)
            UnderlyingIndex.MIDCPNIFTY -> Random.nextDouble(85.0, 155.0)
            UnderlyingIndex.NIFTY -> Random.nextDouble(125.0, 215.0)
        }.let { (it * 2).roundToInt() / 2.0 }

        val sl = if (side == OptionSide.BUY) entry * 0.78 else entry * 1.32
        val target = if (side == OptionSide.BUY) entry * 1.44 else entry * 0.52

        val expiryDecision = ExpirySelectorEngine.selectOptimalExpiry(snapshot, chosen)
        val pickedExpiry = expiryDecision.selected

        val symbol = when (optType) {
            "IC" -> "${index.symbol} ${pickedExpiry.displayLabel} ${atm - index.strikeStep * 2}PE/${atm + index.strikeStep * 2}CE IC"
            else -> "${index.symbol} ${pickedExpiry.displayLabel} $strike $optType"
        }

        val confidence = when {
            bullish && snapshot.putOiChangePct > snapshot.callOiChangePct -> Random.nextInt(76, 89)
            bearish && snapshot.callOiChangePct > snapshot.putOiChangePct -> Random.nextInt(74, 87)
            else -> Random.nextInt(68, 80)
        }

        val rationale = buildString {
            append("${chosen.title}: Spot ${FormatUtils.formatPrice(snapshot.spot)} vs VWAP ${FormatUtils.formatPrice(snapshot.vwap)}, ")
            append("PCR ${String.format("%.2f", snapshot.pcr)}, VIX ${String.format("%.2f", snapshot.indiaVix)}. ")
            append("Put OI Δ ${FormatUtils.formatPct(snapshot.putOiChangePct)} vs Call OI Δ ${FormatUtils.formatPct(snapshot.callOiChangePct)}. ")
            append(expiryDecision.rationale)
        }

        return TradeOrderSuggestion(
            contractSymbol = symbol,
            optionType = optType,
            strike = strike,
            side = side,
            entryPrice = (entry * 20).roundToInt() / 20.0,
            stopLoss = (sl * 20).roundToInt() / 20.0,
            targetPrice = (target * 20).roundToInt() / 20.0,
            strategy = chosen,
            confidence = confidence,
            rationale = rationale
        )
    }

    private fun buildSparkline(start: Double, end: Double, points: Int): List<Double> {
        val list = mutableListOf<Double>()
        for (i in 0 until points) {
            val t = i.toDouble() / (points - 1).coerceAtLeast(1)
            val baseVal = start + (end - start) * t
            val wave = kotlin.math.sin(t * Math.PI * 2.2) * abs(end - start) * 0.25
            val jitter = Random.nextDouble(-0.0005, 0.0005) * end
            list.add(if (i == points - 1) end else baseVal + wave + jitter)
        }
        return list
    }

    private fun normPdf(x: Double): Double =
        exp(-0.5 * x * x) / sqrt(2.0 * Math.PI)

    private fun normCdf(x: Double): Double {
        val a1 = 0.254829592
        val a2 = -0.284496736
        val a3 = 1.421413741
        val a4 = -1.453152027
        val a5 = 1.061405429
        val p = 0.3275911
        val sign = if (x < 0) -1 else 1
        val absX = abs(x) / sqrt(2.0)
        val t = 1.0 / (1.0 + p * absX)
        val y = 1.0 - (((((a5 * t + a4) * t) + a3) * t + a2) * t + a1) * t * exp(-absX * absX)
        return 0.5 * (1.0 + sign * y)
    }
}
