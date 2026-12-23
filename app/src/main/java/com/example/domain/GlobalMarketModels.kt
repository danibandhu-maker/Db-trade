package com.example.domain

enum class GlobalMarketCategory(val label: String) {
    FOREX("Forex"),
    COMMODITIES("Commodities"),
    CRYPTO("Crypto")
}

data class GlobalAssetQuote(
    val id: String,
    val symbol: String,
    val displayName: String,
    val category: GlobalMarketCategory,
    val price: Double,
    val priceCurrency: String, // "USD" or "INR"
    val unitLabel: String, // e.g. "oz", "bbl", "pair", "coin"
    val inrPrice: Double? = null,
    val inrUnitLabel: String? = null, // e.g. "₹/10g", "₹/kg", "₹/bbl"
    val changePct: Double = 0.0,
    val dayHigh: Double? = null,
    val dayLow: Double? = null,
    val source: String = "CACHED", // "BINANCE", "COINGECKO", "YAHOO", "OPEN_ER", "CACHED"
    val isLive: Boolean = false,
    val sparkline: List<Double> = emptyList(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class GlobalMarketsState(
    val assets: List<GlobalAssetQuote> = emptyList(),
    val usdInrRate: Double = 84.5,
    val isSyncing: Boolean = false,
    val lastSyncMs: Long = 0L,
    val liveCount: Int = 0,
    val totalCount: Int = 0,
    val statusLabel: String = "CONNECTING",
    val sourceSummary: String = "Fetching live Forex, Commodities & Crypto quotes…"
)

/**
 * Utility helpers for global asset filtering, Indian unit conversion, and WhatsApp formatting.
 */
object GlobalMarketsFormatter {

    // 1 troy ounce = 31.1034768 grams
    private const val GRAMS_PER_TROY_OZ = 31.1034768

    fun goldUsdOzToInr10g(usdPerOz: Double, usdInr: Double): Double =
        (usdPerOz / GRAMS_PER_TROY_OZ) * 10.0 * usdInr

    fun silverUsdOzToInrKg(usdPerOz: Double, usdInr: Double): Double =
        (usdPerOz / GRAMS_PER_TROY_OZ) * 1000.0 * usdInr

    fun formatAssetPrice(asset: GlobalAssetQuote): String {
        val prefix = if (asset.priceCurrency == "INR") "₹" else if (asset.category == GlobalMarketCategory.FOREX) "" else "$"
        val decimals = when {
            asset.category == GlobalMarketCategory.FOREX && asset.symbol.contains("JPY") -> 3
            asset.category == GlobalMarketCategory.FOREX -> 4
            asset.price < 1.0 -> 4
            asset.price < 10.0 -> 3
            else -> 2
        }
        return "$prefix${String.format(java.util.Locale.US, "%,.${decimals}f", asset.price)}"
    }

    fun formatInrEquivalent(asset: GlobalAssetQuote): String? {
        val inr = asset.inrPrice ?: return null
        val unit = asset.inrUnitLabel?.let { " $it" } ?: ""
        val formatted = if (inr >= 1000.0) {
            FormatUtils.formatInr(inr)
        } else {
            "₹${String.format(java.util.Locale.US, "%.2f", inr)}"
        }
        return "$formatted$unit"
    }

    fun filterAssets(
        assets: List<GlobalAssetQuote>,
        category: GlobalMarketCategory?,
        query: String
    ): List<GlobalAssetQuote> {
        val trimmed = query.trim().lowercase(java.util.Locale.US)
        return assets.filter { item ->
            val catOk = category == null || item.category == category
            val qOk = trimmed.isEmpty() ||
                item.symbol.lowercase(java.util.Locale.US).contains(trimmed) ||
                item.displayName.lowercase(java.util.Locale.US).contains(trimmed)
            catOk && qOk
        }
    }

    fun formatForWhatsApp(asset: GlobalAssetQuote): String = buildString {
        appendLine("GLOBAL MARKET QUOTE · ${asset.symbol} (${asset.category.label.uppercase(java.util.Locale.US)})")
        appendLine("${asset.displayName}: ${formatAssetPrice(asset)} (${FormatUtils.formatPct(asset.changePct)})")
        formatInrEquivalent(asset)?.let { appendLine("INR Equivalent: $it") }
        if (asset.dayLow != null && asset.dayHigh != null) {
            appendLine("Range: ${String.format(java.util.Locale.US, "%.2f", asset.dayLow)} – ${String.format(java.util.Locale.US, "%.2f", asset.dayHigh)}")
        }
        append("Source: ${asset.source} · ${FormatUtils.formatShortTime(asset.updatedAtMs)}")
    }
}
