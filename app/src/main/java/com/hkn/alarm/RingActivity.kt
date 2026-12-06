package com.hkn.alarm

import android.app.Activity
import android.app.KeyguardManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.lang.ref.WeakReference
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RingActivity : Activity() {
    private lateinit var timeTv: TextView
    private lateinit var labelTv: TextView
    private lateinit var subTv: TextView
    private lateinit var snoozeBtn: Button
    private val h = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            timeTv.text = SimpleDateFormat("HH:mm", Locale("tr")).format(Date())
            h.postDelayed(this, 5000)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun btn(text: String, bg: Int, fg: Int): Button {
        val b = Button(this)
        b.text = text; b.setTextColor(fg); b.textSize = 22f; b.isAllCaps = false
        val d = GradientDrawable(); d.setColor(bg); d.cornerRadius = dp(18).toFloat()
        b.background = d
        b.setPadding(dp(10), dp(18), dp(10), dp(18))
        return b
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true); setTurnScreenOn(true)
            (getSystemService(KEYGUARD_SERVICE) as KeyguardManager).requestDismissKeyguard(this, null)
        }
        @Suppress("DEPRECATION")
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        window.statusBarColor = Color.parseColor("#2E3136")
        window.navigationBarColor = Color.parseColor("#2E3136")

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.gravity = Gravity.CENTER
        root.setBackgroundColor(Color.parseColor("#2E3136"))
        root.setPadding(dp(28), dp(40), dp(28), dp(40))

        timeTv = TextView(this); timeTv.textSize = 72f; timeTv.setTextColor(Color.parseColor("#C9D1A7"))
        timeTv.typeface = Typeface.DEFAULT_BOLD; timeTv.gravity = Gravity.CENTER
        labelTv = TextView(this); labelTv.textSize = 26f; labelTv.setTextColor(Color.WHITE); labelTv.gravity = Gravity.CENTER
        subTv = TextView(this); subTv.textSize = 18f; subTv.setTextColor(Color.parseColor("#B8BCC2")); subTv.gravity = Gravity.CENTER

        snoozeBtn = btn("Ertele 10 dk", Color.parseColor("#C9D1A7"), Color.parseColor("#3A4220"))
        val stopBtn = btn("Kapat", Color.parseColor("#D33B3B"), Color.WHITE)
        snoozeBtn.setOnClickListener { RingService.send(this, RingService.ACT_SNOOZE) }
        stopBtn.setOnClickListener { RingService.send(this, RingService.ACT_STOP) }

        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(14)
        root.addView(timeTv)
        root.addView(labelTv, lp)
        root.addView(subTv, lp)
        val gap = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(60))
        root.addView(android.view.View(this), gap)
        root.addView(snoozeBtn, lp)
        root.addView(stopBtn, lp)
        setContentView(root)
        RingService.activity = WeakReference(this)
        refresh()
    }

    fun refresh() {
        runOnUiThread {
            val cur = RingService.current
            if (cur == null) { finish(); return@runOnUiThread }
            labelTv.text = cur.label.substringBefore("\n")
            subTv.text = if (cur.label.contains("\n")) cur.label.substringAfter("\n") else ""
            if (cur.snooze > 0) {
                snoozeBtn.visibility = android.view.View.VISIBLE
                snoozeBtn.text = "Ertele 10 dk  (kalan hak: ${cur.snooze})"
            } else snoozeBtn.visibility = android.view.View.GONE
        }
    }

    fun finishRing() { runOnUiThread { finish() } }

    override fun onResume() { super.onResume(); h.post(tick); refresh() }
    override fun onPause() { super.onPause(); h.removeCallbacks(tick) }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { }
}
