package com.example.data.remote

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.TradeOrderEntity
import com.example.domain.FormatUtils
import java.util.concurrent.atomic.AtomicInteger

class NotificationHelper(private val context: Context) {

    private val channelId = "alchemist_trade_alerts"
    private val idCounter = AtomicInteger(1000)

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                context.getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_channel_desc)
                enableVibration(true)
                enableLights(true)
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.createNotificationChannel(channel)
        }
    }

    fun areNotificationsEnabled(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun showAlert(
        title: String,
        body: String,
        notificationId: Int = idCounter.incrementAndGet()
    ): Boolean {
        if (!areNotificationsEnabled()) return false

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pendingIntent)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun showBotAnalysisAlert(
        symbol: String,
        bias: String,
        confidence: Int,
        contract: String,
        reason: String
    ): Boolean {
        val title = "Bot Analysis: $symbol $bias ($confidence%)"
        val body = "$contract\n$reason"
        return showAlert(title, body)
    }

    fun showTradeExecutedAlert(order: TradeOrderEntity, autoTriggered: Boolean): Boolean {
        val prefix = if (autoTriggered) "AUTO-TRADE" else "TRADE EXECUTED"
        val title = "$prefix: ${order.side} ${order.symbol} (${order.mode})"
        val body = "${order.lots} lot (${order.quantity} qty) @ ₹${FormatUtils.formatPrice(order.entryPrice)} | " +
            "SL ₹${FormatUtils.formatPrice(order.stopLoss)} | Tgt ₹${FormatUtils.formatPrice(order.targetPrice)}\n" +
            order.strategyName
        return showAlert(title, body)
    }
}
