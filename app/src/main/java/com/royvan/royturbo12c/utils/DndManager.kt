package com.royvan.royturbo12c.utils

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings

object DndManager {
    private const val PREF_NAME = "royturbo_settings"
    private const val KEY_AUTO_DND_ENABLED = "auto_dnd_enabled"
    private const val KEY_PREV_FILTER = "prev_interruption_filter"

    fun isAutoDndEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_DND_ENABLED, false)

    fun setAutoDndEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_DND_ENABLED, enabled)
            .apply()
    }

    fun hasPolicyPermission(context: Context): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            nm.isNotificationPolicyAccessGranted
        } else {
            true
        }
    }

    fun openPolicySettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun enableDndIfPermitted(context: Context) {
        if (!isAutoDndEnabled(context) || !hasPolicyPermission(context)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            if (!prefs.contains(KEY_PREV_FILTER)) {
                prefs.edit().putInt(KEY_PREV_FILTER, nm.currentInterruptionFilter).apply()
            }
            try {
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            } catch (_: Exception) {
            }
        }
    }

    fun restoreDndIfChanged(context: Context) {
        if (!hasPolicyPermission(context)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            if (!prefs.contains(KEY_PREV_FILTER)) return
            val prev = prefs.getInt(KEY_PREV_FILTER, NotificationManager.INTERRUPTION_FILTER_ALL)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            try {
                nm.setInterruptionFilter(prev)
            } catch (_: Exception) {
            }
            prefs.edit().remove(KEY_PREV_FILTER).apply()
        }
    }
}
