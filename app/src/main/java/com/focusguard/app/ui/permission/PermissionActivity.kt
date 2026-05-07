package com.focusguard.app.ui.permission

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.focusguard.app.R
import com.focusguard.app.ui.main.MainActivity
import com.focusguard.app.util.PermHelper

class PermissionActivity : AppCompatActivity() {

    // Steps: 0=Overlay, 1=UsageStats, 2=Notification, 3=Battery, 4=Done
    private var currentStep = 0

    private lateinit var tvStepTitle: TextView
    private lateinit var tvStepDesc: TextView
    private lateinit var tvStepIcon: TextView
    private lateinit var tvStepCount: TextView
    private lateinit var btnGrant: Button
    private lateinit var btnSkip: TextView
    private lateinit var progressBar: ProgressBar

    private val notifLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { nextStep() }

    data class Step(
        val icon: String,
        val title: String,
        val desc: String,
        val canSkip: Boolean = false
    )

    private val steps = listOf(
        Step("🪟", "แสดงทับหน้าจอ", "จำเป็นสำหรับการล็อคหน้าจอทับแอปอื่น\n\n→ กด FocusGuard → เปิดสวิตช์"),
        Step("📊", "ดูสถิติการใช้แอป", "จำเป็นสำหรับตรวจจับว่าคุณเปิดแอปอะไร\n\n→ กด FocusGuard → เปิดสวิตช์"),
        Step("🔔", "รับการแจ้งเตือน", "สำหรับเตือนเมื่อคุณเปิดแอปบันเทิง\n\n(จำเป็นสำหรับ Android 13+)", canSkip = true),
        Step("🔋", "ปิดประหยัดแบต", "สำคัญมากสำหรับ POCO! ถ้าไม่ปิด แอปจะโดน kill\n\n→ กด OK เพื่อยืนยัน", canSkip = true)
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_permission)

        tvStepTitle = findViewById(R.id.tvPermTitle)
        tvStepDesc = findViewById(R.id.tvPermDesc)
        tvStepIcon = findViewById(R.id.tvPermIcon)
        tvStepCount = findViewById(R.id.tvStepCount)
        btnGrant = findViewById(R.id.btnGrant)
        btnSkip = findViewById(R.id.tvSkip)
        progressBar = findViewById(R.id.permProgress)

        progressBar.max = steps.size

        // ข้ามไปหน้าหลักถ้าครบแล้ว
        if (allPermissionsGranted()) {
            goToMain()
            return
        }

        showCurrentStep()
    }

    override fun onResume() {
        super.onResume()
        // หลังกลับจาก Settings ตรวจสอบว่า step ปัจจุบันได้รับสิทธิ์แล้วหรือยัง
        if (isCurrentStepGranted()) nextStep()
    }

    private fun showCurrentStep() {
        if (currentStep >= steps.size) { goToMain(); return }

        val step = steps[currentStep]
        tvStepIcon.text = step.icon
        tvStepTitle.text = step.title
        tvStepDesc.text = step.desc
        tvStepCount.text = "ขั้นตอน ${currentStep + 1} จาก ${steps.size}"
        progressBar.progress = currentStep + 1

        btnSkip.visibility = if (step.canSkip) View.VISIBLE else View.GONE

        btnGrant.setOnClickListener { requestCurrentStep() }
        btnSkip.setOnClickListener { nextStep() }

        // ถ้าสิทธิ์นี้ได้รับแล้ว ข้ามเลย
        if (isCurrentStepGranted()) nextStep()
    }

    private fun requestCurrentStep() {
        when (currentStep) {
            0 -> PermHelper.openOverlay(this)
            1 -> PermHelper.openUsageStats(this)
            2 -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    nextStep()
                }
            }
            3 -> PermHelper.openBatteryOptimization(this)
        }
    }

    private fun isCurrentStepGranted(): Boolean = when (currentStep) {
        0 -> PermHelper.hasOverlay(this)
        1 -> PermHelper.hasUsageStats(this)
        2 -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
        } else true
        3 -> !PermHelper.isBatteryOptimized(this)
        else -> true
    }

    private fun nextStep() {
        currentStep++
        if (currentStep >= steps.size) goToMain()
        else showCurrentStep()
    }

    private fun allPermissionsGranted() =
        PermHelper.hasOverlay(this) && PermHelper.hasUsageStats(this)

    private fun goToMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
