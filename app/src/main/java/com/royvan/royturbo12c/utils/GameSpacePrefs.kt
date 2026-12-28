package com.royvan.royturbo12c.utils

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo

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

    /**
     * Daftar aplikasi yang punya launcher (bisa dibuka dari layar utama).
     * Hanya aplikasi itu sendiri yang dikecualikan.
     */
    fun getInstalledUserApps(context: Context, includeSystem: Boolean = true): List<InstalledAppEntry> {
        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(launcherIntent, 0)
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != context.packageName }
            .mapNotNull { pkg ->
                val appInfo = try {
                    pm.getApplicationInfo(pkg, 0)
                } catch (e: Exception) {
                    return@mapNotNull null
                }
                val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                if (!includeSystem && isSystem) return@mapNotNull null
                InstalledAppEntry(
                    packageName = pkg,
                    appName = pm.getApplicationLabel(appInfo).toString(),
                    isSystemApp = isSystem
                )
            }
            .sortedBy { it.appName.lowercase() }
    }
}
