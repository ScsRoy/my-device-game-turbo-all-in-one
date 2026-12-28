package com.royvan.royturbo12c.utils

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject
import java.util.Calendar

data class TurboStatsSnapshot(
    val sessionsThisWeek: Int,
    val totalFreedMb: Long,
    val avgFreedMb: Long,
    val peakTempByGame: Map<String, Float>
)

object StatsPrefs {
    private const val PREF_NAME = "royturbo_stats"
    private const val KEY_WEEK_NUMBER = "week_number"
    private const val KEY_YEAR = "year"
    private const val KEY_SESSIONS_COUNT = "sessions_count"
    private const val KEY_TOTAL_FREED_MB = "total_freed_mb"
    private const val KEY_PEAK_TEMP_JSON = "peak_temp_json"

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    private fun resetIfNewWeek(context: Context) {
        val cal = Calendar.getInstance()
        val currentWeek = cal.get(Calendar.WEEK_OF_YEAR)
        val currentYear = cal.get(Calendar.YEAR)
        val p = prefs(context)
        val savedWeek = p.getInt(KEY_WEEK_NUMBER, -1)
        val savedYear = p.getInt(KEY_YEAR, -1)
        if (savedWeek != currentWeek || savedYear != currentYear) {
            p.edit()
                .putInt(KEY_WEEK_NUMBER, currentWeek)
                .putInt(KEY_YEAR, currentYear)
                .putInt(KEY_SESSIONS_COUNT, 0)
                .putLong(KEY_TOTAL_FREED_MB, 0L)
                .apply()
        }
    }

    fun recordBoostSession(context: Context, freedMb: Long) {
        resetIfNewWeek(context)
        val p = prefs(context)
        val newCount = p.getInt(KEY_SESSIONS_COUNT, 0) + 1
        val newTotal = p.getLong(KEY_TOTAL_FREED_MB, 0L) + freedMb.coerceAtLeast(0L)
        p.edit()
            .putInt(KEY_SESSIONS_COUNT, newCount)
            .putLong(KEY_TOTAL_FREED_MB, newTotal)
            .apply()
    }

    fun recordGamePeakTemp(context: Context, gamePkg: String, tempCelsius: Float) {
        if (gamePkg.isBlank() || tempCelsius <= 0f) return
        val p = prefs(context)
        val raw = p.getString(KEY_PEAK_TEMP_JSON, "{}") ?: "{}"
        val json = try { JSONObject(raw) } catch (_: Exception) { JSONObject() }
        val prev = json.optDouble(gamePkg, 0.0).toFloat()
        if (tempCelsius > prev) {
            json.put(gamePkg, tempCelsius.toDouble())
            p.edit().putString(KEY_PEAK_TEMP_JSON, json.toString()).apply()
        }
    }

    fun resolveAppLabel(context: Context, packageName: String): String {
        return try {
            val pm = context.packageManager
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString()
        } catch (_: Exception) {
            packageName.substringAfterLast('.')
        }
    }

    fun getSnapshot(context: Context): TurboStatsSnapshot {
        resetIfNewWeek(context)
        val p = prefs(context)
        val count = p.getInt(KEY_SESSIONS_COUNT, 0)
        val total = p.getLong(KEY_TOTAL_FREED_MB, 0L)
        val avg = if (count > 0) total / count else 0L

        val raw = p.getString(KEY_PEAK_TEMP_JSON, "{}") ?: "{}"
        val map = mutableMapOf<String, Float>()
        try {
            val json = JSONObject(raw)
            val keys = json.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = json.optDouble(k, 0.0).toFloat()
            }
        } catch (_: Exception) {
        }

        return TurboStatsSnapshot(
            sessionsThisWeek = count,
            totalFreedMb = total,
            avgFreedMb = avg,
            peakTempByGame = map
        )
    }

    fun resetAll(context: Context) {
        prefs(context).edit().clear().apply()
        resetIfNewWeek(context)
    }
}
