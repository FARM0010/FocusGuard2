package com.focusguard.app.data.prefs

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.getSharedPreferences("focusguard_prefs", Context.MODE_PRIVATE)

    // Monitor เปิดอยู่ไหม
    var monitorEnabled: Boolean
        get() = sp.getBoolean("monitor_enabled", false)
        set(v) = sp.edit { putBoolean("monitor_enabled", v) }

    // Pomodoro เปิดอยู่ไหม
    var pomodoroEnabled: Boolean
        get() = sp.getBoolean("pomodoro_enabled", false)
        set(v) = sp.edit { putBoolean("pomodoro_enabled", v) }

    // รหัสผ่านฉุกเฉิน (optional)
    var emergencyPin: String
        get() = sp.getString("pin", "") ?: ""
        set(v) = sp.edit { putString("pin", v) }

    // เป้าหมายโฟกัสต่อวัน (นาที)
    var dailyGoalMinutes: Int
        get() = sp.getInt("daily_goal", 180)
        set(v) = sp.edit { putInt("daily_goal", v) }

    // ขอสิทธิ์ครบแล้วหรือยัง
    var permissionsGranted: Boolean
        get() = sp.getBoolean("perms_granted", false)
        set(v) = sp.edit { putBoolean("perms_granted", v) }

    companion object {
        @Volatile private var instance: Prefs? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            Prefs(context.applicationContext).also { instance = it }
        }
    }
}
