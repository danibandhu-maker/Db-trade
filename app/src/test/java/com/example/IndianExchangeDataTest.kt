package com.example

import com.example.data.remote.LiveMarketDataService
import com.example.data.remote.McxMarketDataService
import com.example.domain.UnderlyingIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class IndianExchangeDataTest {

    private val liveService = LiveMarketDataService()
    private val mcxService = McxMarketDataService()

    @Test
    fun parseNseAllIndicesJson_extractsIndicesAndIndiaVix() {
        val json = """
            {
              "timestamp": "23-Dec-2026 15:29:45",
              "data": [
                {"index":"NIFTY 50","last":24912.45,"open":24800.0,"high":24950.2,"low":24760.1,"previousClose":24790.0,"percentChange":0.49},
                {"index":"NIFTY BANK","last":53120.80,"open":52890.0,"high":53210.0,"low":52750.0,"previousClose":52850.0,"percentChange":0.51},
                {"index":"NIFTY FINANCIAL SERVICES","last":23950.25,"previousClose":23880.0,"percentChange":0.29},
                {"index":"NIFTY MIDCAP SELECT","last":12810.50,"previousClose":12750.0,"percentChange":0.47},
                {"index":"INDIA VIX","last":13.82,"previousClose":14.10,"percentChange":-1.99}
              ]
            }
        """.trimIndent()

        val result = liveService.parseNseAllIndicesJson(json)
        assertNotNull(result)
        assertEquals("23-Dec-2026 15:29:45", result!!.timestamp)
        assertEquals(4, result.quotes.size)
        assertEquals(24912.45, result.quotes[UnderlyingIndex.NIFTY]!!.price, 0.01)
        assertEquals("NSE", result.quotes[UnderlyingIndex.NIFTY]!!.source)
        assertEquals(53120.80, result.quotes[UnderlyingIndex.BANKNIFTY]!!.price, 0.01)
        assertEquals(13.82, result.indiaVix!!, 0.01)

        assertNull(liveService.parseNseAllIndicesJson("{}"))
    }

    @Test
    fun parseNseChartSparklineJson_extractsIntradayPrices() {
        val json = """
            {"grapthData": [[1700000000000, 24810.5], [1700000060000, 24835.0], [1700000120000, 24862.25]]}
        """.trimIndent()
        val pts = liveService.parseNseChartSparklineJson(json)
        assertEquals(3, pts.size)
        assertEquals(24862.25, pts.last(), 0.01)
    }

    @Test
    fun computeDaysToExpiry_parsesNseExpiryFormat() {
        // 23-Dec-2026 00:00 IST -> 26-Dec-2026 15:30 IST ≈ 3.65 days
        val nowMs = java.text.SimpleDateFormat("dd-MMM-yyyy HH:mm", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("Asia/Kolkata")
        }.parse("23-Dec-2026 09:15")!!.time

        val dte = liveService.computeDaysToExpiry("26-Dec-2026", nowMs)
        assertTrue("Expected ~3.26 days to expiry, got $dte", dte in 3.0..3.6)
    }

    @Test
    fun parseBseSensexJson_handlesCommaFormattedStringsAndTableWrapper() {
        val directJson = """
            {"CurrVal":"81,945.32","PrevClose":"81,610.10","OpenVal":"81,700.00","HighVal":"82,050.55","LowVal":"81,580.20","ChgPer":"0.41","DTTM":"23 Dec 2026 | 15:29"}
        """.trimIndent()

        val q1 = liveService.parseBseSensexJson(directJson)
        assertNotNull(q1)
        assertEquals(81945.32, q1!!.price, 0.01)
        assertEquals(81610.10, q1.prevClose, 0.01)
        assertEquals("BSE", q1.source)
        assertEquals(0.41, q1.changePct, 0.01)

        val tableJson = """
            {"Table":[{"IndexName":"BSE SENSEX","CurrVal":"82,110.00","PrevClose":"81,900.00","ChgPer":"0.26"}]}
        """.trimIndent()
        val q2 = liveService.parseBseSensexJson(tableJson)
        assertNotNull(q2)
        assertEquals(82110.0, q2!!.price, 0.01)
        assertEquals("BSE", q2.source)

        assertNull(liveService.parseBseSensexJson("<html>blocked</html>"))
    }

    @Test
    fun parseMcxMarketWatchJson_picksMostLiquidActiveContractInInr() {
        val json = """
            {
              "d": {
                "Data": [
                  {"Symbol":"GOLD","ExpiryDate":"05FEB2027","LTP":"76,420.00","PreviousClose":"76,100.00","High":"76,580.00","Low":"76,050.00","Volume":"12500","OpenInterest":"18200"},
                  {"Symbol":"GOLD","ExpiryDate":"05APR2027","LTP":"77,100.00","PreviousClose":"76,800.00","Volume":"1100","OpenInterest":"2400"},
                  {"Symbol":"SILVER","ExpiryDate":"05MAR2027","LTP":"89,850.00","PreviousClose":"89,200.00","PercentChange":"0.73","Volume":"9200","OpenInterest":"14500"},
                  {"Symbol":"CRUDEOIL","ExpiryDate":"19JAN2027","LTP":"5,912.00","PreviousClose":"5,870.00","Volume":"28000","OpenInterest":"9000"},
                  {"Symbol":"NATURALGAS","ExpiryDate":"24JAN2027","LTP":"291.40","PreviousClose":"286.10","Volume":"45000","OpenInterest":"22000"},
                  {"Symbol":"COPPER","ExpiryDate":"31JAN2027","LTP":"814.55","PreviousClose":"810.00","Volume":"6400","OpenInterest":"5200"}
                ]
              }
            }
        """.trimIndent()

        val quotes = mcxService.parseMcxMarketWatchJson(json)
        assertEquals(5, quotes.size)

        val gold = quotes["GOLD"]!!
        assertEquals(76420.0, gold.ltp, 0.01)
        assertEquals("05FEB2027", gold.expiryDate)
        assertEquals("10g", gold.unitLabel)
        assertTrue(gold.changePct > 0.4)

        assertEquals(89850.0, quotes["SILVER"]!!.ltp, 0.01)
        assertEquals("kg", quotes["SILVER"]!!.unitLabel)
        assertEquals(5912.0, quotes["CRUDEOIL"]!!.ltp, 0.01)
        assertEquals("bbl", quotes["CRUDEOIL"]!!.unitLabel)
        assertEquals(291.40, quotes["NATURALGAS"]!!.ltp, 0.01)
        assertEquals(814.55, quotes["COPPER"]!!.ltp, 0.01)

        assertTrue(mcxService.parseMcxMarketWatchJson("{}").isEmpty())
    }
}
