package com.example

import com.example.domain.VolatilityRegime
import com.example.domain.VolatilityRegimeEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VolatilityRegimeTest {

    @Test
    fun normalRegimeAllowsFullSizeAndShortVol() {
        val status = VolatilityRegimeEvaluator.evaluate(
            currentVix = 14.2,
            sessionOpenVix = 13.8,
            filterEnabled = true,
            cautionThreshold = 18.0,
            extremeThreshold = 22.0
        )
        assertEquals(VolatilityRegime.NORMAL_BALANCED, status.regime)
        assertTrue(status.allowAutoEntries)
        assertTrue(status.allowShortVolStrategies)
        assertEquals(1.0, status.sizeMultiplier, 0.001)
    }

    @Test
    fun cautionRegimeHalvesSizingAndBlocksShortVol() {
        val status = VolatilityRegimeEvaluator.evaluate(
            currentVix = 19.5,
            sessionOpenVix = 17.5,
            filterEnabled = true,
            cautionThreshold = 18.0,
            extremeThreshold = 22.0
        )
        assertEquals(VolatilityRegime.ELEVATED_CAUTION, status.regime)
        assertTrue(status.allowAutoEntries)
        assertFalse(status.allowShortVolStrategies)
        assertEquals(0.5, status.sizeMultiplier, 0.001)
    }

    @Test
    fun extremeSpikePausesTradingAndHoldsHysteresisCooldown() {
        val spiked = VolatilityRegimeEvaluator.evaluate(
            currentVix = 23.1,
            sessionOpenVix = 14.0,
            filterEnabled = true,
            cautionThreshold = 18.0,
            extremeThreshold = 22.0
        )
        assertEquals(VolatilityRegime.EXTREME_SPIKE, spiked.regime)
        assertTrue(spiked.pausedByFilter)
        assertFalse(spiked.allowAutoEntries)

        // Still inside hysteresis band (21.2 > 20.5) -> must remain paused
        val cooling = VolatilityRegimeEvaluator.evaluate(
            currentVix = 21.2,
            sessionOpenVix = 20.5,
            filterEnabled = true,
            cautionThreshold = 18.0,
            extremeThreshold = 22.0,
            wasPausedByVix = true
        )
        assertEquals(VolatilityRegime.EXTREME_SPIKE, cooling.regime)
        assertTrue(cooling.pausedByFilter)

        // Dropped below hysteresis target (20.1 <= 20.5) -> resumes safely
        val resumed = VolatilityRegimeEvaluator.evaluate(
            currentVix = 20.1,
            sessionOpenVix = 20.0,
            filterEnabled = true,
            cautionThreshold = 18.0,
            extremeThreshold = 22.0,
            wasPausedByVix = true
        )
        assertEquals(VolatilityRegime.ELEVATED_CAUTION, resumed.regime)
        assertFalse(resumed.pausedByFilter)
        assertTrue(resumed.allowAutoEntries)
    }

    @Test
    fun rapidIntradaySurgePausesEvenBelowAbsoluteThreshold() {
        val surge = VolatilityRegimeEvaluator.evaluate(
            currentVix = 17.5,
            sessionOpenVix = 13.5, // +29.6% surge > 18%
            filterEnabled = true,
            cautionThreshold = 18.0,
            extremeThreshold = 22.0,
            spikeJumpLimitPct = 18.0
        )
        assertEquals(VolatilityRegime.EXTREME_SPIKE, surge.regime)
        assertTrue(surge.pausedByFilter)
    }
}
