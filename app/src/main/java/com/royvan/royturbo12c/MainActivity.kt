package com.royvan.royturbo12c

import android.content.Intent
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.royvan.royturbo12c.service.GameTurboOverlayService
import com.royvan.royturbo12c.ui.theme.*
import com.royvan.royturbo12c.utils.NetworkPingUtils
import com.royvan.royturbo12c.utils.PermissionUtils
import com.royvan.royturbo12c.utils.PingResult
import com.royvan.royturbo12c.utils.ThemePrefs
import com.royvan.royturbo12c.utils.TurboAccentTheme
import kotlinx.coroutines.launch
import com.royvan.royturbo12c.viewmodel.OtaStatus
import com.royvan.royturbo12c.viewmodel.PerformanceMode
import com.royvan.royturbo12c.viewmodel.TurboUiState
import com.royvan.royturbo12c.viewmodel.TurboViewModel
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val viewModel: TurboViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
                        onClearRam = { viewModel.clearRamAndCache() },
                        onActivateBoostMode = { viewModel.activateBoostMode() },
                        onClearBackgroundApps = { viewModel.clearAllBackgroundAppsClean() },
                        onToggleFanTurbo = { viewModel.setFanTurboEnabled(it) },
                        onOpenAppDetails = { viewModel.openAppDetails(it) },
                        onToggleGame = { viewModel.toggleGamePackage(it) },
                        onStabilizeGame = { viewModel.stabilizeGame(it) },
                        onLaunchGame = { viewModel.launchGame(it) },
                        onLaunchGameWithStabilize = { viewModel.launchGameWithStabilize(it) },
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoyTurboScreen(
    state: TurboUiState,
    onBoostClick: () -> Unit,
    onSelectMode: (PerformanceMode) -> Unit,
    onClearRam: () -> Unit,
    onActivateBoostMode: () -> Unit,
    onClearBackgroundApps: () -> Unit,
    onToggleFanTurbo: (Boolean) -> Unit,
    onOpenAppDetails: (com.royvan.royturbo12c.utils.AppRamInfo) -> Unit,
    onToggleGame: (String) -> Unit,
    onStabilizeGame: (String?) -> Unit,
    onLaunchGame: (String) -> Unit,
    onLaunchGameWithStabilize: (String) -> Unit,
    onRefresh: () -> Unit,
    onCheckOta: () -> Unit,
    onDownloadInstallOta: () -> Unit,
    onDismissOtaMessage: () -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }

    // Terapkan tema aksen tersimpan saat aplikasi dibuka
    LaunchedEffect(Unit) {
        val theme = ThemePrefs.getAccentTheme(context)
        setTurboAccentColor(Color(android.graphics.Color.parseColor(theme.primaryHex)))
    }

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
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.SportsEsports, contentDescription = null) },
                    label = { Text("Game") }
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
                onClearRam = onClearRam,
                onActivateBoostMode = onActivateBoostMode,
                onClearBackgroundApps = onClearBackgroundApps,
                onCheckOta = onCheckOta
            )
            1 -> Redmi12CTweakTab(
                modifier = Modifier.padding(padding),
                state = state,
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
                onOpenAppDetails = onOpenAppDetails
            )
            3 -> GameMenuTab(
                modifier = Modifier.padding(padding),
                state = state,
                onToggleGame = onToggleGame,
                onStabilizeGame = onStabilizeGame,
                onLaunchGame = onLaunchGame,
                onLaunchGameWithStabilize = onLaunchGameWithStabilize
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
    onClearRam: () -> Unit,
    onActivateBoostMode: () -> Unit,
    onClearBackgroundApps: () -> Unit,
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
        // Menu Aksi Cepat: Bersihkan RAM, Boost Mode, Bersihkan Apps Latar
        item {
            QuickActionsCard(
                state = state,
                onClearRam = onClearRam,
                onActivateBoostMode = onActivateBoostMode,
                onClearBackgroundApps = onClearBackgroundApps
            )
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
fun QuickActionsCard(
    state: TurboUiState,
    onClearRam: () -> Unit,
    onActivateBoostMode: () -> Unit,
    onClearBackgroundApps: () -> Unit
) {
    val tel = state.telemetry
    Card(
        colors = CardDefaults.cardColors(containerColor = CardBg),
        border = BorderStroke(1.dp, CardBorder),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Menu Aksi Cepat",
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
            Text(
                text = "RAM tersedia: ${tel?.availRamMb ?: "--"} MB",
                color = TurboCyan,
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickActionButton(
                    modifier = Modifier.weight(1f),
                    title = "Bersihkan RAM",
                    subtitle = "RAM & cache",
                    icon = Icons.Default.Memory,
                    enabled = !state.isBoosting,
                    onClick = onClearRam
                )
                QuickActionButton(
                    modifier = Modifier.weight(1f),
                    title = "Boost Mode",
                    subtitle = "Turbo G85",
                    icon = Icons.Default.RocketLaunch,
                    enabled = !state.isBoosting,
                    highlight = state.activeMode == PerformanceMode.TURBO,
                    onClick = onActivateBoostMode
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            QuickActionButton(
                modifier = Modifier.fillMaxWidth(),
                title = "Bersihkan Apps Latar",
                subtitle = "Hentikan semua proses background non-sistem",
                icon = Icons.Default.DeleteSweep,
                enabled = !state.isBoosting,
                onClick = onClearBackgroundApps
            )
            if (state.isBoosting) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = TurboCyan,
                    trackColor = DarkBg
                )
            }
        }
    }
}

@Composable
fun QuickActionButton(
    modifier: Modifier,
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    highlight: Boolean = false,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.clickable(enabled = enabled, onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (highlight) Color(0xFF132634) else CardBg
        ),
        border = BorderStroke(1.dp, if (highlight) TurboCyan else CardBorder),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = TurboCyan, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                title,
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                subtitle,
                color = TextSecondary,
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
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
            PermissionStatusCard()
        }

        item {
            AccentThemeCard()
        }

        item {
            LowBatteryGuardCard()
        }

        item {
            PingCheckCard()
        }

        item {
            VpnRecommendationCard()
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
fun PermissionStatusCard() {
    val context = LocalContext.current
    var refreshKey by remember { mutableIntStateOf(0) }
    val usageOk = remember(refreshKey) { PermissionUtils.hasUsageStatsPermission(context) }
    val writeOk = remember(refreshKey) { PermissionUtils.hasWriteSettingsPermission(context) }

    Card(
        colors = CardDefaults.cardColors(containerColor = CardBg),
        border = BorderStroke(1.dp, CardBorder),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Status Izin",
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
            PermissionStatusRow(
                title = "Usage Access",
                granted = usageOk,
                onOpen = {
                    PermissionUtils.openUsageStatsSettings(context)
                    refreshKey++
                }
            )
            Spacer(modifier = Modifier.height(8.dp))
            PermissionStatusRow(
                title = "Write Settings",
                granted = writeOk,
                onOpen = {
                    PermissionUtils.openWriteSettings(context)
                    refreshKey++
                }
            )
        }
    }
}

@Composable
fun AccentThemeCard() {
    val context = LocalContext.current
    var selected by remember { mutableStateOf(ThemePrefs.getAccentTheme(context)) }

    Card(
        colors = CardDefaults.cardColors(containerColor = CardBg),
        border = BorderStroke(1.dp, CardBorder),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Tema Aksen",
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Ubah warna aksen aplikasi & overlay Fan Turbo 3D.",
                color = TextSecondary,
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TurboAccentTheme.entries.forEach { theme ->
                    val isSelected = selected == theme
                    val accent = Color(android.graphics.Color.parseColor(theme.primaryHex))
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            ThemePrefs.setAccentTheme(context, theme)
                            selected = theme
                            setTurboAccentColor(accent)
                            if (Settings.canDrawOverlays(context)) {
                                try {
                                    context.startService(
                                        Intent(context, GameTurboOverlayService::class.java).apply {
                                            action = GameTurboOverlayService.ACTION_REFRESH_THEME
                                        }
                                    )
                                } catch (_: Exception) {
                                }
                            }
                        },
                        label = {
                            Text(
                                text = theme.displayName,
                                color = if (isSelected) Color.Black else TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent,
                            selectedLabelColor = Color.Black
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = if (isSelected) accent else CardBorder,
                            selectedBorderColor = accent,
                            borderWidth = 1.dp
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
fun LowBatteryGuardCard() {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(ThemePrefs.isLowBatteryGuardEnabled(context)) }

    Card(
        colors = CardDefaults.cardColors(containerColor = CardBg),
        border = BorderStroke(1.dp, if (enabled) TurboCyan else CardBorder),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Mode Hemat Daya Darurat",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Saat baterai < 20%, auto-boost dijeda dan mode hemat daya diaktifkan.",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = { value ->
                    ThemePrefs.setLowBatteryGuardEnabled(context, value)
                    enabled = value
                },
                colors = SwitchDefaults.colors(checkedThumbColor = TurboCyan)
            )
        }
    }
}

@Composable
fun PingCheckCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var networkType by remember { mutableStateOf(NetworkPingUtils.getCurrentNetworkType(context)) }
    var results by remember { mutableStateOf<List<PingResult>?>(null) }
    var testing by remember { mutableStateOf(false) }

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
                    Text(
                        text = "Cek Ping & Jaringan Cepat",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Text(
                        text = "Jaringan aktif: $networkType",
                        color = TurboCyan,
                        fontSize = 12.sp
                    )
                }
                Button(
                    onClick = {
                        testing = true
                        results = null
                        scope.launch {
                            networkType = NetworkPingUtils.getCurrentNetworkType(context)
                            results = NetworkPingUtils.runQuickPingSuite(context)
                            testing = false
                        }
                    },
                    enabled = !testing,
                    colors = ButtonDefaults.buttonColors(containerColor = TurboCyan),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    if (testing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            color = Color.Black,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = if (testing) "Menguji..." else "Tes Ping Sekarang",
                        color = Color.Black,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }
            if (results != null) {
                Spacer(modifier = Modifier.height(10.dp))
                results!!.forEach { r ->
                    val color = when {
                        r.pingMs < 0 -> TurboOrange
                        r.pingMs < 50 -> TurboGreen
                        r.pingMs < 100 -> TurboCyan
                        r.pingMs < 160 -> TurboOrange
                        else -> Color(0xFFFF5252)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(r.hostLabel, color = TextPrimary, fontSize = 13.sp)
                        Text(
                            text = if (r.pingMs < 0) "${r.statusText} • Timeout" else "${r.pingMs} ms • ${r.statusText}",
                            color = color,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun VpnRecommendationCard() {
    val context = LocalContext.current

    Card(
        colors = CardDefaults.cardColors(containerColor = CardBg),
        border = BorderStroke(1.dp, CardBorder),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Rekomendasi VPN Gaming (Latensi Rendah)",
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "VPN ringan untuk mengurangi ping & packet loss di Redmi 12C.",
                color = TextSecondary,
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
            NetworkPingUtils.RECOMMENDED_VPNS.forEach { vpn ->
                val installed = remember(vpn.packageName) {
                    NetworkPingUtils.isPackageInstalled(context, vpn.packageName)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = vpn.name,
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFF132634))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = vpn.badge,
                                    color = TurboCyan,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Text(
                            text = vpn.description,
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = { NetworkPingUtils.openOrInstallVpn(context, vpn) },
                        border = BorderStroke(1.dp, if (installed) TurboGreen else TurboCyan),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (installed) "Buka" else "Install",
                            color = if (installed) TurboGreen else TurboCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PermissionStatusRow(title: String, granted: Boolean, onOpen: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (granted) TurboGreen else TurboOrange)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(title, color = TextPrimary, fontSize = 13.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (granted) "Aktif" else "Belum Aktif",
                color = if (granted) TurboGreen else TurboOrange,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(onClick = onOpen) {
                Text("Atur", color = TurboCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
    onOpenAppDetails: (com.royvan.royturbo12c.utils.AppRamInfo) -> Unit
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
                text = "Ketuk Info untuk membuka halaman aplikasi. Gunakan 'Force stop' manual jika aplikasi membandel.",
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
                    TextButton(onClick = { onOpenAppDetails(app) }) {
                        Text("Info", color = TurboOrange, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
