package com.example.data.remote

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

private const val TAG = "McxMarketDataService"

data class McxQuote(
    val symbol: String,       // GOLD, SILVER, CRUDEOIL, NATURALGAS, COPPER
    val expiryDate: String,
    val ltp: Double,
    val open: Double?,
    val high: Double?,
    val low: Double?,
    val prevClose: Double?,
    val changePct: Double,
    val volume: Long,
    val openInterest: Long,
    val unitLabel: String     // "10g", "kg", "bbl", "MMBtu"
)

/**
 * Direct fetcher for MCX India (https://www.mcxindia.com) official public Market Watch feed.
 * Uses cookie priming on the Market Watch page followed by the official ASP.NET JSON endpoint.
 * Never returns fabricated quotes; returns emptyMap() if MCX blocks or times out.
 */
class McxMarketDataService {

    private val cookieStore = ConcurrentHashMap<String, List<Cookie>>()
    private var primedAtMs: Long = 0L

    private val client = OkHttpClient.Builder()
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

    suspend fun fetchLiveMcxQuotes(): Map<String, McxQuote> = withContext(Dispatchers.IO) {
        try {
            primeCookiesIfNeeded()
            val quotes = callMarketWatchEndpoint()
            if (quotes.isNotEmpty()) return@withContext quotes

            // Retry once with freshly primed cookies (handles expired ASP.NET session)
            primedAtMs = 0L
            primeCookiesIfNeeded()
            callMarketWatchEndpoint()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "MCX live fetch failed: ${e.message}")
            emptyMap()
        }
    }

    private fun primeCookiesIfNeeded() {
        val now = System.currentTimeMillis()
        if (now - primedAtMs < 180_000L && cookieStore["www.mcxindia.com"]?.isNotEmpty() == true) return

        val req = Request.Builder()
            .url("https://www.mcxindia.com/market-data/market-watch")
            .header("User-Agent", CHROME_UA)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-IN,en-GB;q=0.9,en-US;q=0.8,en;q=0.7")
            .header("Upgrade-Insecure-Requests", "1")
            .get()
            .build()
        try {
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    primedAtMs = now
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "MCX cookie warm-up failed: ${e.message}")
        }
    }

    private fun callMarketWatchEndpoint(): Map<String, McxQuote> {
        val jsonMedia = "application/json; charset=UTF-8".toMediaType()
        val body = """{"symbol":"ALL","expiry":""}""".toRequestBody(jsonMedia)
        val req = Request.Builder()
            .url("https://www.mcxindia.com/backpage.aspx/GetMarketWatch")
            .header("User-Agent", CHROME_UA)
            .header("Accept", "application/json, text/javascript, */*; q=0.01")
            .header("Accept-Language", "en-IN,en-GB;q=0.9,en-US;q=0.8,en;q=0.7")
            .header("Content-Type", "application/json; charset=UTF-8")
            .header("X-Requested-With", "XMLHttpRequest")
            .header("Origin", "https://www.mcxindia.com")
            .header("Referer", "https://www.mcxindia.com/market-data/market-watch")
            .post(body)
            .build()

        return client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                Log.w(TAG, "MCX GetMarketWatch HTTP ${resp.code}")
                return@use emptyMap()
            }
            val raw = resp.body?.string().orEmpty()
            if (raw.isBlank()) return@use emptyMap()
            parseMcxMarketWatchJson(raw)
        }
    }

    /**
     * Parses MCX GetMarketWatch JSON (`{ "d": { "Data": [ ... ] } }`) and selects the most-liquid
     * active futures contract for each core commodity (GOLD, SILVER, CRUDEOIL, NATURALGAS, COPPER).
     */
    internal fun parseMcxMarketWatchJson(raw: String): Map<String, McxQuote> {
        return try {
            val root = JSONObject(raw)
            val dAny = root.opt("d")
            val dataArr: JSONArray? = when (dAny) {
                is JSONObject -> dAny.optJSONArray("Data") ?: dAny.optJSONArray("data")
                is JSONArray -> dAny
                is String -> {
                    val trimmed = dAny.trim()
                    when {
                        trimmed.startsWith("[") -> JSONArray(trimmed)
                        trimmed.startsWith("{") -> JSONObject(trimmed).optJSONArray("Data")
                            ?: JSONObject(trimmed).optJSONArray("data")
                        else -> null
                    }
                }
                else -> root.optJSONArray("Data") ?: root.optJSONArray("data")
            }
            if (dataArr == null || dataArr.length() == 0) return emptyMap()

            val targetSymbols = mapOf(
                "GOLD" to "10g",
                "SILVER" to "kg",
                "CRUDEOIL" to "bbl",
                "NATURALGAS" to "MMBtu",
                "COPPER" to "kg"
            )

            // Keep the highest-volume/OI contract for each exact MCX symbol
            val bestBySymbol = mutableMapOf<String, McxQuote>()
            for (i in 0 until dataArr.length()) {
                val obj = dataArr.optJSONObject(i) ?: continue
                val sym = obj.optString("Symbol", obj.optString("symbol", ""))
                    .trim()
                    .uppercase(Locale.US)
                val unit = targetSymbols[sym] ?: continue

                val ltp = parseNum(obj, "LTP", "LastTradedPrice", "ltp", "Close")
                if (ltp == null || ltp <= 0.0) continue

                val prevClose = parseNum(obj, "PreviousClose", "PrevClose", "prevClose")
                val open = parseNum(obj, "Open", "open")
                val high = parseNum(obj, "High", "high")
                val low = parseNum(obj, "Low", "low")
                val pctFromField = parseNum(obj, "PercentChange", "PChange", "pChange")
                val changePct = pctFromField ?: if (prevClose != null && prevClose > 0.0) {
                    ((ltp - prevClose) / prevClose) * 100.0
                } else {
                    0.0
                }

                val vol = parseNum(obj, "Volume", "TradedVolume", "volume")?.toLong()?.coerceAtLeast(0L) ?: 0L
                val oi = parseNum(obj, "OpenInterest", "OI", "openInterest")?.toLong()?.coerceAtLeast(0L) ?: 0L
                val expiry = obj.optString("ExpiryDate", obj.optString("expiryDate", "")).trim()

                val candidate = McxQuote(
                    symbol = sym,
                    expiryDate = expiry,
                    ltp = ltp,
                    open = open,
                    high = high,
                    low = low,
                    prevClose = prevClose,
                    changePct = changePct,
                    volume = vol,
                    openInterest = oi,
                    unitLabel = unit
                )

                val existing = bestBySymbol[sym]
                val candidateLiquidity = candidate.volume * 10L + candidate.openInterest
                val existingLiquidity = existing?.let { it.volume * 10L + it.openInterest } ?: -1L
                if (existing == null || candidateLiquidity > existingLiquidity) {
                    bestBySymbol[sym] = candidate
                }
            }
            bestBySymbol
        } catch (e: Exception) {
            Log.w(TAG, "MCX JSON parse error: ${e.message}")
            emptyMap()
        }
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

    companion object {
        private const val CHROME_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
    }
}
