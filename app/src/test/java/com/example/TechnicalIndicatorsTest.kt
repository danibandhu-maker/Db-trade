package com.example

import com.example.data.remote.CandleChartDataService
import com.example.domain.CandleBar
import com.example.domain.ChartCatalog
import com.example.domain.ChartTimeframe
import com.example.domain.IndicatorSettings
import com.example.domain.TechnicalIndicatorEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TechnicalIndicatorsTest {

    private val candleService = CandleChartDataService()

    private fun uptrendBars(count: Int = 60, start: Double = 100.0, step: Double = 1.2): List<CandleBar> =
        (0 until count).map { i ->
            val open = start + i * step
            val close = open + step * 0.8
            CandleBar(
                timestampMs = 1_700_000_000_000L + i * 300_000L,
                open = open,
                high = close + 0.6,
                low = open - 0.4,
                close = close,
                volume = 1000.0 + i * 10
            )
        }

    private fun downtrendBars(count: Int = 60, start: Double = 200.0, step: Double = 1.5): List<CandleBar> =
        (0 until count).map { i ->
            val open = start - i * step
            val close = open - step * 0.85
            CandleBar(
                timestampMs = 1_700_000_000_000L + i * 300_000L,
                open = open,
                high = open + 0.5,
                low = close - 0.7,
                close = close,
                volume = 1200.0
            )
        }

    @Test
    fun rsi_handlesUptrendDowntrendAndFlat() {
        val upRsi = TechnicalIndicatorEngine.computeRsi(uptrendBars().map { it.close }, period = 14)
        assertTrue("Expected RSI near 100 on monotonic uptrend", upRsi.last()!! > 90.0)

        val downRsi = TechnicalIndicatorEngine.computeRsi(downtrendBars().map { it.close }, period = 14)
        assertTrue("Expected RSI near 0 on monotonic downtrend", downRsi.last()!! < 10.0)

        val flatRsi = TechnicalIndicatorEngine.computeRsi(List(30) { 100.0 }, period = 14)
        assertEquals(50.0, flatRsi.last()!!, 0.001)
    }

    @Test
    fun macd_producesAlignedLineSignalAndHistogram() {
        val bars = uptrendBars(70)
        val macd = TechnicalIndicatorEngine.computeMacd(bars.map { it.close }, fastPeriod = 12, slowPeriod = 26, signalPeriod = 9)
        assertEquals(bars.size, macd.size)
        val last = macd.last()
        assertNotNull(last)
        assertEquals(last!!.macd - last.signal, last.histogram, 0.0001)
        assertTrue("Expected positive MACD line in steady uptrend", last.macd > 0.0)
    }

    @Test
    fun supertrend_latchesBullishThenFlipsBearishOnCrash() {
        val up = uptrendBars(40, start = 100.0, step = 2.0)
        val stUp = TechnicalIndicatorEngine.computeSupertrend(up, period = 10, multiplier = 3.0)
        assertTrue("Expected Supertrend bullish at end of rally", stUp.last()!!.isBullish)

        // Append a sharp selloff below the trailing lower band
        val crash = (0 until 15).map { i ->
            val base = up.last().close - (i + 1) * 8.0
            CandleBar(
                timestampMs = up.last().timestampMs + (i + 1) * 300_000L,
                open = base + 3.0,
                high = base + 4.0,
                low = base - 2.0,
                close = base,
                volume = 5000.0
            )
        }
        val combined = up + crash
        val stAfter = TechnicalIndicatorEngine.computeSupertrend(combined, period = 10, multiplier = 3.0)
        assertFalse("Expected Supertrend to flip bearish after sharp drop", stAfter.last()!!.isBullish)
        assertTrue("Bearish Supertrend must sit above close", stAfter.last()!!.value > combined.last().close)
    }

    @Test
    fun analyze_computesCompositeSummaryAndWhatsAppFormat() {
        val bundle = TechnicalIndicatorEngine.analyze(uptrendBars(70), IndicatorSettings())
        assertTrue(bundle.summary.score in -100..100)
        assertNotNull(bundle.summary.rsiValue)
        assertNotNull(bundle.summary.macdValue)
        assertNotNull(bundle.summary.supertrendValue)

        val text = TechnicalIndicatorEngine.formatCandleSignalForWhatsApp(
            instrument = ChartCatalog.byId("IDX_NIFTY"),
            timeframe = ChartTimeframe.M5,
            bundle = bundle,
            sourceLabel = "LIVE · YAHOO"
        )
        assertTrue(text.contains("NIFTY"))
        assertTrue(text.contains("Supertrend"))
        assertTrue(text.contains("RSI"))
        assertTrue(text.contains("MACD"))
    }

    @Test
    fun parseBinanceKlinesJson_parsesSortsAndSkipsBadEntries() {
        val json = """
            [
              [1700000600000,"95100.00","95250.00","95050.00","95200.50","12.5",0,"0",0,"0","0","0"],
              [1700000300000,"94900.00","95120.00","94850.00","95100.00","18.1",0,"0",0,"0","0","0"],
              [1700000900000,"0","0","0","0","0",0,"0",0,"0","0","0"]
            ]
        """.trimIndent()

        val bars = candleService.parseBinanceKlinesJson(json)
        assertEquals(2, bars.size)
        assertTrue("Expected ascending timestamp sort", bars[0].timestampMs < bars[1].timestampMs)
        assertEquals(95200.50, bars[1].close, 0.001)
        assertTrue(candleService.parseBinanceKlinesJson("bad-json").isEmpty())
    }

    @Test
    fun parseYahooCandlesJson_parsesAndFiltersNullBars() {
        val json = """
            {
              "chart": {
                "result": [
                  {
                    "timestamp": [1700000000, 1700000300, 1700000600],
                    "indicators": {
                      "quote": [
                        {
                          "open": [24500.0, null, 24525.0],
                          "high": [24540.0, null, 24560.0],
                          "low": [24490.0, null, 24510.0],
                          "close": [24520.0, null, 24555.0],
                          "volume": [1000, 0, 1500]
                        }
                      ]
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val bars = candleService.parseYahooCandlesJson(json)
        assertEquals(2, bars.size)
        assertEquals(1700000000_000L, bars[0].timestampMs)
        assertEquals(24555.0, bars[1].close, 0.001)
        assertTrue(candleService.parseYahooCandlesJson("{}").isEmpty())
    }
}
