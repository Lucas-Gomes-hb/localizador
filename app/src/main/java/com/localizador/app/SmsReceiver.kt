package com.localizador.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Telephony
import android.util.Log
import androidx.core.app.NotificationCompat
import com.google.android.gms.maps.model.LatLng

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val messages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            Telephony.Sms.Intents.getMessagesFromIntent(intent)
        } else {
            @Suppress("DEPRECATION")
            val pdus = intent.extras?.get("pdus") as? Array<*>
            pdus?.mapNotNull { pdu ->
                android.telephony.SmsMessage.createFromPdu(pdu as ByteArray)
            }?.toTypedArray() ?: emptyArray()
        }

        val prefs = context.getSharedPreferences("localizador", Context.MODE_PRIVATE)
        val myNumber = prefs.getString("my_number", "") ?: ""

        for (message in messages) {
            val body = message.messageBody ?: continue
            if (!SmsCodec.isOurs(body)) continue

            val sender = message.originatingAddress ?: continue
            val partnerNumber = sender
            val passphrase = SmsCodec.resolvePassphrase(myNumber, partnerNumber)

            val decoded = SmsCodec.decode(body, passphrase)
                ?: SmsCodec.decode(body, null)
            if (decoded == null) continue

            Log.d("SmsReceiver", "De $sender: lat=${decoded.lat} lng=${decoded.lng} msg=${decoded.message}")

            val contact = LocationState.getOrCreateContact(sender)

            if (decoded.lat != null && decoded.lng != null) {
                contact.lastLocation = LatLng(decoded.lat, decoded.lng)
                contact.lastLocationTime = System.currentTimeMillis()
            }
            contact.lastMessage = decoded.message

            contact.messages.add(
                ChatMessage(
                    direction = ChatMessage.Direction.RECEIVED,
                    text = decoded.message,
                    lat = decoded.lat,
                    lng = decoded.lng
                )
            )

            LocationState.partnerMessage = decoded.message
            if (LocationState.selectedContactNumber == null) {
                LocationState.selectedContactNumber = sender
            }

            val channelId = "localizador_chat"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(channelId, "Chat", NotificationManager.IMPORTANCE_HIGH)
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.createNotificationChannel(channel)
            }
            val notifBody = buildString {
                if (decoded.lat != null && decoded.lng != null) {
                    append("📍 ${String.format("%.4f", decoded.lat)}, ${String.format("%.4f", decoded.lng)}")
                    if (!decoded.message.isNullOrBlank()) append("\n")
                }
                if (!decoded.message.isNullOrBlank()) append(decoded.message)
            }
            val notification = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Localizador - $sender")
                .setContentText(notifBody)
                .setStyle(NotificationCompat.BigTextStyle().bigText(notifBody))
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(notifBody.hashCode(), notification)
        }
    }
}
