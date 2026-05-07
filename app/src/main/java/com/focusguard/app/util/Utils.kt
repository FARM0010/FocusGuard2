package com.focusguard.app.util

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.focusguard.app.data.model.AppInfo
import com.focusguard.app.data.model.LockMode
import com.focusguard.app.data.model.Schedule
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.text.SimpleDateFormat
import java.util.*

// ============================================================
// Quotes
// ============================================================
object Quotes {
    val warning = listOf(
        "🚫 ยังไม่ถึงเวลาเล่นนะ กลับไปทำงานก่อน!",
        "😤 YouTube รอได้ แต่ความฝันรอไม่ได้ตลอดไป",
        "⚡ อนาคตของคุณสร้างจากสิ่งที่ทำตอนนี้ ไม่ใช่สิ่งที่ดูใน TikTok",
        "🔥 อีกนิดเดียวจะเสร็จแล้ว อย่าหยุดตอนนี้!",
        "💀 โค้ดไม่เขียนเอง กลับไปทำก่อน"
    )

    val encourage = listOf(
        "💪 เหนื่อยก็พักได้ แต่อย่าล้มเลิกนะ",
        "🚀 ทุกนาทีที่โฟกัส = ก้าวหนึ่งสู่เป้าหมาย",
        "🎯 คนเก่งไม่ได้เกิดมาเก่ง แต่ฝึกทุกวัน เหมือนที่คุณทำอยู่",
        "⭐ จำความรู้สึกตอนเขียนโค้ดสำเร็จได้ไหม? ก้าวผ่านตรงนี้ไปให้ได้!",
        "🏆 วันนี้ทำได้ดีมาก อีกนิดเดียวก็จะได้พักแล้ว!",
        "🔥 อีกไม่นาน แอปของคุณจะสำเร็จแน่นอน!"
    )

    val breakTime = listOf(
        "☕ ลุกขึ้น ยืดเส้น ดื่มน้ำ พักสายตา!",
        "🌿 พักสมองแป๊บนึง ดีกว่าฝืนจนหัวระเบิด",
        "💧 ดื่มน้ำด้วยนะ ร่างกายต้องการน้ำ!",
        "👁️ พักสายตาจากหน้าจอ มองไกลๆ 20 วินาที"
    )

    fun randomWarning() = warning.random()
    fun randomEncourage() = encourage.random()
    fun randomBreak() = breakTime.random()
}

// ============================================================
// Permission Helper
// ============================================================
object PermHelper {
    fun hasUsageStats(ctx: Context): Boolean {
        val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = ops.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            android.os.Process.myUid(), ctx.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun hasOverlay(ctx: Context) = Settings.canDrawOverlays(ctx)

    fun isBatteryOptimized(ctx: Context): Boolean {
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        return !pm.isIgnoringBatteryOptimizations(ctx.packageName)
    }

    fun openUsageStats(ctx: Context) =
        ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))

    fun openOverlay(ctx: Context) = ctx.startActivity(
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${ctx.packageName}"))
    )

    fun openBatteryOptimization(ctx: Context) = ctx.startActivity(
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${ctx.packageName}"))
    )

    // Xiaomi: เปิดหน้า AutoStart settings
    fun openXiaomiAutoStart(ctx: Context) {
        try {
            val intent = Intent().apply {
                component = android.content.ComponentName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity"
                )
            }
            ctx.startActivity(intent)
        } catch (e: Exception) {
            // fallback ถ้าเปิดไม่ได้
            ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${ctx.packageName}")))
        }
    }

    fun allGranted(ctx: Context) = hasUsageStats(ctx) && hasOverlay(ctx)
}

// ============================================================
// Date Utils
// ============================================================
object DateUtil {
    private val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

    fun today(): String = fmt.format(Date())

    fun formatHHMM(hour: Int, min: Int) = String.format("%02d:%02d", hour, min)

    fun isNowInRange(startH: Int, startM: Int, endH: Int, endM: Int): Boolean {
        val cal = Calendar.getInstance()
        val now = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val start = startH * 60 + startM
        val end = endH * 60 + endM
        return if (end > start) now in start..end
        else now >= start || now <= end // ข้ามเที่ยงคืน
    }
}

// ============================================================
// App List Helper
// ============================================================
object AppListHelper {
    // แอประบบที่ไม่ควรแสดงในรายการ
    private val systemPackagePrefixes = listOf(
        "com.android.", "android.", "com.google.android.gms",
        "com.google.android.gsf", "com.miui.home", "com.miui.securitycenter",
        "com.focusguard.app"
    )

    fun getInstalledApps(ctx: Context): List<AppInfo> {
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        return pm.queryIntentActivities(intent, 0)
            .filter { ri ->
                val pkg = ri.activityInfo.packageName
                systemPackagePrefixes.none { pkg.startsWith(it) }
            }
            .map { ri ->
                AppInfo(
                    packageName = ri.activityInfo.packageName,
                    appName = ri.loadLabel(pm).toString(),
                    icon = ri.loadIcon(pm)
                )
            }
            .sortedBy { it.appName }
    }
}

// ============================================================
// JSON helper สำหรับ selected apps
// ============================================================
object JsonUtil {
    private val gson = Gson()

    fun toJson(list: List<String>): String = gson.toJson(list)

    fun fromJson(json: String): List<String> = try {
        gson.fromJson(json, object : TypeToken<List<String>>() {}.type)
    } catch (e: Exception) { emptyList() }
}

// ============================================================
// Schedule checker - เช็กว่าแอปนี้ควรถูกบล็อคไหม
// ============================================================
fun Schedule.shouldBlock(packageName: String): Boolean {
    val selected = JsonUtil.fromJson(selectedApps)
    return when (lockMode) {
        LockMode.BLACKLIST -> selected.contains(packageName)
        LockMode.WHITELIST -> !selected.contains(packageName)
    }
}
