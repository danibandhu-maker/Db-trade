package com.example

import com.example.domain.AlchemistStrategy
import com.example.domain.BacktestConfig
import com.example.domain.BacktestEngine
import com.example.domain.BacktestPeriod
import com.example.domain.HistoricalMarketData
import com.example.domain.UnderlyingIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BacktestEngineTest {

    @Test
    fun niftyIronCondorBacktestProducesConsistentMetrics() {
        val bars = HistoricalMarketData.getHistoricalBars(UnderlyingIndex.NIFTY, 126)
        val config = BacktestConfig(
            underlying = UnderlyingIndex.NIFTY,
            strategy = AlchemistStrategy.IRON_CONDOR,
            period = BacktestPeriod.SIX_MONTHS,
            startingCapital = 250000.0
        )
        val result = BacktestEngine.runBacktest(config, bars, "Test NIFTY 6M")

        assertEquals(126, result.barsAnalyzed)
        assertTrue(result.totalTrades > 0)
        assertEquals(result.winCount + result.lossCount, result.totalTrades)
        assertEquals(result.grossPnl - result.totalCharges, result.netPnl, 1.0)
        assertEquals(result.equityCurve.size, result.totalTrades + 1)
        assertEquals(result.drawdownCurve.size, result.totalTrades + 1)
        assertTrue(result.totalCharges > 0.0)
        assertTrue(result.maxDrawdownPct >= 0.0)
    }

    @Test
    fun bankNiftyVwapBacktestRunsAcrossOneYear() {
        val bars = HistoricalMarketData.getHistoricalBars(UnderlyingIndex.BANKNIFTY, 240)
        val config = BacktestConfig(
            underlying = UnderlyingIndex.BANKNIFTY,
            strategy = AlchemistStrategy.VWAP_CPR_MOMENTUM,
            period = BacktestPeriod.ONE_YEAR,
            startingCapital = 300000.0,
            stopLossPct = 22.0,
            targetPct = 45.0
        )
        val result = BacktestEngine.runBacktest(config, bars, "Test BANKNIFTY 1Y")

        assertEquals(240, result.barsAnalyzed)
        assertTrue(result.totalTrades > 5)
        assertTrue(result.monthlyReturns.isNotEmpty())
        assertTrue(result.endingCapital > 0.0)
    }

    @Test
    fun customCsvParserAcceptsValidSampleAndRejectsShortInput() {
        val sample = HistoricalMarketData.sampleCsvTemplate(UnderlyingIndex.NIFTY)
        val ok = HistoricalMarketData.parseCustomCsv(sample)
        assertTrue(ok.isSuccess)
        assertEquals(14, ok.getOrThrow().size)

        val bad = HistoricalMarketData.parseCustomCsv("date,open,high,low,close\n2026-01-01,100,110,95,105")
        assertTrue(bad.isFailure)
    }
}
