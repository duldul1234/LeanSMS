package com.private.leansms

import android.Manifest
import android.app.role.RoleManager
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.Telephony
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SmsThread(
    val threadId: Long,
    val address: String,
    val snippet: String,
    val date: Long,
    val isLocked: Boolean
)

class MainActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var statusBanner: TextView
    private lateinit var prefs: Prefs
    private val threads = mutableListOf<SmsThread>()

    private val roleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { loadThreads() }

    private val permLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { requestDefaultSmsRole() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#121212"))
            setPadding(36, 96, 36, 24)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 24)
        }

        val title = TextView(this).apply {
            text = "LeanSMS"
            textSize = 22f
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val purgeBtn = Button(this).apply {
            text = "Purge Old"
            setOnClickListener {
                CleanupWorker.purgeNow(this@MainActivity)
                loadThreads()
                Toast.makeText(this@MainActivity, "Purged expired OTPs (24h) & SMS (3d)", Toast.LENGTH_SHORT).show()
            }
        }

        header.addView(title)
        header.addView(purgeBtn)
        root.addView(header)

        statusBanner = TextView(this).apply {
            text = "Loading messages..."
            textSize = 14f
            setTextColor(Color.LTGRAY)
            setPadding(0, 16, 0, 16)
        }
        root.addView(statusBanner)

        recyclerView = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            addItemDecoration(DividerItemDecoration(this@MainActivity, DividerItemDecoration.VERTICAL))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        root.addView(recyclerView)
        setContentView(root)

        checkPermissionsAndRole()
    }

    override fun onResume() {
        super.onResume()
        if (hasSmsPermissions()) {
            loadThreads()
        } else {
            statusBanner.text = "SMS permission missing. Enable in Settings > Apps > LeanSMS > Permissions."
        }
    }

    private fun hasSmsPermissions(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
    }

    private fun checkPermissionsAndRole() {
        val needed = mutableListOf(
            Manifest.permission.READ_SMS,
            Manifest.permission.RECEIVE_SMS,
            Manifest.permission.SEND_SMS
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permLauncher.launch(needed.toTypedArray())
    }

    private fun requestDefaultSmsRole() {
        val roleManager = getSystemService(RoleManager::class.java)
        if (roleManager.isRoleAvailable(RoleManager.ROLE_SMS) &&
            !roleManager.isRoleHeld(RoleManager.ROLE_SMS)
        ) {
            roleLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_SMS))
        } else {
            loadThreads()
        }
    }

    private fun loadThreads() {
        threads.clear()
        try {
            val seenThreads = HashSet<Long>()
            val cursor = contentResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(
                    Telephony.Sms.THREAD_ID,
                    Telephony.Sms.ADDRESS,
                    Telephony.Sms.BODY,
                    Telephony.Sms.DATE,
                    Telephony.Sms.LOCKED
                ),
                null,
                null,
                "${Telephony.Sms.DATE} DESC"
            )

            cursor?.use {
                val idxThread = it.getColumnIndexOrThrow(Telephony.Sms.THREAD_ID)
                val idxAddr = it.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
                val idxBody = it.getColumnIndexOrThrow(Telephony.Sms.BODY)
                val idxDate = it.getColumnIndexOrThrow(Telephony.Sms.DATE)
                val idxLocked = it.getColumnIndexOrThrow(Telephony.Sms.LOCKED)

                while (it.moveToNext()) {
                    val tId = it.getLong(idxThread)
                    if (seenThreads.add(tId)) {
                        threads.add(
                            SmsThread(
                                threadId = tId,
                                address = it.getString(idxAddr) ?: "Unknown",
                                snippet = it.getString(idxBody) ?: "",
                                date = it.getLong(idxDate),
                                isLocked = it.getInt(idxLocked) == 1
                            )
                        )
                    }
                }
            }
            statusBanner.text = if (threads.isEmpty()) "Inbox empty (0 threads)" else "${threads.size} threads"
        } catch (e: Exception) {
            statusBanner.text = "Error reading SMS: ${e.message}"
        }
        recyclerView.adapter = ThreadAdapter()
    }

    private fun deleteThread(threadId: Long) {
        contentResolver.delete(
            Telephony.Sms.CONTENT_URI,
            "${Telephony.Sms.THREAD_ID} = ?",
            arrayOf(threadId.toString())
        )
        loadThreads()
    }

    private fun toggleThreadLock(thread: SmsThread) {
        val newLockState = if (thread.isLocked) 0 else 1
        val values = ContentValues().apply { put(Telephony.Sms.LOCKED, newLockState) }
        contentResolver.update(
            Telephony.Sms.CONTENT_URI,
            values,
            "${Telephony.Sms.THREAD_ID} = ?",
            arrayOf(thread.threadId.toString())
        )
        loadThreads()
    }

    inner class ThreadAdapter : RecyclerView.Adapter<ThreadAdapter.VH>() {
        private val fmt = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())

        inner class VH(val container: LinearLayout) : RecyclerView.ViewHolder(container) {
            val senderTxt = TextView(container.context).apply {
                textSize = 16f
                setTextColor(Color.WHITE)
            }
            val bodyTxt = TextView(container.context).apply {
                textSize = 13f
                maxLines = 2
                setTextColor(Color.LTGRAY)
            }
            val muteBtn = Button(container.context)
            val lockBtn = Button(container.context)
            val delBtn = Button(container.context).apply { text = "Del" }

            init {
                container.orientation = LinearLayout.VERTICAL
                container.setPadding(8, 20, 8, 20)
                container.addView(senderTxt)
                container.addView(bodyTxt)

                val actions = LinearLayout(container.context).apply {
                    orientation = LinearLayout.HORIZONTAL
                }
                actions.addView(muteBtn)
                actions.addView(lockBtn)
                actions.addView(delBtn)
                container.addView(actions)
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            return VH(LinearLayout(parent.context))
        }

        override fun getItemCount(): Int = threads.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = threads[position]
            val unmuted = prefs.isSenderUnmuted(item.address)

            holder.senderTxt.text = "${item.address}  •  ${fmt.format(Date(item.date))}"
            holder.bodyTxt.text = item.snippet

            holder.muteBtn.text = if (unmuted) "Alerts: ON" else "Muted"
            holder.muteBtn.setOnClickListener {
                prefs.toggleSenderMute(item.address)
                notifyItemChanged(position)
            }

            holder.lockBtn.text = if (item.isLocked) "Locked" else "Keep"
            holder.lockBtn.setOnClickListener { toggleThreadLock(item) }

            holder.delBtn.setOnClickListener { deleteThread(item.threadId) }

            holder.container.setOnClickListener {
                startActivity(
                    Intent(this@MainActivity, ThreadActivity::class.java).apply {
                        putExtra("thread_id", item.threadId)
                        putExtra("address", item.address)
                    }
                )
            }
        }
    }
}
