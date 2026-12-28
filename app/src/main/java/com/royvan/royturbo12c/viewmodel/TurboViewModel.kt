package com.royvan.royturbo12c.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.royvan.royturbo12c.utils.AppRamInfo
import com.royvan.royturbo12c.utils.DeviceTelemetry
import com.royvan.royturbo12c.service.GameTurboOverlayService
import com.royvan.royturbo12c.utils.GameSpacePrefs
import com.royvan.royturbo12c.utils.OtaUpdateManager
import com.royvan.royturbo12c.utils.StatsPrefs
import com.royvan.royturbo12c.utils.SystemUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val activeMode: PerformanceMode = PerformanceMode.DAILY,
    val isBoosting: Boolean = false,
    val userApps: List<AppRamInfo> = emptyList(),
    val gamePackages: Set<String> = emptySet(),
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
                _uiState.update { it.copy(telemetry = tel) }
                delay(2500L)
            }
        }
    }

    fun refreshAll() {
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>()
            val tel = SystemUtils.getDeviceTelemetry(context)
            val apps = SystemUtils.getInstalledUserApps(context)
            val games = GameSpacePrefs.getSavedGamePackages(context)
            _uiState.update {
                it.copy(telemetry = tel, userApps = apps, gamePackages = games)
            }
        }
    }

    fun toggleGamePackage(pkg: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>()
            GameSpacePrefs.toggleGamePackage(context, pkg)
            val games = GameSpacePrefs.getSavedGamePackages(context)
            _uiState.update { it.copy(gamePackages = games) }
            appendLog("Daftar game diperbarui (${games.size} game dipilih).")
        }
    }

    /** Membersihkan RAM & cache aplikasi sendiri secara instan. */
    fun clearRamAndCache() {
        if (_uiState.value.isBoosting) return
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isBoosting = true) }
            val context = getApplication<Application>()
            appendLog("Bersihkan RAM & cache dimulai...")
            val (killedCount, freedMb) = SystemUtils.boostRamStandard(context)
            val appCacheMb = SystemUtils.clearAppOwnCache(context)
            StatsPrefs.recordBoostSession(context, freedMb)
            appendLog("RAM dibersihkan: $killedCount proses dihentikan, +${freedMb}MB RAM bebas, ${appCacheMb}MB cache dihapus.")
            val updatedTel = SystemUtils.getDeviceTelemetry(context)
            _uiState.update { it.copy(isBoosting = false, telemetry = updatedTel) }
        }
    }

    /** Mengaktifkan Boost Mode (profil Turbo Helio G85) + pembersihan RAM & cache. */
    fun activateBoostMode() {
        if (_uiState.value.isBoosting) return
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(activeMode = PerformanceMode.TURBO, isBoosting = true) }
            val context = getApplication<Application>()
            appendLog("Boost Mode (Turbo Helio G85) diaktifkan...")
            val (killedCount, freedMb) = SystemUtils.boostRamStandard(context)
            val appCacheMb = SystemUtils.clearAppOwnCache(context)
            System.gc()
            StatsPrefs.recordBoostSession(context, freedMb)
            appendLog("Boost Mode aktif: $killedCount proses dibersihkan, +${freedMb}MB RAM bebas, ${appCacheMb}MB cache dihapus. Prioritas performa gaming.")
            val updatedTel = SystemUtils.getDeviceTelemetry(context)
            _uiState.update { it.copy(isBoosting = false, telemetry = updatedTel) }
        }
    }

    /** Membersihkan semua aplikasi non-sistem di latar belakang. */
    fun clearAllBackgroundAppsClean() {
        if (_uiState.value.isBoosting) return
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isBoosting = true) }
            val context = getApplication<Application>()
            appendLog("Bersihkan semua aplikasi latar belakang...")
            val (clearedCount, freedMb) = SystemUtils.clearAllBackgroundApps(context)
            StatsPrefs.recordBoostSession(context, freedMb)
            appendLog("Selesai: $clearedCount aplikasi latar dihentikan, +${freedMb}MB RAM dibebaskan.")
            val updatedTel = SystemUtils.getDeviceTelemetry(context)
            _uiState.update { it.copy(isBoosting = false, telemetry = updatedTel) }
        }
    }

    fun runOneTapBoost() = clearRamAndCache()

    fun selectPerformanceMode(mode: PerformanceMode) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(activeMode = mode, isBoosting = true) }
            val context = getApplication<Application>()
            appendLog("Menerapkan profil: ${mode.title}...")

            when (mode) {
                PerformanceMode.DAILY -> {
                    appendLog("Profil Hemat & Harian aktif. Animasi & baterai dioptimalkan untuk penggunaan sehari-hari.")
                }
                PerformanceMode.TURBO -> {
                    val (killed, freedMb) = SystemUtils.boostRamStandard(context)
                    val appCacheMb = SystemUtils.clearAppOwnCache(context)
                    System.gc()
                    appendLog("Boost Mode aktif: $killed proses dibersihkan, +${freedMb}MB RAM, ${appCacheMb}MB cache dihapus.")
                }
                PerformanceMode.EXTREME_GAMING -> {
                    appendLog("Membersihkan semua aplikasi latar sebelum sesi game...")
                    val (cleared, freedMb) = SystemUtils.clearAllBackgroundApps(context)
                    StatsPrefs.recordBoostSession(context, freedMb)
                    SystemUtils.clearAppOwnCache(context)
                    appendLog("Gaming Extreme: $cleared aplikasi latar dihentikan, +${freedMb}MB RAM bebas. Siap bermain!")
                }
            }

            val updatedTel = SystemUtils.getDeviceTelemetry(context)
            _uiState.update { it.copy(isBoosting = false, telemetry = updatedTel) }
        }
    }

    /** Membuka halaman Info Aplikasi agar pengguna bisa force-stop manual. */
    fun openAppDetails(app: AppRamInfo) {
        viewModelScope.launch(Dispatchers.Main) {
            val context = getApplication<Application>()
            try {
                context.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:${app.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                appendLog("Membuka Info Aplikasi ${app.appName} untuk force-stop manual.")
            } catch (e: Exception) {
                appendLog("[Gagal] Tidak dapat membuka Info Aplikasi ${app.appName}.")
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

    /** Pembersihan performa game: kill background (kecuali target), cache, GC, aktifkan Boost Mode. */
    private suspend fun doStabilizeGame(targetPkg: String?) {
        val context = getApplication<Application>()
        val (cleared, freedMb) = SystemUtils.clearAllBackgroundApps(context, excludePackage = targetPkg)
        SystemUtils.clearAppOwnCache(context)
        System.gc()
        StatsPrefs.recordBoostSession(context, freedMb)
        if (_uiState.value.activeMode != PerformanceMode.TURBO &&
            _uiState.value.activeMode != PerformanceMode.EXTREME_GAMING
        ) {
            _uiState.update { it.copy(activeMode = PerformanceMode.TURBO) }
        }
        appendLog("Stabilkan Game: $cleared aplikasi latar dihentikan, +${freedMb}MB RAM bebas, Boost Mode aktif.")
        val updatedTel = SystemUtils.getDeviceTelemetry(context)
        _uiState.update { it.copy(telemetry = updatedTel) }
    }

    /** Menstabilkan performa sebelum bermain (opsional mengecualikan game target). */
    fun stabilizeGame(targetPkg: String? = null) {
        if (_uiState.value.isBoosting) return
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isBoosting = true) }
            appendLog("Menstabilkan performa game...")
            doStabilizeGame(targetPkg)
            _uiState.update { it.copy(isBoosting = false) }
        }
    }

    /** Stabilkan dulu baru langsung membuka game. */
    fun launchGameWithStabilize(pkg: String) {
        if (_uiState.value.isBoosting) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBoosting = true) }
            appendLog("Stabilkan & Main: $pkg")
            doStabilizeGame(pkg)
            launchGameIntent(pkg)
            _uiState.update { it.copy(isBoosting = false) }
        }
    }

    /** Langsung membuka game tanpa boost ulang. */
    fun launchGame(pkg: String) {
        viewModelScope.launch {
            appendLog("Membuka game: $pkg")
            launchGameIntent(pkg)
        }
    }

    private suspend fun launchGameIntent(pkg: String) {
        withContext(Dispatchers.Main) {
            val context = getApplication<Application>()
            val intent = context.packageManager.getLaunchIntentForPackage(pkg)
            if (intent != null) {
                // Picu Auto-Optimize & Floating Fan Turbo 3D sebelum game dibuka
                if (Settings.canDrawOverlays(context)) {
                    val overlayIntent = Intent(context, GameTurboOverlayService::class.java).apply {
                        action = GameTurboOverlayService.ACTION_TRIGGER_TURBO
                        putExtra(GameTurboOverlayService.EXTRA_GAME_PACKAGE, pkg)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        ContextCompat.startForegroundService(context, overlayIntent)
                    } else {
                        context.startService(overlayIntent)
                    }
                }
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            } else {
                appendLog("[Gagal] Game tidak ditemukan / belum terinstal: $pkg")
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
