package com.private.leansms

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import androidx.core.app.NotificationCompat

class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        // Reassemble multi-part SMS into a single message
        val sender = messages[0].displayOriginatingAddress ?: "Unknown"
        val fullBody = messages.joinToString(separator = "") { it.displayMessageBody ?: "" }
        val timestamp = messages[0].timestampMillis

        val otpCode = OtpParser.extractOtp(fullBody)
        val isUnmuted = Prefs(context).isSenderUnmuted(sender)

        // 1. Insert into Android's native SMS Inbox
        val values = ContentValues().apply {
            put(Telephony.Sms.ADDRESS, sender)
            put(Telephony.Sms.BODY, fullBody)
            put(Telephony.Sms.DATE, timestamp)
            put(Telephony.Sms.READ, 0)
            put(Telephony.Sms.SEEN, 0)
            // Tag OTPs via SUBJECT column internally so CleanupWorker purges them at 24h
            if (otpCode != null) {
                put(Telephony.Sms.SUBJECT, "OTP_TAG")
            }
        }
        context.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values)

        // 2. Preset A Rule: Silent by default unless OTP or manually unmuted
        if (otpCode == null && !isUnmuted) return

        // 3. Auto-copy OTP to clipboard
        if (otpCode != null) {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("OTP", otpCode))
        }

        // 4. Show minimal notification
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            sender.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (otpCode != null) "OTP Copied: $otpCode ($sender)" else sender
        val notification = NotificationCompat.Builder(context, LeanSmsApp.CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle(title)
            .setContentText(fullBody)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(System.currentTimeMillis().toInt(), notification)
    }
}