package com.example

import com.example.domain.OptionSide
import com.example.domain.TrailingStage
import com.example.domain.TrailingStopConfig
import com.example.domain.TrailingStopEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrailingStopEngineTest {

    private val defaultConfig = TrailingStopConfig(
        enabled = true,
        activationPct = 12.0,
        trailDistancePct = 10.0,
        stepPct = 3.0,
        momentumTightenEnabled = true
    )

    @Test
    fun buyLeg_staysWaitingBelowActivation() {
        val update = TrailingStopEngine.evaluate(
            side = OptionSide.BUY,
            entryPrice = 100.0,
            currentPrice = 108.0, // +8% < 12%
            currentStopLoss = 78.0,
            previousPeakPrice = 100.0,
            previousStage = TrailingStage.WAITING,
            quantity = 75,
            config = defaultConfig
        )
        assertEquals(TrailingStage.WAITING, update.stage)
        assertEquals(78.0, update.newStopLoss, 0.01)
        assertEquals(108.0, update.newPeakPrice, 0.01)
        assertFalse(update.didAdvance)
        assertFalse(update.crossedBreakevenNow)
    }

    @Test
    fun buyLeg_locksBreakevenBufferAtActivation() {
        val update = TrailingStopEngine.evaluate(
            side = OptionSide.BUY,
            entryPrice = 100.0,
            currentPrice = 112.0, // +12% activation reached
            currentStopLoss = 78.0,
            previousPeakPrice = 108.0,
            previousStage = TrailingStage.WAITING,
            quantity = 50,
            config = defaultConfig
        )
        // beStop = 102.0, peakTrailStop = 112 * 0.90 = 100.8 -> picks 102.0
        assertEquals(TrailingStage.BREAKEVEN, update.stage)
        assertEquals(102.0, update.newStopLoss, 0.05)
        assertTrue(update.didAdvance)
        assertTrue(update.crossedBreakevenNow)
        assertEquals(100.0, update.lockedProfitInr, 0.1) // (102 - 100) * 50
    }

    @Test
    fun buyLeg_trailsPeakAndTightensInMomentumMode() {
        val trailUpdate = TrailingStopEngine.evaluate(
            side = OptionSide.BUY,
            entryPrice = 100.0,
            currentPrice = 120.0, // +20% -> peak trail 108.0
            currentStopLoss = 102.0,
            previousPeakPrice = 112.0,
            previousStage = TrailingStage.BREAKEVEN,
            quantity = 75,
            config = defaultConfig
        )
        assertEquals(TrailingStage.TRAILING, trailUpdate.stage)
        assertEquals(108.0, trailUpdate.newStopLoss, 0.05)
        assertTrue(trailUpdate.didAdvance)
        assertFalse(trailUpdate.crossedBreakevenNow)

        // +30% >= 2 * 12% triggers MOMENTUM_LOCK with 6% trail distance
        val momUpdate = TrailingStopEngine.evaluate(
            side = OptionSide.BUY,
            entryPrice = 100.0,
            currentPrice = 130.0,
            currentStopLoss = trailUpdate.newStopLoss,
            previousPeakPrice = trailUpdate.newPeakPrice,
            previousStage = trailUpdate.stage,
            quantity = 75,
            config = defaultConfig
        )
        assertEquals(TrailingStage.MOMENTUM_LOCK, momUpdate.stage)
        // 130 * (1 - 0.06) = 122.2
        assertEquals(122.2, momUpdate.newStopLoss, 0.05)
        assertTrue(momUpdate.lockedProfitInr > trailUpdate.lockedProfitInr)

        // Pullback must never widen SL
        val pullback = TrailingStopEngine.evaluate(
            side = OptionSide.BUY,
            entryPrice = 100.0,
            currentPrice = 124.0,
            currentStopLoss = momUpdate.newStopLoss,
            previousPeakPrice = momUpdate.newPeakPrice,
            previousStage = momUpdate.stage,
            quantity = 75,
            config = defaultConfig
        )
        assertEquals(momUpdate.newStopLoss, pullback.newStopLoss, 0.01)
        assertEquals(130.0, pullback.newPeakPrice, 0.01)
        assertEquals(TrailingStage.MOMENTUM_LOCK, pullback.stage)
        assertFalse(pullback.didAdvance)
    }

    @Test
    fun buyLeg_respectsStepIncrementWhenAlreadyLocked() {
        val update = TrailingStopEngine.evaluate(
            side = OptionSide.BUY,
            entryPrice = 100.0,
            currentPrice = 115.0, // trail = 103.5 (+1.5% above current SL 102.0 < 3% step)
            currentStopLoss = 102.0,
            previousPeakPrice = 112.0,
            previousStage = TrailingStage.BREAKEVEN,
            quantity = 75,
            config = defaultConfig
        )
        assertEquals(102.0, update.newStopLoss, 0.01)
        assertEquals(115.0, update.newPeakPrice, 0.01)
        assertFalse(update.didAdvance)
    }

    @Test
    fun sellLeg_tracksDownwardPeakAndLocksBreakeven() {
        val be = TrailingStopEngine.evaluate(
            side = OptionSide.SELL,
            entryPrice = 200.0,
            currentPrice = 175.0, // +12.5% favorable move for short option
            currentStopLoss = 250.0,
            previousPeakPrice = 190.0,
            previousStage = TrailingStage.WAITING,
            quantity = 30,
            config = defaultConfig
        )
        // beStop = 196.0, peakTrailStop = 175 * 1.10 = 192.5 -> picks min(196, 192.5) = 192.5
        assertEquals(TrailingStage.TRAILING, be.stage)
        assertEquals(192.5, be.newStopLoss, 0.05)
        assertTrue(be.crossedBreakevenNow)
        assertTrue(be.lockedProfitInr > 0.0)

        // Bounce upward must not widen SL above 192.5
        val bounce = TrailingStopEngine.evaluate(
            side = OptionSide.SELL,
            entryPrice = 200.0,
            currentPrice = 185.0,
            currentStopLoss = be.newStopLoss,
            previousPeakPrice = be.newPeakPrice,
            previousStage = be.stage,
            quantity = 30,
            config = defaultConfig
        )
        assertEquals(192.5, bounce.newStopLoss, 0.01)
        assertEquals(175.0, bounce.newPeakPrice, 0.01)
        assertFalse(bounce.didAdvance)
    }

    @Test
    fun disabledConfig_returnsDisabledAndLeavesStopUnchanged() {
        val update = TrailingStopEngine.evaluate(
            side = OptionSide.BUY,
            entryPrice = 100.0,
            currentPrice = 140.0,
            currentStopLoss = 78.0,
            previousPeakPrice = 100.0,
            previousStage = TrailingStage.WAITING,
            quantity = 75,
            config = defaultConfig.copy(enabled = false)
        )
        assertEquals(TrailingStage.DISABLED, update.stage)
        assertEquals(78.0, update.newStopLoss, 0.01)
        assertFalse(update.didAdvance)
        assertFalse(update.crossedBreakevenNow)
    }
}
