package com.example

import com.example.domain.AlchemistQuantEngine
import com.example.domain.AlchemistStrategy
import com.example.domain.AutoAnalysisBotEngine
import com.example.domain.OptionChainEngine
import com.example.domain.UnderlyingIndex
import com.example.domain.VolatilityRegimeEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoAnalysisBotEngineTest {

    @Test
    fun analyzeLiveMarket_generatesBullishTradeOnStrongVwapAndPcr() {
        val base = AlchemistQuantEngine.initialSnapshots()[UnderlyingIndex.NIFTY]!!
        val bullishSnap = base.copy(
            spot = 24920.0,
            vwap = 24800.0,
            changePct = 0.82,
            pcr = 1.31,
            indiaVix = 13.8,
            isSimulated = false
        )
        val chain = OptionChainEngine.buildLiveChain(bullishSnap, strikesEachSide = 8)
        val vol = VolatilityRegimeEvaluator.evaluate(13.8, 13.5, true, 18.0, 22.0)

        val verdict = AutoAnalysisBotEngine.analyzeLiveMarket(
            snapshot = bullishSnap,
            chain = chain,
            enabledStrategies = AlchemistStrategy.entries.map { it.id }.toSet(),
            volatilityStatus = vol
        )

        assertEquals("BULLISH", verdict.bias)
        assertTrue(verdict.confidence >= AutoAnalysisBotEngine.DEFAULT_MIN_CONVICTION)
        assertTrue(verdict.shouldExecute)
        assertEquals("CE", verdict.suggestion.optionType)
        assertEquals("QUANT_LIVE_BOT", verdict.signalEntity.source)
    }

    @Test
    fun analyzeLiveMarket_blocksAutoTradeWhenVixExtreme() {
        val base = AlchemistQuantEngine.initialSnapshots()[UnderlyingIndex.BANKNIFTY]!!
        val stressedSnap = base.copy(
            spot = base.spot - 250.0,
            vwap = base.spot,
            indiaVix = 24.5,
            changePct = -1.2,
            pcr = 0.72
        )
        val chain = OptionChainEngine.buildLiveChain(stressedSnap, strikesEachSide = 8)
        val vol = VolatilityRegimeEvaluator.evaluate(24.5, 13.5, true, 18.0, 22.0)

        val verdict = AutoAnalysisBotEngine.analyzeLiveMarket(
            snapshot = stressedSnap,
            chain = chain,
            enabledStrategies = AlchemistStrategy.entries.map { it.id }.toSet(),
            volatilityStatus = vol
        )

        assertEquals("BEARISH", verdict.bias)
        assertFalse(verdict.shouldExecute)
        assertTrue(verdict.decisionReason.contains("VIX", ignoreCase = true))
    }
}
