package com.royvan.royturbo12c

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import android.content.Intent
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.royvan.royturbo12c.ui.theme.*
import com.royvan.royturbo12c.service.GameTurboOverlayService
import com.royvan.royturbo12c.utils.DndManager
import com.royvan.royturbo12c.utils.GameCacheHelper
import com.royvan.royturbo12c.utils.GameSpacePrefs
import com.royvan.royturbo12c.utils.InstalledAppEntry
import com.royvan.royturbo12c.utils.OverlayPrefs
import com.royvan.royturbo12c.utils.StatsPrefs
import com.royvan.royturbo12c.viewmodel.TurboUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AppIconImage(packageName: String, size: androidx.compose.ui.unit.Dp = 36.dp) {
    val context = LocalContext.current
    val icon = remember(packageName) {
        try {
            context.packageManager.getApplicationIcon(packageName).toBitmap().asImageBitmap()
        } catch (e: Exception) {
            null
        }
    }
    if (icon != null) {
        Image(
            bitmap = icon,
            contentDescription = null,
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(8.dp))
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(8.dp))
                .background(CardBg),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = packageName.take(1).uppercase(),
                color = TurboCyan,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun GamePickerDialog(
    selected: Set<String>,
    onToggle: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var installedApps by remember { mutableStateOf<List<InstalledAppEntry>>(emptyList()) }

    // Muat ulang daftar aplikasi setiap kali dialog dibuka
    LaunchedEffect(Unit) {
        installedApps = withContext(Dispatchers.IO) {
            GameSpacePrefs.getInstalledUserApps(context)
        }
    }

    val filtered = remember(query, installedApps) {
        if (query.isBlank()) installedApps
        else installedApps.filter {
            it.appName.contains(query, ignoreCase = true) ||
                it.packageName.contains(query, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Pilih Game", color = TextPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Cari aplikasi...", color = TextSecondary) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = TurboCyan
                    )
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (installedApps.isEmpty()) {
                    Text(
                        text = "Memuat daftar aplikasi...",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                ) {
                    items(filtered.take(300), key = { it.packageName }) { app ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggle(app.packageName) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = app.packageName in selected,
                                onCheckedChange = { onToggle(app.packageName) },
                                colors = CheckboxDefaults.colors(checkedColor = TurboCyan)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            AppIconImage(packageName = app.packageName, size = 32.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.appName,
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = app.packageName,
                                    color = TextSecondary,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Selesai", color = TurboCyan, fontWeight = FontWeight.Bold)
            }
        },
        containerColor = CardBg
    )
}

@Composable
fun GameMenuTab(
    modifier: Modifier,
    state: TurboUiState,
    onToggleGame: (String) -> Unit,
    onStabilizeGame: (String?) -> Unit,
    onLaunchGame: (String) -> Unit,
    onLaunchGameWithStabilize: (String) -> Unit
) {
    val context = LocalContext.current
    var showPicker by remember { mutableStateOf(false) }
    var statsRefresh by remember { mutableIntStateOf(0) }
    val tel = state.telemetry

    // Statistik sesi dimuat ulang setiap boost selesai atau manual refresh
    val stats = remember(statsRefresh, state.isBoosting) {
        StatsPrefs.getSnapshot(context)
    }

    val gameList = remember(state.gamePackages, state.userApps) {
        state.gamePackages.mapNotNull { pkg ->
            val name = state.userApps.firstOrNull { it.packageName == pkg }?.appName
                ?: try {
                    context.packageManager
                        .getApplicationLabel(context.packageManager.getApplicationInfo(pkg, 0))
                        .toString()
                } catch (e: Exception) {
                    pkg
                }
            pkg to name
        }.sortedBy { it.second.lowercase() }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.SportsEsports,
                        contentDescription = null,
                        tint = TurboCyan,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Menu Game",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                }
                TextButton(onClick = { showPicker = true }) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = TurboCyan, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Pilih Game", color = TurboCyan, fontWeight = FontWeight.Bold)
                }
            }
        }

        item {
            DndAutoModeCard()
        }

        item {
            MiniHudToggleCard()
        }

        item {
            StatsSessionCard(
                stats = stats,
                onReset = {
                    StatsPrefs.resetAll(context)
                    statsRefresh++
                    Toast.makeText(context, "Statistik direset", Toast.LENGTH_SHORT).show()
                }
            )
        }

        item {
            GameCacheCard()
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardBg),
                border = BorderStroke(1.dp, CardBorder),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("Stabilkan Game", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        text = "RAM tersedia: ${tel?.availRamMb ?: "--"} MB",
                        color = TurboCyan,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = { onStabilizeGame(null) },
                        enabled = !state.isBoosting,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = TurboCyan),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Bolt, contentDescription = null, tint = Color.Black)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (state.isBoosting) "Memproses..." else "Stabilkan Game",
                            color = Color.Black,
                            fontWeight = FontWeight.Bold
                        )
                    }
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

        if (gameList.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardBg),
                    border = BorderStroke(1.dp, CardBorder),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Belum ada game dipilih.",
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Tekan \"+ Pilih Game\" untuk menambahkan game favorit Anda.",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        items(gameList, key = { it.first }) { (pkg, name) ->
            Card(
                colors = CardDefaults.cardColors(containerColor = CardBg),
                border = BorderStroke(1.dp, CardBorder),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppIconImage(packageName = pkg, size = 40.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = name,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = pkg,
                                color = TextSecondary,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { onToggleGame(pkg) }) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Hapus game",
                                tint = TurboOrange,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onLaunchGameWithStabilize(pkg) },
                            enabled = !state.isBoosting,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = TurboCyan),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) {
                            Text("Stabilkan & Main", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = { onLaunchGame(pkg) },
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, CardBorder),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) {
                            Text("Buka", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }

    if (showPicker) {
        GamePickerDialog(
            selected = state.gamePackages,
            onToggle = onToggleGame,
            onDismiss = { showPicker = false }
        )
    }
}

@Composable
fun DndAutoModeCard() {
    val context = LocalContext.current
    var autoDnd by remember { mutableStateOf(DndManager.isAutoDndEnabled(context)) }

    Card(
        colors = CardDefaults.cardColors(containerColor = CardBg),
        border = BorderStroke(1.dp, if (autoDnd) TurboCyan else CardBorder),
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
                        text = "Mode DND Otomatis",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Aktifkan Jangan Ganggu (prioritas) saat masuk game dan pulihkan saat keluar.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
                Switch(
                    checked = autoDnd,
                    onCheckedChange = { enabled ->
                        if (enabled) {
                            if (DndManager.hasPolicyPermission(context)) {
                                DndManager.setAutoDndEnabled(context, true)
                                autoDnd = true
                            } else {
                                Toast.makeText(
                                    context,
                                    "Aktifkan izin Jangan Ganggu untuk RoyTurbo 12C",
                                    Toast.LENGTH_SHORT
                                ).show()
                                DndManager.openPolicySettings(context)
                            }
                        } else {
                            DndManager.setAutoDndEnabled(context, false)
                            autoDnd = false
                        }
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = TurboCyan)
                )
            }
        }
    }
}

@Composable
fun MiniHudToggleCard() {
    val context = LocalContext.current
    var miniHud by remember { mutableStateOf(OverlayPrefs.isMiniHudEnabled(context)) }

    Card(
        colors = CardDefaults.cardColors(containerColor = CardBg),
        border = BorderStroke(1.dp, if (miniHud) TurboCyan else CardBorder),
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
                        text = "Mini HUD Melayang",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tampilkan suhu & penggunaan RAM melayang saat bermain. Bisa digeser posisinya.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
                Switch(
                    checked = miniHud,
                    onCheckedChange = { enabled ->
                        OverlayPrefs.setMiniHudEnabled(context, enabled)
                        miniHud = enabled
                        try {
                            context.startService(
                                Intent(context, GameTurboOverlayService::class.java).apply {
                                    action = GameTurboOverlayService.ACTION_REFRESH_HUD
                                }
                            )
                        } catch (_: Exception) {
                        }
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = TurboCyan)
                )
            }
        }
    }
}

@Composable
fun StatsSessionCard(
    stats: com.royvan.royturbo12c.utils.TurboStatsSnapshot,
    onReset: () -> Unit
) {
    val context = LocalContext.current
    Card(
        colors = CardDefaults.cardColors(containerColor = CardBg),
        border = BorderStroke(1.dp, CardBorder),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Statistik & Riwayat Sesi",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                TextButton(onClick = onReset) {
                    Text("Reset Statistik", color = TurboOrange, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatsMetricBox(
                    modifier = Modifier.weight(1f),
                    title = "Sesi Minggu Ini",
                    value = "${stats.sessionsThisWeek}"
                )
                StatsMetricBox(
                    modifier = Modifier.weight(1f),
                    title = "Total RAM Bebas",
                    value = "${stats.totalFreedMb} MB"
                )
                StatsMetricBox(
                    modifier = Modifier.weight(1f),
                    title = "Rata-rata Boost",
                    value = "${stats.avgFreedMb} MB"
                )
            }
            if (stats.peakTempByGame.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Suhu Puncak per Game",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                stats.peakTempByGame.entries
                    .sortedByDescending { it.value }
                    .forEach { (pkg, temp) ->
                        val label = StatsPrefs.resolveAppLabel(context, pkg)
                        Text(
                            text = "$label: ${String.format(java.util.Locale.US, "%.1f", temp)}°C",
                            color = TurboCyan,
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
            }
        }
    }
}

@Composable
fun GameCacheCard() {
    val context = LocalContext.current
    var refreshKey by remember { mutableIntStateOf(0) }
    Card(
        colors = CardDefaults.cardColors(containerColor = CardBg),
        border = BorderStroke(1.dp, CardBorder),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Cache Media Game",
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Buka Penyimpanan HP untuk membersihkan cache/media game, atau buka Info aplikasi game untuk Clear Cache manual.",
                color = TextSecondary,
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = { GameCacheHelper.openDeviceStorageSettings(context) },
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, TurboCyan)
            ) {
                Icon(Icons.Default.Storage, contentDescription = null, tint = TurboCyan, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Buka Penyimpanan HP", color = TurboCyan, fontSize = 12.sp)
            }
            Spacer(modifier = Modifier.height(8.dp))
            val games = remember(refreshKey) {
                GameCacheHelper.getTrackedGameEntries(context)
            }
            if (games.isEmpty()) {
                Text(
                    text = "Belum ada game dipilih. Tekan \"+ Pilih Game\" untuk menambahkan.",
                    color = TextSecondary,
                    fontSize = 11.sp
                )
            } else {
                games.forEach { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppIconImage(packageName = entry.packageName, size = 28.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = entry.appName,
                            color = TextPrimary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = {
                            GameCacheHelper.openGameAppInfo(context, entry.packageName)
                        }) {
                            Text("Info / Cache", color = TurboCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StatsMetricBox(modifier: Modifier, title: String, value: String) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF0A0D12))
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = value,
            color = TurboCyan,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = title,
            color = TextSecondary,
            fontSize = 10.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
