package com.royvan.royturbo12c.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.royvan.royturbo12c.utils.AppRamInfo
import com.royvan.royturbo12c.utils.DeviceTelemetry
import com.royvan.royturbo12c.service.GameTurboOverlayService
import com.royvan.royturbo12c.utils.OtaUpdateManager
import com.royvan.royturbo12c.utils.ShizukuManager
import com.royvan.royturbo12c.utils.ShizukuStatus
import com.royvan.royturbo12c.utils.SystemUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PerformanceMode(val title: String, val desc: String) {
    DAILY("Hemat & Harian", "Animasi 1.0x, hemat baterai untuk penggunaan harian"),
    TURBO("Turbo Helio G85", "Animasi 0.5x, trim cache sistem, prioritas CPU/GPU"),
    EXTREME_GAMING("Gaming MLBB / PUBG", "Turbo + Force-Stop background berat & optimasi thermal")
}

enum class OtaStatus {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    DOWNLOADING,
    ERROR
}

data class TurboUiState(
    val telemetry: DeviceTelemetry? = null,
    val shizukuStatus: ShizukuStatus = ShizukuStatus.NOT_RUNNING,
    val activeMode: PerformanceMode = PerformanceMode.DAILY,
    val isBoosting: Boolean = false,
    val userApps: List<AppRamInfo> = emptyList(),
    val joyoseDisabled: Boolean = false,
    val fanTurboEnabled: Boolean = false,
    val otaStatus: OtaStatus = OtaStatus.IDLE,
    val otaInfo: OtaUpdateManager.OtaInfo? = null,
    val otaProgress: Int = -1,
    val otaMessage: String? = null,
    val logs: List<String> = listOf("RoyTurbo 12C siap. Target perangkat: Redmi 12C (MT6768 Helio G85).")
)

class TurboViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(TurboUiState())
    val uiState: StateFlow<TurboUiState> = _uiState.asStateFlow()

    init {
        refreshAll()
        startTelemetryLoop()
    }

    private fun startTelemetryLoop() {
        viewModelScope.launch(Dispatchers.IO) {
            while (true) {
                val context = getApplication<Application>()
                val tel = SystemUtils.getDeviceTelemetry(context)
                val shizuku = ShizukuManager.checkStatus()
                _uiState.update {
                    it.copy(telemetry = tel, shizukuStatus = shizuku)
                }
                delay(2500L)
            }
        }
    }

    fun refreshAll() {
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>()
            val tel = SystemUtils.getDeviceTelemetry(context)
            val shizuku = ShizukuManager.checkStatus()
            val apps = SystemUtils.getInstalledUserApps(context)
            _uiState.update {
                it.copy(
                    telemetry = tel,
                    shizukuStatus = shizuku,
                    userApps = apps
                )
            }
        }
    }

    fun requestShizukuPermission() {
        ShizukuManager.requestPermission()
        appendLog("Meminta izin Shizuku...")
    }

    fun runOneTapBoost() {
        if (_uiState.value.isBoosting) return
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isBoosting = true) }
            val context = getApplication<Application>()
            appendLog("Memulai One-Tap Boost untuk Redmi 12C...")

            val (killedCount, freedMb) = SystemUtils.boostRamStandard(context)
            val appCacheMb = SystemUtils.clearAppOwnCache(context)
            appendLog("RAM Boost standar: $killedCount proses dibersihkan, +${freedMb}MB RAM bebas, ${appCacheMb}MB cache dihapus.")

            if (ShizukuManager.checkStatus() == ShizukuStatus.READY) {
                val (trimOk, _) = ShizukuManager.executeShellCommand("pm trim-caches 1073741824")
                if (trimOk) {
                    appendLog("[Shizuku] Trim cache seluruh aplikasi sistem berhasil.")
                }
            } else {
                appendLog("[Info] Aktifkan Shizuku untuk deep force-stop & trim cache global.")
            }

            val updatedTel = SystemUtils.getDeviceTelemetry(context)
            _uiState.update { it.copy(isBoosting = false, telemetry = updatedTel) }
        }
    }

    fun selectPerformanceMode(mode: PerformanceMode) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(activeMode = mode, isBoosting = true) }
            val context = getApplication<Application>()
            appendLog("Menerapkan profil: ${mode.title}...")

            val shizukuReady = ShizukuManager.checkStatus() == ShizukuStatus.READY
            when (mode) {
                PerformanceMode.DAILY -> {
                    if (shizukuReady) {
                        ShizukuManager.restoreBalancedPreset().forEach { appendLog(it) }
                    } else {
                        appendLog("Profil Harian aktif (tanpa Shizuku: mode hemat standar).")
                    }
                }
                PerformanceMode.TURBO -> {
                    SystemUtils.boostRamStandard(context)
                    if (shizukuReady) {
                        ShizukuManager.applyRedmi12CTurboPreset().forEach { appendLog(it) }
                    } else {
                        appendLog("RAM Boost dijalankan. Hubungkan Shizuku untuk animasi 0.5x & speed-profile.")
                    }
                }
                PerformanceMode.EXTREME_GAMING -> {
                    val (killed, _) = SystemUtils.boostRamStandard(context)
                    appendLog("Membersihkan $killed aplikasi latar sebelum sesi game.")
                    if (shizukuReady) {
                        ShizukuManager.applyRedmi12CTurboPreset().forEach { appendLog(it) }
                        // Force-stop aplikasi sosial media berat yang sering memakan RAM 3GB/4GB Redmi 12C
                        val heavySocials = listOf(
                            "com.instagram.android",
                            "com.zhiliaoapp.musically",
                            "com.ss.android.ugc.trill",
                            "com.facebook.katana",
                            "com.facebook.orca"
                        )
                        var stopped = 0
                        for (pkg in heavySocials) {
                            if (ShizukuManager.forceStopPackage(pkg)) stopped++
                        }
                        appendLog("[Shizuku] Force-stop $stopped aplikasi berat selesai. Siap bermain!")
                    } else {
                        appendLog("[Peringatan] Hubungkan Shizuku agar force-stop aplikasi berat berjalan maksimal.")
                    }
                }
            }

            val updatedTel = SystemUtils.getDeviceTelemetry(context)
            _uiState.update { it.copy(isBoosting = false, telemetry = updatedTel) }
        }
    }

    fun toggleJoyosePowerKeeper(disable: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            if (ShizukuManager.checkStatus() != ShizukuStatus.READY) {
                appendLog("[Gagal] Fitur Joyose/PowerKeeper membutuhkan Shizuku aktif.")
                return@launch
            }
            val logs = ShizukuManager.setJoyoseAndPowerKeeperState(enable = !disable)
            logs.forEach { appendLog(it) }
            _uiState.update { it.copy(joyoseDisabled = disable) }
        }
    }

    fun forceStopSingleApp(app: AppRamInfo) {
        viewModelScope.launch(Dispatchers.IO) {
            if (ShizukuManager.checkStatus() == ShizukuStatus.READY) {
                val ok = ShizukuManager.forceStopPackage(app.packageName)
                if (ok) {
                    appendLog("[Shizuku] Force-stop ${app.appName} berhasil.")
                } else {
                    appendLog("[Gagal] Tidak dapat force-stop ${app.appName}.")
                }
            } else {
                appendLog("[Info] Aktifkan Shizuku untuk memaksa berhenti ${app.appName}.")
            }
        }
    }

    fun checkOtaUpdate() {
        if (_uiState.value.otaStatus == OtaStatus.CHECKING ||
            _uiState.value.otaStatus == OtaStatus.DOWNLOADING
        ) return
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(otaStatus = OtaStatus.CHECKING, otaMessage = null, otaProgress = -1)
            }
            appendLog("Memeriksa pembaruan OTA dari GitHub...")
            try {
                val info = OtaUpdateManager.checkForUpdate()
                if (info != null) {
                    _uiState.update {
                        it.copy(otaStatus = OtaStatus.UPDATE_AVAILABLE, otaInfo = info)
                    }
                    appendLog("Update baru tersedia: ${info.versionName}")
                } else {
                    _uiState.update {
                        it.copy(otaStatus = OtaStatus.UP_TO_DATE, otaInfo = null)
                    }
                    appendLog("Aplikasi sudah versi terbaru.")
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        otaStatus = OtaStatus.ERROR,
                        otaMessage = "Gagal memeriksa update: ${e.message}"
                    )
                }
                appendLog("[OTA Error] ${e.message}")
            }
        }
    }

    fun downloadAndInstallOta() {
        val info = _uiState.value.otaInfo ?: return
        if (_uiState.value.otaStatus == OtaStatus.DOWNLOADING) return
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>()
            _uiState.update {
                it.copy(otaStatus = OtaStatus.DOWNLOADING, otaProgress = 0, otaMessage = null)
            }
            appendLog("Mengunduh APK ${info.versionName}...")
            try {
                val apkFile = OtaUpdateManager.downloadApk(context, info) { progress ->
                    _uiState.update { it.copy(otaProgress = progress) }
                }
                appendLog("Unduhan selesai (${apkFile.length() / 1024} KB). Membuka installer...")

                if (!OtaUpdateManager.canRequestInstallPackages(context)) {
                    _uiState.update {
                        it.copy(
                            otaStatus = OtaStatus.UPDATE_AVAILABLE,
                            otaProgress = -1,
                            otaMessage = "Izin instalasi aplikasi belum aktif. Mengarahkan ke pengaturan..."
                        )
                    }
                    OtaUpdateManager.openInstallPermissionSettings(context)
                    return@launch
                }

                OtaUpdateManager.installApk(context, apkFile)
                _uiState.update {
                    it.copy(otaStatus = OtaStatus.UPDATE_AVAILABLE, otaProgress = -1)
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        otaStatus = OtaStatus.UPDATE_AVAILABLE,
                        otaProgress = -1,
                        otaMessage = "Gagal mengunduh update: ${e.message}"
                    )
                }
                appendLog("[OTA Error] ${e.message}")
            }
        }
    }

    fun setFanTurboEnabled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.Main) {
            val context = getApplication<Application>()
            if (enabled) {
                if (Settings.canDrawOverlays(context)) {
                    ContextCompat.startForegroundService(
                        context,
                        Intent(context, GameTurboOverlayService::class.java)
                    )
                    _uiState.update { it.copy(fanTurboEnabled = true) }
                    appendLog("Floating Fan Turbo diaktifkan. Deteksi game otomatis berjalan.")
                } else {
                    _uiState.update { it.copy(fanTurboEnabled = false) }
                    appendLog("Izin 'Tampilkan di atas aplikasi lain' diperlukan. Membuka pengaturan...")
                    try {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    } catch (e: Exception) {
                        appendLog("[Info] Buka manual: Settings > Aplikasi > RoyTurbo 12C > Tampilkan di atas aplikasi lain.")
                    }
                }
            } else {
                context.stopService(Intent(context, GameTurboOverlayService::class.java))
                _uiState.update { it.copy(fanTurboEnabled = false) }
                appendLog("Floating Fan Turbo dinonaktifkan.")
            }
        }
    }

    fun dismissOtaMessage() {
        _uiState.update { it.copy(otaMessage = null) }
    }

    private fun appendLog(message: String) {
        _uiState.update { state ->
            val updated = (listOf(message) + state.logs).take(30)
            state.copy(logs = updated)
        }
    }
}
