package com.private.leansms

import android.content.ContentValues
import android.os.Bundle
import android.provider.Telephony
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ThreadActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val threadId = intent.getLongExtra("thread_id", -1L)
        val address = intent.getStringExtra("address") ?: "Thread"

        // Mark thread read
        val readValues = ContentValues().apply { put(Telephony.Sms.READ, 1) }
        contentResolver.update(
            Telephony.Sms.CONTENT_URI,
            readValues,
            "${Telephony.Sms.THREAD_ID} = ?",
            arrayOf(threadId.toString())
        )

        val scroll = ScrollView(this)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 48, 32, 32)
        }

        val header = TextView(this).apply {
            text = address
            textSize = 20f
            setPadding(0, 0, 0, 24)
        }
        container.addView(header)

        val fmt = SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault())
        val cursor = contentResolver.query(
            Telephony.Sms.CONTENT_URI,
            arrayOf(Telephony.Sms.BODY, Telephony.Sms.DATE),
            "${Telephony.Sms.THREAD_ID} = ?",
            arrayOf(threadId.toString()),
            "${Telephony.Sms.DATE} ASC"
        )

        cursor?.use {
            val idxBody = it.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val idxDate = it.getColumnIndexOrThrow(Telephony.Sms.DATE)
            while (it.moveToNext()) {
                val msgView = TextView(this).apply {
                    text = "[${fmt.format(Date(it.getLong(idxDate)))}]\n${it.getString(idxBody)}\n"
                    textSize = 15f
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                }
                container.addView(msgView)
            }
        }

        scroll.addView(container)
        setContentView(scroll)
    }
}