package com.example.data.remote

import com.example.domain.AutoPilotCoordinator
import com.example.domain.BrokerType
import com.example.domain.OptionSide
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.InetAddress
import java.util.concurrent.TimeUnit

data class BrokerCredentials(
    val brokerType: BrokerType,
    val baseUrl: String,
    val clientCode: String,
    val apiKey: String,
    val apiSecret: String,
    val accessToken: String
)

data class BrokerApiResult(
    val success: Boolean,
    val httpCode: Int = 0,
    val orderId: String? = null,
    val message: String
)

data class BrokerFundsResult(
    val success: Boolean,
    val availableMarginInr: Double? = null,
    val message: String
)

/**
 * Multi-broker HTTPS connector for Indian F&O brokers (Zerodha Kite, Angel One SmartAPI,
 * Upstox v2, Dhan HQ, Fyers v3, and custom HTTPS broker REST bridges).
 */
class BrokerApiService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun testConnection(creds: BrokerCredentials): BrokerApiResult = withContext(Dispatchers.IO) {
        if (creds.accessToken.isBlank() && creds.apiKey.isBlank()) {
            return@withContext BrokerApiResult(
                success = false,
                message = "Enter your broker API Key and Access Token before testing."
            )
        }
        val cleanBase = creds.baseUrl.trim().trimEnd('/')
        val fullUrl = "$cleanBase${creds.brokerType.profilePath}"
        val urlValidation = validateSafeHttpsUrl(fullUrl)
        if (urlValidation != null) {
            return@withContext BrokerApiResult(success = false, message = urlValidation)
        }

        try {
            val requestBuilder = Request.Builder().url(fullUrl).get()
            applyAuthHeaders(requestBuilder, creds)
            client.newCall(requestBuilder.build()).execute().use { response ->
                val code = response.code
                val snippet = response.body?.string()?.take(180).orEmpty()
                if (response.isSuccessful) {
                    BrokerApiResult(
                        success = true,
                        httpCode = code,
                        message = "Connected to ${creds.brokerType.displayName} (HTTP $code)."
                    )
                } else {
                    BrokerApiResult(
                        success = false,
                        httpCode = code,
                        message = "${creds.brokerType.displayName} rejected request (HTTP $code). Verify token/session." +
                            if (snippet.isNotBlank()) " Detail: ${snippet.replace("\n", " ")}" else ""
                    )
                }
            }
        } catch (e: Exception) {
            BrokerApiResult(
                success = false,
                message = "Network error contacting ${creds.brokerType.displayName}: ${e.localizedMessage ?: "Connection failed"}"
            )
        }
    }

    suspend fun fetchAvailableFunds(creds: BrokerCredentials): BrokerFundsResult = withContext(Dispatchers.IO) {
        if (creds.accessToken.isBlank()) {
            return@withContext BrokerFundsResult(success = false, message = "Missing access token.")
        }
        val cleanBase = creds.baseUrl.trim().trimEnd('/')
        val fullUrl = "$cleanBase${creds.brokerType.fundsPath}"
        val urlValidation = validateSafeHttpsUrl(fullUrl)
        if (urlValidation != null) {
            return@withContext BrokerFundsResult(success = false, message = urlValidation)
        }

        try {
            val requestBuilder = Request.Builder().url(fullUrl).get()
            applyAuthHeaders(requestBuilder, creds)
            client.newCall(requestBuilder.build()).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    val margin = AutoPilotCoordinator.extractAvailableMargin(body, creds.brokerType)
                    BrokerFundsResult(
                        success = true,
                        availableMarginInr = margin,
                        message = if (margin != null) {
                            "Synced available margin: ₹${String.format("%.2f", margin)}"
                        } else {
                            "Funds endpoint reachable (HTTP ${response.code}), keeping configured capital."
                        }
                    )
                } else {
                    BrokerFundsResult(
                        success = false,
                        message = "Margin sync skipped (HTTP ${response.code})."
                    )
                }
            }
        } catch (e: Exception) {
            BrokerFundsResult(
                success = false,
                message = "Margin sync failed: ${e.localizedMessage ?: "Network error"}"
            )
        }
    }

    suspend fun placeOptionOrder(
        creds: BrokerCredentials,
        symbol: String,
        exchange: String,
        side: OptionSide,
        quantity: Int,
        limitPrice: Double
    ): BrokerApiResult = withContext(Dispatchers.IO) {
        if (creds.accessToken.isBlank()) {
            return@withContext BrokerApiResult(
                success = false,
                message = "Missing access token. Live order blocked for safety."
            )
        }
        val cleanBase = creds.baseUrl.trim().trimEnd('/')
        val fullUrl = "$cleanBase${creds.brokerType.orderPath}"
        val urlValidation = validateSafeHttpsUrl(fullUrl)
        if (urlValidation != null) {
            return@withContext BrokerApiResult(success = false, message = urlValidation)
        }

        val payload = buildBrokerOrderPayload(creds, symbol, exchange, side, quantity, limitPrice)

        try {
            val requestBuilder = Request.Builder()
                .url(fullUrl)
                .post(payload.toString().toRequestBody(jsonMedia))
            applyAuthHeaders(requestBuilder, creds)

            client.newCall(requestBuilder.build()).execute().use { response ->
                val code = response.code
                val bodyText = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    val extractedId = extractOrderId(bodyText)
                    BrokerApiResult(
                        success = true,
                        httpCode = code,
                        orderId = extractedId,
                        message = "Live order accepted by ${creds.brokerType.displayName} (ID: ${extractedId ?: "HTTP $code"})."
                    )
                } else {
                    BrokerApiResult(
                        success = false,
                        httpCode = code,
                        message = "Broker rejected live order (HTTP $code): ${bodyText.take(160)}"
                    )
                }
            }
        } catch (e: Exception) {
            BrokerApiResult(
                success = false,
                message = "Order transmission failed: ${e.localizedMessage ?: "Unknown network error"}"
            )
        }
    }

    private fun applyAuthHeaders(builder: Request.Builder, creds: BrokerCredentials) {
        builder.header("Accept", "application/json")
        builder.header("Content-Type", "application/json")
        when (creds.brokerType) {
            BrokerType.ZERODHA -> {
                builder.header("X-Kite-Version", "3")
                builder.header("Authorization", "token ${creds.apiKey}:${creds.accessToken}")
            }
            BrokerType.ANGEL_ONE -> {
                builder.header("Authorization", "Bearer ${creds.accessToken}")
                builder.header("X-PrivateKey", creds.apiKey)
                builder.header("X-UserType", "USER")
                builder.header("X-SourceID", "WEB")
                builder.header("X-ClientLocalIP", "127.0.0.1")
                builder.header("X-ClientPublicIP", "127.0.0.1")
            }
            BrokerType.UPSTOX -> {
                builder.header("Authorization", "Bearer ${creds.accessToken}")
            }
            BrokerType.DHAN -> {
                builder.header("access-token", creds.accessToken)
                if (creds.clientCode.isNotBlank()) {
                    builder.header("client-id", creds.clientCode)
                }
            }
            BrokerType.FYERS -> {
                val token = if (creds.accessToken.contains(":")) creds.accessToken
                else "${creds.apiKey}:${creds.accessToken}"
                builder.header("Authorization", token)
            }
            BrokerType.CUSTOM_REST -> {
                builder.header("Authorization", "Bearer ${creds.accessToken}")
                if (creds.apiKey.isNotBlank()) {
                    builder.header("X-API-Key", creds.apiKey)
                }
            }
        }
    }

    private fun buildBrokerOrderPayload(
        creds: BrokerCredentials,
        symbol: String,
        exchange: String,
        side: OptionSide,
        quantity: Int,
        limitPrice: Double
    ): JSONObject {
        val compactSymbol = symbol.replace(" ", "")
        return when (creds.brokerType) {
            BrokerType.ZERODHA -> JSONObject().apply {
                put("exchange", exchange)
                put("tradingsymbol", compactSymbol)
                put("transaction_type", side.name)
                put("quantity", quantity)
                put("product", "NRML")
                put("order_type", "LIMIT")
                put("price", limitPrice)
                put("validity", "DAY")
            }
            BrokerType.ANGEL_ONE -> JSONObject().apply {
                put("variety", "NORMAL")
                put("tradingsymbol", compactSymbol)
                put("transactiontype", side.name)
                put("exchange", exchange)
                put("ordertype", "LIMIT")
                put("producttype", "CARRYFORWARD")
                put("duration", "DAY")
                put("price", limitPrice.toString())
                put("quantity", quantity.toString())
            }
            BrokerType.UPSTOX -> JSONObject().apply {
                put("quantity", quantity)
                put("product", "D")
                put("validity", "DAY")
                put("price", limitPrice)
                put("instrument_token", "$exchange|$compactSymbol")
                put("order_type", "LIMIT")
                put("transaction_type", side.name)
            }
            BrokerType.DHAN -> JSONObject().apply {
                put("dhanClientId", creds.clientCode)
                put("transactionType", side.name)
                put("exchangeSegment", "NSE_FNO")
                put("productType", "MARGIN")
                put("orderType", "LIMIT")
                put("validity", "DAY")
                put("tradingSymbol", compactSymbol)
                put("quantity", quantity)
                put("price", limitPrice)
            }
            BrokerType.FYERS -> JSONObject().apply {
                put("symbol", "$exchange:$compactSymbol")
                put("qty", quantity)
                put("type", 1)
                put("side", if (side == OptionSide.BUY) 1 else -1)
                put("productType", "MARGIN")
                put("limitPrice", limitPrice)
                put("validity", "DAY")
            }
            BrokerType.CUSTOM_REST -> JSONObject().apply {
                put("symbol", symbol)
                put("exchange", exchange)
                put("side", side.name)
                put("quantity", quantity)
                put("price", limitPrice)
                put("order_type", "LIMIT")
                put("client_code", creds.clientCode)
            }
        }
    }

    private fun extractOrderId(rawJson: String): String? {
        return try {
            val obj = JSONObject(rawJson)
            obj.optString("order_id").takeIf { it.isNotBlank() }
                ?: obj.optString("orderId").takeIf { it.isNotBlank() }
                ?: obj.optJSONObject("data")?.optString("order_id")?.takeIf { it.isNotBlank() }
                ?: obj.optJSONObject("data")?.optString("orderid")?.takeIf { it.isNotBlank() }
                ?: obj.optString("id").takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    private fun validateSafeHttpsUrl(rawUrl: String): String? {
        val parsed = rawUrl.toHttpUrlOrNull()
            ?: return "Invalid broker endpoint URL."
        if (!parsed.isHttps) {
            return "Only secure HTTPS broker endpoints are permitted."
        }
        val host = parsed.host.lowercase()
        if (host == "localhost" || host.endsWith(".local") || host == "169.254.169.254") {
            return "Private or loopback broker URLs are blocked for security."
        }
        try {
            val addr = InetAddress.getByName(host)
            if (addr.isLoopbackAddress || addr.isLinkLocalAddress || addr.isSiteLocalAddress) {
                return "Private network broker endpoints are blocked."
            }
        } catch (_: Exception) {
            // DNS errors will surface naturally during the request
        }
        return null
    }
}
