package com.example.domain

import com.squareup.moshi.Moshi

enum class AutoPilotStage(val label: String) {
    IDLE("STANDBY"),
    CONNECTING("AUTO-CONNECTING"),
    SYNCING_FUNDS("SYNCING MARGIN"),
    ACTIVE_AUTOPILOT("AUTOPILOT LIVE"),
    VERIFIED_STANDBY("VERIFIED"),
    FAILED("CONNECT FAILED"),
    DISARMED("MANUAL OVERRIDE")
}

data class AutoPilotStatus(
    val stage: AutoPilotStage = AutoPilotStage.IDLE,
    val brokerName: String = "",
    val syncedMarginInr: Double? = null,
    val lastConnectedAt: Long? = null,
    val message: String = "Provide broker API credentials to auto-connect and hand over control."
)

/**
 * Coordinates automatic broker handshake readiness checks and multi-broker
 * available margin parsing before handing autonomous execution control to the bot.
 */
object AutoPilotCoordinator {

    private const val MIN_TOKEN_LENGTH = 16
    private const val MIN_KEY_LENGTH = 6

    private val mapAdapter = Moshi.Builder().build().adapter(Map::class.java)

    fun hasMinimumCredentials(
        brokerType: BrokerType,
        baseUrl: String,
        clientCode: String,
        apiKey: String,
        accessToken: String
    ): Boolean {
        val url = baseUrl.trim().lowercase()
        if (!url.startsWith("https://") || url.length < 12) return false
        val token = accessToken.trim()
        val key = apiKey.trim()
        val client = clientCode.trim()
        if (token.length < MIN_TOKEN_LENGTH) return false

        return when (brokerType) {
            BrokerType.ZERODHA -> key.length >= MIN_KEY_LENGTH
            BrokerType.ANGEL_ONE -> key.length >= MIN_KEY_LENGTH && client.isNotBlank()
            BrokerType.DHAN -> client.isNotBlank()
            BrokerType.FYERS -> key.length >= MIN_KEY_LENGTH || token.contains(":")
            BrokerType.UPSTOX -> true
            BrokerType.CUSTOM_REST -> true
        }
    }

    /**
     * Parses available trading margin/funds in INR across Zerodha Kite, Angel One SmartAPI,
     * Upstox v2, Dhan HQ v2, Fyers v3, and custom HTTPS REST bridges.
     */
    fun extractAvailableMargin(rawJson: String, brokerType: BrokerType): Double? {
        if (rawJson.isBlank()) return null
        return try {
            val root = mapAdapter.fromJson(rawJson) ?: return null
            val candidate: Double? = when (brokerType) {
                BrokerType.ZERODHA -> {
                    val equity = root.obj("data")?.obj("equity")
                    positiveOrNull(equity?.num("net"))
                        ?: positiveOrNull(equity?.obj("available")?.num("cash"))
                        ?: positiveOrNull(equity?.obj("available")?.num("live_balance"))
                }
                BrokerType.ANGEL_ONE -> {
                    val data = root.obj("data")
                    positiveOrNull(data?.num("availablecash"))
                        ?: positiveOrNull(data?.num("net"))
                }
                BrokerType.UPSTOX -> {
                    val equity = root.obj("data")?.obj("equity")
                    positiveOrNull(equity?.num("available_margin"))
                        ?: positiveOrNull(equity?.num("used_margin"))
                }
                BrokerType.DHAN -> {
                    positiveOrNull(root.num("availabelBalance")) // Dhan API spelling
                        ?: positiveOrNull(root.num("availableBalance"))
                        ?: positiveOrNull(root.num("sodLimit"))
                }
                BrokerType.FYERS -> {
                    val limits = root["fund_limit"] as? List<*>
                    var found: Double? = null
                    if (limits != null) {
                        for (entry in limits) {
                            val item = entry as? Map<*, *> ?: continue
                            val title = (item["title"] as? String).orEmpty().lowercase()
                            val id = item.num("id")?.toInt()
                            if ("available" in title || "total balance" in title || id == 10) {
                                val v = positiveOrNull(item.num("equityAmount"))
                                if (v != null) {
                                    found = v
                                    break
                                }
                            }
                        }
                    }
                    found
                }
                BrokerType.CUSTOM_REST -> {
                    positiveOrNull(root.num("available_margin"))
                        ?: positiveOrNull(root.num("availableMargin"))
                        ?: positiveOrNull(root.num("balance"))
                        ?: positiveOrNull(root.num("net"))
                        ?: positiveOrNull(root.obj("data")?.num("available_margin"))
                }
            }
            candidate
        } catch (_: Exception) {
            null
        }
    }

    private fun Map<*, *>.obj(key: String): Map<*, *>? = this[key] as? Map<*, *>

    private fun Map<*, *>.num(key: String): Double? = when (val v = this[key]) {
        is Number -> v.toDouble()
        is String -> v.trim().toDoubleOrNull()
        else -> null
    }

    private fun positiveOrNull(value: Double?): Double? =
        value?.takeIf { !it.isNaN() && !it.isInfinite() && it > 0.0 }
}
