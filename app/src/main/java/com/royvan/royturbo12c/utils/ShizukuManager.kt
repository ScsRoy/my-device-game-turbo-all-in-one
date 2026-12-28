package com.royvan.royturbo12c.utils

import android.content.pm.PackageManager
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.InputStreamReader

enum class ShizukuStatus {
    NOT_RUNNING,
    PERMISSION_REQUIRED,
    READY
}

object ShizukuManager {

    const val SHIZUKU_REQUEST_CODE = 1201

    fun checkStatus(): ShizukuStatus {
        return try {
            if (!Shizuku.pingBinder()) {
                ShizukuStatus.NOT_RUNNING
            } else if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                ShizukuStatus.PERMISSION_REQUIRED
            } else {
                ShizukuStatus.READY
            }
        } catch (e: Exception) {
            ShizukuStatus.NOT_RUNNING
        }
    }

    fun requestPermission() {
        try {
            if (Shizuku.pingBinder() && Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                Shizuku.requestPermission(SHIZUKU_REQUEST_CODE)
            }
        } catch (_: Exception) {
        }
    }

    fun executeShellCommand(command: String): Pair<Boolean, String> {
        if (checkStatus() != ShizukuStatus.READY) {
            return Pair(false, "Shizuku belum aktif atau izin belum diberikan.")
        }
        return try {
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java
            )
            method.isAccessible = true
            val process = method.invoke(null, arrayOf("sh", "-c", command), null, null) as Process

            val stdout = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
            val stderr = BufferedReader(InputStreamReader(process.errorStream)).use { it.readText() }
            val exitCode = process.waitFor()

            if (exitCode == 0) {
                Pair(true, stdout.trim().ifEmpty { "OK" })
            } else {
                Pair(false, stderr.trim().ifEmpty { "Exit code: $exitCode" })
            }
        } catch (e: Exception) {
            Pair(false, e.message ?: "Gagal menjalankan perintah shell Shizuku")
        }
    }

    // Preset Optimasi Khusus Redmi 12C (Helio G85 / MIUI / HyperOS)
    fun applyRedmi12CTurboPreset(): List<String> {
        val logs = mutableListOf<String>()
        val commands = listOf(
            "Trim Cache Sistem (1GB target)" to "pm trim-caches 1073741824",
            "Skala Animasi Window 0.5x" to "settings put global window_animation_scale 0.5",
            "Skala Animasi Transisi 0.5x" to "settings put global transition_animation_scale 0.5",
            "Skala Durasi Animator 0.5x" to "settings put global animator_duration_scale 0.5",
            "Mode Performa Fixed Thermal" to "settings put system speed_mode_enable 1",
            "Optimasi ART Speed-Profile" to "cmd package compile -m speed-profile -a"
        )
        for ((label, cmd) in commands) {
            val (ok, out) = executeShellCommand(cmd)
            logs.add(if (ok) "[OK] $label" else "[SKIP] $label ($out)")
        }
        return logs
    }

    fun restoreBalancedPreset(): List<String> {
        val logs = mutableListOf<String>()
        val commands = listOf(
            "Skala Animasi Window 1.0x" to "settings put global window_animation_scale 1.0",
            "Skala Animasi Transisi 1.0x" to "settings put global transition_animation_scale 1.0",
            "Skala Durasi Animator 1.0x" to "settings put global animator_duration_scale 1.0",
            "Mode Performa Default" to "settings put system speed_mode_enable 0"
        )
        for ((label, cmd) in commands) {
            val (ok, out) = executeShellCommand(cmd)
            logs.add(if (ok) "[OK] $label" else "[SKIP] $label ($out)")
        }
        return logs
    }

    fun setJoyoseAndPowerKeeperState(enable: Boolean): List<String> {
        val logs = mutableListOf<String>()
        val action = if (enable) "enable" else "disable-user --user 0"
        val targets = listOf(
            "Xiaomi Joyose (Thermal/Game Limiter)" to "com.xiaomi.joyose",
            "MIUI PowerKeeper (Aggressive BG Kill/FPS Cap)" to "com.miui.powerkeeper"
        )
        for ((name, pkg) in targets) {
            val (ok, out) = executeShellCommand("pm $action $pkg")
            logs.add(if (ok) "[OK] $name -> ${if (enable) "Aktif" else "Nonaktif"}" else "[INFO] $name: $out")
        }
        return logs
    }

    fun forceStopPackage(packageName: String): Boolean {
        val (ok, _) = executeShellCommand("am force-stop $packageName")
        return ok
    }
}
