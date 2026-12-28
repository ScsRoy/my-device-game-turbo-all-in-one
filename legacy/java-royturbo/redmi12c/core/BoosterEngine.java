package com.royturbo.redmi12c.core;

import android.app.ActivityManager;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import com.royturbo.redmi12c.services.TurboAccessibilityService;

import java.util.List;
import java.util.Set;

/**
 * Mesin optimasi performa non-root:
 * - Pembersihan proses latar belakang via ActivityManager
 * - Pengaturan Mode Fokus DND (bila izin diberikan)
 * - Kunci mode kecerahan manual (bila WRITE_SETTINGS diberikan)
 * - Antrean Auto Force-Stop berbasis Accessibility Service
 */
public final class BoosterEngine {

    public static final class BoostResult {
        public final long freedMbEstimate;
        public final int killedAttempts;
        public final boolean dndApplied;
        public final boolean brightnessLocked;

        public BoostResult(long freedMbEstimate, int killedAttempts, boolean dndApplied, boolean brightnessLocked) {
            this.freedMbEstimate = freedMbEstimate;
            this.killedAttempts = killedAttempts;
            this.dndApplied = dndApplied;
            this.brightnessLocked = brightnessLocked;
        }
    }

    private final Context context;
    private final TurboPrefs prefs;
    private final DeviceMonitor monitor;
    private final AppScanner scanner;

    public BoosterEngine(Context context) {
        this.context = context.getApplicationContext();
        this.prefs = new TurboPrefs(this.context);
        this.monitor = new DeviceMonitor(this.context);
        this.scanner = new AppScanner(this.context);
    }

    public BoostResult performBoost(int profile) {
        DeviceMonitor.DeviceStats before = monitor.collectStats();

        int killedCount = 0;
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        Set<String> blocked = prefs.getBlockedApps();
        Set<String> games = prefs.getSavedGamePackages();
        String selfPkg = context.getPackageName();

        if (am != null) {
            List<String> targets = scanner.getBackgroundCandidatePackages(games);
            for (String pkg : targets) {
                if (pkg.equals(selfPkg)) {
                    continue;
                }
                if (profile == TurboPrefs.PROFILE_ECO && !blocked.contains(pkg)) {
                    continue;
                }
                try {
                    am.killBackgroundProcesses(pkg);
                    killedCount++;
                } catch (Exception ignored) {
                }
            }
        }

        boolean dndApplied = false;
        if (prefs.isDndEnabled() || profile == TurboPrefs.PROFILE_WILD) {
            dndApplied = applyDnd(true);
        }

        boolean brightnessLocked = false;
        if (prefs.isLockBrightnessEnabled()) {
            brightnessLocked = applyBrightnessLock(true);
        }

        DeviceMonitor.DeviceStats after = monitor.collectStats();
        long freedMb = Math.max(0L, after.ramAvailMb - before.ramAvailMb);
        prefs.setLastBoostTime(System.currentTimeMillis());

        return new BoostResult(freedMb, killedCount, dndApplied, brightnessLocked);
    }

    public boolean applyDnd(boolean enable) {
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null || !nm.isNotificationPolicyAccessGranted()) {
            return false;
        }
        try {
            if (enable) {
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY);
            } else {
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL);
            }
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    public boolean applyBrightnessLock(boolean lock) {
        if (!Settings.System.canWrite(context)) {
            return false;
        }
        try {
            if (lock) {
                int currentMode = Settings.System.getInt(
                        context.getContentResolver(),
                        Settings.System.SCREEN_BRIGHTNESS_MODE,
                        Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
                );
                if (prefs.getPreviousBrightnessMode() == -1) {
                    prefs.setPreviousBrightnessMode(currentMode);
                }
                Settings.System.putInt(
                        context.getContentResolver(),
                        Settings.System.SCREEN_BRIGHTNESS_MODE,
                        Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                );
            } else {
                int prev = prefs.getPreviousBrightnessMode();
                if (prev != -1) {
                    Settings.System.putInt(
                            context.getContentResolver(),
                            Settings.System.SCREEN_BRIGHTNESS_MODE,
                            prev
                    );
                    prefs.setPreviousBrightnessMode(-1);
                }
            }
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    public boolean hasDndPermission() {
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        return nm != null && nm.isNotificationPolicyAccessGranted();
    }

    public boolean hasOverlayPermission() {
        return Settings.canDrawOverlays(context);
    }

    public boolean hasWriteSettingsPermission() {
        return Settings.System.canWrite(context);
    }

    public boolean isAccessibilityActive() {
        return TurboAccessibilityService.isConnected();
    }

    /**
     * Memicu antrean Force-Stop menggunakan Accessibility Service untuk aplikasi yang dicentang di Firewall.
     * Mengembalikan jumlah aplikasi yang dimasukkan ke antrean, atau -1 jika Accessibility belum aktif.
     */
    public int startDeepForceStopQueue() {
        if (!TurboAccessibilityService.isConnected()) {
            return -1;
        }
        Set<String> blocked = prefs.getBlockedApps();
        if (blocked.isEmpty()) {
            return 0;
        }
        TurboAccessibilityService.enqueueForceStop(blocked);
        String first = blocked.iterator().next();
        openAppDetails(first);
        return blocked.size();
    }

    public void openAppDetails(String packageName) {
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            intent.setData(Uri.parse("package:" + packageName));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Exception ignored) {
        }
    }

    public boolean isNotificationPermissionGranted() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return true;
        }
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        return nm != null && nm.areNotificationsEnabled();
    }
}
