package com.royvan.royturbo12c.utils

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.royvan.royturbo12c.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

object OtaUpdateManager {

    private const val VERSION_URL =
        "https://raw.githubusercontent.com/ScsRoy/my-device-game-turbo-all-in-one/main/version.json"
    private const val APK_FILE_NAME = "RoyTurbo12C-update.apk"

    data class OtaInfo(
        val versionCode: Int,
        val versionName: String,
        val apkUrl: String,
        val changelog: String
    )

    /** Mengambil version.json dan mengembalikan info jika server lebih baru. Null jika sudah terbaru. */
    suspend fun checkForUpdate(): OtaInfo? = withContext(Dispatchers.IO) {
        val connection = URL(VERSION_URL).openConnection() as HttpURLConnection
        connection.connectTimeout = 10000
        connection.readTimeout = 10000
        connection.requestMethod = "GET"
        connection.setRequestProperty("Accept", "application/json")

        if (connection.responseCode != HttpURLConnection.HTTP_OK) {
            connection.disconnect()
            throw Exception("HTTP ${connection.responseCode}")
        }

        val body = connection.inputStream.bufferedReader().use { it.readText() }
        connection.disconnect()

        val json = JSONObject(body)
        val info = OtaInfo(
            versionCode = json.optInt("versionCode", 0),
            versionName = json.optString("versionName", ""),
            apkUrl = json.optString("apkUrl", ""),
            changelog = json.optString("changelog", "")
        )
        if (isUpdateAvailable(info)) info else null
    }

    /** Mengunduh APK ke cache aplikasi dengan callback progress 0-100. */
    suspend fun downloadApk(
        context: Context,
        info: OtaInfo,
        onProgress: (Int) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val otaDir = File(context.cacheDir, "ota").apply { mkdirs() }
        val apkFile = File(otaDir, APK_FILE_NAME)
        if (apkFile.exists()) apkFile.delete()

        val connection = URL(info.apkUrl).openConnection() as HttpURLConnection
        connection.connectTimeout = 15000
        connection.readTimeout = 30000
        connection.instanceFollowRedirects = true

        try {
            val totalBytes = connection.contentLengthLong.coerceAtLeast(1L)
            connection.inputStream.use { input ->
                FileOutputStream(apkFile).use { output ->
                    val buffer = ByteArray(8192)
                    var downloaded = 0L
                    var read: Int
                    var lastProgress = -1
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                        downloaded += read
                        val progress = ((downloaded * 100) / totalBytes).toInt().coerceIn(0, 100)
                        if (progress != lastProgress) {
                            lastProgress = progress
                            onProgress(progress)
                        }
                    }
                }
            }
        } finally {
            connection.disconnect()
        }

        if (!apkFile.exists() || apkFile.length() == 0L) {
            throw Exception("File APK hasil unduhan kosong atau gagal.")
        }
        apkFile
    }

    fun canRequestInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings(context: Context) {
        try {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (e: Exception) {
            context.startActivity(
                Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun installApk(context: Context, apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }

    fun isUpdateAvailable(info: OtaInfo?): Boolean =
        info != null && info.versionCode > BuildConfig.VERSION_CODE
}
