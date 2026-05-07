package com.focusguard.app.service

import android.app.*
import android.content.Intent
import android.os.*
import androidx.core.app.NotificationCompat
import com.focusguard.app.FocusGuardApp
import com.focusguard.app.R
import com.focusguard.app.data.db.AppDatabase
import com.focusguard.app.ui.overlay.OverlayActivity
import com.focusguard.app.util.DateUtil
import kotlinx.coroutines.*

class PomodoroService : Service() {

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var timer: CountDownTimer? = null
    private lateinit var db: AppDatabase

    private var isFocus = true
    private var sessionCount = 0

    companion object {
        const val NOTIF_ID = 2001
        const val FOCUS_MS = 50 * 60 * 1000L
        const val BREAK_MS = 10 * 60 * 1000L

        const val ACTION_START = "START"
        const val ACTION_STOP = "STOP"
        const val ACTION_SKIP_BREAK = "SKIP_BREAK"

        @Volatile var isRunning = false
        @Volatile var remainingMs = 0L
        @Volatile var isFocusSession = true
    }

    override fun onCreate() {
        super.onCreate()
        db = AppDatabase.get(this)
        isRunning = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> { startFocus() }
            ACTION_STOP -> { stopSelf() }
            ACTION_SKIP_BREAK -> { startFocus() }
        }
        return START_STICKY
    }

    private fun startFocus() {
        timer?.cancel()
        isFocus = true
        isFocusSession = true
        sessionCount++

        startForeground(NOTIF_ID, buildNotif("🎯 โฟกัส: 50:00"))

        timer = object : CountDownTimer(FOCUS_MS, 1000) {
            override fun onTick(ms: Long) {
                remainingMs = ms
                updateNotif("🎯 โฟกัส: ${formatTime(ms)}")
            }
            override fun onFinish() {
                // บันทึกสถิติ
                scope.launch { db.dailyStatDao().addFocusMinutes(DateUtil.today(), 50) }
                startBreak()
            }
        }.start()
    }

    private fun startBreak() {
        timer?.cancel()
        isFocus = false
        isFocusSession = false

        // แสดงหน้าบังคับพัก
        startActivity(Intent(this, OverlayActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(OverlayActivity.EXTRA_TYPE, OverlayActivity.TYPE_BREAK)
            putExtra(OverlayActivity.EXTRA_BREAK_MS, BREAK_MS)
        })

        scope.launch { db.dailyStatDao().addBreak(DateUtil.today()) }

        timer = object : CountDownTimer(BREAK_MS, 1000) {
            override fun onTick(ms: Long) {
                remainingMs = ms
                updateNotif("☕ พัก: ${formatTime(ms)}")
            }
            override fun onFinish() { startFocus() }
        }.start()
    }

    private fun buildNotif(text: String): Notification {
        val stopIntent = PendingIntent.getService(
            this, 0,
            Intent(this, PomodoroService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, FocusGuardApp.CHANNEL_POMODORO)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle("Pomodoro")
            .setContentText(text)
            .addAction(R.drawable.ic_stop, "หยุด", stopIntent)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    private fun updateNotif(text: String) {
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
            .notify(NOTIF_ID, buildNotif(text))
    }

    private fun formatTime(ms: Long): String {
        val m = ms / 60000
        val s = (ms % 60000) / 1000
        return String.format("%02d:%02d", m, s)
    }

    override fun onDestroy() {
        super.onDestroy()
        timer?.cancel()
        scope.cancel()
        isRunning = false
    }

    override fun onBind(intent: Intent?) = null
}
