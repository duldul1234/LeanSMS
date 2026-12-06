package com.private.leansms

import android.content.Context
import android.provider.Telephony
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

class CleanupWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : Worker(appContext, workerParams) {

    override fun doWork(): Result {
        return try {
            purgeNow(applicationContext)
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {
        fun purgeNow(context: Context) {
            val now = System.currentTimeMillis()
            val cutoff24h = now - TimeUnit.HOURS.toMillis(24)
            val cutoff3d = now - TimeUnit.DAYS.toMillis(3)

            // 1. Delete unlocked OTPs older than 24 hours
            context.contentResolver.delete(
                Telephony.Sms.CONTENT_URI,
                "${Telephony.Sms.SUBJECT} = ? AND ${Telephony.Sms.DATE} < ? AND ${Telephony.Sms.LOCKED} = 0",
                arrayOf("OTP_TAG", cutoff24h.toString())
            )

            // 2. Delete all other unlocked SMS older than 3 days
            context.contentResolver.delete(
                Telephony.Sms.CONTENT_URI,
                "${Telephony.Sms.DATE} < ? AND ${Telephony.Sms.LOCKED} = 0",
                arrayOf(cutoff3d.toString())
            )
        }
    }
}