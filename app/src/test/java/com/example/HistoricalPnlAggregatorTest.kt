package com.example

import com.example.data.local.TradeOrderEntity
import com.example.domain.HistoricalPnlAggregator
import com.example.domain.PnlDataSource
import com.example.domain.PnlGranularity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoricalPnlAggregatorTest {

    private fun sampleOrder(
        id: Long,
        dateKey: String,
        underlying: String,
        netPnl: Double,
        charges: Double = 45.0,
        status: String = "CLOSED"
    ) = TradeOrderEntity(
        id = id,
        dateKey = dateKey,
        symbol = "${underlying}24500CE",
        underlying = underlying,
        exchange = "NFO",
        optionType = "CE",
        strike = 24500,
        side = "BUY",
        strategyName = "VWAP + CPR Momentum",
        lots = 1,
        lotSize = 75,
        quantity = 75,
        entryPrice = 100.0,
        currentPrice = 110.0,
        exitPrice = 110.0,
        stopLoss = 80.0,
        targetPrice = 140.0,
        grossPnl = netPnl + charges,
        charges = charges,
        netPnl = netPnl,
        mode = "PAPER",
        brokerName = "Paper Desk",
        brokerOrderId = "P$id",
        status = status,
        reasoning = "Test"
    )

    @Test
    fun aggregateOrders_monthlyGroupsByIndexAndComputesCumulative() {
        val orders = listOf(
            sampleOrder(1, "2026-10-05", "NIFTY", 2000.0),
            sampleOrder(2, "2026-10-12", "BANKNIFTY", -800.0),
            sampleOrder(3, "2026-11-04", "NIFTY", 1500.0),
            sampleOrder(4, "2026-11-18", "BANKNIFTY", 2200.0),
            sampleOrder(5, "2026-11-20", "NIFTY", -500.0, status = "REJECTED") // ignored
        )

        val report = HistoricalPnlAggregator.aggregateOrders(
            orders = orders,
            granularity = PnlGranularity.MONTHLY
        )

        assertEquals(PnlDataSource.LEDGER, report.source)
        assertEquals(2, report.buckets.size)
        assertEquals(listOf("NIFTY", "BANKNIFTY"), report.availableIndices)
        assertEquals(4900.0, report.totalNetPnl, 0.01)
        assertEquals(4, report.totalTrades)

        val oct = report.buckets[0]
        assertEquals("2026-10", oct.periodKey)
        assertEquals(2000.0, oct.byIndex["NIFTY"] ?: 0.0, 0.01)
        assertEquals(-800.0, oct.byIndex["BANKNIFTY"] ?: 0.0, 0.01)
        assertEquals(1200.0, oct.cumulativeTotal, 0.01)

        val nov = report.buckets[1]
        assertEquals(4900.0, nov.cumulativeTotal, 0.01)
        assertEquals(3500.0, nov.cumulativeByIndex["NIFTY"] ?: 0.0, 0.01)
        assertEquals(1400.0, nov.cumulativeByIndex["BANKNIFTY"] ?: 0.0, 0.01)
        assertEquals(100.0, report.profitablePeriodPct, 0.01)
    }

    @Test
    fun aggregateOrders_weeklyBucketsByIsoMondayAndFiltersByIndex() {
        val orders = listOf(
            sampleOrder(1, "2026-12-01", "NIFTY", 1200.0), // Tue, week of 2026-11-30
            sampleOrder(2, "2026-12-03", "NIFTY", 800.0),  // Thu, same week
            sampleOrder(3, "2026-12-08", "BANKNIFTY", -400.0), // week of 2026-12-07
            sampleOrder(4, "2026-12-10", "NIFTY", 600.0)   // same week of 2026-12-07
        )

        val reportAll = HistoricalPnlAggregator.aggregateOrders(orders, PnlGranularity.WEEKLY)
        assertEquals(2, reportAll.buckets.size)
        assertEquals("2026-11-30", reportAll.buckets[0].periodKey)
        assertEquals("2026-12-07", reportAll.buckets[1].periodKey)
        assertEquals(2000.0, reportAll.buckets[0].totalPnl(emptySet()), 0.01)
        assertEquals(200.0, reportAll.buckets[1].totalPnl(emptySet()), 0.01)

        val reportBankNifty = HistoricalPnlAggregator.aggregateOrders(
            orders = orders,
            granularity = PnlGranularity.WEEKLY,
            selectedIndices = setOf("BANKNIFTY")
        )
        assertEquals(1, reportBankNifty.buckets.size)
        assertEquals(-400.0, reportBankNifty.totalNetPnl, 0.01)
        assertEquals(1, reportBankNifty.totalTrades)
    }

    @Test
    fun buildBenchmarkReplayReport_producesMultiMonthMultiIndexBreakdown() {
        val report = HistoricalPnlAggregator.buildBenchmarkReplayReport(
            startingCapital = 250000.0,
            riskPerTradePct = 1.5,
            vixFilterEnabled = true,
            vixExtremeThreshold = 22.0,
            granularity = PnlGranularity.MONTHLY
        )

        assertEquals(PnlDataSource.BENCHMARK_REPLAY, report.source)
        assertTrue(report.buckets.size >= 4)
        assertEquals(listOf("NIFTY", "BANKNIFTY"), report.availableIndices)
        assertTrue(report.totalTrades > 10)
        assertEquals(2, report.summaries.size)
    }
}
