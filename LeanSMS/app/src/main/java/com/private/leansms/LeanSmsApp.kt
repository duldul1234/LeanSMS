package com.private.leansms

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

class LeanSmsApp : Application() {

    companion object {
        const val CHANNEL_ALERTS = "lean_sms_alerts"
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        scheduleDailyCleanup()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ALERTS,
            "OTPs & Unmuted Senders",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts only for detected OTPs and manually unmuted threads"
            enableVibration(true)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun scheduleDailyCleanup() {
        val constraints = Constraints.Builder()
            .setRequiresDeviceIdle(true)
            .build()

        val request = PeriodicWorkRequestBuilder<CleanupWorker>(24, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "sms_auto_purge",
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}