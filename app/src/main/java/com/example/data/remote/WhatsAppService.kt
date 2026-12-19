package com.example.data.remote

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.data.local.EodReportEntity
import com.example.data.local.TradeOrderEntity
import com.example.domain.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class WhatsAppSendResult(
    val success: Boolean,
    val channel: String,
    val status: String,
    val detail: String
)

/**
 * Dual-mode WhatsApp notification bridge:
 * 1. Automated HTTPS delivery via Meta WhatsApp Cloud API (when Phone Number ID + Token configured).
 * 2. One-tap direct WhatsApp launch via wa.me URI for instant personal delivery with zero API setup.
 */
class WhatsAppService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun sendCloudMessage(
        recipientPhoneDigits: String,
        phoneNumberId: String,
        accessToken: String,
        messageText: String
    ): WhatsAppSendResult = withContext(Dispatchers.IO) {
        val cleanPhone = recipientPhoneDigits.filter { it.isDigit() }
        if (cleanPhone.length < 10) {
            return@withContext WhatsAppSendResult(
                success = false,
                channel = "CLOUD_API",
                status = "FAILED",
                detail = "Recipient WhatsApp number is invalid."
            )
        }
        if (phoneNumberId.isBlank() || accessToken.isBlank()) {
            return@withContext WhatsAppSendResult(
                success = false,
                channel = "WHATSAPP_APP",
                status = "READY_TO_SHARE",
                detail = "Cloud API token not configured. Tap Share to send directly via WhatsApp app."
            )
        }

        val url = "https://graph.facebook.com/v20.0/${phoneNumberId.trim()}/messages"
        val bodyJson = JSONObject().apply {
            put("messaging_product", "whatsapp")
            put("recipient_type", "individual")
            put("to", cleanPhone)
            put("type", "text")
            put("text", JSONObject().apply {
                put("preview_url", false)
                put("body", messageText.take(3900))
            })
        }

        try {
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer ${accessToken.trim()}")
                .header("Content-Type", "application/json")
                .post(bodyJson.toString().toRequestBody(jsonMedia))
                .build()

            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    WhatsAppSendResult(
                        success = true,
                        channel = "CLOUD_API",
                        status = "SENT",
                        detail = "Delivered via WhatsApp Cloud API (HTTP ${resp.code})."
                    )
                } else {
                    val err = resp.body?.string()?.take(180).orEmpty()
                    WhatsAppSendResult(
                        success = false,
                        channel = "CLOUD_API",
                        status = "FAILED",
                        detail = "WhatsApp Cloud API error (HTTP ${resp.code}): $err"
                    )
                }
            }
        } catch (e: Exception) {
            WhatsAppSendResult(
                success = false,
                channel = "CLOUD_API",
                status = "FAILED",
                detail = "Network error sending WhatsApp message: ${e.localizedMessage ?: "Failed"}"
            )
        }
    }

    fun openDirectWhatsApp(context: Context, recipientPhoneDigits: String, messageText: String): Boolean {
        val cleanPhone = recipientPhoneDigits.filter { it.isDigit() }
        val encoded = URLEncoder.encode(messageText, Charsets.UTF_8.name())
        val uri = if (cleanPhone.length >= 10) {
            Uri.parse("https://wa.me/$cleanPhone?text=$encoded")
        } else {
            Uri.parse("https://wa.me/?text=$encoded")
        }
        return try {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun formatOrderPlacedAlert(order: TradeOrderEntity): String = buildString {
        appendLine("ALCHEMIST ALGO · ORDER ${order.mode}")
        appendLine("━━━━━━━━━━━━━━━━━━")
        appendLine("Action: ${order.side} ${order.symbol}")
        appendLine("Strategy: ${order.strategyName}")
        appendLine("Qty: ${order.quantity} (${order.lots} lot)")
        appendLine("Entry: ₹${FormatUtils.formatPrice(order.entryPrice)}")
        appendLine("SL: ₹${FormatUtils.formatPrice(order.stopLoss)} | Target: ₹${FormatUtils.formatPrice(order.targetPrice)}")
        appendLine("Broker: ${order.brokerName} (${order.brokerOrderId})")
        appendLine("Time: ${FormatUtils.formatDateTime(order.createdAt)}")
    }

    fun formatTradeClosedAlert(order: TradeOrderEntity, reason: String): String = buildString {
        val icon = if (order.netPnl >= 0) "PROFIT" else "LOSS"
        appendLine("ALCHEMIST ALGO · TRADE CLOSED ($icon)")
        appendLine("━━━━━━━━━━━━━━━━━━")
        appendLine("${order.symbol} [${order.mode}]")
        appendLine("Trigger: $reason")
        appendLine("Entry: ₹${FormatUtils.formatPrice(order.entryPrice)} → Exit: ₹${FormatUtils.formatPrice(order.exitPrice ?: order.currentPrice)}")
        appendLine("Gross P&L: ${FormatUtils.formatInr(order.grossPnl, showSign = true)}")
        appendLine("Charges/STT: ₹${FormatUtils.formatPrice(order.charges)}")
        appendLine("Net P&L: ${FormatUtils.formatInr(order.netPnl, showSign = true)}")
    }

    fun formatRiskAlert(title: String, detail: String): String = buildString {
        appendLine("ALCHEMIST ALGO · RISK GUARD ALERT")
        appendLine("━━━━━━━━━━━━━━━━━━")
        appendLine(title)
        appendLine(detail)
    }

    fun formatEodReportMessage(report: EodReportEntity, traderPhone: String): String = buildString {
        appendLine("ALCHEMIST ALGO · EOD P&L REPORT")
        appendLine("Date: ${report.dateKey} | Account: $traderPhone")
        appendLine("━━━━━━━━━━━━━━━━━━")
        appendLine("Trades: ${report.totalTrades} (W: ${report.winCount} / L: ${report.lossCount})")
        appendLine("Win Rate: ${String.format("%.1f", report.winRatePct)}%")
        appendLine("Gross P&L: ${FormatUtils.formatInr(report.grossPnl, showSign = true)}")
        appendLine("Brokerage & Taxes: ₹${FormatUtils.formatPrice(report.totalCharges)}")
        appendLine("Net P&L: ${FormatUtils.formatInr(report.netPnl, showSign = true)}")
        appendLine("Capital: ${FormatUtils.formatInr(report.capitalStart)} → ${FormatUtils.formatInr(report.capitalEnd)}")
        appendLine("Max Drawdown: ${String.format("%.2f", report.maxDrawdownPct)}%")
        appendLine("━━━━━━━━━━━━━━━━━━")
        appendLine("AI Desk Review:")
        appendLine(report.aiCommentary)
    }
}
