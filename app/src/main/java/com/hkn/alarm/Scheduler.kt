package com.hkn.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class Trigger(
    val rc: Int, val at: Long, val kind: String, val label: String,
    val snooze: Int, val key: String
)

object Scheduler {
    const val KIND_BUZZ = "buzz"
    const val KIND_WATER = "water"
    private val hm = SimpleDateFormat("HH:mm", Locale("tr"))
    private val dt = SimpleDateFormat("d MMMM EEEE HH:mm", Locale("tr"))

    private fun snd(o: JSONObject): String =
        if (o.optString("sound", KIND_WATER) == KIND_BUZZ) KIND_BUZZ else KIND_WATER

    private fun dayIdx(cal: Calendar) = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7

    fun nextDaily(h: Int, m: Int, days: Set<Int>, after: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = after
        cal.set(Calendar.HOUR_OF_DAY, h); cal.set(Calendar.MINUTE, m)
        cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        for (i in 0..8) {
            if (cal.timeInMillis > after && (days.isEmpty() || days.contains(dayIdx(cal)))) return cal.timeInMillis
            cal.add(Calendar.DAY_OF_MONTH, 1)
            cal.set(Calendar.HOUR_OF_DAY, h); cal.set(Calendar.MINUTE, m)
        }
        return cal.timeInMillis
    }

    fun buildTriggers(c: Context, after: Long): List<Trigger> {
        val st = Store.getState(c)
        val out = ArrayList<Trigger>()
        val gs = if (st.optString("sound", KIND_WATER) == KIND_BUZZ) KIND_BUZZ else KIND_WATER
        val main = st.optJSONObject("main")
        if (main != null && main.optBoolean("enabled")) {
            val days = HashSet<Int>()
            val arr = main.optJSONArray("days")
            if (arr != null) for (i in 0 until arr.length()) days.add(arr.getInt(i))
            val h = main.optInt("h"); val m = main.optInt("m")
            out.add(Trigger(100, nextDaily(h, m, days, after), gs,
                "Alarm " + String.format("%02d:%02d", h, m), 1, "main"))
        }
        val pr = st.optJSONArray("presets")
        if (pr != null) for (i in 0 until pr.length()) {
            val p = pr.getJSONObject(i)
            if (!p.optBoolean("enabled")) continue
            val h = p.optInt("h"); val m = p.optInt("m")
            val name = p.optString("name", "").ifBlank { "Alarm ${i + 1}" }
            out.add(Trigger(200 + i, nextDaily(h, m, emptySet(), after), gs,
                name + " · " + String.format("%02d:%02d", h, m), 1, "p$i"))
        }
        val fu = st.optJSONArray("future")
        if (fu != null) for (i in 0 until fu.length()) {
            val f = fu.getJSONObject(i)
            val at = f.optLong("at")
            val id = f.optString("id")
            val desc = f.optString("desc", "").ifBlank { "İleri alarm" }
            val base = 1000 + (Math.abs(id.hashCode()) % 150000) * 5
            val whenTxt = dt.format(at)
            if (at > after) out.add(Trigger(base, at, gs, desc + "\n" + whenTxt, 2, "f:$id"))
            if (f.optBoolean("pre1d")) {
                val t = at - 86_400_000L
                if (t > after) out.add(Trigger(base + 1, t, gs, "Yarın: $desc\n$whenTxt", 2, "f1d:$id"))
            }
            if (f.optBoolean("pre1h")) {
                val t = at - 3_600_000L
                if (t > after) out.add(Trigger(base + 2, t, gs, "1 saat sonra: $desc\n$whenTxt", 2, "f1h:$id"))
            }
            if (f.optBoolean("pre10m")) {
                val t = at - 600_000L
                if (t > after) out.add(Trigger(base + 3, t, gs, "10 dk sonra: $desc\n$whenTxt", 2, "f10:$id"))
            }
        }
        val sn = Store.getSnoozes(c)
        for (i in 0 until sn.length()) {
            val s = sn.getJSONObject(i)
            val at = s.optLong("at")
            if (at > after - 120_000L) {
                out.add(Trigger(s.optInt("rc"), Math.max(at, System.currentTimeMillis() + 2000), s.optString("kind"),
                    s.optString("label"), s.optInt("snooze"), "snz:" + s.optInt("rc")))
            }
        }
        val tAt = Store.getTimerAt(c)
        if (tAt > 0) out.add(Trigger(800000, Math.max(tAt, System.currentTimeMillis() + 1000), KIND_BUZZ,
            "Zamanlayıcı bitti", 0, "timer"))
        return out
    }

    private fun pi(c: Context, rc: Int, t: Trigger?): PendingIntent {
        val i = Intent(c, AlarmReceiver::class.java)
        i.action = "com.hkn.alarm.FIRE.$rc"
        if (t != null) {
            i.putExtra("at", t.at); i.putExtra("kind", t.kind); i.putExtra("label", t.label)
            i.putExtra("snooze", t.snooze); i.putExtra("key", t.key)
        }
        return PendingIntent.getBroadcast(c, rc, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun rescheduleAll(c: Context, after: Long = System.currentTimeMillis()) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        for (rc in Store.getScheduled(c)) {
            try { am.cancel(pi(c, rc, null)) } catch (_: Exception) {}
        }
        val list = buildTriggers(c, after)
        val show = PendingIntent.getActivity(c, 1, Intent(c, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val done = ArrayList<Int>()
        for (t in list) {
            try {
                am.setAlarmClock(AlarmManager.AlarmClockInfo(t.at, show), pi(c, t.rc, t))
                done.add(t.rc)
            } catch (e: Exception) {
                try {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t.at, pi(c, t.rc, t))
                    done.add(t.rc)
                } catch (_: Exception) {}
            }
        }
        Store.setScheduled(c, done)
    }

    fun addSnooze(c: Context, kind: String, label: String, left: Int) {
        val sn = Store.getSnoozes(c)
        var rc = 900000
        val used = HashSet<Int>()
        for (i in 0 until sn.length()) used.add(sn.getJSONObject(i).optInt("rc"))
        while (used.contains(rc)) rc++
        val o = JSONObject()
        o.put("rc", rc); o.put("at", System.currentTimeMillis() + 10 * 60_000L)
        o.put("kind", kind); o.put("label", label); o.put("snooze", left)
        sn.put(o)
        Store.setSnoozes(c, sn)
        rescheduleAll(c)
    }

    fun onFired(c: Context, key: String, at: Long) {
        if (key == "main") {
            val st = Store.getState(c)
            val main = st.optJSONObject("main")
            if (main != null && (main.optJSONArray("days")?.length() ?: 0) == 0) {
                main.put("enabled", false); Store.setState(c, st)
            }
        } else if (key.startsWith("snz:")) {
            val rc = key.substring(4).toIntOrNull()
            val sn = Store.getSnoozes(c)
            val keep = org.json.JSONArray()
            for (i in 0 until sn.length()) if (sn.getJSONObject(i).optInt("rc") != rc) keep.put(sn.getJSONObject(i))
            Store.setSnoozes(c, keep)
        } else if (key == "timer") {
            Store.setTimerAt(c, 0)
        }
        rescheduleAll(c, Math.max(System.currentTimeMillis(), at) + 1000)
    }

    fun fmt(t: Long): String = hm.format(t)
}
