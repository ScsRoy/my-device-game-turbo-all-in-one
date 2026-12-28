package com.royvan.royturbo12c.utils

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager

data class InstalledAppEntry(
    val packageName: String,
    val appName: String,
    val isSystemApp: Boolean
)

object GameSpacePrefs {

    private const val PREFS_NAME = "royturbo_gamespace"
    private const val KEY_GAME_PACKAGES = "selected_game_packages"

    private val DEFAULT_GAME_PACKAGES = listOf(
        "com.mobile.legends",          // Mobile Legends
        "com.tencent.ig",              // PUBG Mobile
        "com.pubg.imobile",            // PUBG Mobile (CN)
        "com.dts.freefireth",          // Free Fire
        "com.dts.freefiremax",         // Free Fire MAX
        "com.activision.callofduty.shooter", // COD Mobile
        "com.miHoYo.GenshinImpact",    // Genshin Impact
        "com.HoYoverse.Nap"            // Zenless Zone Zero
    )

    fun getSavedGamePackages(context: Context): Set<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getStringSet(KEY_GAME_PACKAGES, null)
        if (!saved.isNullOrEmpty()) return saved.toSet()

        // Default: game populer yang benar-benar terinstal di perangkat
        val installedDefaults = DEFAULT_GAME_PACKAGES
            .filter { context.packageManager.getLaunchIntentForPackage(it) != null }
            .toSet()
        if (installedDefaults.isNotEmpty()) {
            saveGamePackages(context, installedDefaults)
        }
        return installedDefaults
    }

    fun saveGamePackages(context: Context, packages: Set<String>) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_GAME_PACKAGES, packages.toSet())
            .apply()
    }

    fun toggleGamePackage(context: Context, pkg: String) {
        val current = getSavedGamePackages(context).toMutableSet()
        if (!current.add(pkg)) {
            current.remove(pkg)
        }
        saveGamePackages(context, current)
    }

    /** Daftar semua aplikasi terinstal (non-sistem & sistem) untuk dialog pemilih game. */
    fun getInstalledUserApps(context: Context, includeSystem: Boolean = false): List<InstalledAppEntry> {
        val pm = context.packageManager
        return pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .filter {
                it.packageName != context.packageName &&
                    (includeSystem || (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0)
            }
            .map {
                InstalledAppEntry(
                    packageName = it.packageName,
                    appName = pm.getApplicationLabel(it).toString(),
                    isSystemApp = (it.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                )
            }
            .sortedBy { it.appName.lowercase() }
    }
}
