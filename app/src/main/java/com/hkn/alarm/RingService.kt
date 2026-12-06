package com.hkn.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import java.lang.ref.WeakReference

data class RingInfo(val kind: String, val label: String, val snooze: Int, val start: Long)

class RingService : Service() {
    companion object {
        const val ACT_START = "start"
        const val ACT_SNOOZE = "snooze"
        const val ACT_STOP = "stop"
        const val CH = "ring_channel"
        @Volatile var current: RingInfo? = null
        var activity: WeakReference<RingActivity>? = null

        fun send(c: Context, act: String) {
            val i = Intent(c, RingService::class.java); i.action = act
            c.startService(i)
        }
    }

    private var player: MediaPlayer? = null
    private var wake: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())
    private val autoStop = Runnable { stopRing() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACT_START -> {
                val info = RingInfo(
                    intent.getStringExtra("kind") ?: Scheduler.KIND_BUZZ,
                    intent.getStringExtra("label") ?: "Alarm",
                    intent.getIntExtra("snooze", 0),
                    System.currentTimeMillis()
                )
                startRing(info)
            }
            ACT_SNOOZE -> {
                val cur = current
                if (cur != null && cur.snooze > 0) {
                    Scheduler.addSnooze(this, cur.kind, cur.label, cur.snooze - 1)
                }
                stopRing()
            }
            ACT_STOP -> stopRing()
            else -> if (current == null) stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun channel() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CH) == null) {
            val ch = NotificationChannel(CH, "Çalan alarm", NotificationManager.IMPORTANCE_HIGH)
            ch.setSound(null, null)
            ch.enableVibration(false)
            ch.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            nm.createNotificationChannel(ch)
        }
    }

    private fun startRing(info: RingInfo) {
        stopSound()
        current = info
        channel()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (wake == null) {
            wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "alarm:ring")
        }
        try { if (wake?.isHeld == false) wake?.acquire(11 * 60_000L) } catch (_: Exception) {}

        val full = Intent(this, RingActivity::class.java)
        full.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
        val fullPi = PendingIntent.getActivity(this, 11, full,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        fun svc(act: String, rc: Int): PendingIntent {
            val i = Intent(this, RingService::class.java); i.action = act
            return PendingIntent.getService(this, rc, i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
        val title = info.label.substringBefore("\n")
        val b = Notification.Builder(this, CH)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText(if (info.label.contains("\n")) info.label.substringAfter("\n") else "Alarm çalıyor")
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setFullScreenIntent(fullPi, true)
            .setContentIntent(fullPi)
        if (info.snooze > 0) {
            b.addAction(Notification.Action.Builder(null, "Ertele 10 dk (${info.snooze})", svc(ACT_SNOOZE, 21)).build())
        }
        b.addAction(Notification.Action.Builder(null, "Kapat", svc(ACT_STOP, 22)).build())
        val n = b.build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(7, n)
        }
        try { startActivity(full) } catch (_: Exception) {}
        activity?.get()?.refresh()

        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        try {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            val want = (max * 0.8).toInt().coerceAtLeast(1)
            if (am.getStreamVolume(AudioManager.STREAM_ALARM) < want) {
                am.setStreamVolume(AudioManager.STREAM_ALARM, want, 0)
            }
        } catch (_: Exception) {}
        try {
            val res = if (info.kind == Scheduler.KIND_WATER) R.raw.water else R.raw.buzzer
            val afd = resources.openRawResourceFd(res)
            val mp = MediaPlayer()
            mp.setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            mp.isLooping = true
            mp.prepare()
            mp.start()
            player = mp
        } catch (_: Exception) {}
        try {
            val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            val pattern = if (info.kind == Scheduler.KIND_WATER) longArrayOf(0, 400, 1600) else longArrayOf(0, 700, 400)
            v.vibrate(VibrationEffect.createWaveform(pattern, 0))
        } catch (_: Exception) {}
        handler.removeCallbacks(autoStop)
        handler.postDelayed(autoStop, 10 * 60_000L)
    }

    private fun stopSound() {
        try { player?.stop() } catch (_: Exception) {}
        try { player?.release() } catch (_: Exception) {}
        player = null
        try { (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator).cancel() } catch (_: Exception) {}
    }

    private fun stopRing() {
        handler.removeCallbacks(autoStop)
        stopSound()
        current = null
        activity?.get()?.finishRing()
        try { if (wake?.isHeld == true) wake?.release() } catch (_: Exception) {}
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopSound()
        super.onDestroy()
    }
}
