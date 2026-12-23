package com.example.data.remote

import android.util.Log
import com.example.domain.GlobalAssetQuote
import com.example.domain.GlobalMarketCategory
import com.example.domain.GlobalMarketsFormatter
import com.example.domain.GlobalMarketsState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

private const val TAG = "GlobalMarketDataService"

/**
 * Multi-provider redundant live market data fetcher (ZERO API keys required):
 *
 * - FOREX: Yahoo Finance v8 Chart (query1/query2 failover) with Open ER-API fallback
 *          (USD/INR, EUR/INR, GBP/INR, JPY/INR, EUR/USD, GBP/USD, USD/JPY)
 * - COMMODITIES: Yahoo Finance v8 Chart (query1/query2 failover) with live USD/INR conversion
 *          (Gold GC=F -> ₹/10g, Silver SI=F -> ₹/kg, WTI Crude CL=F, Brent BZ=F, Natural Gas NG=F, Copper HG=F)
 * - CRYPTO: Binance Public 24h Ticker API with automatic CoinGecko & Yahoo Finance fallback
 *          (BTC, ETH, SOL, BNB, XRP, DOGE in USD + live INR equivalent)
 *
 * Strictly safe & error-free: every request has explicit timeouts and isolated exception handling.
 * Unreachable symbols retain last cached values honestly labeled "CACHED".
 */
class GlobalMarketDataService(
    private val mcxService: McxMarketDataService = McxMarketDataService()
) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private data class AssetSpec(
        val id: String,
        val symbol: String,
        val displayName: String,
        val category: GlobalMarketCategory,
        val yahooTicker: String,
        val priceCurrency: String,
        val unitLabel: String,
        val binanceSymbol: String? = null,
        val coinGeckoId: String? = null,
        val fallbackPrice: Double = 0.0
    )

    private val specs: List<AssetSpec> = listOf(
        // Forex Pairs
        AssetSpec("FX_USDINR", "USD/INR", "US Dollar / Indian Rupee", GlobalMarketCategory.FOREX, "USDINR=X", "INR", "pair", fallbackPrice = 84.50),
        AssetSpec("FX_EURINR", "EUR/INR", "Euro / Indian Rupee", GlobalMarketCategory.FOREX, "EURINR=X", "INR", "pair", fallbackPrice = 89.20),
        AssetSpec("FX_GBPINR", "GBP/INR", "British Pound / Indian Rupee", GlobalMarketCategory.FOREX, "GBPINR=X", "INR", "pair", fallbackPrice = 106.80),
        AssetSpec("FX_JPYINR", "JPY/INR", "Japanese Yen / Indian Rupee", GlobalMarketCategory.FOREX, "JPYINR=X", "INR", "pair", fallbackPrice = 0.545),
        AssetSpec("FX_EURUSD", "EUR/USD", "Euro / US Dollar", GlobalMarketCategory.FOREX, "EURUSD=X", "USD", "pair", fallbackPrice = 1.055),
        AssetSpec("FX_GBPUSD", "GBP/USD", "British Pound / US Dollar", GlobalMarketCategory.FOREX, "GBPUSD=X", "USD", "pair", fallbackPrice = 1.264),
        AssetSpec("FX_USDJPY", "USD/JPY", "US Dollar / Japanese Yen", GlobalMarketCategory.FOREX, "USDJPY=X", "JPY", "pair", fallbackPrice = 154.90),

        // Global Commodities (with live INR reference conversions)
        AssetSpec("CM_GOLD", "GOLD", "Gold Futures (COMEX)", GlobalMarketCategory.COMMODITIES, "GC=F", "USD", "oz", fallbackPrice = 2635.0),
        AssetSpec("CM_SILVER", "SILVER", "Silver Futures (COMEX)", GlobalMarketCategory.COMMODITIES, "SI=F", "USD", "oz", fallbackPrice = 30.25),
        AssetSpec("CM_CRUDE", "WTI CRUDE", "WTI Crude Oil (NYMEX)", GlobalMarketCategory.COMMODITIES, "CL=F", "USD", "bbl", fallbackPrice = 69.80),
        AssetSpec("CM_BRENT", "BRENT", "Brent Crude Oil (ICE)", GlobalMarketCategory.COMMODITIES, "BZ=F", "USD", "bbl", fallbackPrice = 73.20),
        AssetSpec("CM_NATGAS", "NATURAL GAS", "Natural Gas (NYMEX)", GlobalMarketCategory.COMMODITIES, "NG=F", "USD", "MMBtu", fallbackPrice = 3.45),
        AssetSpec("CM_COPPER", "COPPER", "Copper Futures (COMEX)", GlobalMarketCategory.COMMODITIES, "HG=F", "USD", "lb", fallbackPrice = 4.18),

        // Major Crypto Assets
        AssetSpec("CR_BTC", "BTC/USD", "Bitcoin", GlobalMarketCategory.CRYPTO, "BTC-USD", "USD", "coin", "BTCUSDT", "bitcoin", fallbackPrice = 94500.0),
        AssetSpec("CR_ETH", "ETH/USD", "Ethereum", GlobalMarketCategory.CRYPTO, "ETH-USD", "USD", "coin", "ETHUSDT", "ethereum", fallbackPrice = 3350.0),
        AssetSpec("CR_SOL", "SOL/USD", "Solana", GlobalMarketCategory.CRYPTO, "SOL-USD", "USD", "coin", "SOLUSDT", "solana", fallbackPrice = 192.0),
        AssetSpec("CR_BNB", "BNB/USD", "BNB", GlobalMarketCategory.CRYPTO, "BNB-USD", "USD", "coin", "BNBUSDT", "binancecoin", fallbackPrice = 685.0),
        AssetSpec("CR_XRP", "XRP/USD", "XRP", GlobalMarketCategory.CRYPTO, "XRP-USD", "USD", "coin", "XRPUSDT", "ripple", fallbackPrice = 2.25),
        AssetSpec("CR_DOGE", "DOGE/USD", "Dogecoin", GlobalMarketCategory.CRYPTO, "DOGE-USD", "USD", "coin", "DOGEUSDT", "dogecoin", fallbackPrice = 0.34)
    )

    internal data class ParsedTick(
        val price: Double,
        val changePct: Double,
        val dayHigh: Double? = null,
        val dayLow: Double? = null,
        val sparkline: List<Double> = emptyList(),
        val source: String
    )

    fun initialCachedState(): GlobalMarketsState = GlobalMarketsState(
        assets = specs.map { spec ->
            GlobalAssetQuote(
                id = spec.id,
                symbol = spec.symbol,
                displayName = spec.displayName,
                category = spec.category,
                price = spec.fallbackPrice,
                priceCurrency = spec.priceCurrency,
                unitLabel = spec.unitLabel,
                source = "CACHED",
                isLive = false,
                sparkline = listOf(spec.fallbackPrice, spec.fallbackPrice)
            )
        },
        totalCount = specs.size,
        statusLabel = "CONNECTING",
        sourceSummary = "Connecting to live Forex, Commodities & Crypto feeds…"
    )

    suspend fun fetchAllGlobalMarkets(
        previous: List<GlobalAssetQuote>
    ): GlobalMarketsState = withContext(Dispatchers.IO) {
        val prevMap = previous.associateBy { it.id }

        // Launch all live providers concurrently (MCX India official + Binance + OpenER + CoinGecko + Yahoo)
        val mcxDeferred = async { mcxService.fetchLiveMcxQuotes() }
        val binanceDeferred = async { fetchBinanceTickers() }
        val openErDeferred = async { fetchOpenErRates() }
        val coinGeckoDeferred = async { fetchCoinGeckoPrices() }
        val yahooDeferreds = specs.map { spec ->
            async { spec.id to fetchYahooChart(spec.yahooTicker) }
        }

        val mcxMap = mcxDeferred.await()
        val binanceMap = binanceDeferred.await()
        val openErMap = openErDeferred.await()
        val coinGeckoMap = coinGeckoDeferred.await()
        val yahooMap = yahooDeferreds.awaitAll().toMap()

        // Establish best live USD/INR rate first for accurate INR equivalents
        val liveUsdInr = yahooMap["FX_USDINR"]?.price
            ?: openErMap["INR"]
            ?: prevMap["FX_USDINR"]?.price
            ?: 84.50

        val now = System.currentTimeMillis()
        var liveCount = 0
        val sourcesUsed = linkedSetOf<String>()

        val updated = specs.map { spec ->
            val prev = prevMap[spec.id]
            val bestTick: ParsedTick? = when (spec.category) {
                GlobalMarketCategory.CRYPTO -> {
                    val bin = spec.binanceSymbol?.let { binanceMap[it] }
                    val yh = yahooMap[spec.id]
                    val cg = spec.coinGeckoId?.let { coinGeckoMap[it] }
                    // Prefer Binance price (fastest) + Yahoo sparkline if available
                    when {
                        bin != null -> bin.copy(sparkline = yh?.sparkline?.takeIf { it.size >= 4 } ?: listOf(prev?.price ?: bin.price, bin.price))
                        yh != null -> yh
                        cg != null -> cg.copy(sparkline = prev?.sparkline?.takeIf { it.size >= 4 }?.let { it.drop(1) + cg.price } ?: listOf(cg.price, cg.price))
                        else -> null
                    }
                }

                GlobalMarketCategory.FOREX -> {
                    val yh = yahooMap[spec.id]
                    val erRate = deriveOpenErPair(spec.id, openErMap)
                    when {
                        yh != null -> yh
                        erRate != null -> ParsedTick(
                            price = erRate,
                            changePct = prev?.changePct ?: 0.0,
                            sparkline = prev?.sparkline?.takeIf { it.size >= 4 }?.let { it.drop(1) + erRate } ?: listOf(erRate, erRate),
                            source = "OPEN_ER"
                        )
                        else -> null
                    }
                }

                GlobalMarketCategory.COMMODITIES -> {
                    val mcxKey = when (spec.id) {
                        "CM_GOLD" -> "GOLD"
                        "CM_SILVER" -> "SILVER"
                        "CM_CRUDE" -> "CRUDEOIL"
                        "CM_NATGAS" -> "NATURALGAS"
                        "CM_COPPER" -> "COPPER"
                        else -> null
                    }
                    val mcx = mcxKey?.let { mcxMap[it] }
                    if (mcx != null) {
                        val spark = prev?.takeIf { it.source == "MCX" && it.sparkline.size >= 4 }
                            ?.sparkline?.drop(1)?.plus(mcx.ltp)
                            ?: listOf(mcx.prevClose ?: mcx.ltp, mcx.ltp)
                        ParsedTick(
                            price = mcx.ltp,
                            changePct = mcx.changePct,
                            dayHigh = mcx.high,
                            dayLow = mcx.low,
                            sparkline = spark,
                            source = "MCX"
                        )
                    } else {
                        yahooMap[spec.id]
                    }
                }
            }

            if (bestTick != null && bestTick.price > 0.0) {
                liveCount++
                sourcesUsed.add(bestTick.source)
                val mcxMatch = if (bestTick.source == "MCX") {
                    when (spec.id) {
                        "CM_GOLD" -> mcxMap["GOLD"]
                        "CM_SILVER" -> mcxMap["SILVER"]
                        "CM_CRUDE" -> mcxMap["CRUDEOIL"]
                        "CM_NATGAS" -> mcxMap["NATURALGAS"]
                        "CM_COPPER" -> mcxMap["COPPER"]
                        else -> null
                    }
                } else null

                val effectiveCurrency = if (mcxMatch != null) "INR" else spec.priceCurrency
                val effectiveUnit = mcxMatch?.unitLabel ?: spec.unitLabel
                val effectiveName = if (mcxMatch != null) {
                    val exp = mcxMatch.expiryDate.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""
                    "${spec.displayName.substringBefore(" (")} (MCX$exp)"
                } else {
                    spec.displayName
                }
                val (inrPrice, inrUnit) = if (mcxMatch != null) {
                    null to null // Primary price is already exact official MCX INR
                } else {
                    computeInrEquivalent(spec, bestTick.price, liveUsdInr, coinGeckoMap)
                }
                val spark = bestTick.sparkline.ifEmpty {
                    prev?.sparkline?.takeIf { it.size >= 2 }?.let { it.drop(1) + bestTick.price } ?: listOf(bestTick.price, bestTick.price)
                }
                GlobalAssetQuote(
                    id = spec.id,
                    symbol = spec.symbol,
                    displayName = effectiveName,
                    category = spec.category,
                    price = bestTick.price,
                    priceCurrency = effectiveCurrency,
                    unitLabel = effectiveUnit,
                    inrPrice = inrPrice,
                    inrUnitLabel = inrUnit,
                    changePct = round2(bestTick.changePct),
                    dayHigh = bestTick.dayHigh,
                    dayLow = bestTick.dayLow,
                    source = bestTick.source,
                    isLive = true,
                    sparkline = spark,
                    updatedAtMs = now
                )
            } else {
                val cachedPrice = prev?.price ?: spec.fallbackPrice
                val (inrPrice, inrUnit) = computeInrEquivalent(spec, cachedPrice, liveUsdInr, coinGeckoMap)
                GlobalAssetQuote(
                    id = spec.id,
                    symbol = spec.symbol,
                    displayName = spec.displayName,
                    category = spec.category,
                    price = cachedPrice,
                    priceCurrency = spec.priceCurrency,
                    unitLabel = spec.unitLabel,
                    inrPrice = inrPrice,
                    inrUnitLabel = inrUnit,
                    changePct = prev?.changePct ?: 0.0,
                    dayHigh = prev?.dayHigh,
                    dayLow = prev?.dayLow,
                    source = "CACHED",
                    isLive = false,
                    sparkline = prev?.sparkline?.ifEmpty { listOf(cachedPrice, cachedPrice) } ?: listOf(cachedPrice, cachedPrice),
                    updatedAtMs = prev?.updatedAtMs ?: now
                )
            }
        }

        val statusLabel = when {
            liveCount == specs.size -> "LIVE ALL"
            liveCount >= (specs.size * 0.6).toInt() -> "LIVE FEED"
            liveCount > 0 -> "PARTIAL LIVE"
            else -> "OFFLINE / CACHED"
        }
        val sourceSummary = if (liveCount > 0) {
            "$liveCount/${specs.size} live · Sources: ${sourcesUsed.joinToString(" + ")} · USD/INR ₹${String.format(Locale.US, "%.2f", liveUsdInr)}"
        } else {
            "Unable to reach live Forex, Commodities or Crypto APIs. Showing last cached quotes."
        }

        GlobalMarketsState(
            assets = updated,
            usdInrRate = liveUsdInr,
            isSyncing = false,
            lastSyncMs = if (liveCount > 0) now else previous.maxOfOrNull { it.updatedAtMs } ?: 0L,
            liveCount = liveCount,
            totalCount = specs.size,
            statusLabel = statusLabel,
            sourceSummary = sourceSummary
        )
    }

    private fun computeInrEquivalent(
        spec: AssetSpec,
        price: Double,
        usdInr: Double,
        coinGeckoMap: Map<String, ParsedTick>
    ): Pair<Double?, String?> = when (spec.id) {
        "CM_GOLD" -> GlobalMarketsFormatter.goldUsdOzToInr10g(price, usdInr) to "/ 10g"
        "CM_SILVER" -> GlobalMarketsFormatter.silverUsdOzToInrKg(price, usdInr) to "/ kg"
        "CM_CRUDE", "CM_BRENT" -> (price * usdInr) to "/ bbl"
        "CM_NATGAS" -> (price * usdInr) to "/ MMBtu"
        "CM_COPPER" -> (price * usdInr) to "/ lb"
        else -> {
            if (spec.category == GlobalMarketCategory.CRYPTO && spec.priceCurrency == "USD") {
                (price * usdInr) to null
            } else {
                null to null
            }
        }
    }

    private fun deriveOpenErPair(id: String, usdRates: Map<String, Double>): Double? {
        if (usdRates.isEmpty()) return null
        val inr = usdRates["INR"] ?: return null
        val eur = usdRates["EUR"]
        val gbp = usdRates["GBP"]
        val jpy = usdRates["JPY"]
        return when (id) {
            "FX_USDINR" -> inr
            "FX_EURINR" -> if (eur != null && eur > 0) inr / eur else null
            "FX_GBPINR" -> if (gbp != null && gbp > 0) inr / gbp else null
            "FX_JPYINR" -> if (jpy != null && jpy > 0) inr / jpy else null
            "FX_EURUSD" -> if (eur != null && eur > 0) 1.0 / eur else null
            "FX_GBPUSD" -> if (gbp != null && gbp > 0) 1.0 / gbp else null
            "FX_USDJPY" -> jpy
            else -> null
        }
    }

    private fun fetchBinanceTickers(): Map<String, ParsedTick> {
        val symbols = specs.mapNotNull { it.binanceSymbol }
        if (symbols.isEmpty()) return emptyMap()
        return try {
            val arrJson = "[" + symbols.joinToString(",") { "\"$it\"" } + "]"
            val encoded = URLEncoder.encode(arrJson, "UTF-8")
            val url = "https://api.binance.com/api/v3/ticker/24hr?symbols=$encoded"
            val req = Request.Builder().url(url).header("Accept", "application/json").get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w(TAG, "Binance HTTP ${resp.code}")
                    return emptyMap()
                }
                parseBinanceTickersJson(resp.body?.string().orEmpty())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Binance ticker fetch failed: ${e.message}")
            emptyMap()
        }
    }

    internal fun parseBinanceTickersJson(body: String): Map<String, ParsedTick> {
        return try {
            val arr = JSONArray(body)
            buildMap {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val sym = o.optString("symbol", "")
                    val price = o.optDouble("lastPrice", Double.NaN)
                    if (sym.isBlank() || price.isNaN() || price <= 0.0) continue
                    val pct = o.optDouble("priceChangePercent", 0.0).takeIf { !it.isNaN() } ?: 0.0
                    val high = o.optDouble("highPrice", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
                    val low = o.optDouble("lowPrice", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
                    put(
                        sym,
                        ParsedTick(
                            price = price,
                            changePct = pct,
                            dayHigh = high,
                            dayLow = low,
                            source = "BINANCE"
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Binance JSON parse error: ${e.message}")
            emptyMap()
        }
    }

    private fun fetchCoinGeckoPrices(): Map<String, ParsedTick> {
        val ids = specs.mapNotNull { it.coinGeckoId }.joinToString(",")
        if (ids.isBlank()) return emptyMap()
        return try {
            val url = "https://api.coingecko.com/api/v3/simple/price?ids=$ids&vs_currencies=usd&include_24hr_change=true"
            val req = Request.Builder().url(url).header("Accept", "application/json").get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w(TAG, "CoinGecko HTTP ${resp.code}")
                    return emptyMap()
                }
                parseCoinGeckoJson(resp.body?.string().orEmpty())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "CoinGecko fetch failed: ${e.message}")
            emptyMap()
        }
    }

    internal fun parseCoinGeckoJson(body: String): Map<String, ParsedTick> {
        return try {
            val root = JSONObject(body)
            buildMap {
                val keys = root.keys()
                while (keys.hasNext()) {
                    val id = keys.next()
                    val obj = root.optJSONObject(id) ?: continue
                    val price = obj.optDouble("usd", Double.NaN)
                    if (price.isNaN() || price <= 0.0) continue
                    val pct = obj.optDouble("usd_24h_change", 0.0).takeIf { !it.isNaN() } ?: 0.0
                    put(id, ParsedTick(price = price, changePct = pct, source = "COINGECKO"))
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "CoinGecko parse error: ${e.message}")
            emptyMap()
        }
    }

    private fun fetchOpenErRates(): Map<String, Double> {
        return try {
            val req = Request.Builder()
                .url("https://open.er-api.com/v6/latest/USD")
                .header("Accept", "application/json")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w(TAG, "Open ER-API HTTP ${resp.code}")
                    return emptyMap()
                }
                parseOpenErJson(resp.body?.string().orEmpty())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Open ER-API fetch failed: ${e.message}")
            emptyMap()
        }
    }

    internal fun parseOpenErJson(body: String): Map<String, Double> {
        return try {
            val rates = JSONObject(body).optJSONObject("rates") ?: return emptyMap()
            buildMap {
                for (code in listOf("INR", "EUR", "GBP", "JPY")) {
                    val r = rates.optDouble(code, Double.NaN)
                    if (!r.isNaN() && r > 0.0) put(code, r)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Open ER parse error: ${e.message}")
            emptyMap()
        }
    }

    private fun fetchYahooChart(symbol: String): ParsedTick? {
        val hosts = listOf("query1.finance.yahoo.com", "query2.finance.yahoo.com")
        for (host in hosts) {
            try {
                val encoded = URLEncoder.encode(symbol, "UTF-8")
                val url = "https://$host/v8/finance/chart/$encoded?interval=5m&range=1d"
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
                    .header("Accept", "application/json")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val body = resp.body?.string().orEmpty()
                    val parsed = parseYahooGlobalChart(body)
                    if (parsed != null) return parsed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Yahoo $host $symbol error: ${e.message}")
            }
        }
        return null
    }

    private fun parseYahooGlobalChart(body: String): ParsedTick? {
        return try {
            val root = JSONObject(body)
            val resultArr = root.optJSONObject("chart")?.optJSONArray("result") ?: return null
            if (resultArr.length() == 0) return null
            val res = resultArr.getJSONObject(0)
            val meta = res.optJSONObject("meta") ?: return null

            val price = meta.optDouble("regularMarketPrice", Double.NaN)
            if (price.isNaN() || price <= 0.0) return null
            val prevClose = meta.optDouble("chartPreviousClose", meta.optDouble("previousClose", price))
                .takeIf { !it.isNaN() && it > 0.0 } ?: price
            val pct = if (prevClose > 0.0) ((price - prevClose) / prevClose) * 100.0 else 0.0
            val high = meta.optDouble("regularMarketDayHigh", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
            val low = meta.optDouble("regularMarketDayLow", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }

            val closes = mutableListOf<Double>()
            val closeArr = res.optJSONObject("indicators")?.optJSONArray("quote")?.optJSONObject(0)?.optJSONArray("close")
            if (closeArr != null) {
                for (i in 0 until closeArr.length()) {
                    val c = closeArr.optDouble(i, Double.NaN)
                    if (!c.isNaN() && c > 0.0) closes.add(c)
                }
            }
            val spark = if (closes.size > 20) {
                val step = closes.size / 20.0
                (0 until 19).map { closes[(it * step).toInt().coerceIn(0, closes.lastIndex)] } + price
            } else if (closes.isNotEmpty()) {
                closes + price
            } else {
                listOf(prevClose, price)
            }

            ParsedTick(
                price = price,
                changePct = pct,
                dayHigh = high,
                dayLow = low,
                sparkline = spark,
                source = "YAHOO"
            )
        } catch (e: Exception) {
            Log.w(TAG, "Yahoo global chart parse error: ${e.message}")
            null
        }
    }

    private fun round2(v: Double): Double = (v * 100.0).roundToInt() / 100.0
}
