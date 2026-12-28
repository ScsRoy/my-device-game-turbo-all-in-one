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

        val dm = context.resources.displayMetrics
        val width = (dm.widthPixels * 0.52f).toInt().coerceAtLeast(480)
        val height = (dm.heightPixels * 0.68f).toInt().coerceAtLeast(620)
        val left = ((dm.widthPixels - width) / 2).coerceAtLeast(0)
        val top = ((dm.heightPixels - height) / 2).coerceAtLeast(0)
        val bounds = Rect(left, top, left + width, top + height)

        // Prioritas 1: Shizuku shell (Paling stabil di HyperOS)
        if (ShizukuManager.checkStatus() == ShizukuStatus.READY) {
            val component = launchIntent.component?.flattenToShortString()
            if (!component.isNullOrEmpty()) {
                // Pastikan flag freeform global aktif di HyperOS/Android
                ShizukuManager.executeShellCommand("settings put global enable_freeform_support 1")
                ShizukuManager.executeShellCommand("settings put global force_resizable_activities 1")

                val (ok, _) = ShizukuManager.executeShellCommand(
                    "am start --windowingMode 5 --activity-multiple-task -f 0x10008000 -n $component"
                )
                if (ok) {
                    return Pair(true, "Dibuka via Shizuku Freeform: $pkg")
                }
            }
        }

        // Prioritas 2: Fallback tanpa Shizuku (Intent MIUI/HyperOS + setLaunchBounds)
        return try {
            launchIntent.addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_MULTIPLE_TASK or
                    Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT
            )

            // Extra opsional yang dikenali beberapa build MIUI/HyperOS untuk freeform
            launchIntent.putExtra("miui.intent.extra.FREEFORM_WINDOW_MODE", true)
            launchIntent.putExtra("android.intent.extra.FREEFORM_WINDOW_MODE", 5)

            val options = ActivityOptions.makeBasic()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                options.setLaunchBounds(bounds)
            }

            // Set windowing mode via reflection jika tersedia di Android/HyperOS API
            try {
                val method = ActivityOptions::class.java.getMethod(
                    "setLaunchWindowingMode",
                    Int::class.javaPrimitiveType
                )
                method.invoke(options, 5) // 5 = WINDOWING_MODE_FREEFORM
            } catch (_: Exception) {
            }

            context.startActivity(launchIntent, options.toBundle())
            Pair(true, "Pop-Up dikirim (Jika fullscreen, aktifkan Shizuku / Freeform)")
        } catch (e: Exception) {
            Pair(false, "Gagal membuka $pkg: ${e.message}")
        }
    }
}
