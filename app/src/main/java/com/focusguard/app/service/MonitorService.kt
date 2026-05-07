package com.focusguard.app.service

import android.app.*
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.*
import androidx.core.app.NotificationCompat
import com.focusguard.app.FocusGuardApp
import com.focusguard.app.R
import com.focusguard.app.data.db.AppDatabase
import com.focusguard.app.data.prefs.Prefs
import com.focusguard.app.ui.overlay.OverlayActivity
import com.focusguard.app.util.DateUtil
import com.focusguard.app.util.Quotes
import com.focusguard.app.util.shouldBlock
import kotlinx.coroutines.*

class MonitorService : Service() {

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var db: AppDatabase
    private lateinit var prefs: Prefs

    private var warningStartTime = 0L
    private var lastBlockedPkg = ""
    private var isOverlayShowing = false
    private var lastNotifTime = 0L
    private var lastDetectedPkg = ""
    private var lastQueryTime = 0L

    private val checkRunnable = object : Runnable {
        override fun run() {
            scope.launch { checkForegroundApp() }
            handler.postDelayed(this, CHECK_INTERVAL)
        }
    }

    companion object {
        const val CHECK_INTERVAL = 800L
        const val WARNING_DELAY = 60_000L
        const val NOTIF_COOLDOWN = 30_000L
        const val QUERY_CACHE_MS = 500L
        const val NOTIF_ID = 1001
        const val ACTION_UNLOCK = "ACTION_UNLOCK"
        const val ACTION_OVERLAY_DISMISSED = "ACTION_OVERLAY_DISMISSED"

        @Volatile var isRunning = false
    }

    override fun onCreate() {
        super.onCreate()
        db = AppDatabase.get(this)
        prefs = Prefs.get(this)
        isRunning = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_UNLOCK -> handleUnlock()
            ACTION_OVERLAY_DISMISSED -> isOverlayShowing = false
            else -> {
                startForeground(NOTIF_ID, buildStatusNotif("🛡️ FocusGuard กำลังทำงาน"))
                handler.post(checkRunnable)
            }
        }
        return START_STICKY
    }

    // กัน kill: ถ้าถูก swipe ออกจาก recents → restart ใน 500ms
    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val restart = Intent(applicationContext, MonitorService::class.java)
        val pi = PendingIntent.getService(
            applicationContext, 1, restart,
            PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
        )
        (getSystemService(ALARM_SERVICE) as AlarmManager)
            .set(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + 500, pi)
    }

    private suspend fun checkForegroundApp() {
        if (!hasUsageStatsPermission()) return
        val fg = getForegroundPackage() ?: return
        if (fg == packageName || fg.startsWith("com.android.") || fg.startsWith("android.")) return

        val schedules = db.scheduleDao().getActive()
        if (schedules.isEmpty()) return

        for (schedule in schedules) {
            if (!DateUtil.isNowInRange(
                    schedule.startHour, schedule.startMinute,
                    schedule.endHour, schedule.endMinute)) continue
            if (schedule.shouldBlock(fg)) {
                handleViolation(fg)
                return
            }
        }

        if (lastBlockedPkg.isNotEmpty() && fg != lastBlockedPkg) resetState()
    }

    private fun handleViolation(pkg: String) {
        val now = System.currentTimeMillis()
        if (warningStartTime == 0L || lastBlockedPkg != pkg) {
            warningStartTime = now
            lastBlockedPkg = pkg
        }
        val elapsed = now - warningStartTime
        when {
            elapsed < WARNING_DELAY -> {
                if (now - lastNotifTime > NOTIF_COOLDOWN) {
                    lastNotifTime = now
                    showWarningNotif(((WARNING_DELAY - elapsed) / 1000).toInt())
                    updateStatusNotif("⚠️ ตรวจพบแอปบันเทิง!")
                }
            }
            else -> {
                if (!isOverlayShowing) {
                    isOverlayShowing = true
                    scope.launch(Dispatchers.Main) { showLockScreen() }
                    scope.launch { db.dailyStatDao().addLock(DateUtil.today()) }
                    updateStatusNotif("🔒 หน้าจอถูกล็อค")
                }
            }
        }
    }

    private fun showLockScreen() {
        startActivity(Intent(this, OverlayActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(OverlayActivity.EXTRA_TYPE, OverlayActivity.TYPE_LOCK)
        })
    }

    private fun handleUnlock() { resetState(); updateStatusNotif("🛡️ FocusGuard กำลังทำงาน") }

    private fun resetState() {
        warningStartTime = 0L; lastBlockedPkg = ""
        isOverlayShowing = false; lastNotifTime = 0L
    }

    private fun getForegroundPackage(): String? {
        val now = System.currentTimeMillis()
        if (now - lastQueryTime < QUERY_CACHE_MS && lastDetectedPkg.isNotEmpty())
            return lastDetectedPkg
        lastQueryTime = now
        return try {
            val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 10_000, now)
            val pkg = stats?.maxByOrNull { it.lastTimeUsed }?.packageName ?: return null
            lastDetectedPkg = pkg; pkg
        } catch (e: Exception) { null }
    }

    private fun hasUsageStatsPermission(): Boolean = try {
        val ops = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
            android.os.Process.myUid(), packageName) == AppOpsManager.MODE_ALLOWED
    } catch (e: Exception) { false }

    private fun showWarningNotif(remainingSec: Int) {
        try {
            val notif = NotificationCompat.Builder(this, FocusGuardApp.CHANNEL_ALERT)
                .setSmallIcon(R.drawable.ic_warning)
                .setContentTitle("⚠️ ตรวจพบแอปบันเทิง!")
                .setContentText("${Quotes.randomWarning()} (จะล็อคใน ${remainingSec}วิ)")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setVibrate(longArrayOf(0, 400, 200, 400))
                .build()
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(1002, notif)
        } catch (e: Exception) {}
    }

    private fun buildStatusNotif(text: String): Notification {
        val pi = PendingIntent.getActivity(this, 0,
            packageManager.getLaunchIntentForPackage(packageName),
            PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, FocusGuardApp.CHANNEL_MONITOR)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle("FocusGuard")
            .setContentText(text)
            .setContentIntent(pi)
            .setOngoing(true)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun updateStatusNotif(text: String) {
        try {
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
                .notify(NOTIF_ID, buildStatusNotif(text))
        } catch (e: Exception) {}
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(checkRunnable)
        scope.cancel()
        isRunning = false
    }

    override fun onBind(intent: Intent?) = null
}
