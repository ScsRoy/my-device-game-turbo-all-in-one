package com.royvan.royturbo12c.utils

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast

data class GameStorageEntry(
    val packageName: String,
    val appName: String
)

object GameCacheHelper {

    fun getTrackedGameEntries(context: Context): List<GameStorageEntry> {
        val pm = context.packageManager
        val saved = GameSpacePrefs.getSavedGamePackages(context)
        return saved.mapNotNull { pkg ->
            try {
                val appInfo = pm.getApplicationInfo(pkg, 0)
                val label = pm.getApplicationLabel(appInfo).toString()
                GameStorageEntry(packageName = pkg, appName = label)
            } catch (_: Exception) {
                null
            }
        }.sortedBy { it.appName.lowercase() }
    }

    fun openGameAppInfo(context: Context, packageName: String) {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:$packageName")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "Tidak dapat membuka info aplikasi", Toast.LENGTH_SHORT).show()
        }
    }

    fun openDeviceStorageSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "Tidak dapat membuka setelan penyimpanan", Toast.LENGTH_SHORT).show()
        }
    }
}
