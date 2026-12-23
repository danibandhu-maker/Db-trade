package com.example.data.remote

import android.util.Log
import com.example.domain.CandleBar
import com.example.domain.ChartInstrument
import com.example.domain.ChartTimeframe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

private const val TAG = "CandleChartDataService"

data class CandleFetchResult(
    val candles: List<CandleBar>,
    val source: String, // "BINANCE", "YAHOO", "NONE"
    val isLive: Boolean,
    val error: String? = null
)

/**
 * Redundant real-time OHLCV candlestick data fetcher (ZERO API keys required):
 * - Crypto: Binance Klines REST API (primary, true real-time) with Yahoo Finance v8 failover
 * - Indian Indices, Forex & Commodities: Yahoo Finance v8 Chart (query1 / query2 failover)
 */
class CandleChartDataService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun fetchCandles(
        instrument: ChartInstrument,
        timeframe: ChartTimeframe,
        limit: Int = 120
    ): CandleFetchResult = withContext(Dispatchers.IO) {
        // 1. Try Binance Klines first for crypto symbols (sub-second live bars)
        instrument.binanceSymbol?.let { binSym ->
            val binBars = fetchBinanceKlines(binSym, timeframe.binanceInterval, limit)
            if (binBars.size >= 15) {
                return@withContext CandleFetchResult(
                    candles = binBars,
                    source = "BINANCE",
                    isLive = true
                )
            }
        }

        // 2. Try Yahoo Finance v8 Chart (query1 / query2 failover)
        val yahooBars = fetchYahooCandles(instrument.yahooTicker, timeframe, limit)
        if (yahooBars.size >= 10) {
            return@withContext CandleFetchResult(
                candles = yahooBars,
                source = "YAHOO",
                isLive = true
            )
        }

        CandleFetchResult(
            candles = emptyList(),
            source = "NONE",
            isLive = false,
            error = "Unable to reach live OHLCV feed for ${instrument.symbol} (${timeframe.label}). Check internet or retry."
        )
    }

    private fun fetchBinanceKlines(symbol: String, interval: String, limit: Int): List<CandleBar> {
        return try {
            val safeLimit = limit.coerceIn(30, 200)
            val url = "https://api.binance.com/api/v3/klines?symbol=$symbol&interval=$interval&limit=$safeLimit"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w(TAG, "Binance klines HTTP ${resp.code} for $symbol $interval")
                    return emptyList()
                }
                parseBinanceKlinesJson(resp.body?.string().orEmpty())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Binance klines error for $symbol: ${e.message}")
            emptyList()
        }
    }

    internal fun parseBinanceKlinesJson(body: String): List<CandleBar> {
        return try {
            val arr = JSONArray(body)
            val bars = ArrayList<CandleBar>(arr.length())
            for (i in 0 until arr.length()) {
                val item = arr.optJSONArray(i) ?: continue
                if (item.length() < 6) continue
                val ts = item.optLong(0, -1L)
                val open = item.optString(1).toDoubleOrNull() ?: continue
                val high = item.optString(2).toDoubleOrNull() ?: continue
                val low = item.optString(3).toDoubleOrNull() ?: continue
                val close = item.optString(4).toDoubleOrNull() ?: continue
                val vol = item.optString(5).toDoubleOrNull() ?: 0.0
                if (ts <= 0L || open <= 0.0 || high <= 0.0 || low <= 0.0 || close <= 0.0) continue
                bars.add(
                    CandleBar(
                        timestampMs = ts,
                        open = open,
                        high = maxOf(high, open, close),
                        low = minOf(low, open, close),
                        close = close,
                        volume = vol.coerceAtLeast(0.0)
                    )
                )
            }
            bars.sortedBy { it.timestampMs }.distinctBy { it.timestampMs }
        } catch (e: Exception) {
            Log.w(TAG, "Binance klines JSON parse error: ${e.message}")
            emptyList()
        }
    }

    private fun fetchYahooCandles(symbol: String, timeframe: ChartTimeframe, limit: Int): List<CandleBar> {
        val hosts = listOf("query1.finance.yahoo.com", "query2.finance.yahoo.com")
        for (host in hosts) {
            try {
                val encoded = URLEncoder.encode(symbol, "UTF-8")
                val url = "https://$host/v8/finance/chart/$encoded?interval=${timeframe.yahooInterval}&range=${timeframe.yahooRange}&includePrePost=false"
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
                    .header("Accept", "application/json")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        Log.w(TAG, "Yahoo $host HTTP ${resp.code} for $symbol ${timeframe.yahooInterval}")
                        return@use
                    }
                    val parsed = parseYahooCandlesJson(resp.body?.string().orEmpty(), maxBars = limit)
                    if (parsed.isNotEmpty()) return parsed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Yahoo $host error for $symbol: ${e.message}")
            }
        }
        return emptyList()
    }

    internal fun parseYahooCandlesJson(body: String, maxBars: Int = 120): List<CandleBar> {
        return try {
            val root = JSONObject(body)
            val resultArr = root.optJSONObject("chart")?.optJSONArray("result") ?: return emptyList()
            if (resultArr.length() == 0) return emptyList()
            val res = resultArr.getJSONObject(0)
            val timestamps = res.optJSONArray("timestamp") ?: return emptyList()
            val quote = res.optJSONObject("indicators")?.optJSONArray("quote")?.optJSONObject(0) ?: return emptyList()
            val opens = quote.optJSONArray("open") ?: return emptyList()
            val highs = quote.optJSONArray("high") ?: return emptyList()
            val lows = quote.optJSONArray("low") ?: return emptyList()
            val closes = quote.optJSONArray("close") ?: return emptyList()
            val volumes = quote.optJSONArray("volume")

            val count = minOf(timestamps.length(), opens.length(), highs.length(), lows.length(), closes.length())
            val bars = ArrayList<CandleBar>(count)
            for (i in 0 until count) {
                val tsSec = timestamps.optLong(i, -1L)
                val o = opens.optDouble(i, Double.NaN)
                val h = highs.optDouble(i, Double.NaN)
                val l = lows.optDouble(i, Double.NaN)
                val c = closes.optDouble(i, Double.NaN)
                if (tsSec <= 0L || o.isNaN() || h.isNaN() || l.isNaN() || c.isNaN()) continue
                if (o <= 0.0 || h <= 0.0 || l <= 0.0 || c <= 0.0) continue
                val v = volumes?.optDouble(i, 0.0)?.takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0
                bars.add(
                    CandleBar(
                        timestampMs = tsSec * 1000L,
                        open = o,
                        high = maxOf(h, o, c),
                        low = minOf(l, o, c),
                        close = c,
                        volume = v
                    )
                )
            }
            val cleaned = bars.sortedBy { it.timestampMs }.distinctBy { it.timestampMs }
            if (cleaned.size > maxBars) cleaned.takeLast(maxBars) else cleaned
        } catch (e: Exception) {
            Log.w(TAG, "Yahoo candles parse error: ${e.message}")
            emptyList()
        }
    }
}
