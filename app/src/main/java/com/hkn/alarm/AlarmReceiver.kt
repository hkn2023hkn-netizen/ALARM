package com.hkn.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val key = intent.getStringExtra("key") ?: return
        val at = intent.getLongExtra("at", System.currentTimeMillis())
        val s = Intent(c, RingService::class.java)
        s.action = RingService.ACT_START
        s.putExtra("kind", intent.getStringExtra("kind") ?: Scheduler.KIND_BUZZ)
        s.putExtra("label", intent.getStringExtra("label") ?: "Alarm")
        s.putExtra("snooze", intent.getIntExtra("snooze", 0))
        try { c.startForegroundService(s) } catch (_: Exception) {}
        Scheduler.onFired(c, key, at)
    }
}
