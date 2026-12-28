package com.royvan.royturbo12c.utils

import android.content.Context
import android.content.SharedPreferences

enum class TurboAccentTheme(
    val id: String,
    val displayName: String,
    val primaryHex: String,
    val secondaryHex: String,
    val glowPrimaryHex: String,
    val glowSecondaryHex: String
) {
    NEON_CYAN(
        id = "neon_cyan",
        displayName = "Neon Cyan",
        primaryHex = "#00E5FF",
        secondaryHex = "#2979FF",
        glowPrimaryHex = "#6600E5FF",
        glowSecondaryHex = "#33FF3B30"
    ),
    CRIMSON(
        id = "crimson",
        displayName = "Crimson",
        primaryHex = "#FF3B30",
        secondaryHex = "#FF6D00",
        glowPrimaryHex = "#66FF3B30",
        glowSecondaryHex = "#33FF9100"
    ),
    GOLD(
        id = "gold",
        displayName = "Luxury Gold",
        primaryHex = "#FFD700",
        secondaryHex = "#FF9100",
        glowPrimaryHex = "#66FFD700",
        glowSecondaryHex = "#33FFAB00"
    );

    companion object {
        fun fromId(id: String?): TurboAccentTheme =
            entries.firstOrNull { it.id == id } ?: NEON_CYAN
    }
}

object ThemePrefs {
    private const val PREF_NAME = "royturbo_theme_prefs"
    private const val KEY_ACCENT_THEME = "accent_theme"
    private const val KEY_LOW_BATTERY_GUARD = "low_battery_guard_enabled"

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun getAccentTheme(context: Context): TurboAccentTheme {
        val id = prefs(context).getString(KEY_ACCENT_THEME, TurboAccentTheme.NEON_CYAN.id)
        return TurboAccentTheme.fromId(id)
    }

    fun setAccentTheme(context: Context, theme: TurboAccentTheme) {
        prefs(context).edit().putString(KEY_ACCENT_THEME, theme.id).apply()
    }

    fun isLowBatteryGuardEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_LOW_BATTERY_GUARD, true)

    fun setLowBatteryGuardEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_LOW_BATTERY_GUARD, enabled).apply()
    }
}
