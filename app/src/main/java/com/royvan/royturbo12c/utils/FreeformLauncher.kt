package com.royvan.royturbo12c.utils

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Build

object FreeformLauncher {

    data class QuickApp(
        val label: String,
        val packages: List<String>
    )

    val DEFAULT_QUICK_APPS = listOf(
        QuickApp("WhatsApp", listOf("com.whatsapp")),
        QuickApp("TikTok", listOf("com.ss.android.ugc.trill", "com.zhiliaoapp.musically")),
        QuickApp("Instagram", listOf("com.instagram.android")),
        QuickApp("Threads", listOf("com.instagram.barcelona"))
    )

    fun resolveInstalledPackage(context: Context, candidates: List<String>): String? {
        val pm = context.packageManager
        for (pkg in candidates) {
            if (pm.getLaunchIntentForPackage(pkg) != null) {
                return pkg
            }
        }
        return null
    }

    fun launchInFreeformWindow(context: Context, candidates: List<String>): Pair<Boolean, String> {
        val pkg = resolveInstalledPackage(context, candidates)
            ?: return Pair(false, "Aplikasi belum terinstal.")

        val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)
            ?: return Pair(false, "Activity peluncur tidak ditemukan untuk $pkg")

        // Prioritas 1: Shizuku shell am start --windowingMode 5 (Freeform Window)
        if (ShizukuManager.checkStatus() == ShizukuStatus.READY) {
            val component = launchIntent.component?.flattenToShortString()
            if (!component.isNullOrEmpty()) {
                val (ok, _) = ShizukuManager.executeShellCommand(
                    "am start --windowingMode 5 -n $component"
                )
                if (ok) {
                    return Pair(true, "Dibuka via Shizuku Freeform: $pkg")
                }
            }
        }

        // Prioritas 2: Fallback ActivityOptions setLaunchBounds (memerlukan Enable Freeform Windows di Dev Options)
        return try {
            val dm = context.resources.displayMetrics
            val width = (dm.widthPixels * 0.62f).toInt().coerceAtLeast(520)
            val height = (dm.heightPixels * 0.58f).toInt().coerceAtLeast(620)
            val left = ((dm.widthPixels - width) / 2).coerceAtLeast(0)
            val top = ((dm.heightPixels - height) / 2).coerceAtLeast(0)
            val bounds = Rect(left, top, left + width, top + height)

            launchIntent.addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_MULTIPLE_TASK or
                    Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT
            )

            val options = ActivityOptions.makeBasic()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                options.setLaunchBounds(bounds)
            }
            context.startActivity(launchIntent, options.toBundle())
            Pair(true, "Dibuka dalam mode Pop-Up: $pkg")
        } catch (e: Exception) {
            Pair(false, "Gagal membuka $pkg: ${e.message}")
        }
    }
}
