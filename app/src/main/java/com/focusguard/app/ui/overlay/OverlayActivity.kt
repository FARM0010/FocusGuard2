package com.focusguard.app.ui.overlay

import android.content.Intent
import android.os.*
import android.view.WindowManager
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.focusguard.app.R
import com.focusguard.app.service.MonitorService
import com.focusguard.app.service.PomodoroService
import com.focusguard.app.util.Quotes

class OverlayActivity : AppCompatActivity() {

    private var countdown: CountDownTimer? = null
    private val handler = Handler(Looper.getMainLooper())

    companion object {
        const val EXTRA_TYPE = "type"
        const val EXTRA_BREAK_MS = "break_ms"
        const val TYPE_LOCK = "lock"
        const val TYPE_BREAK = "break"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // แสดงทับหน้าจอล็อค
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }

        // สั่นแจ้งเตือน
        vibrate()

        when (intent.getStringExtra(EXTRA_TYPE)) {
            TYPE_LOCK -> setupLockScreen()
            TYPE_BREAK -> setupBreakScreen(intent.getLongExtra(EXTRA_BREAK_MS, 600_000L))
            else -> finish()
        }
    }

    // ==================== หน้าจอล็อค ====================
    private fun setupLockScreen() {
        setContentView(R.layout.activity_overlay_lock)

        val tvMessage = findViewById<TextView>(R.id.tvLockMessage)
        val tvQuote = findViewById<TextView>(R.id.tvQuote)
        val tvTimer = findViewById<TextView>(R.id.tvLockTimer)
        val btnUnlock = findViewById<Button>(R.id.btnConfirmWork)

        tvMessage.text = "🔒 ยังไม่ถึงเวลาเล่น!\nกลับไปทำงานเดี๋ยวนี้"
        tvQuote.text = Quotes.randomWarning()

        // นับถอยหลัง 60 วิก่อนให้ปลดล็อคได้
        btnUnlock.isEnabled = false
        btnUnlock.text = "รอก่อน... (60)"

        countdown = object : CountDownTimer(60_000L, 1000) {
            override fun onTick(ms: Long) {
                val sec = ms / 1000
                tvTimer.text = "ล็อคอีก $sec วินาที"
                btnUnlock.text = "รอก่อน... ($sec)"
            }
            override fun onFinish() {
                tvTimer.text = ""
                btnUnlock.isEnabled = true
                btnUnlock.text = "✅ ฉันจะกลับไปทำงานแล้ว"
            }
        }.start()

        // สลับ quote ทุก 10 วิ
        scheduleQuoteRotation(tvQuote) { Quotes.randomWarning() }

        btnUnlock.setOnClickListener { unlock() }
    }

    // ==================== หน้าจอพักสมอง ====================
    private fun setupBreakScreen(breakMs: Long) {
        setContentView(R.layout.activity_overlay_break)

        val tvTimer = findViewById<TextView>(R.id.tvBreakTimer)
        val tvQuote = findViewById<TextView>(R.id.tvBreakQuote)
        val btnSkip = findViewById<Button>(R.id.btnSkipBreak)

        tvQuote.text = Quotes.randomBreak()

        // ปุ่ม Skip เปิดได้หลัง 5 นาที
        btnSkip.isEnabled = false
        btnSkip.text = "ต้องพักอย่างน้อย 5 นาที"

        handler.postDelayed({
            btnSkip.isEnabled = true
            btnSkip.text = "⏩ พักพอแล้ว กลับทำงาน"
        }, 5 * 60 * 1000L)

        countdown = object : CountDownTimer(breakMs, 1000) {
            override fun onTick(ms: Long) {
                val m = ms / 60000
                val s = (ms % 60000) / 1000
                tvTimer.text = String.format("%02d:%02d", m, s)
            }
            override fun onFinish() { finish() }
        }.start()

        scheduleQuoteRotation(tvQuote) { Quotes.randomBreak() }

        btnSkip.setOnClickListener {
            // บอก PomodoroService ให้เริ่ม focus รอบใหม่
            startService(Intent(this, PomodoroService::class.java).apply {
                action = PomodoroService.ACTION_SKIP_BREAK
            })
            finish()
        }
    }

    private fun unlock() {
        // บอก MonitorService ว่าปลดล็อคแล้ว
        startService(Intent(this, MonitorService::class.java).apply {
            action = MonitorService.ACTION_UNLOCK
        })
        finish()
    }

    private fun vibrate() {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(VIBRATOR_SERVICE) as Vibrator
        }
        vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400), -1))
    }

    private fun scheduleQuoteRotation(tv: TextView, provider: () -> String) {
        val r = object : Runnable {
            override fun run() {
                tv.text = provider()
                handler.postDelayed(this, 10_000)
            }
        }
        handler.postDelayed(r, 10_000)
    }

    // กด Back ไม่ได้!
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { /* ไม่ทำอะไร */ }

    override fun onDestroy() {
        super.onDestroy()
        countdown?.cancel()
        handler.removeCallbacksAndMessages(null)
        // แจ้ง MonitorService ว่า overlay ปิดแล้ว
        startService(Intent(this, MonitorService::class.java).apply {
            action = MonitorService.ACTION_OVERLAY_DISMISSED
        })
    }
}
