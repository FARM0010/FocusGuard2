package com.focusguard.app.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "schedules")
data class Schedule(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val label: String,
    val startHour: Int,
    val startMinute: Int,
    val endHour: Int,
    val endMinute: Int,
    val isEnabled: Boolean = true,
    val lockMode: LockMode = LockMode.BLACKLIST,
    // BLACKLIST: บล็อคเฉพาะแอปที่เลือก
    // WHITELIST: บล็อคทุกแอปยกเว้นที่เลือก
    val selectedApps: String = "[]" // JSON array of package names
)

enum class LockMode { BLACKLIST, WHITELIST }

@Entity(tableName = "daily_stats")
data class DailyStat(
    @PrimaryKey val date: String,
    val focusMinutes: Int = 0,
    val lockCount: Int = 0,
    val breakCount: Int = 0
)

// ใช้แค่ใน UI ไม่ได้เก็บใน DB
data class AppInfo(
    val packageName: String,
    val appName: String,
    val icon: android.graphics.drawable.Drawable?,
    var isSelected: Boolean = false
)
