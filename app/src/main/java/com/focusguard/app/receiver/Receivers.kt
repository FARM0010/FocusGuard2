package com.focusguard.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.focusguard.app.data.prefs.Prefs
import com.focusguard.app.service.MonitorService

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == "android.intent.action.QUICKBOOT_POWERON") {
            // เปิด service อัตโนมัติถ้าเคยเปิดไว้ก่อน reboot
            if (Prefs.get(ctx).monitorEnabled) {
                ctx.startForegroundService(Intent(ctx, MonitorService::class.java))
            }
        }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (Prefs.get(ctx).monitorEnabled) {
            ctx.startForegroundService(Intent(ctx, MonitorService::class.java))
        }
    }
}
