package com.example

import com.example.domain.AlchemistQuantEngine
import com.example.domain.AlchemistStrategy
import com.example.domain.ExpiryCycle
import com.example.domain.ExpirySelectorEngine
import com.example.domain.UnderlyingIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Locale

class ExpirySelectorEngineTest {

    private fun calMs(year: Int, monthZeroBased: Int, day: Int): Long =
        Calendar.getInstance(Locale.US).apply {
            clear()
            set(year, monthZeroBased, day, 10, 0, 0)
        }.timeInMillis

    @Test
    fun nifty_hasWeeklyAndMonthlyCycles_bankNiftyIsMonthlyOnly() {
        val niftySnap = AlchemistQuantEngine.initialSnapshots()[UnderlyingIndex.NIFTY]!!
        val bnSnap = AlchemistQuantEngine.initialSnapshots()[UnderlyingIndex.BANKNIFTY]!!
        val ref = calMs(2026, Calendar.DECEMBER, 14) // Monday

        val niftyCands = ExpirySelectorEngine.buildCandidates(niftySnap, ref)
        assertEquals(3, niftyCands.size)
        assertEquals(ExpiryCycle.CURRENT_WEEKLY, niftyCands[0].cycle)
        assertEquals(ExpiryCycle.NEXT_WEEKLY, niftyCands[1].cycle)
        assertEquals(ExpiryCycle.CURRENT_MONTHLY, niftyCands[2].cycle)

        val bnCands = ExpirySelectorEngine.buildCandidates(bnSnap, ref)
        assertEquals(2, bnCands.size)
        assertEquals(ExpiryCycle.CURRENT_MONTHLY, bnCands[0].cycle)
        assertEquals(ExpiryCycle.NEXT_MONTHLY, bnCands[1].cycle)
    }

    @Test
    fun directionalBuyer_rollsOutOfZeroDteExpiryToProtectAgainstGammaAndTheta() {
        val niftySnap = AlchemistQuantEngine.initialSnapshots()[UnderlyingIndex.NIFTY]!!
        // Thursday 2026-12-17 -> CURRENT_WEEKLY is 0 DTE!
        val expiryDay = calMs(2026, Calendar.DECEMBER, 17)

        val decision = ExpirySelectorEngine.selectOptimalExpiry(
            snapshot = niftySnap,
            strategy = AlchemistStrategy.VWAP_CPR_MOMENTUM,
            referenceTimeMs = expiryDay
        )

        assertTrue(decision.rollOverTriggered)
        assertTrue(decision.selected.daysToExpiry >= 2)
        assertEquals(ExpiryCycle.NEXT_WEEKLY, decision.selected.cycle)
        assertTrue(decision.rationale.contains("Rolled out"))
    }

    @Test
    fun ironCondor_rollsOutOnExpiryDayWhenVixIsElevated() {
        val calmNifty = AlchemistQuantEngine.initialSnapshots()[UnderlyingIndex.NIFTY]!!
        val highVixNifty = calmNifty.copy(indiaVix = 21.5)
        val expiryDay = calMs(2026, Calendar.DECEMBER, 17) // Thursday 0 DTE

        val decision = ExpirySelectorEngine.selectOptimalExpiry(
            snapshot = highVixNifty,
            strategy = AlchemistStrategy.IRON_CONDOR,
            referenceTimeMs = expiryDay
        )

        assertTrue(decision.rollOverTriggered)
        assertTrue(decision.selected.daysToExpiry >= 2)
    }

    @Test
    fun gammaScalp_selectsNearWeeklyWhenCalmAndLiquid() {
        val niftySnap = AlchemistQuantEngine.initialSnapshots()[UnderlyingIndex.NIFTY]!!.copy(indiaVix = 13.0)
        // Monday 2026-12-14 -> CURRENT_WEEKLY is 3 DTE (prime 1-4 DTE gamma burst!)
        val monday = calMs(2026, Calendar.DECEMBER, 14)

        val decision = ExpirySelectorEngine.selectOptimalExpiry(
            snapshot = niftySnap,
            strategy = AlchemistStrategy.ORB_GAMMA_SCALP,
            referenceTimeMs = monday
        )

        assertFalse(decision.rollOverTriggered)
        assertEquals(ExpiryCycle.CURRENT_WEEKLY, decision.selected.cycle)
        assertEquals(3, decision.selected.daysToExpiry)
    }

    @Test
    fun ruleSignal_embedsAutoSelectedExpiryDateInSymbolAndRationale() {
        val niftySnap = AlchemistQuantEngine.initialSnapshots()[UnderlyingIndex.NIFTY]!!
        val suggestion = AlchemistQuantEngine.generateAlchemistRuleSignal(
            snapshot = niftySnap,
            enabledStrategies = setOf(AlchemistStrategy.VWAP_CPR_MOMENTUM.id)
        )
        assertTrue(suggestion.rationale.contains("Algo picked"))
        assertTrue(suggestion.contractSymbol.split(" ").size >= 4)
    }
}
