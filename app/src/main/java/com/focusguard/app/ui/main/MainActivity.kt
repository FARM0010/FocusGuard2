package com.focusguard.app.ui.main

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.focusguard.app.R
import com.focusguard.app.data.db.AppDatabase
import com.focusguard.app.data.model.DailyStat
import com.focusguard.app.data.prefs.Prefs
import com.focusguard.app.service.MonitorService
import com.focusguard.app.service.PomodoroService
import com.focusguard.app.ui.schedule.ScheduleActivity
import com.focusguard.app.ui.stats.StatsActivity
import com.focusguard.app.util.DateUtil
import com.focusguard.app.util.PermHelper
import com.focusguard.app.util.Quotes
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var db: AppDatabase
    private lateinit var prefs: Prefs
    private val handler = Handler(Looper.getMainLooper())

    // Views
    private lateinit var tvStatus: TextView
    private lateinit var tvQuote: TextView
    private lateinit var progressToday: ProgressBar
    private lateinit var tvProgressLabel: TextView
    private lateinit var btnMonitor: Button
    private lateinit var btnPomodoro: Button
    private lateinit var cardPermission: View
    private lateinit var tvPermText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        db = AppDatabase.get(this)
        prefs = Prefs.get(this)

        bindViews()
        setupButtons()
        observeStats()
        rotateQuote()
        requestNotificationPermission()
    }

    override fun onResume() {
        super.onResume()
        checkPermissions()
        updateButtonStates()
        ensureTodayStatExists()
    }

    private fun bindViews() {
        tvStatus = findViewById(R.id.tvStatus)
        tvQuote = findViewById(R.id.tvQuote)
        progressToday = findViewById(R.id.progressToday)
        tvProgressLabel = findViewById(R.id.tvProgressLabel)
        btnMonitor = findViewById(R.id.btnMonitor)
        btnPomodoro = findViewById(R.id.btnPomodoro)
        cardPermission = findViewById(R.id.cardPermission)
        tvPermText = findViewById(R.id.tvPermText)
    }

    private fun setupButtons() {
        btnMonitor.setOnClickListener { toggleMonitor() }
        btnPomodoro.setOnClickListener { togglePomodoro() }

        findViewById<Button>(R.id.btnSchedule).setOnClickListener {
            startActivity(Intent(this, ScheduleActivity::class.java))
        }
        findViewById<Button>(R.id.btnStats).setOnClickListener {
            startActivity(Intent(this, StatsActivity::class.java))
        }
        findViewById<Button>(R.id.btnGrantPerms).setOnClickListener {
            requestPermissions()
        }

        // Xiaomi: ปุ่มพิเศษตั้งค่า AutoStart
        findViewById<Button>(R.id.btnXiaomiSetup).setOnClickListener {
            showXiaomiSetupDialog()
        }
    }

    private fun checkPermissions() {
        val hasUsage = PermHelper.hasUsageStats(this)
        val hasOverlay = PermHelper.hasOverlay(this)
        val isBattOk = !PermHelper.isBatteryOptimized(this)

        if (!hasUsage || !hasOverlay) {
            cardPermission.visibility = View.VISIBLE
            tvPermText.text = buildString {
                append("⚠️ ต้องการสิทธิ์เพิ่มเติม:\n")
                if (!hasUsage) append("• ดูสถิติการใช้แอป\n")
                if (!hasOverlay) append("• แสดงทับหน้าจออื่น\n")
                if (!isBattOk) append("• ปิดประหยัดแบต (สำคัญสำหรับ Xiaomi)")
            }
        } else {
            cardPermission.visibility = View.GONE
        }
    }

    private fun requestPermissions() {
        when {
            !PermHelper.hasUsageStats(this) -> PermHelper.openUsageStats(this)
            !PermHelper.hasOverlay(this) -> PermHelper.openOverlay(this)
            PermHelper.isBatteryOptimized(this) -> PermHelper.openBatteryOptimization(this)
        }
    }

    private fun showXiaomiSetupDialog() {
        AlertDialog.Builder(this)
            .setTitle("⚙️ ตั้งค่า POCO / Xiaomi")
            .setMessage(
                "เพื่อให้ FocusGuard ทำงานได้อย่างสมบูรณ์บน POCO M8 Pro:\n\n" +
                "1. เปิด AutoStart ให้ FocusGuard\n" +
                "2. ตั้งค่าแบตเตอรี่เป็น \"ไม่จำกัด\"\n" +
                "3. ล็อคแอปไว้ใน Recent Apps (กด Recent → กดค้างที่ FocusGuard → ล็อค)\n\n" +
                "กด OK เพื่อไปหน้า AutoStart"
            )
            .setPositiveButton("ไปตั้งค่า AutoStart") { _, _ ->
                PermHelper.openXiaomiAutoStart(this)
            }
            .setNeutralButton("ไปตั้งค่าแบต") { _, _ ->
                PermHelper.openBatteryOptimization(this)
            }
            .setNegativeButton("ปิด", null)
            .show()
    }

    private fun toggleMonitor() {
        if (MonitorService.isRunning) {
            stopService(Intent(this, MonitorService::class.java))
            prefs.monitorEnabled = false
        } else {
            if (!PermHelper.allGranted(this)) {
                Toast.makeText(this, "กรุณาให้สิทธิ์ก่อนนะครับ", Toast.LENGTH_SHORT).show()
                return
            }
            startForegroundService(Intent(this, MonitorService::class.java))
            prefs.monitorEnabled = true
        }
        updateButtonStates()
    }

    private fun togglePomodoro() {
        if (PomodoroService.isRunning) {
            stopService(Intent(this, PomodoroService::class.java))
            prefs.pomodoroEnabled = false
        } else {
            startForegroundService(Intent(this, PomodoroService::class.java).apply {
                action = PomodoroService.ACTION_START
            })
            prefs.pomodoroEnabled = true
        }
        updateButtonStates()
    }

    private fun updateButtonStates() {
        if (MonitorService.isRunning) {
            btnMonitor.text = "⛔ ปิดการเฝ้าระวัง"
            btnMonitor.setBackgroundColor(getColor(R.color.red))
            tvStatus.text = "🛡️ กำลังเฝ้าระวังอยู่"
        } else {
            btnMonitor.text = "🛡️ เปิดการเฝ้าระวัง"
            btnMonitor.setBackgroundColor(getColor(R.color.green))
            tvStatus.text = "😴 หยุดพัก"
        }

        if (PomodoroService.isRunning) {
            btnPomodoro.text = "⏹️ หยุด Pomodoro"
        } else {
            btnPomodoro.text = "⏱️ เริ่ม Pomodoro (50/10)"
        }
    }

    private fun observeStats() {
        lifecycleScope.launch {
            db.dailyStatDao().getLast14Days().collectLatest { stats ->
                val today = stats.firstOrNull { it.date == DateUtil.today() }
                updateProgress(today)
            }
        }
    }

    private fun updateProgress(stat: DailyStat?) {
        val focused = stat?.focusMinutes ?: 0
        val goal = prefs.dailyGoalMinutes
        val pct = ((focused.toFloat() / goal) * 100).toInt().coerceAtMost(100)
        progressToday.progress = pct
        val h = focused / 60; val m = focused % 60
        tvProgressLabel.text = "วันนี้: ${h}ชม.${m}นาที / เป้า ${goal/60}ชม. ($pct%)"
    }

    private fun ensureTodayStatExists() {
        lifecycleScope.launch {
            db.dailyStatDao().insertIfNotExists(
                com.focusguard.app.data.model.DailyStat(date = DateUtil.today())
            )
        }
    }

    private fun rotateQuote() {
        tvQuote.text = Quotes.randomEncourage()
        handler.postDelayed({ rotateQuote() }, 30_000)
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 100)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
    }
}
