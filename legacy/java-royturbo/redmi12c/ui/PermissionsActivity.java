package com.royturbo.redmi12c.ui;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.royturbo.redmi12c.R;
import com.royturbo.redmi12c.core.BoosterEngine;

/**
 * Pusat pengaturan seluruh izin non-root dan panduan khusus MIUI/HyperOS untuk Redmi 12C.
 */
public class PermissionsActivity extends AppCompatActivity {

    private BoosterEngine booster;
    private TextView tvOverlay;
    private TextView tvDnd;
    private TextView tvWrite;
    private TextView tvAccessibility;
    private TextView tvNotif;

    private final ActivityResultLauncher<String> notifLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> refreshStatuses());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_permissions);

        booster = new BoosterEngine(this);

        ImageButton btnBack = findViewById(R.id.btn_back_perm);
        tvOverlay = findViewById(R.id.tv_status_overlay);
        tvDnd = findViewById(R.id.tv_status_dnd);
        tvWrite = findViewById(R.id.tv_status_write);
        tvAccessibility = findViewById(R.id.tv_status_accessibility);
        tvNotif = findViewById(R.id.tv_status_notif);

        Button btnOverlay = findViewById(R.id.btn_perm_overlay);
        Button btnDnd = findViewById(R.id.btn_perm_dnd);
        Button btnWrite = findViewById(R.id.btn_perm_write);
        Button btnAccessibility = findViewById(R.id.btn_perm_accessibility);
        Button btnNotif = findViewById(R.id.btn_perm_notif);
        Button btnAppInfo = findViewById(R.id.btn_open_app_info);

        btnBack.setOnClickListener(v -> finish());

        btnOverlay.setOnClickListener(v -> {
            Intent intent = new Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())
            );
            startActivity(intent);
        });

        btnDnd.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)));

        btnWrite.setOnClickListener(v -> {
            Intent intent = new Intent(
                    Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    Uri.parse("package:" + getPackageName())
            );
            startActivity(intent);
        });

        btnAccessibility.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));

        btnNotif.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
                }
            }
        });

        btnAppInfo.setOnClickListener(v -> booster.openAppDetails(getPackageName()));
    }

    private void refreshStatuses() {
        applyStatus(tvOverlay, booster.hasOverlayPermission());
        applyStatus(tvDnd, booster.hasDndPermission());
        applyStatus(tvWrite, booster.hasWriteSettingsPermission());
        applyStatus(tvAccessibility, booster.isAccessibilityActive());
        applyStatus(tvNotif, booster.isNotificationPermissionGranted());
    }

    private void applyStatus(TextView view, boolean granted) {
        view.setText(granted ? "AKTIF" : "BELUM AKTIF");
        view.setTextColor(ContextCompat.getColor(this, granted ? R.color.neon_green : R.color.neon_red));
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatuses();
    }
}
