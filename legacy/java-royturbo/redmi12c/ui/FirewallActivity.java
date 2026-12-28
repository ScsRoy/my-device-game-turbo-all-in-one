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
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.royturbo.redmi12c.R;
import com.royturbo.redmi12c.core.AppScanner;
import com.royturbo.redmi12c.core.TurboPrefs;
import com.royturbo.redmi12c.services.TurboVpnService;
import com.royturbo.redmi12c.ui.adapters.FirewallAppAdapter;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Halaman pemilihan aplikasi latar belakang yang diblokir oleh Local Firewall (VpnService).
 */
public class FirewallActivity extends AppCompatActivity {

    private TurboPrefs prefs;
    private AppScanner scanner;
    private FirewallAppAdapter adapter;
    private TextView tvBlockedCount;
    private ProgressBar progressApps;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();

    private final ActivityResultLauncher<Intent> vpnPermLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK) {
                    launchFirewallService();
                } else {
                    Toast.makeText(this, "Izin VPN ditolak.", Toast.LENGTH_SHORT).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_firewall);

        prefs = new TurboPrefs(this);
        scanner = new AppScanner(this);

        ImageButton btnBack = findViewById(R.id.btn_back_firewall);
        ImageButton btnRefresh = findViewById(R.id.btn_refresh_apps);
        Button btnApply = findViewById(R.id.btn_apply_firewall);
        tvBlockedCount = findViewById(R.id.tv_blocked_count);
        progressApps = findViewById(R.id.progress_apps);

        RecyclerView rvApps = findViewById(R.id.rv_firewall_apps);
        rvApps.setLayoutManager(new LinearLayoutManager(this));
        adapter = new FirewallAppAdapter(count -> tvBlockedCount.setText(count + " app diblokir"));
        rvApps.setAdapter(adapter);

        btnBack.setOnClickListener(v -> finish());
        btnRefresh.setOnClickListener(v -> loadApps());
        btnApply.setOnClickListener(v -> saveAndApplyFirewall());

        loadApps();
    }

    private void loadApps() {
        progressApps.setVisibility(View.VISIBLE);
        ioExecutor.execute(() -> {
            Set<String> blocked = prefs.getBlockedApps();
            List<AppScanner.AppEntry> apps = scanner.scanAllLaunchableApps(blocked, prefs.getSavedGamePackages());
            mainHandler.post(() -> {
                progressApps.setVisibility(View.GONE);
                adapter.submitList(apps, blocked);
            });
        });
    }

    private void saveAndApplyFirewall() {
        Set<String> selected = adapter.getBlockedPackages();
        prefs.setBlockedApps(selected);

        if (selected.isEmpty()) {
            if (TurboVpnService.isRunning) {
                Intent stop = new Intent(this, TurboVpnService.class);
                stop.setAction(TurboVpnService.ACTION_STOP);
                startService(stop);
            }
            Toast.makeText(this, "Daftar kosong — Firewall dinonaktifkan.", Toast.LENGTH_SHORT).show();
            return;
        }

        Intent prepareIntent = VpnService.prepare(this);
        if (prepareIntent != null) {
            vpnPermLauncher.launch(prepareIntent);
        } else {
            launchFirewallService();
        }
    }

    private void launchFirewallService() {
        Intent start = new Intent(this, TurboVpnService.class);
        start.setAction(TurboVpnService.isRunning ? TurboVpnService.ACTION_RELOAD : TurboVpnService.ACTION_START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(start);
        } else {
            startService(start);
        }
        Toast.makeText(this, "Local Firewall diperbarui.", Toast.LENGTH_SHORT).show();
        finish();
    }

    @Override
    protected void onDestroy() {
        mainHandler.removeCallbacksAndMessages(null);
        ioExecutor.shutdownNow();
        super.onDestroy();
    }
}
