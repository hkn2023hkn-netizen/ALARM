package com.hkn.alarm

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object Store {
    private const val P = "alarm_store"

    private fun prefs(c: Context) = c.getSharedPreferences(P, Context.MODE_PRIVATE)

    fun getState(c: Context): JSONObject {
        val s = prefs(c).getString("state", null)
        return try { if (s != null) JSONObject(s) else defaultState() } catch (e: Exception) { defaultState() }
    }

    fun setState(c: Context, o: JSONObject) {
        prefs(c).edit().putString("state", o.toString()).apply()
    }

    fun defaultState(): JSONObject {
        val o = JSONObject()
        val main = JSONObject()
        main.put("h", 7); main.put("m", 0); main.put("enabled", false); main.put("days", JSONArray())
        o.put("main", main)
        val pr = JSONArray()
        val defs = intArrayOf(6, 6, 7, 7, 8, 12, 18, 22)
        val mins = intArrayOf(0, 30, 0, 30, 0, 0, 0, 0)
        for (i in 0 until 8) {
            val p = JSONObject()
            p.put("h", defs[i]); p.put("m", mins[i]); p.put("enabled", false); p.put("name", "")
            pr.put(p)
        }
        o.put("presets", pr)
        o.put("future", JSONArray())
        return o
    }

    fun getSnoozes(c: Context): JSONArray =
        try { JSONArray(prefs(c).getString("snoozes", "[]")) } catch (e: Exception) { JSONArray() }

    fun setSnoozes(c: Context, a: JSONArray) {
        prefs(c).edit().putString("snoozes", a.toString()).apply()
    }

    fun getTimerAt(c: Context): Long = prefs(c).getLong("timerAt", 0L)
    fun setTimerAt(c: Context, t: Long) { prefs(c).edit().putLong("timerAt", t).apply() }

    fun getScheduled(c: Context): List<Int> {
        val s = prefs(c).getString("scheduled", "") ?: ""
        return s.split(",").mapNotNull { it.toIntOrNull() }
    }
    fun setScheduled(c: Context, l: List<Int>) {
        prefs(c).edit().putString("scheduled", l.joinToString(",")).apply()
    }

    fun getFlag(c: Context, k: String) = prefs(c).getBoolean(k, false)
    fun setFlag(c: Context, k: String) { prefs(c).edit().putBoolean(k, true).apply() }
}
