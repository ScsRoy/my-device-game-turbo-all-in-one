package com.royvan.royturbo12c

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.royvan.royturbo12c.ui.theme.*
import com.royvan.royturbo12c.utils.ShizukuManager
import com.royvan.royturbo12c.utils.ShizukuStatus
import com.royvan.royturbo12c.viewmodel.OtaStatus
import com.royvan.royturbo12c.viewmodel.PerformanceMode
import com.royvan.royturbo12c.viewmodel.TurboUiState
import com.royvan.royturbo12c.viewmodel.TurboViewModel
import rikka.shizuku.Shizuku
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val viewModel: TurboViewModel by viewModels()

    private val shizukuPermissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == ShizukuManager.SHIZUKU_REQUEST_CODE && grantResult == PackageManager.PERMISSION_GRANTED) {
            viewModel.refreshAll()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            Shizuku.addRequestPermissionResultListener(shizukuPermissionListener)
        } catch (_: Exception) {
        }

        setContent {
            RoyTurbo12CTheme {
                val state by viewModel.uiState.collectAsState()
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = DarkBg
                ) {
                    RoyTurboScreen(
                        state = state,
                        onBoostClick = { viewModel.runOneTapBoost() },
                        onSelectMode = { viewModel.selectPerformanceMode(it) },
                        onRequestShizuku = { viewModel.requestShizukuPermission() },
                        onToggleJoyose = { viewModel.toggleJoyosePowerKeeper(it) },
                        onToggleFanTurbo = { viewModel.setFanTurboEnabled(it) },
                        onForceStopApp = { viewModel.forceStopSingleApp(it) },
                        onRefresh = { viewModel.refreshAll() },
                        onCheckOta = { viewModel.checkOtaUpdate() },
                        onDownloadInstallOta = { viewModel.downloadAndInstallOta() },
                        onDismissOtaMessage = { viewModel.dismissOtaMessage() }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshAll()
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener)
        } catch (_: Exception) {
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoyTurboScreen(
    state: TurboUiState,
    onBoostClick: () -> Unit,
    onSelectMode: (PerformanceMode) -> Unit,
    onRequestShizuku: () -> Unit,
    onToggleJoyose: (Boolean) -> Unit,
    onToggleFanTurbo: (Boolean) -> Unit,
    onForceStopApp: (com.royvan.royturbo12c.utils.AppRamInfo) -> Unit,
    onRefresh: () -> Unit,
    onCheckOta: () -> Unit,
    onDownloadInstallOta: () -> Unit,
    onDismissOtaMessage: () -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }

    if (state.otaStatus == OtaStatus.UPDATE_AVAILABLE && state.otaInfo != null) {
        OtaUpdateDialog(
            state = state,
            onDownloadInstall = onDownloadInstallOta,
            onDismiss = onDismissOtaMessage
        )
    }
    if (state.otaStatus == OtaStatus.ERROR && state.otaMessage != null) {
        AlertDialog(
            onDismissRequest = onDismissOtaMessage,
            title = { Text("OTA Update", color = TextPrimary) },
            text = { Text(state.otaMessage.orEmpty(), color = TextSecondary) },
            confirmButton = {
                TextButton(onClick = onDismissOtaMessage) { Text("OK", color = TurboCyan) }
            },
            containerColor = CardBg
        )
    }

    Scaffold(
        containerColor = DarkBg,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Speed,
                            contentDescription = null,
                            tint = TurboCyan,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "RoyTurbo 12C",
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = TextPrimary
                            )
                            Text(
                                text = state.telemetry?.socHardware ?: "MediaTek Helio G85 Edition",
                                fontSize = 11.sp,
                                color = TurboCyan
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = TextSecondary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkBg)
            )
        },
        bottomBar = {
            NavigationBar(containerColor = CardBg) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Dashboard, contentDescription = null) },
                    label = { Text("Turbo") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Tune, contentDescription = null) },
                    label = { Text("Redmi 12C") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Apps, contentDescription = null) },
                    label = { Text("Aplikasi") }
                )
            }
        }
    ) { padding ->
        when (selectedTab) {
            0 -> DashboardTab(
                modifier = Modifier.padding(padding),
                state = state,
                onBoostClick = onBoostClick,
                onSelectMode = onSelectMode,
                onRequestShizuku = onRequestShizuku,
                onCheckOta = onCheckOta
            )
            1 -> Redmi12CTweakTab(
                modifier = Modifier.padding(padding),
                state = state,
                onToggleJoyose = onToggleJoyose,
                onToggleFanTurbo = onToggleFanTurbo,
                onOpenDevOptions = {
                    try {
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
                    } catch (_: Exception) {
                        context.startActivity(Intent(Settings.ACTION_SETTINGS))
                    }
                }
            )
            2 -> AppFreezeTab(
                modifier = Modifier.padding(padding),
                state = state,
                onForceStopApp = onForceStopApp
            )
        }
    }
}

@Composable
fun DashboardTab(
    modifier: Modifier,
    state: TurboUiState,
    onBoostClick: () -> Unit,
    onSelectMode: (PerformanceMode) -> Unit,
    onRequestShizuku: () -> Unit,
    onCheckOta: () -> Unit
) {
    val tel = state.telemetry
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 12.dp)
    ) {
        // Status Shizuku Banner
        item {
            ShizukuStatusCard(status = state.shizukuStatus, onRequestShizuku = onRequestShizuku)
        }

        // Kartu RAM & One-Tap Boost
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardBg),
                border = BorderStroke(1.dp, CardBorder),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Penggunaan RAM", color = TextSecondary, fontSize = 12.sp)
                            Text(
                                text = if (tel != null) "${tel.usedRamPercent}% Terpakai" else "Memuat...",
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 22.sp
                            )
                            Text(
                                text = if (tel != null) "Tersedia ${tel.availRamMb} MB / ${tel.totalRamMb} MB" else "",
                                color = TurboCyan,
                                fontSize = 12.sp
                            )
                        }

                        Button(
                            onClick = onBoostClick,
                            enabled = !state.isBoosting,
                            colors = ButtonDefaults.buttonColors(containerColor = TurboCyan),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.RocketLaunch, contentDescription = null, tint = Color.Black)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (state.isBoosting) "Boosting..." else "BOOST",
                                color = Color.Black,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { (tel?.usedRamPercent ?: 0) / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape),
                        color = if ((tel?.usedRamPercent ?: 0) > 80) TurboOrange else TurboCyan,
                        trackColor = DarkBg
                    )
                }
            }
        }

        // Telemetri Suhu Baterai & Penyimpanan
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricMiniCard(
                    modifier = Modifier.weight(1f),
                    title = "Suhu Baterai",
                    value = if (tel != null) String.format(Locale.US, "%.1f°C", tel.batteryTempC) else "--",
                    subtitle = if (tel != null) "Daya ${tel.batteryLevel}%" else "",
                    accent = if ((tel?.batteryTempC ?: 30f) >= 41f) TurboOrange else TurboGreen
                )
                MetricMiniCard(
                    modifier = Modifier.weight(1f),
                    title = "Sisa Memori",
                    value = if (tel != null) String.format(Locale.US, "%.1f GB", tel.freeStorageGb) else "--",
                    subtitle = if (tel != null) "Dari ${String.format(Locale.US, "%.0f", tel.totalStorageGb)} GB" else "",
                    accent = TurboCyan
                )
            }
        }

        // Pilihan Profil Performa
        item {
            Text(
                text = "Profil Performa Helio G85",
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp
            )
        }

        items(PerformanceMode.entries) { mode ->
            val selected = state.activeMode == mode
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectMode(mode) },
                colors = CardDefaults.cardColors(
                    containerColor = if (selected) Color(0xFF132634) else CardBg
                ),
                border = BorderStroke(1.dp, if (selected) TurboCyan else CardBorder),
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = selected,
                        onClick = { onSelectMode(mode) },
                        colors = RadioButtonDefaults.colors(selectedColor = TurboCyan)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(mode.title, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(mode.desc, color = TextSecondary, fontSize = 12.sp)
                    }
                }
            }
        }

        // Kartu OTA Updater
        item {
            OtaUpdateCard(state = state, onCheckOta = onCheckOta)
        }

        // Log Konsol Real-Time
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0A0D12)),
                border = BorderStroke(1.dp, CardBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Log Eksekusi", color = TurboCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(6.dp))
                    state.logs.take(6).forEach { log ->
                        Text(
                            text = "> $log",
                            color = TextSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ShizukuStatusCard(status: ShizukuStatus, onRequestShizuku: () -> Unit) {
    val (bg, border, title, subtitle) = when (status) {
        ShizukuStatus.READY -> listOf(
            Color(0xFF0F291E), TurboGreen,
            "Shizuku Terhubung (Mode Penuh)",
            "Kontrol animasi 0.5x, trim cache global, & Joyose limiter aktif."
        )
        ShizukuStatus.PERMISSION_REQUIRED -> listOf(
            Color(0xFF2B1E10), TurboOrange,
            "Izin Shizuku Diperlukan",
            "Ketuk untuk memberikan akses Shizuku ke RoyTurbo 12C."
        )
        ShizukuStatus.NOT_RUNNING -> listOf(
            CardBg, CardBorder,
            "Mode Standar (Shizuku Tidak Aktif)",
            "Jalankan layanan Shizuku via Wireless Debugging untuk fitur penuh."
        )
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = status == ShizukuStatus.PERMISSION_REQUIRED) { onRequestShizuku() },
        colors = CardDefaults.cardColors(containerColor = bg as Color),
        border = BorderStroke(1.dp, border as Color),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(border)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(title as String, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(subtitle as String, color = TextSecondary, fontSize = 11.sp)
            }
        }
    }
}

@Composable
fun MetricMiniCard(
    modifier: Modifier,
    title: String,
    value: String,
    subtitle: String,
    accent: Color
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = CardBg),
        border = BorderStroke(1.dp, CardBorder),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, color = TextSecondary, fontSize = 12.sp)
            Spacer(modifier = Modifier.height(4.dp))
            Text(value, color = accent, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Text(subtitle, color = TextSecondary, fontSize = 11.sp)
        }
    }
}

@Composable
fun Redmi12CTweakTab(
    modifier: Modifier,
    state: TurboUiState,
    onToggleJoyose: (Boolean) -> Unit,
    onToggleFanTurbo: (Boolean) -> Unit,
    onOpenDevOptions: () -> Unit
) {
    val context = LocalContext.current
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardBg),
                border = BorderStroke(1.dp, CardBorder),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Kontrol Pembatas Performa Xiaomi",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Menonaktifkan sementara com.xiaomi.joyose & com.miui.powerkeeper mencegah penurunan FPS agresif saat bermain game di Redmi 12C. Pantau suhu baterai agar tetap di bawah 42°C.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Bypass Joyose & PowerKeeper", color = TextPrimary, fontSize = 14.sp)
                        Switch(
                            checked = state.joyoseDisabled,
                            onCheckedChange = onToggleJoyose,
                            colors = SwitchDefaults.colors(checkedThumbColor = TurboCyan)
                        )
                    }
                }
            }
        }

        item {
            FanTurboOverlayCard(
                enabled = state.fanTurboEnabled,
                onToggle = onToggleFanTurbo,
                onOpenUsageAccess = {
                    try {
                        context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    } catch (_: Exception) {
                        context.startActivity(Intent(Settings.ACTION_SETTINGS))
                    }
                }
            )
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardBg),
                border = BorderStroke(1.dp, CardBorder),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Rekomendasi Pengaturan MIUI / HyperOS", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("1. Matikan Penambahan Memori (Memory Extension) jika internal eMMC 5.1 terasa lambat.", color = TextSecondary, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("2. Atur Ukuran Buffer Logger ke 64K atau Mati di Opsi Pengembang.", color = TextSecondary, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("3. Gunakan Driver Grafis Sistem pada game berat di Opsi Pengembang.", color = TextSecondary, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onOpenDevOptions,
                        modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, TurboCyan)
                    ) {
                        Text("Buka Opsi Pengembang", color = TurboCyan)
                    }
                }
            }
        }
    }
}

@Composable
fun OtaUpdateCard(state: TurboUiState, onCheckOta: () -> Unit) {
    val checking = state.otaStatus == OtaStatus.CHECKING
    val downloading = state.otaStatus == OtaStatus.DOWNLOADING

    val (statusText, statusColor) = when (state.otaStatus) {
        OtaStatus.UP_TO_DATE -> "Sudah versi terbaru" to TurboGreen
        OtaStatus.UPDATE_AVAILABLE -> "Update tersedia: ${state.otaInfo?.versionName}" to TurboOrange
        OtaStatus.ERROR -> "Pemeriksaan gagal" to TurboOrange
        else -> "Periksa pembaruan dari GitHub" to TextSecondary
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = CardBg),
        border = BorderStroke(1.dp, CardBorder),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.SystemUpdate,
                        contentDescription = null,
                        tint = TurboCyan,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text("OTA Updater", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            text = "Versi saat ini: ${BuildConfig.VERSION_NAME}",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
                Button(
                    onClick = onCheckOta,
                    enabled = !checking && !downloading,
                    colors = ButtonDefaults.buttonColors(containerColor = TurboCyan),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    if (checking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = Color.Black,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cek...", color = Color.Black, fontWeight = FontWeight.Bold)
                    } else {
                        Text("Cek Update", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (downloading) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Mengunduh update... ${state.otaProgress.coerceAtLeast(0)}%",
                    color = TurboCyan,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { state.otaProgress.coerceIn(0, 100) / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = TurboCyan,
                    trackColor = DarkBg
                )
            } else {
                Spacer(modifier = Modifier.height(8.dp))
                Text(statusText, color = statusColor, fontSize = 12.sp)
                state.otaMessage?.let {
                    Text(it, color = TurboOrange, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
fun OtaUpdateDialog(
    state: TurboUiState,
    onDownloadInstall: () -> Unit,
    onDismiss: () -> Unit
) {
    val info = state.otaInfo ?: return
    val downloading = state.otaStatus == OtaStatus.DOWNLOADING

    AlertDialog(
        onDismissRequest = { if (!downloading) onDismiss() },
        title = {
            Text("Pembaruan Tersedia", color = TextPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Column {
                Text(
                    text = "Versi baru: ${info.versionName}",
                    color = TurboCyan,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = info.changelog.ifBlank { "Perbaikan & peningkatan stabilitas." },
                    color = TextSecondary,
                    fontSize = 12.sp
                )
                if (downloading) {
                    Spacer(modifier = Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { state.otaProgress.coerceIn(0, 100) / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape),
                        color = TurboCyan,
                        trackColor = DarkBg
                    )
                    Text(
                        text = "Mengunduh... ${state.otaProgress.coerceAtLeast(0)}%",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                }
                state.otaMessage?.let {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(it, color = TurboOrange, fontSize = 11.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDownloadInstall,
                enabled = !downloading,
                colors = ButtonDefaults.buttonColors(containerColor = TurboCyan),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = if (downloading) "Mengunduh..." else "Download & Install",
                    color = Color.Black,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !downloading) {
                Text("Nanti", color = TextSecondary)
            }
        },
        containerColor = CardBg
    )
}

@Composable
fun FanTurboOverlayCard(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onOpenUsageAccess: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardBg),
        border = BorderStroke(1.dp, if (enabled) TurboCyan else CardBorder),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-Optimize & Floating Fan Turbo",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Deteksi otomatis saat masuk game, boost RAM + banner Fan Turbo melayang, dan pop-up aplikasi cepat (WhatsApp, TikTok, Instagram, Threads).",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(checkedThumbColor = TurboCyan)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Izin yang dibutuhkan: 'Tampilkan di atas aplikasi lain' dan 'Akses penggunaan' (Usage Access) untuk deteksi game.",
                color = TextSecondary,
                fontSize = 11.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onOpenUsageAccess,
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, TurboCyan)
            ) {
                Icon(Icons.Default.Settings, contentDescription = null, tint = TurboCyan, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Buka Usage Access", color = TurboCyan, fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun AppFreezeTab(
    modifier: Modifier,
    state: TurboUiState,
    onForceStopApp: (com.royvan.royturbo12c.utils.AppRamInfo) -> Unit
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 12.dp)
    ) {
        item {
            Text(
                text = "Aplikasi Terinstal (${state.userApps.size})",
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
            Text(
                text = "Ketuk Stop untuk menghentikan proses latar belakang secara paksa (memerlukan Shizuku).",
                color = TextSecondary,
                fontSize = 12.sp
            )
        }

        items(state.userApps, key = { it.packageName }) { app ->
            Card(
                colors = CardDefaults.cardColors(containerColor = CardBg),
                border = BorderStroke(1.dp, CardBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = app.appName,
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = app.packageName,
                            color = TextSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(onClick = { onForceStopApp(app) }) {
                        Text("Stop", color = TurboOrange, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
