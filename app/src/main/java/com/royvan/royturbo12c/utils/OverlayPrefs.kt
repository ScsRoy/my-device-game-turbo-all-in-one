package com.royvan.royturbo12c.utils

import android.content.Context
import android.content.SharedPreferences

object OverlayPrefs {
    private const val PREF_NAME = "royturbo_overlay_prefs"
    private const val KEY_MINI_HUD_ENABLED = "mini_hud_enabled"
    private const val KEY_HANDLE_X = "handle_x"
    private const val KEY_HANDLE_Y = "handle_y"

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun isMiniHudEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_MINI_HUD_ENABLED, true)

    fun setMiniHudEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_MINI_HUD_ENABLED, enabled).apply()
    }

    fun getHandlePosition(context: Context, defaultX: Int, defaultY: Int): Pair<Int, Int> {
        val p = prefs(context)
        return Pair(
            p.getInt(KEY_HANDLE_X, defaultX),
            p.getInt(KEY_HANDLE_Y, defaultY)
        )
    }

    fun saveHandlePosition(context: Context, x: Int, y: Int) {
        prefs(context).edit()
            .putInt(KEY_HANDLE_X, x)
            .putInt(KEY_HANDLE_Y, y)
            .apply()
    }
}
