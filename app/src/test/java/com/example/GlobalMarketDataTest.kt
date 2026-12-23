package com.example

import com.example.data.remote.GlobalMarketDataService
import com.example.domain.GlobalAssetQuote
import com.example.domain.GlobalMarketCategory
import com.example.domain.GlobalMarketsFormatter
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
class GlobalMarketDataTest {

    private val service = GlobalMarketDataService()

    @Test
    fun parseBinanceTickersJson_parsesValidAndSkipsInvalid() {
        val json = """
            [
              {"symbol":"BTCUSDT","lastPrice":"95250.50","priceChangePercent":"2.35","highPrice":"96100.0","lowPrice":"92800.0"},
              {"symbol":"DOGEUSDT","lastPrice":"0.3421","priceChangePercent":"-1.15","highPrice":"0.35","lowPrice":"0.33"},
              {"symbol":"BADZERO","lastPrice":"0","priceChangePercent":"5.0"}
            ]
        """.trimIndent()

        val result = service.parseBinanceTickersJson(json)
        assertEquals(2, result.size)

        val btc = result["BTCUSDT"]
        assertNotNull(btc)
        assertEquals(95250.50, btc!!.price, 0.001)
        assertEquals(2.35, btc.changePct, 0.001)
        assertEquals(96100.0, btc.dayHigh!!, 0.001)
        assertEquals(92800.0, btc.dayLow!!, 0.001)
        assertEquals("BINANCE", btc.source)

        assertNull(result["BADZERO"])
    }

    @Test
    fun parseBinanceTickersJson_handlesMalformedGracefully() {
        assertTrue(service.parseBinanceTickersJson("{not json").isEmpty())
        assertTrue(service.parseBinanceTickersJson("").isEmpty())
    }

    @Test
    fun parseCoinGeckoJson_parsesValidAndHandlesErrors() {
        val json = """
            {
              "bitcoin": {"usd": 94800.25, "usd_24h_change": 1.82},
              "solana": {"usd": 195.4, "usd_24h_change": -0.74},
              "broken": {"usd": -5.0}
            }
        """.trimIndent()

        val result = service.parseCoinGeckoJson(json)
        assertEquals(2, result.size)
        assertEquals(94800.25, result["bitcoin"]!!.price, 0.001)
        assertEquals(1.82, result["bitcoin"]!!.changePct, 0.001)
        assertEquals("COINGECKO", result["bitcoin"]!!.source)
        assertNull(result["broken"])
        assertTrue(service.parseCoinGeckoJson("[]").isEmpty())
    }

    @Test
    fun parseOpenErJson_extractsSupportedCurrenciesSafely() {
        val json = """
            {
              "result": "success",
              "rates": {
                "INR": 84.62,
                "EUR": 0.948,
                "GBP": 0.791,
                "JPY": 154.55,
                "AUD": 1.54
              }
            }
        """.trimIndent()

        val rates = service.parseOpenErJson(json)
        assertEquals(4, rates.size)
        assertEquals(84.62, rates["INR"]!!, 0.001)
        assertEquals(0.948, rates["EUR"]!!, 0.001)
        assertEquals(0.791, rates["GBP"]!!, 0.001)
        assertEquals(154.55, rates["JPY"]!!, 0.001)
        assertNull(rates["AUD"])
        assertTrue(service.parseOpenErJson("{}").isEmpty())
    }

    @Test
    fun unitConversions_matchTroyOunceMath() {
        val goldInr10g = GlobalMarketsFormatter.goldUsdOzToInr10g(2635.0, 84.5)
        // (2635 / 31.1034768) * 10 * 84.5 ≈ 71,586.0
        assertEquals(71586.0, goldInr10g, 5.0)

        val silverInrKg = GlobalMarketsFormatter.silverUsdOzToInrKg(30.25, 84.5)
        // (30.25 / 31.1034768) * 1000 * 84.5 ≈ 82,181.3
        assertEquals(82181.3, silverInrKg, 5.0)
    }

    @Test
    fun formattingAndFiltering_workForAllCategories() {
        val usdInr = GlobalAssetQuote(
            id = "FX_USDINR",
            symbol = "USD/INR",
            displayName = "US Dollar / Indian Rupee",
            category = GlobalMarketCategory.FOREX,
            price = 84.525,
            priceCurrency = "INR",
            unitLabel = "pair"
        )
        val usdJpy = GlobalAssetQuote(
            id = "FX_USDJPY",
            symbol = "USD/JPY",
            displayName = "US Dollar / Japanese Yen",
            category = GlobalMarketCategory.FOREX,
            price = 154.9,
            priceCurrency = "JPY",
            unitLabel = "pair"
        )
        val gold = GlobalAssetQuote(
            id = "CM_GOLD",
            symbol = "GOLD",
            displayName = "Gold Futures (COMEX)",
            category = GlobalMarketCategory.COMMODITIES,
            price = 2635.5,
            priceCurrency = "USD",
            unitLabel = "oz",
            inrPrice = 71600.0,
            inrUnitLabel = "/ 10g",
            dayLow = 2620.0,
            dayHigh = 2648.0,
            source = "YAHOO",
            isLive = true
        )
        val doge = GlobalAssetQuote(
            id = "CR_DOGE",
            symbol = "DOGE/USD",
            displayName = "Dogecoin",
            category = GlobalMarketCategory.CRYPTO,
            price = 0.3421,
            priceCurrency = "USD",
            unitLabel = "coin",
            inrPrice = 28.91
        )

        assertEquals("₹84.5250", GlobalMarketsFormatter.formatAssetPrice(usdInr))
        assertEquals("154.900", GlobalMarketsFormatter.formatAssetPrice(usdJpy))
        assertEquals("$2,635.50", GlobalMarketsFormatter.formatAssetPrice(gold))
        assertEquals("$0.3421", GlobalMarketsFormatter.formatAssetPrice(doge))

        assertEquals("₹28.91", GlobalMarketsFormatter.formatInrEquivalent(doge))
        assertTrue(GlobalMarketsFormatter.formatInrEquivalent(gold)!!.contains("/ 10g"))
        assertNull(GlobalMarketsFormatter.formatInrEquivalent(usdInr))

        val all = listOf(usdInr, usdJpy, gold, doge)
        assertEquals(2, GlobalMarketsFormatter.filterAssets(all, GlobalMarketCategory.FOREX, "").size)
        assertEquals(listOf(gold), GlobalMarketsFormatter.filterAssets(all, null, "comex"))
        assertEquals(listOf(doge), GlobalMarketsFormatter.filterAssets(all, GlobalMarketCategory.CRYPTO, "doge"))

        val share = GlobalMarketsFormatter.formatForWhatsApp(gold)
        assertTrue(share.contains("GOLD"))
        assertTrue(share.contains("YAHOO"))
        assertTrue(share.contains("INR Equivalent"))
    }
}
