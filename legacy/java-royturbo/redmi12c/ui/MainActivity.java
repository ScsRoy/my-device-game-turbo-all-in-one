package com.royturbo.redmi12c.ui;

import android.content.Intent;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.switchmaterial.SwitchMaterial;
import com.royturbo.redmi12c.R;
import com.royturbo.redmi12c.core.AppScanner;
import com.royturbo.redmi12c.core.BoosterEngine;
import com.royturbo.redmi12c.core.DeviceMonitor;
import com.royturbo.redmi12c.core.TurboPrefs;
import com.royturbo.redmi12c.services.OverlayService;
import com.royturbo.redmi12c.services.TurboVpnService;
import com.royturbo.redmi12c.ui.adapters.GameAdapter;
import com.royturbo.redmi12c.ui.views.CyberGaugeView;
import com.royturbo.redmi12c.ui.views.PingGraphView;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Dashboard utama RoyTurbo 12C (Cyber/Robotic Game Booster untuk Redmi 12C).
 */
public class MainActivity extends AppCompatActivity {

    private TurboPrefs prefs;
    private DeviceMonitor monitor;
    private BoosterEngine booster;
    private AppScanner scanner;

    private CyberGaugeView gaugeRam;
    private PingGraphView pingGraph;
    private TextView tvRamDetail;
    private TextView tvBoostStatus;
    private TextView tvTempValue;
    private TextView tvBatteryValue;
    private TextView tvStorageValue;
    private TextView tvPingValue;
    private TextView tvGamesCount;
    private TextView tvEmptyGames;

    private TextView chipEco;
    private TextView chipBalanced;
    private TextView chipWild;
    private Button btnToggleVpn;
    private Button btnToggleHud;
    private SwitchMaterial swDndFocus;
    private SwitchMaterial swLockBrightness;

    private GameAdapter gameAdapter;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();
    private boolean monitoring = false;

    private final ActivityResultLauncher<Intent> vpnPermLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK) {
                    startVpnServiceInternal();
                } else {
                    Toast.makeText(this, "Izin VPN diperlukan untuk Local Firewall.", Toast.LENGTH_SHORT).show();
                }
            });

    private final Runnable telemetryTick = new Runnable() {
        @Override
        public void run() {
            if (!monitoring) {
                return;
            }
            refreshTelemetry();
            mainHandler.postDelayed(this, 2500L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = new TurboPrefs(this);
        monitor = new DeviceMonitor(this);
        booster = new BoosterEngine(this);
        scanner = new AppScanner(this);

        bindViews();
        setupListeners();
        applyProfileChips(prefs.getProfile());
        loadGames();
    }

    private void bindViews() {
        TextView tvDeviceBadge = findViewById(R.id.tv_device_badge);
        tvDeviceBadge.setText(monitor.getDeviceLabel());

        gaugeRam = findViewById(R.id.gauge_ram);
        pingGraph = findViewById(R.id.ping_graph);
        tvRamDetail = findViewById(R.id.tv_ram_detail);
        tvBoostStatus = findViewById(R.id.tv_boost_status);
        tvTempValue = findViewById(R.id.tv_temp_value);
        tvBatteryValue = findViewById(R.id.tv_battery_value);
        tvStorageValue = findViewById(R.id.tv_storage_value);
        tvPingValue = findViewById(R.id.tv_ping_value);
        tvGamesCount = findViewById(R.id.tv_games_count);
        tvEmptyGames = findViewById(R.id.tv_empty_games);

        chipEco = findViewById(R.id.chip_eco);
        chipBalanced = findViewById(R.id.chip_balanced);
        chipWild = findViewById(R.id.chip_wild);
        btnToggleVpn = findViewById(R.id.btn_toggle_vpn);
        btnToggleHud = findViewById(R.id.btn_toggle_hud);
        swDndFocus = findViewById(R.id.sw_dnd_focus);
        swLockBrightness = findViewById(R.id.sw_lock_brightness);

        RecyclerView rvGames = findViewById(R.id.rv_games);
        rvGames.setLayoutManager(new LinearLayoutManager(this));
        gameAdapter = new GameAdapter(this::boostAndLaunchGame);
        rvGames.setAdapter(gameAdapter);
    }

    private void setupListeners() {
        ImageButton btnPermissions = findViewById(R.id.btn_open_permissions);
        Button btnTurboBoost = findViewById(R.id.btn_turbo_boost);
        Button btnFirewallApps = findViewById(R.id.btn_firewall_apps);
        Button btnDeepClean = findViewById(R.id.btn_deep_clean);

        btnPermissions.setOnClickListener(v -> startActivity(new Intent(this, PermissionsActivity.class)));
        btnFirewallApps.setOnClickListener(v -> startActivity(new Intent(this, FirewallActivity.class)));

        chipEco.setOnClickListener(v -> selectProfile(TurboPrefs.PROFILE_ECO));
        chipBalanced.setOnClickListener(v -> selectProfile(TurboPrefs.PROFILE_BALANCED));
        chipWild.setOnClickListener(v -> selectProfile(TurboPrefs.PROFILE_WILD));

        btnTurboBoost.setOnClickListener(v -> executeBoost(null));
        btnToggleVpn.setOnClickListener(v -> toggleFirewallVpn());
        btnToggleHud.setOnClickListener(v -> toggleFloatingHud());

        btnDeepClean.setOnClickListener(v -> {
            int queued = booster.startDeepForceStopQueue();
            if (queued == -1) {
                Toast.makeText(this, "Aktifkan Aksesibilitas RoyTurbo di Pusat Izin.", Toast.LENGTH_LONG).show();
                startActivity(new Intent(this, PermissionsActivity.class));
            } else if (queued == 0) {
                Toast.makeText(this, "Centang aplikasi dulu di Firewall & Apps.", Toast.LENGTH_SHORT).show();
                startActivity(new Intent(this, FirewallActivity.class));
            } else {
                Toast.makeText(this, "Memulai Force-Stop otomatis untuk " + queued + " aplikasi.", Toast.LENGTH_SHORT).show();
            }
        });

        swDndFocus.setChecked(prefs.isDndEnabled());
        swDndFocus.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked && !booster.hasDndPermission()) {
                buttonView.setChecked(false);
                Toast.makeText(this, "Berikan izin Do Not Disturb di Pusat Izin.", Toast.LENGTH_SHORT).show();
                startActivity(new Intent(this, PermissionsActivity.class));
                return;
            }
            prefs.setDndEnabled(isChecked);
            booster.applyDnd(isChecked);
        });

        swLockBrightness.setChecked(prefs.isLockBrightnessEnabled());
        swLockBrightness.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked && !booster.hasWriteSettingsPermission()) {
                buttonView.setChecked(false);
                Toast.makeText(this, "Berikan izin Ubah Setelan Sistem di Pusat Izin.", Toast.LENGTH_SHORT).show();
                startActivity(new Intent(this, PermissionsActivity.class));
                return;
            }
            prefs.setLockBrightnessEnabled(isChecked);
            booster.applyBrightnessLock(isChecked);
        });
    }

    private void selectProfile(int profile) {
        prefs.setProfile(profile);
        applyProfileChips(profile);
    }

    private void applyProfileChips(int profile) {
        int cyan = ContextCompat.getColor(this, R.color.electric_cyan);
        int orange = ContextCompat.getColor(this, R.color.wild_orange);
        int muted = ContextCompat.getColor(this, R.color.text_secondary);

        chipEco.setBackgroundResource(profile == TurboPrefs.PROFILE_ECO ? R.drawable.bg_chip_selected_cyan : R.drawable.bg_chip_unselected);
        chipEco.setTextColor(profile == TurboPrefs.PROFILE_ECO ? cyan : muted);

        chipBalanced.setBackgroundResource(profile == TurboPrefs.PROFILE_BALANCED ? R.drawable.bg_chip_selected_cyan : R.drawable.bg_chip_unselected);
        chipBalanced.setTextColor(profile == TurboPrefs.PROFILE_BALANCED ? cyan : muted);

        chipWild.setBackgroundResource(profile == TurboPrefs.PROFILE_WILD ? R.drawable.bg_chip_selected_orange : R.drawable.bg_chip_unselected);
        chipWild.setTextColor(profile == TurboPrefs.PROFILE_WILD ? orange : muted);
    }

    private void executeBoost(String launchPackage) {
        tvBoostStatus.setText("OPTIMIZING HELIO G85...");
        ioExecutor.execute(() -> {
            BoosterEngine.BoostResult result = booster.performBoost(prefs.getProfile());
            mainHandler.post(() -> {
                String msg = String.format(Locale.US,
                        "BOOST OK • %d proses dirapikan • +%d MB bebas",
                        result.killedAttempts, result.freedMbEstimate);
                tvBoostStatus.setText(msg);
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                refreshTelemetry();

                if (launchPackage != null) {
                    Intent launch = getPackageManager().getLaunchIntentForPackage(launchPackage);
                    if (launch != null) {
                        startActivity(launch);
                    }
                }
            });
        });
    }

    private void boostAndLaunchGame(AppScanner.AppEntry game) {
        executeBoost(game.packageName);
    }

    private void toggleFirewallVpn() {
        if (TurboVpnService.isRunning) {
            Intent stop = new Intent(this, TurboVpnService.class);
            stop.setAction(TurboVpnService.ACTION_STOP);
            startService(stop);
            btnToggleVpn.setText(R.string.btn_vpn_start);
            return;
        }
        if (prefs.getBlockedApps().isEmpty()) {
            Toast.makeText(this, "Pilih minimal 1 aplikasi latar di Firewall & Apps.", Toast.LENGTH_SHORT).show();
            startActivity(new Intent(this, FirewallActivity.class));
            return;
        }
        Intent prepareIntent = VpnService.prepare(this);
        if (prepareIntent != null) {
            vpnPermLauncher.launch(prepareIntent);
        } else {
            startVpnServiceInternal();
        }
    }

    private void startVpnServiceInternal() {
        Intent start = new Intent(this, TurboVpnService.class);
        start.setAction(TurboVpnService.ACTION_START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(start);
        } else {
            startService(start);
        }
        btnToggleVpn.setText(R.string.btn_vpn_stop);
    }

    private void toggleFloatingHud() {
        if (OverlayService.isRunning) {
            Intent stop = new Intent(this, OverlayService.class);
            stop.setAction(OverlayService.ACTION_STOP);
            startService(stop);
            btnToggleHud.setText(R.string.btn_hud_start);
            return;
        }
        if (!booster.hasOverlayPermission()) {
            Toast.makeText(this, "Aktifkan izin Tampil di atas aplikasi dulu.", Toast.LENGTH_SHORT).show();
            startActivity(new Intent(this, PermissionsActivity.class));
            return;
        }
        Intent start = new Intent(this, OverlayService.class);
        start.setAction(OverlayService.ACTION_START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(start);
        } else {
            startService(start);
        }
        btnToggleHud.setText(R.string.btn_hud_stop);
    }

    private void loadGames() {
        ioExecutor.execute(() -> {
            List<AppScanner.AppEntry> games = scanner.scanGames(prefs.getSavedGamePackages());
            mainHandler.post(() -> {
                gameAdapter.submitList(games);
                tvGamesCount.setText(games.size() + " terdeteksi");
                tvEmptyGames.setVisibility(games.isEmpty() ? View.VISIBLE : View.GONE);
            });
        });
    }

    private void refreshTelemetry() {
        ioExecutor.execute(() -> {
            DeviceMonitor.DeviceStats stats = monitor.collectStats();
            int pingMs = monitor.measurePingMs("1.1.1.1", 443, 1200);
            mainHandler.post(() -> {
                gaugeRam.setPercent(stats.ramUsedPercent, true);
                tvRamDetail.setText(String.format(Locale.US,
                        "RAM: %.2f / %.2f GB%s",
                        (stats.ramTotalMb - stats.ramAvailMb) / 1024f,
                        stats.ramTotalMb / 1024f,
                        stats.cpuFreqMhz > 0 ? " • CPU " + stats.cpuFreqMhz + " MHz" : ""));
                tvTempValue.setText(String.format(Locale.US, "%.1f°C", stats.batteryTempC));
                tvBatteryValue.setText(stats.batteryLevel + "%");
                tvStorageValue.setText(String.format(Locale.US, "%.1f GB", stats.storageFreeGb));
                tvPingValue.setText(pingMs > 0 ? pingMs + " ms" : "TIMEOUT");
                pingGraph.addSample(pingMs);
                syncServiceButtons();
            });
        });
    }

    private void syncServiceButtons() {
        btnToggleVpn.setText(TurboVpnService.isRunning ? R.string.btn_vpn_stop : R.string.btn_vpn_start);
        btnToggleHud.setText(OverlayService.isRunning ? R.string.btn_hud_stop : R.string.btn_hud_start);
    }

    @Override
    protected void onResume() {
        super.onResume();
        syncServiceButtons();
        monitoring = true;
        mainHandler.post(telemetryTick);
    }

    @Override
    protected void onPause() {
        monitoring = false;
        mainHandler.removeCallbacks(telemetryTick);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        monitoring = false;
        mainHandler.removeCallbacksAndMessages(null);
        ioExecutor.shutdownNow();
        super.onDestroy();
    }
}
