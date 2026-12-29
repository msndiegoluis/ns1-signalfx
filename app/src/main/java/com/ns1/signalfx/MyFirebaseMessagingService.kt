package com.ns1.signalfx

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import android.util.Log
import com.ns1.signalfx.data.Signal
import com.ns1.signalfx.data.SignalDatabase
import com.ns1.signalfx.utils.PriceFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject

class MyFirebaseMessagingService : FirebaseMessagingService() {

    private val TAG = "MyFirebaseMsgService"
    private val CHANNEL_ID = "fcm_default_channel"
    private val GROUP_KEY_SIGNALS = "com.ns1.signalfx.SIGNALS"

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        Log.d(TAG, "---------- MESSAGE RECEIVED ----------")
        
        val data = remoteMessage.data
        if (data.isNotEmpty()) {
            val type = data["type"]
            val payloadStr = data["payload"]

            if (type == null || payloadStr == null) return

            try {
                val payload = JSONObject(payloadStr)
                when (type) {
                    "signal_open" -> handleSignalOpen(payload)
                    "signal_close" -> handleSignalClose(payload)
                    "message", "custom_message" -> handleCustomMessage(payload)
                    else -> Log.w(TAG, "Unknown message type: $type")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing payload JSON", e)
            }
        }
    }

    override fun onNewToken(token: String) {
        Log.d(TAG, "Refreshed token: $token")
    }

    private fun handleSignalOpen(payload: JSONObject) {
        val timestamp = payload.optString("timestamp")
        val signal = Signal(
            itemType = "SIGNAL",
            timestamp = timestamp,
            signalId = payload.optString("signal_id"),
            asset = payload.optString("asset", "N/A"),
            action = payload.optString("action", ""),
            entryPrice = payload.optString("entry_price", "N/A"),
            takeProfit = payload.optString("take_profit", "N/A"),
            stopLoss = payload.optString("stop_loss", "N/A")
        )

        val database = SignalDatabase.getDatabase(applicationContext)
        CoroutineScope(Dispatchers.IO).launch {
            database.signalDao().insertAndTrim(signal)
        }

        val entry = PriceFormatter.format(signal.entryPrice, signal.asset)
        val tp = PriceFormatter.format(signal.takeProfit, signal.asset)
        val sl = PriceFormatter.format(signal.stopLoss, signal.asset)

        val title = "NEW SIGNAL: ${signal.asset} ${signal.action}"
        val body = "Entry: $entry | TP: $tp | SL: $sl"
        sendNotification(title, body, signal.asset ?: "Signal")
    }

    private fun handleSignalClose(payload: JSONObject) {
        val signalId = payload.optString("signal_id")
        if (signalId.isEmpty()) return

        val result = payload.optString("result")
        val profitPips = payload.optString("profit_pips")
        val profitUsd = payload.optString("profit_usd")
        val closeTimestamp = payload.optString("timestamp")
        val asset = payload.optString("asset", "Signal")

        val database = SignalDatabase.getDatabase(applicationContext)
        CoroutineScope(Dispatchers.IO).launch {
            database.signalDao().updateSignalResult(signalId, result, profitPips, profitUsd, closeTimestamp)
        }

        val title = "SIGNAL CLOSED: $asset"
        val body = "Result: $result | Pips: $profitPips"
        sendNotification(title, body, asset)
    }

    private fun handleCustomMessage(payload: JSONObject) {
        val messageText = payload.optString("message", "")
        if (messageText.isEmpty()) return

        val timestamp = payload.optString("timestamp")
        val messageItem = Signal(
            itemType = "MESSAGE",
            timestamp = timestamp,
            message = messageText
        )

        val database = SignalDatabase.getDatabase(applicationContext)
        CoroutineScope(Dispatchers.IO).launch {
            database.signalDao().insertAndTrim(messageItem)
        }

        sendNotification("System Alert", messageText, "Alert")
    }

    private fun sendNotification(title: String, body: String, summaryText: String) {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("from_notification", true)
        }
        val pendingIntent = PendingIntent.getActivity(this, System.currentTimeMillis().toInt(), intent, 
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val defaultSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        
        val notificationBuilder = NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_small)
                .setContentTitle(title)
                .setContentText(body)
                .setAutoCancel(true)
                .setSound(defaultSoundUri)
                .setVibrate(longArrayOf(0, 500, 200, 500))
                .setContentIntent(pendingIntent)
                .setGroup(GROUP_KEY_SIGNALS)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)

        val summaryNotification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_small)
            .setGroup(GROUP_KEY_SIGNALS)
            .setGroupSummary(true)
            .setAutoCancel(true)
            .build()

        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Signals", NotificationManager.IMPORTANCE_HIGH)
            notificationManager.createNotificationChannel(channel)
        }

        val notificationId = System.currentTimeMillis().toInt()
        notificationManager.notify(notificationId, notificationBuilder.build())
        notificationManager.notify(0, summaryNotification)
    }
}
