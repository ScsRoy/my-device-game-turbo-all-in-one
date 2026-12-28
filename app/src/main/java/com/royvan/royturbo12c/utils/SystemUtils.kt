package com.royvan.royturbo12c.utils

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import kotlin.math.roundToInt

data class DeviceTelemetry(
    val deviceModel: String,
    val socHardware: String,
    val androidVersion: String,
    val totalRamMb: Long,
    val availRamMb: Long,
    val usedRamPercent: Int,
    val batteryTempC: Float,
    val batteryLevel: Int,
    val freeStorageGb: Float,
    val totalStorageGb: Float,
    val isHelioG85: Boolean
)

data class AppRamInfo(
    val packageName: String,
    val appName: String,
    val isSystemApp: Boolean
)

object SystemUtils {

    fun getDeviceTelemetry(context: Context): DeviceTelemetry {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)

        val totalRamMb = memInfo.totalMem / (1024 * 1024)
        val availRamMb = memInfo.availMem / (1024 * 1024)
        val usedRamMb = (totalRamMb - availRamMb).coerceAtLeast(0L)
        val usedRamPercent = if (totalRamMb > 0) ((usedRamMb.toFloat() / totalRamMb) * 100).roundToInt() else 0

        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val rawTemp = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 300) ?: 300
        val batteryTempC = rawTemp / 10f
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val batteryPct = if (level >= 0 && scale > 0) ((level / scale.toFloat()) * 100).roundToInt() else 0

        val statFs = StatFs(Environment.getDataDirectory().path)
        val totalBytes = statFs.blockCountLong * statFs.blockSizeLong
        val freeBytes = statFs.availableBlocksLong * statFs.blockSizeLong
        val totalStorageGb = totalBytes / (1024f * 1024f * 1024f)
        val freeStorageGb = freeBytes / (1024f * 1024f * 1024f)

        val hardwareProp = getSystemProperty("ro.board.platform").ifEmpty {
            getSystemProperty("ro.hardware")
        }
        val isG85 = hardwareProp.contains("mt6768", ignoreCase = true) ||
                Build.HARDWARE.contains("mt6768", ignoreCase = true) ||
                Build.MODEL.contains("22120RN86", ignoreCase = true) ||
                Build.MODEL.contains("12C", ignoreCase = true)

        return DeviceTelemetry(
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            socHardware = if (hardwareProp.contains("mt6768", true)) "MediaTek Helio G85 (MT6768)" else hardwareProp.ifEmpty { Build.HARDWARE },
            androidVersion = "Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})",
            totalRamMb = totalRamMb,
            availRamMb = availRamMb,
            usedRamPercent = usedRamPercent,
            batteryTempC = batteryTempC,
            batteryLevel = batteryPct,
            freeStorageGb = freeStorageGb,
            totalStorageGb = totalStorageGb,
            isHelioG85 = isG85
        )
    }

    fun getSystemProperty(key: String): String {
        return try {
            val process = Runtime.getRuntime().exec(arrayOf("getprop", key))
            val reader = BufferedReader(InputStreamReader(process.inputStream))
            val value = reader.readLine()?.trim() ?: ""
            reader.close()
            value
        } catch (e: Exception) {
            ""
        }
    }

    fun boostRamStandard(context: Context): Pair<Int, Long> {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val beforeMem = ActivityManager.MemoryInfo()
        am.getMemoryInfo(beforeMem)

        val pm = context.packageManager
        val installedApps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        var killedCount = 0

        for (app in installedApps) {
            if (app.packageName == context.packageName) continue
            val isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            if (!isSystem) {
                try {
                    am.killBackgroundProcesses(app.packageName)
                    killedCount++
                } catch (_: Exception) {
                }
            }
        }

        // Jalankan Garbage Collector ringan pada VM
        System.gc()

        val afterMem = ActivityManager.MemoryInfo()
        am.getMemoryInfo(afterMem)
        val freedMb = ((afterMem.availMem - beforeMem.availMem) / (1024 * 1024)).coerceAtLeast(0L)
        return Pair(killedCount, freedMb)
    }

    /**
     * Membersihkan semua aplikasi non-sistem yang berjalan di latar belakang
     * tanpa memerlukan root. Aplikasi sendiri dan [excludePackage]
     * (misal game yang sedang dimainkan) tidak disentuh.
     *
     * @return Pair(jumlah aplikasi yang dibersihkan, perkiraan MB RAM yang dibebaskan)
     */
    fun clearAllBackgroundApps(context: Context, excludePackage: String? = null): Pair<Int, Long> {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val beforeMem = ActivityManager.MemoryInfo()
        am.getMemoryInfo(beforeMem)

        val pm = context.packageManager
        val installedApps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        var clearedCount = 0

        for (app in installedApps) {
            if (app.packageName == context.packageName) continue
            if (!excludePackage.isNullOrEmpty() && app.packageName == excludePackage) continue
            val isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            if (!isSystem) {
                try {
                    am.killBackgroundProcesses(app.packageName)
                    clearedCount++
                } catch (_: Exception) {
                }
            }
        }

        // Hapus cache internal & eksternal milik aplikasi ini
        clearAppOwnCache(context)

        // Paksa GC untuk melepas objek memori yang tidak terpakai
        System.gc()

        val afterMem = ActivityManager.MemoryInfo()
        am.getMemoryInfo(afterMem)
        val freedMb = ((afterMem.availMem - beforeMem.availMem) / (1024 * 1024)).coerceAtLeast(0L)
        return Pair(clearedCount, freedMb)
    }

    fun clearAppOwnCache(context: Context): Long {
        var clearedBytes = 0L
        try {
            clearedBytes += deleteDirContent(context.cacheDir)
            context.externalCacheDir?.let { clearedBytes += deleteDirContent(it) }
        } catch (_: Exception) {
        }
        return clearedBytes / (1024 * 1024)
    }

    private fun deleteDirContent(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        var bytes = 0L
        dir.listFiles()?.forEach { file ->
            if (file.isDirectory) {
                bytes += deleteDirContent(file)
                file.delete()
            } else {
                val len = file.length()
                if (file.delete()) bytes += len
            }
        }
        return bytes
    }

    fun getInstalledUserApps(context: Context): List<AppRamInfo> {
        val pm = context.packageManager
        return pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 && it.packageName != context.packageName }
            .map {
                AppRamInfo(
                    packageName = it.packageName,
                    appName = pm.getApplicationLabel(it).toString(),
                    isSystemApp = false
                )
            }
            .sortedBy { it.appName.lowercase() }
    }
}
