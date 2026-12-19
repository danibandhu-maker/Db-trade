package com.example

import com.example.domain.DrawdownIndexFilter
import com.example.domain.DrawdownTimeframe
import com.example.domain.PerformanceDrawdownAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformanceDrawdownAnalyzerTest {

    @Test
    fun computeFromDailyPnl_tracksHighWaterMarkAndMaxDrawdown() {
        val flows = listOf(
            "2026-10-01" to 10000.0,  // cum +10k, HWM +10k, equity 110k, dd 0%
            "2026-10-02" to 15000.0,  // cum +25k, HWM +25k, equity 125k, dd 0%
            "2026-10-03" to -12500.0, // cum +12.5k, HWM +25k, dd -12.5k / 125k = -10%
            "2026-10-04" to -12500.0, // cum 0, HWM +25k, dd -25k / 125k = -20% (MAX DD)
            "2026-10-05" to 20000.0   // cum +20k, HWM +25k, dd -5k / 125k = -4%
        )

        val report = PerformanceDrawdownAnalyzer.computeFromDailyPnl(
            dailyPnl = flows,
            startingCapital = 100000.0
        )

        assertEquals(20000.0, report.netPnl, 0.01)
        assertEquals(25000.0, report.peakPnl, 0.01)
        assertEquals(-25000.0, report.maxDrawdownInr, 0.01)
        assertEquals(-20.0, report.maxDrawdownPct, 0.01)
        assertEquals(3, report.maxDrawdownPointIndex)
        assertEquals(-5000.0, report.currentDrawdownInr, 0.01)
        assertEquals(-4.0, report.currentDrawdownPct, 0.01)
        assertEquals(3, report.maxUnderwaterPeriods)
        assertEquals(0.8, report.recoveryFactor, 0.01) // 20k / 25k
        assertEquals(1.8, report.profitFactor, 0.01)   // 45k / 25k
        assertEquals(60.0, report.winPeriodPct, 0.01)
    }

    @Test
    fun computeFromDailyPnl_emptySeriesReturnsZeroedReport() {
        val report = PerformanceDrawdownAnalyzer.computeFromDailyPnl(
            dailyPnl = emptyList(),
            startingCapital = 500000.0
        )
        assertTrue(report.points.isEmpty())
        assertEquals(0.0, report.netPnl, 0.01)
        assertEquals(0.0, report.maxDrawdownPct, 0.01)
        assertNull(report.maxDrawdownPointIndex)
    }

    @Test
    fun computeFromDailyPnl_singleSessionSeedsOriginAnchorForCharting() {
        val report = PerformanceDrawdownAnalyzer.computeFromDailyPnl(
            dailyPnl = listOf("2026-11-10" to 8500.0),
            startingCapital = 200000.0
        )
        assertEquals(2, report.points.size)
        assertEquals("Start", report.points.first().label)
        assertEquals(0.0, report.points.first().cumulativePnl, 0.01)
        assertEquals(8500.0, report.points.last().cumulativePnl, 0.01)
        assertEquals(0.0, report.maxDrawdownPct, 0.01)
    }

    @Test
    fun analyzeBenchmarkReplay_generatesValidSeriesAndNegativeOrZeroDrawdown() {
        val report = PerformanceDrawdownAnalyzer.analyzeBenchmarkReplay(
            startingCapital = 500000.0,
            riskPerTradePct = 1.5,
            vixFilterEnabled = true,
            vixExtremeThreshold = 20.0,
            timeframe = DrawdownTimeframe.THREE_MONTHS,
            indexFilter = DrawdownIndexFilter.ALL
        )
        assertTrue(report.isSimulated)
        assertTrue(report.points.size >= 2)
        assertTrue(report.points.all { it.drawdownPct <= 0.001 })
        assertTrue(report.maxDrawdownPct <= 0.001)
        assertNotNull(report.caption)
    }
}
