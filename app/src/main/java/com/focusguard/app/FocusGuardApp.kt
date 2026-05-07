package com.focusguard.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager

class FocusGuardApp : Application() {

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        val manager = getSystemService(NotificationManager::class.java)

        // Channel สำหรับ Monitor Service
        NotificationChannel(
            CHANNEL_MONITOR, "การเฝ้าระวัง", NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "แสดงสถานะการทำงานของ FocusGuard"
            setShowBadge(false)
        }.also { manager.createNotificationChannel(it) }

        // Channel สำหรับ Pomodoro
        NotificationChannel(
            CHANNEL_POMODORO, "Pomodoro Timer", NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "แสดงเวลา Pomodoro"
            setShowBadge(false)
        }.also { manager.createNotificationChannel(it) }

        // Channel สำหรับ Alert (เตือน)
        NotificationChannel(
            CHANNEL_ALERT, "แจ้งเตือน", NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "แจ้งเตือนเมื่อเปิดแอปบันเทิง"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 400, 200, 400)
        }.also { manager.createNotificationChannel(it) }
    }

    companion object {
        const val CHANNEL_MONITOR = "ch_monitor"
        const val CHANNEL_POMODORO = "ch_pomodoro"
        const val CHANNEL_ALERT = "ch_alert"
    }
}
