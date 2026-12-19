package com.example.domain

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class TrailingStage(val label: String) {
    DISABLED("TSL OFF"),
    WAITING("ARMING"),
    BREAKEVEN("BE LOCK"),
    TRAILING("TRAILING"),
    MOMENTUM_LOCK("MOMENTUM LOCK")
}

data class TrailingStopConfig(
    val enabled: Boolean = true,
    val activationPct: Double = 12.0,
    val trailDistancePct: Double = 10.0,
    val stepPct: Double = 3.0,
    val momentumTightenEnabled: Boolean = true
)

data class TrailingStopUpdate(
    val newStopLoss: Double,
    val newPeakPrice: Double,
    val stage: TrailingStage,
    val lockedProfitInr: Double,
    val favorableMovePct: Double,
    val didAdvance: Boolean,
    val crossedBreakevenNow: Boolean
)

/**
 * 3-stage monotonic trailing stop-loss ratchet for Indian index options:
 *  1) Breakeven Lock once favorable move reaches [activationPct] (+2% buffer covers charges)
 *  2) Dynamic Peak Trail lagging [peakPrice] by [trailDistancePct]
 *  3) High-Momentum Tightening (60% of distance) once gain exceeds 2x [activationPct]
 * Never widens stop-loss on adverse pullbacks.
 */
object TrailingStopEngine {

    private const val BREAKEVEN_BUFFER_PCT = 2.0

    fun evaluate(
        side: OptionSide,
        entryPrice: Double,
        currentPrice: Double,
        currentStopLoss: Double,
        previousPeakPrice: Double,
        previousStage: TrailingStage,
        quantity: Int,
        config: TrailingStopConfig
    ): TrailingStopUpdate {
        val safeEntry = entryPrice.coerceAtLeast(0.05)
        val safeCurrent = currentPrice.coerceAtLeast(0.05)
        val isBuy = side == OptionSide.BUY

        val basePeak = if (previousPeakPrice <= 0.0) safeEntry else previousPeakPrice
        val newPeak = if (isBuy) max(basePeak, safeCurrent) else min(basePeak, safeCurrent)

        val peakMovePct = if (isBuy) {
            ((newPeak - safeEntry) / safeEntry) * 100.0
        } else {
            ((safeEntry - newPeak) / safeEntry) * 100.0
        }

        if (!config.enabled) {
            val locked = computeLockedPnl(side, safeEntry, currentStopLoss, quantity)
            return TrailingStopUpdate(
                newStopLoss = currentStopLoss,
                newPeakPrice = roundTick(newPeak),
                stage = TrailingStage.DISABLED,
                lockedProfitInr = locked,
                favorableMovePct = peakMovePct,
                didAdvance = false,
                crossedBreakevenNow = false
            )
        }

        val activation = config.activationPct.coerceIn(4.0, 50.0)
        val baseDistance = config.trailDistancePct.coerceIn(3.0, 35.0)
        val minStep = config.stepPct.coerceIn(0.5, 15.0)

        var candidateSl = currentStopLoss
        var stage = TrailingStage.WAITING

        if (peakMovePct >= activation) {
            val momentumMode = config.momentumTightenEnabled && peakMovePct >= activation * 2.0
            val effectiveDistPct = if (momentumMode) (baseDistance * 0.6).coerceAtLeast(2.5) else baseDistance

            val beStop = if (isBuy) {
                safeEntry * (1.0 + BREAKEVEN_BUFFER_PCT / 100.0)
            } else {
                (safeEntry * (1.0 - BREAKEVEN_BUFFER_PCT / 100.0)).coerceAtLeast(0.5)
            }

            val peakTrailStop = if (isBuy) {
                newPeak * (1.0 - effectiveDistPct / 100.0)
            } else {
                newPeak * (1.0 + effectiveDistPct / 100.0)
            }

            val targetStop = if (isBuy) max(beStop, peakTrailStop) else min(beStop, peakTrailStop)
            stage = when {
                momentumMode -> TrailingStage.MOMENTUM_LOCK
                (isBuy && peakTrailStop > beStop) || (!isBuy && peakTrailStop < beStop) -> TrailingStage.TRAILING
                else -> TrailingStage.BREAKEVEN
            }

            // Advance only if strictly better and either first lock or >= step increment
            val improvementPct = if (isBuy) {
                ((targetStop - currentStopLoss) / safeEntry) * 100.0
            } else {
                ((currentStopLoss - targetStop) / safeEntry) * 100.0
            }
            val firstLock = previousStage == TrailingStage.WAITING || previousStage == TrailingStage.DISABLED

            if (improvementPct > 0.05 && (firstLock || improvementPct >= minStep)) {
                candidateSl = roundTick(targetStop)
            } else {
                // Keep monotonic best SL & preserve active stage if already locked
                if (previousStage != TrailingStage.WAITING && previousStage != TrailingStage.DISABLED) {
                    stage = maxStage(previousStage, stage)
                }
            }
        }

        // Strict monotonic safety guarantee
        val finalSl = if (isBuy) max(currentStopLoss, candidateSl) else min(currentStopLoss, candidateSl)
        val didAdvance = if (isBuy) finalSl > currentStopLoss + 0.04 else finalSl < currentStopLoss - 0.04
        val wasLocked = (isBuy && currentStopLoss >= safeEntry) || (!isBuy && currentStopLoss <= safeEntry)
        val nowLocked = (isBuy && finalSl >= safeEntry) || (!isBuy && finalSl <= safeEntry)
        val crossedBe = !wasLocked && nowLocked

        return TrailingStopUpdate(
            newStopLoss = roundTick(finalSl),
            newPeakPrice = roundTick(newPeak),
            stage = stage,
            lockedProfitInr = computeLockedPnl(side, safeEntry, finalSl, quantity),
            favorableMovePct = peakMovePct,
            didAdvance = didAdvance,
            crossedBreakevenNow = crossedBe
        )
    }

    private fun maxStage(a: TrailingStage, b: TrailingStage): TrailingStage =
        if (a.ordinal >= b.ordinal) a else b

    private fun computeLockedPnl(side: OptionSide, entry: Double, sl: Double, qty: Int): Double {
        val dir = if (side == OptionSide.BUY) 1.0 else -1.0
        return roundTick((sl - entry) * qty * dir)
    }

    private fun roundTick(v: Double): Double = (v * 20.0).roundToInt() / 20.0
}
