package com.example.data.remote

import android.util.Log
import com.example.domain.AlchemistQuantEngine
import com.example.domain.MarketSnapshot
import com.example.domain.Moneyness
import com.example.domain.OiBuildup
import com.example.domain.OptionChainEngine
import com.example.domain.OptionChainRow
import com.example.domain.OptionChainSnapshot
import com.example.domain.OptionLegQuote
import com.example.domain.UnderlyingIndex
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "LiveMarketDataService"

enum class LiveFeedStatus(val label: String) {
    LIVE_NSE_CHAIN("NSE / BSE LIVE"),
    LIVE_YAHOO_SPOT("BACKUP FEED"),
    PARTIAL_LIVE("PARTIAL LIVE"),
    OFFLINE_STALE("OFFLINE · CACHED")
}

data class LiveQuoteFetchResult(
    val snapshots: Map<UnderlyingIndex, MarketSnapshot>,
    val nseChains: Map<UnderlyingIndex, OptionChainSnapshot>,
    val indiaVix: Double?,
    val status: LiveFeedStatus,
    val sourceDetail: String,
    val fetchedAtMs: Long = System.currentTimeMillis(),
    val errorMessage: String? = null
)

/**
 * Fetches official Indian market data directly from exchange websites first, with transparent backup:
 * 1) NSE India (https://www.nseindia.com):
 *    - /api/allIndices -> NIFTY 50, NIFTY BANK, NIFTY FINANCIAL SERVICES, NIFTY MIDCAP SELECT, INDIA VIX
 *    - /api/option-chain-indices -> Real CE/PE LTP, OI, Chg OI, Volume, IV & actual expiry DTE
 *    - /api/chart-databyindex -> Official intraday index sparkline
 * 2) BSE India (https://api.bseindia.com):
 *    - /BseIndiaAPI/api/SensexData/w?code=16 (with HomeData/w fallback) -> Official SENSEX live quote
 * 3) Backup only when exchange endpoints block/timeout:
 *    - Yahoo Finance v8 Chart API — explicitly labeled "YAHOO BACKUP" (never disguised as NSE/BSE).
 */
class LiveMarketDataService {

    private val cookieStore = ConcurrentHashMap<String, List<Cookie>>()
    private var nseCookiePrimedAtMs: Long = 0L

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .cookieJar(object : CookieJar {
            override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
                val existing = cookieStore[url.host].orEmpty().associateBy { it.name }.toMutableMap()
                cookies.forEach { existing[it.name] = it }
                cookieStore[url.host] = existing.values.toList()
            }

            override fun loadForRequest(url: HttpUrl): List<Cookie> {
                return cookieStore[url.host].orEmpty()
            }
        })
        .build()

    private val nseIndexApiNames = mapOf(
        UnderlyingIndex.NIFTY to "NIFTY 50",
        UnderlyingIndex.BANKNIFTY to "NIFTY BANK",
        UnderlyingIndex.FINNIFTY to "NIFTY FINANCIAL SERVICES",
        UnderlyingIndex.MIDCPNIFTY to "NIFTY MIDCAP SELECT"
    )

    private val nseChartIndexNames = mapOf(
        UnderlyingIndex.NIFTY to "NIFTY 50",
        UnderlyingIndex.BANKNIFTY to "NIFTY BANK",
        UnderlyingIndex.FINNIFTY to "NIFTY FIN SERVICE",
        UnderlyingIndex.MIDCPNIFTY to "NIFTY MIDCAP SELECT"
    )

    private val nseChainSymbols = mapOf(
        UnderlyingIndex.NIFTY to "NIFTY",
        UnderlyingIndex.BANKNIFTY to "BANKNIFTY",
        UnderlyingIndex.FINNIFTY to "FINNIFTY",
        UnderlyingIndex.MIDCPNIFTY to "MIDCPNIFTY"
    )

    private val yahooSymbols = mapOf(
        UnderlyingIndex.NIFTY to "^NSEI",
        UnderlyingIndex.BANKNIFTY to "^NSEBANK",
        UnderlyingIndex.FINNIFTY to "NIFTY_FIN_SERVICE.NS",
        UnderlyingIndex.MIDCPNIFTY to "NIFTY_MID_SELECT.NS",
        UnderlyingIndex.SENSEX to "^BSESN"
    )

    internal data class ExchangeQuote(
        val price: Double,
        val open: Double,
        val high: Double,
        val low: Double,
        val prevClose: Double,
        val changePct: Double,
        val source: String,       // "NSE", "BSE", "YAHOO BACKUP"
        val timestamp: String = "",
        val vwap: Double? = null,
        val sparkline: List<Double> = emptyList()
    )

    internal data class NseAllIndicesResult(
        val quotes: Map<UnderlyingIndex, ExchangeQuote>,
        val indiaVix: Double?,
        val timestamp: String
    )

    suspend fun fetchLiveMarketState(
        previousSnapshots: Map<UnderlyingIndex, MarketSnapshot>,
        preferredIndex: UnderlyingIndex
    ): LiveQuoteFetchResult = withContext(Dispatchers.IO) {
        // Fetch official NSE & BSE endpoints concurrently
        val nseAllDeferred = async { fetchNseAllIndices() }
        val bseSensexDeferred = async { fetchBseSensex() }
        val nseChainDeferred = async {
            if (nseChainSymbols.containsKey(preferredIndex)) {
                fetchNseOptionChain(preferredIndex)
            } else {
                null
            }
        }
        val nseChartDeferred = async {
            nseChartIndexNames[preferredIndex]?.let { fetchNseIntradayChart(it) } ?: emptyList()
        }

        val nseAll = nseAllDeferred.await()
        val bseSensex = bseSensexDeferred.await()
        val liveNseChain = nseChainDeferred.await()
        val nseSparkline = nseChartDeferred.await()

        // Only query Yahoo backup for symbols missing from official NSE/BSE APIs
        val missingFromExchanges = UnderlyingIndex.entries.filter { idx ->
            when (idx) {
                UnderlyingIndex.SENSEX -> bseSensex == null
                else -> nseAll?.quotes?.get(idx) == null && (idx != preferredIndex || liveNseChain == null)
            }
        }
        val yahooVixDeferred = if (nseAll?.indiaVix == null) async { fetchYahooChart("^INDIAVIX") } else null
        val yahooMissingDeferreds = missingFromExchanges.map { idx ->
            async { idx to (yahooSymbols[idx]?.let { fetchYahooChart(it) }) }
        }

        val yahooVix = yahooVixDeferred?.await()
        val yahooBackups = yahooMissingDeferreds.awaitAll().toMap()

        val liveVix = nseAll?.indiaVix?.takeIf { it in 5.0..95.0 }
            ?: yahooVix?.price?.takeIf { it in 5.0..95.0 }

        var directExchangeCount = 0
        var backupCount = 0
        val updatedSnapshots = mutableMapOf<UnderlyingIndex, MarketSnapshot>()
        val nseChainsMap = mutableMapOf<UnderlyingIndex, OptionChainSnapshot>()
        if (liveNseChain != null) {
            nseChainsMap[preferredIndex] = liveNseChain
        }

        for (idx in UnderlyingIndex.entries) {
            val prev = previousSnapshots[idx] ?: AlchemistQuantEngine.initialSnapshots()[idx]!!
            val nseForIdx = nseChainsMap[idx]

            val chosenQuote: ExchangeQuote? = when (idx) {
                UnderlyingIndex.SENSEX -> bseSensex ?: yahooBackups[idx]
                else -> nseAll?.quotes?.get(idx) ?: yahooBackups[idx]
            }

            val spot = when {
                chosenQuote != null && chosenQuote.source in setOf("NSE", "BSE") -> chosenQuote.price
                nseForIdx?.spot?.let { it > 0.0 } == true -> nseForIdx.spot
                chosenQuote != null && chosenQuote.price > 0.0 -> chosenQuote.price
                else -> null
            }

            if (spot != null && spot > 0.0) {
                val resolvedSource = when {
                    chosenQuote != null && chosenQuote.source in setOf("NSE", "BSE") -> {
                        directExchangeCount++
                        chosenQuote.source
                    }
                    nseForIdx != null -> {
                        directExchangeCount++
                        "NSE"
                    }
                    else -> {
                        backupCount++
                        chosenQuote?.source ?: "YAHOO BACKUP"
                    }
                }

                val step = idx.strikeStep
                val atm = ((spot / step).roundToInt()) * step
                val changePct = chosenQuote?.changePct ?: prev.changePct
                val high = chosenQuote?.high?.takeIf { it > 0.0 } ?: spot
                val low = chosenQuote?.low?.takeIf { it > 0.0 } ?: spot
                val vwap = chosenQuote?.vwap?.takeIf { it > 0.0 }
                    ?: if (high > 0.0 && low > 0.0) (high + low + spot) / 3.0 else spot

                val spark = when {
                    idx == preferredIndex && nseSparkline.size >= 4 -> nseSparkline
                    chosenQuote?.sparkline?.size?.let { it >= 4 } == true -> chosenQuote.sparkline
                    prev.sparkline.size >= 4 -> prev.sparkline.drop(1) + spot
                    else -> listOf(chosenQuote?.prevClose ?: spot, spot)
                }

                val vixVal = liveVix ?: prev.indiaVix
                val pcrVal = nseForIdx?.pcrOi ?: prev.pcr
                val support = nseForIdx?.putWallStrike?.toDouble()
                    ?: low.takeIf { it > 0.0 }
                    ?: (atm - step * 3).toDouble()
                val resistance = nseForIdx?.callWallStrike?.toDouble()
                    ?: high.takeIf { it > 0.0 }
                    ?: (atm + step * 3).toDouble()

                val callOiChgPct = nseForIdx?.let { chain ->
                    val prevCallOi = (chain.totalCallOi - chain.totalCallOiChange).coerceAtLeast(1L)
                    round1((chain.totalCallOiChange.toDouble() / prevCallOi.toDouble()) * 100.0)
                } ?: prev.callOiChangePct
                val putOiChgPct = nseForIdx?.let { chain ->
                    val prevPutOi = (chain.totalPutOi - chain.totalPutOiChange).coerceAtLeast(1L)
                    round1((chain.totalPutOiChange.toDouble() / prevPutOi.toDouble()) * 100.0)
                } ?: prev.putOiChangePct

                val tsLabel = chosenQuote?.timestamp?.takeIf { it.isNotBlank() }
                    ?: nseAll?.timestamp.orEmpty()

                updatedSnapshots[idx] = prev.copy(
                    spot = round2(spot),
                    changePct = round2(changePct),
                    vwap = round2(vwap),
                    pcr = round2(pcrVal),
                    indiaVix = round2(vixVal),
                    atmStrike = atm,
                    callOiChangePct = callOiChgPct,
                    putOiChangePct = putOiChgPct,
                    supportLevel = round2(support),
                    resistanceLevel = round2(resistance),
                    isSimulated = false,
                    sparkline = spark,
                    exchangeSource = resolvedSource,
                    exchangeTimestamp = tsLabel
                )
            } else {
                // Never pretend offline cached numbers are fresh live quotes
                updatedSnapshots[idx] = prev.copy(
                    exchangeSource = if (prev.isSimulated) "OFFLINE" else "CACHED"
                )
            }
        }

        val totalLive = directExchangeCount + backupCount
        val status = when {
            directExchangeCount >= 3 -> LiveFeedStatus.LIVE_NSE_CHAIN
            directExchangeCount > 0 && backupCount > 0 -> LiveFeedStatus.PARTIAL_LIVE
            backupCount >= 3 -> LiveFeedStatus.LIVE_YAHOO_SPOT
            totalLive > 0 -> LiveFeedStatus.PARTIAL_LIVE
            else -> LiveFeedStatus.OFFLINE_STALE
        }

        val exchangeTimeSuffix = nseAll?.timestamp?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""
        val detail = when {
            directExchangeCount >= 4 -> buildString {
                append("Official ")
                val exNames = buildList {
                    if (updatedSnapshots.values.any { it.exchangeSource == "NSE" }) add("NSE India")
                    if (updatedSnapshots.values.any { it.exchangeSource == "BSE" }) add("BSE India")
                }
                append(exNames.joinToString(" + "))
                if (liveNseChain != null) append(" + Option Chain")
                if (backupCount > 0) append(" ($backupCount backup)")
                if (liveVix != null) append(" · VIX ${String.format(Locale.US, "%.2f", liveVix)}")
                append(exchangeTimeSuffix)
            }
            directExchangeCount > 0 ->
                "Direct exchange: $directExchangeCount NSE/BSE live, $backupCount backup${if (liveVix != null) " · VIX ${String.format(Locale.US, "%.2f", liveVix)}" else ""}$exchangeTimeSuffix"
            backupCount > 0 ->
                "NSE/BSE websites blocked direct request · Showing Yahoo Finance backup ($backupCount/${UnderlyingIndex.entries.size} indices)${if (liveVix != null) " · VIX ${String.format(Locale.US, "%.2f", liveVix)}" else ""}"
            else ->
                "Unable to reach NSE, BSE, or backup feeds. Check internet and tap Sync to retry."
        }

        LiveQuoteFetchResult(
            snapshots = updatedSnapshots,
            nseChains = nseChainsMap,
            indiaVix = liveVix,
            status = status,
            sourceDetail = detail,
            errorMessage = if (status == LiveFeedStatus.OFFLINE_STALE) "NSE/BSE feeds unreachable" else null
        )
    }

    // -------------------------------------------------------------------------
    // NSE INDIA (https://www.nseindia.com)
    // -------------------------------------------------------------------------

    private fun primeNseCookiesIfNeeded(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - nseCookiePrimedAtMs < 180_000L && cookieStore["www.nseindia.com"]?.isNotEmpty() == true) {
            return
        }
        val warmUrls = listOf(
            "https://www.nseindia.com/",
            "https://www.nseindia.com/market-data/live-market-indices"
        )
        for (url in warmUrls) {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", CHROME_UA)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8")
                .header("Accept-Language", "en-IN,en-GB;q=0.9,en-US;q=0.8,en;q=0.7")
                .header("Sec-Fetch-Dest", "document")
                .header("Sec-Fetch-Mode", "navigate")
                .header("Sec-Fetch-Site", if (url.endsWith("/")) "none" else "same-origin")
                .header("Upgrade-Insecure-Requests", "1")
                .get()
                .build()
            try {
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        nseCookiePrimedAtMs = now
                    }
                    // Consume body so OkHttp persists Set-Cookie headers cleanly
                    resp.body?.close()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "NSE cookie warm-up failed on $url: ${e.message}")
            }
        }
    }

    private fun fetchNseAllIndices(): NseAllIndicesResult? {
        repeat(2) { attempt ->
            try {
                primeNseCookiesIfNeeded(force = attempt == 1)
                val req = Request.Builder()
                    .url("https://www.nseindia.com/api/allIndices")
                    .header("User-Agent", CHROME_UA)
                    .header("Accept", "application/json, text/plain, */*")
                    .header("Accept-Language", "en-IN,en-GB;q=0.9,en-US;q=0.8,en;q=0.7")
                    .header("Referer", "https://www.nseindia.com/market-data/live-market-indices")
                    .header("Sec-Fetch-Dest", "empty")
                    .header("Sec-Fetch-Mode", "cors")
                    .header("Sec-Fetch-Site", "same-origin")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.code == 401 || resp.code == 403) {
                        Log.w(TAG, "NSE allIndices HTTP ${resp.code} (attempt ${attempt + 1})")
                        nseCookiePrimedAtMs = 0L
                        return@use
                    }
                    if (!resp.isSuccessful) {
                        Log.w(TAG, "NSE allIndices HTTP ${resp.code}")
                        return null
                    }
                    val body = resp.body?.string().orEmpty()
                    if (!body.trimStart().startsWith("{")) return null
                    val parsed = parseNseAllIndicesJson(body)
                    if (parsed != null) return parsed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "NSE allIndices error: ${e.message}")
                return null
            }
        }
        return null
    }

    internal fun parseNseAllIndicesJson(body: String): NseAllIndicesResult? {
        return try {
            val root = JSONObject(body)
            val dataArr = root.optJSONArray("data") ?: return null
            val timestamp = root.optString("timestamp", "").trim()
            val quotes = mutableMapOf<UnderlyingIndex, ExchangeQuote>()
            var indiaVix: Double? = null

            val reverseMap = nseIndexApiNames.entries.associate { (k, v) -> v.uppercase(Locale.US) to k }

            for (i in 0 until dataArr.length()) {
                val obj = dataArr.optJSONObject(i) ?: continue
                val name = obj.optString("index", obj.optString("indexSymbol", "")).trim().uppercase(Locale.US)
                val last = parseNum(obj, "last", "lastPrice") ?: continue
                if (last <= 0.0) continue

                if (name == "INDIA VIX") {
                    indiaVix = last
                    continue
                }

                val underlying = reverseMap[name] ?: continue
                val prevClose = parseNum(obj, "previousClose") ?: last
                val open = parseNum(obj, "open") ?: last
                val high = parseNum(obj, "high") ?: last
                val low = parseNum(obj, "low") ?: last
                val pct = parseNum(obj, "percentChange")
                    ?: if (prevClose > 0.0) ((last - prevClose) / prevClose) * 100.0 else 0.0

                quotes[underlying] = ExchangeQuote(
                    price = last,
                    open = open,
                    high = high,
                    low = low,
                    prevClose = prevClose,
                    changePct = pct,
                    source = "NSE",
                    timestamp = timestamp
                )
            }

            if (quotes.isEmpty() && indiaVix == null) null
            else NseAllIndicesResult(quotes = quotes, indiaVix = indiaVix, timestamp = timestamp)
        } catch (e: Exception) {
            Log.w(TAG, "NSE allIndices JSON parse error: ${e.message}")
            null
        }
    }

    private fun fetchNseIntradayChart(nseIndexName: String): List<Double> {
        return try {
            primeNseCookiesIfNeeded()
            val encoded = URLEncoder.encode(nseIndexName, "UTF-8").replace("+", "%20")
            val url = "https://www.nseindia.com/api/chart-databyindex?index=$encoded&indices=true"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", CHROME_UA)
                .header("Accept", "application/json, text/plain, */*")
                .header("Referer", "https://www.nseindia.com/market-data/live-market-indices")
                .header("Sec-Fetch-Dest", "empty")
                .header("Sec-Fetch-Mode", "cors")
                .header("Sec-Fetch-Site", "same-origin")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string().orEmpty()
                if (!body.trimStart().startsWith("{")) return emptyList()
                parseNseChartSparklineJson(body)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "NSE intraday chart error for $nseIndexName: ${e.message}")
            emptyList()
        }
    }

    internal fun parseNseChartSparklineJson(body: String): List<Double> {
        return try {
            val arr = JSONObject(body).optJSONArray("grapthData")
                ?: JSONObject(body).optJSONArray("graphData")
                ?: return emptyList()
            val pts = mutableListOf<Double>()
            for (i in 0 until arr.length()) {
                val pair = arr.optJSONArray(i) ?: continue
                if (pair.length() < 2) continue
                val price = pair.optDouble(1, Double.NaN)
                if (!price.isNaN() && price > 0.0) pts.add(price)
            }
            if (pts.size > 28) {
                val step = pts.size / 28.0
                (0 until 27).map { pts[(it * step).toInt().coerceIn(0, pts.lastIndex)] } + pts.last()
            } else {
                pts
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun fetchNseOptionChain(index: UnderlyingIndex): OptionChainSnapshot? {
        val nseSymbol = nseChainSymbols[index] ?: return null
        repeat(2) { attempt ->
            try {
                primeNseCookiesIfNeeded(force = attempt == 1)
                val req = Request.Builder()
                    .url("https://www.nseindia.com/api/option-chain-indices?symbol=$nseSymbol")
                    .header("User-Agent", CHROME_UA)
                    .header("Accept", "application/json, text/plain, */*")
                    .header("Accept-Language", "en-IN,en-GB;q=0.9,en-US;q=0.8,en;q=0.7")
                    .header("Referer", "https://www.nseindia.com/option-chain")
                    .header("Sec-Fetch-Dest", "empty")
                    .header("Sec-Fetch-Mode", "cors")
                    .header("Sec-Fetch-Site", "same-origin")
                    .get()
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    if (resp.code == 401 || resp.code == 403) {
                        Log.w(TAG, "NSE option chain $nseSymbol HTTP ${resp.code} (attempt ${attempt + 1})")
                        nseCookiePrimedAtMs = 0L
                        return@use
                    }
                    if (!resp.isSuccessful) {
                        Log.w(TAG, "NSE option chain $nseSymbol HTTP ${resp.code}")
                        return null
                    }
                    val body = resp.body?.string().orEmpty()
                    if (body.isBlank() || !body.trimStart().startsWith("{")) return null
                    val parsed = parseNseOptionChainJson(index, body)
                    if (parsed != null) return parsed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "NSE option chain unavailable for $nseSymbol: ${e.message}")
                return null
            }
        }
        return null
    }

    internal fun parseNseOptionChainJson(
        index: UnderlyingIndex,
        body: String,
        nowMs: Long = System.currentTimeMillis()
    ): OptionChainSnapshot? {
        return try {
            val root = JSONObject(body)
            val records = root.optJSONObject("records") ?: return null
            val spot = records.optDouble("underlyingValue", Double.NaN)
            if (spot.isNaN() || spot <= 0.0) return null

            val expiryDates = records.optJSONArray("expiryDates")
            val activeExpiry = if (expiryDates != null && expiryDates.length() > 0) {
                expiryDates.optString(0, index.expiryLabel)
            } else {
                index.expiryLabel
            }

            val dataArr = records.optJSONArray("data") ?: return null
            val atm = ((spot / index.strikeStep).roundToInt()) * index.strikeStep
            val step = index.strikeStep
            val minStrike = atm - step * 10
            val maxStrike = atm + step * 10

            // Real days-to-expiry parsed directly from NSE expiryDate (e.g. "26-Dec-2026")
            val dte = computeDaysToExpiry(activeExpiry, nowMs)
            val parsedLegs = mutableListOf<Pair<OptionLegQuote, OptionLegQuote>>()

            for (i in 0 until dataArr.length()) {
                val item = dataArr.optJSONObject(i) ?: continue
                if (item.optString("expiryDate", "") != activeExpiry) continue
                val strike = item.optInt("strikePrice", 0)
                if (strike !in minStrike..maxStrike) continue

                val ce = item.optJSONObject("CE")
                val pe = item.optJSONObject("PE")
                if (ce == null || pe == null) continue

                val ceLeg = buildLegFromNseJson(ce, strike, spot, dte, isCall = true, atm = atm)
                val peLeg = buildLegFromNseJson(pe, strike, spot, dte, isCall = false, atm = atm)
                parsedLegs.add(ceLeg to peLeg)
            }

            if (parsedLegs.size < 5) return null
            val sorted = parsedLegs.sortedBy { it.first.strike }
            val totalCallOi = sorted.sumOf { it.first.oi }
            val totalPutOi = sorted.sumOf { it.second.oi }
            val totalCallVol = sorted.sumOf { it.first.volume }
            val totalPutVol = sorted.sumOf { it.second.volume }
            val totalCallChg = sorted.sumOf { it.first.oiChange }
            val totalPutChg = sorted.sumOf { it.second.oiChange }

            val pcrOi = if (totalCallOi > 0) totalPutOi.toDouble() / totalCallOi.toDouble() else 1.0
            val pcrVol = if (totalCallVol > 0) totalPutVol.toDouble() / totalCallVol.toDouble() else 1.0
            val pcrChg = when {
                totalCallChg > 0 && totalPutChg > 0 -> (totalPutChg.toDouble() / totalCallChg.toDouble()).coerceIn(0.1, 4.0)
                totalPutChg > 0 && totalCallChg <= 0 -> 2.5
                totalCallChg > 0 && totalPutChg <= 0 -> 0.35
                else -> 1.0
            }

            val callWall = sorted.maxByOrNull { it.first.oi }?.first?.strike ?: atm + step * 2
            val putWall = sorted.maxByOrNull { it.second.oi }?.second?.strike ?: atm - step * 2
            val (maxPainStrike, payouts) = OptionChainEngine.computeMaxPain(
                sorted.map { (c, p) -> Triple(c.strike, c.oi, p.oi) }
            )

            val rows = sorted.map { (c, p) ->
                OptionChainRow(
                    strike = c.strike,
                    isAtm = c.strike == atm,
                    isMaxPain = c.strike == maxPainStrike,
                    isCallWall = c.strike == callWall,
                    isPutWall = c.strike == putWall,
                    call = c,
                    put = p,
                    painPayoutValue = payouts[c.strike] ?: 0.0
                )
            }

            val domCall = sorted.map { it.first }.groupingBy { it.buildup }.eachCount().maxByOrNull { it.value }?.key ?: OiBuildup.NEUTRAL
            val domPut = sorted.map { it.second }.groupingBy { it.buildup }.eachCount().maxByOrNull { it.value }?.key ?: OiBuildup.NEUTRAL
            val sentiment = when {
                pcrOi >= 1.25 -> "STRONG BULLISH"
                pcrOi >= 1.06 -> "MILD BULLISH"
                pcrOi <= 0.78 -> "STRONG BEARISH"
                pcrOi <= 0.94 -> "MILD BEARISH"
                else -> "RANGEBOUND"
            }

            val atmIv = rows.firstOrNull { it.isAtm }?.let { (it.call.iv + it.put.iv) / 2.0 } ?: 14.0

            OptionChainSnapshot(
                underlying = index,
                spot = round2(spot),
                atmStrike = atm,
                indiaVix = round2(atmIv),
                expiryLabel = activeExpiry,
                daysToExpiry = dte,
                totalCallOi = totalCallOi,
                totalPutOi = totalPutOi,
                totalCallOiChange = totalCallChg,
                totalPutOiChange = totalPutChg,
                pcrOi = round2(pcrOi),
                pcrVolume = round2(pcrVol),
                pcrChangeOi = round2(pcrChg),
                maxPainStrike = maxPainStrike,
                maxPainDistancePts = round1(spot - maxPainStrike),
                callWallStrike = callWall,
                putWallStrike = putWall,
                dominantCallBuildup = domCall,
                dominantPutBuildup = domPut,
                sentimentLabel = sentiment,
                isSimulated = false,
                rows = rows
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed parsing NSE option chain JSON: ${e.message}")
            null
        }
    }

    internal fun computeDaysToExpiry(expiryDateStr: String, nowMs: Long): Double {
        return try {
            val fmt = SimpleDateFormat("dd-MMM-yyyy", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("Asia/Kolkata")
            }
            val parsed = fmt.parse(expiryDateStr.trim()) ?: return 3.5
            // Market expiry closes at 15:30 IST
            val expiryCloseMs = parsed.time + (15L * 60L + 30L) * 60_000L
            val diffDays = (expiryCloseMs - nowMs).toDouble() / 86_400_000.0
            round2(diffDays.coerceIn(0.25, 90.0))
        } catch (_: Exception) {
            3.5
        }
    }

    // -------------------------------------------------------------------------
    // BSE INDIA (https://api.bseindia.com)
    // -------------------------------------------------------------------------

    private fun fetchBseSensex(): ExchangeQuote? {
        val urls = listOf(
            "https://api.bseindia.com/BseIndiaAPI/api/SensexData/w?code=16",
            "https://api.bseindia.com/BseIndiaAPI/api/HomeData/w"
        )
        for (url in urls) {
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", CHROME_UA)
                    .header("Accept", "application/json, text/plain, */*")
                    .header("Origin", "https://www.bseindia.com")
                    .header("Referer", "https://www.bseindia.com/")
                    .get()
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        Log.w(TAG, "BSE HTTP ${resp.code} on $url")
                        return@use
                    }
                    val body = resp.body?.string().orEmpty()
                    val parsed = parseBseSensexJson(body)
                    if (parsed != null) return parsed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "BSE Sensex fetch error on $url: ${e.message}")
            }
        }
        return null
    }

    internal fun parseBseSensexJson(body: String): ExchangeQuote? {
        return try {
            val trimmed = body.trim()
            val targetObj: JSONObject = when {
                trimmed.startsWith("[") -> {
                    val arr = JSONArray(trimmed)
                    if (arr.length() == 0) return null
                    var match: JSONObject? = null
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val name = o.optString("IndexName", o.optString("indexname", "")).uppercase(Locale.US)
                        if (name.contains("SENSEX") || o.has("CurrVal") || o.has("currval")) {
                            match = o
                            break
                        }
                    }
                    match ?: arr.getJSONObject(0)
                }
                trimmed.startsWith("{") -> {
                    val obj = JSONObject(trimmed)
                    obj.optJSONArray("Table")?.optJSONObject(0) ?: obj
                }
                else -> return null
            }

            val price = parseNum(targetObj, "CurrVal", "currval", "ltp", "LTP", "IndexVal", "CurValue")
                ?: return null
            if (price <= 0.0) return null
            val prevClose = parseNum(targetObj, "PrevClose", "prevclose", "Prev_Close", "PClose") ?: price
            val open = parseNum(targetObj, "OpenVal", "open", "Open") ?: price
            val high = parseNum(targetObj, "HighVal", "high", "High") ?: price
            val low = parseNum(targetObj, "LowVal", "low", "Low") ?: price
            val pct = parseNum(targetObj, "ChgPer", "pchg", "PerChg", "chgper")
                ?: if (prevClose > 0.0) ((price - prevClose) / prevClose) * 100.0 else 0.0
            val ts = targetObj.optString("DTTM", targetObj.optString("IndexTime", targetObj.optString("dt", ""))).trim()

            ExchangeQuote(
                price = price,
                open = open,
                high = high,
                low = low,
                prevClose = prevClose,
                changePct = pct,
                source = "BSE",
                timestamp = ts
            )
        } catch (e: Exception) {
            Log.w(TAG, "BSE JSON parse error: ${e.message}")
            null
        }
    }

    // -------------------------------------------------------------------------
    // YAHOO FINANCE BACKUP (strictly labeled "YAHOO BACKUP")
    // -------------------------------------------------------------------------

    private fun fetchYahooChart(symbol: String): ExchangeQuote? {
        val hosts = listOf("query1.finance.yahoo.com", "query2.finance.yahoo.com")
        for (host in hosts) {
            val encoded = URLEncoder.encode(symbol, "UTF-8")
            val url = "https://$host/v8/finance/chart/$encoded?interval=1m&range=1d"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", CHROME_UA)
                .header("Accept", "application/json")
                .get()
                .build()
            try {
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val body = resp.body?.string().orEmpty()
                    if (body.isBlank()) return@use
                    val parsed = parseYahooChartJson(body)
                    if (parsed != null) return parsed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Yahoo backup failed for $symbol on $host: ${e.message}")
            }
        }
        return null
    }

    private fun parseYahooChartJson(jsonStr: String): ExchangeQuote? {
        return try {
            val root = JSONObject(jsonStr)
            val resultArr = root.optJSONObject("chart")?.optJSONArray("result") ?: return null
            if (resultArr.length() == 0) return null
            val res = resultArr.getJSONObject(0)
            val meta = res.optJSONObject("meta") ?: return null

            val regPrice = meta.optDouble("regularMarketPrice", Double.NaN)
            if (regPrice.isNaN() || regPrice <= 0.0) return null

            val prevClose = meta.optDouble("chartPreviousClose", meta.optDouble("previousClose", regPrice))
                .takeIf { !it.isNaN() && it > 0.0 } ?: regPrice
            val changePct = if (prevClose > 0.0) ((regPrice - prevClose) / prevClose) * 100.0 else 0.0
            val dayHigh = meta.optDouble("regularMarketDayHigh", regPrice).takeIf { !it.isNaN() && it > 0.0 } ?: regPrice
            val dayLow = meta.optDouble("regularMarketDayLow", regPrice).takeIf { !it.isNaN() && it > 0.0 } ?: regPrice

            val closes = mutableListOf<Double>()
            val volumes = mutableListOf<Double>()
            val quoteObj = res.optJSONObject("indicators")?.optJSONArray("quote")?.optJSONObject(0)
            val closeArr = quoteObj?.optJSONArray("close")
            val volArr = quoteObj?.optJSONArray("volume")
            if (closeArr != null) {
                for (i in 0 until closeArr.length()) {
                    val c = closeArr.optDouble(i, Double.NaN)
                    if (!c.isNaN() && c > 0.0) {
                        closes.add(c)
                        val v = volArr?.optDouble(i, 0.0)?.takeIf { !it.isNaN() && it > 0.0 } ?: 1.0
                        volumes.add(v)
                    }
                }
            }

            val vwap = if (closes.isNotEmpty()) {
                val volSum = volumes.sum()
                if (volSum > 0.0) closes.zip(volumes).sumOf { (c, v) -> c * v } / volSum else closes.average()
            } else {
                (dayHigh + dayLow + regPrice) / 3.0
            }

            val spark = if (closes.size > 24) {
                val step = closes.size / 24.0
                (0 until 23).map { closes[(it * step).toInt().coerceIn(0, closes.lastIndex)] } + regPrice
            } else if (closes.isNotEmpty()) {
                closes + regPrice
            } else {
                listOf(prevClose, regPrice)
            }

            ExchangeQuote(
                price = regPrice,
                open = prevClose,
                high = dayHigh,
                low = dayLow,
                prevClose = prevClose,
                changePct = changePct,
                source = "YAHOO BACKUP",
                vwap = vwap,
                sparkline = spark
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed parsing Yahoo backup JSON: ${e.message}")
            null
        }
    }

    private fun buildLegFromNseJson(
        obj: JSONObject,
        strike: Int,
        spot: Double,
        dte: Double,
        isCall: Boolean,
        atm: Int
    ): OptionLegQuote {
        val ltp = obj.optDouble("lastPrice", 0.0).coerceAtLeast(0.05)
        val chgPct = obj.optDouble("pChange", 0.0)
        val oi = obj.optLong("openInterest", 0L).coerceAtLeast(0L)
        val oiChg = obj.optLong("changeinOpenInterest", 0L)
        val oiChgPct = obj.optDouble("pchangeinOpenInterest", 0.0)
        val volume = obj.optLong("totalTradedVolume", 0L).coerceAtLeast(0L)
        val rawIv = obj.optDouble("impliedVolatility", 0.0)
        val iv = if (rawIv > 2.0) round1(rawIv) else OptionChainEngine.solveImpliedVolatility(ltp, spot, strike.toDouble(), dte, isCall)
        val greeks = AlchemistQuantEngine.calculateGreeks(spot, strike.toDouble(), dte, iv, isCall)
        val intrinsic = if (isCall) max(0.0, spot - strike) else max(0.0, strike - spot)
        val timeVal = max(0.0, ltp - intrinsic)
        val moneyness = when {
            strike == atm -> Moneyness.ATM
            (isCall && strike < atm) || (!isCall && strike > atm) -> Moneyness.ITM
            else -> Moneyness.OTM
        }

        return OptionLegQuote(
            strike = strike,
            isCall = isCall,
            ltp = round2(ltp),
            changePct = round1(chgPct),
            oi = oi,
            oiChange = oiChg,
            oiChangePct = round1(oiChgPct),
            volume = volume,
            iv = iv,
            delta = greeks.delta,
            gamma = greeks.gamma,
            theta = greeks.theta,
            vega = greeks.vega,
            intrinsicValue = round2(intrinsic),
            timeValue = round2(timeVal),
            moneyness = moneyness,
            buildup = OptionChainEngine.classifyBuildup(chgPct, oiChgPct)
        )
    }

    private fun parseNum(obj: JSONObject, vararg keys: String): Double? {
        for (k in keys) {
            if (!obj.has(k) || obj.isNull(k)) continue
            val raw = obj.optString(k, "").replace(",", "").replace("%", "").trim()
            val v = raw.toDoubleOrNull()
            if (v != null && !v.isNaN() && v.isFinite()) return v
        }
        return null
    }

    private fun round1(v: Double): Double = (v * 10.0).roundToInt() / 10.0
    private fun round2(v: Double): Double = (v * 100.0).roundToInt() / 100.0

    companion object {
        private const val CHROME_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
    }
}
