package com.royturbo.redmi12c.core;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.WindowManager;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Hardware profile & MIUI/HyperOS deep-link helpers specifically tuned
 * for Xiaomi Redmi 12C (codename: earth, MediaTek Helio G85 / MT6769Z).
 */
public final class Redmi12CProfile {

    // Known Redmi 12C model identifiers (Global / Indonesia / India / China / NFC)
    private static final Set<String> KNOWN_MODELS = new HashSet<>(Arrays.asList(
            "22120RN86G",
            "22120RN86I",
            "22120RN86H",
            "22120RN86C",
            "22126RN91Y",
            "2212ARNC4L",
            "REDMI 12C"
    ));

    private static final Set<String> KNOWN_DEVICES = new HashSet<>(Arrays.asList(
            "earth",
            "aether"
    ));

    // Helio G85 (MT6769Z) Reference Baselines
    public static final String TARGET_SOC = "MediaTek Helio G85 (MT6769Z)";
    public static final String TARGET_GPU = "ARM Mali-G52 MC2 (~1000 MHz)";
    public static final String TARGET_DISPLAY = "6.71\" IPS LCD, 720x1650 @ 60Hz";
    public static final int LITTLE_CORES_END = 5;   // cpu0..cpu5 Cortex-A55 @ 1.8GHz
    public static final int BIG_CORES_START = 6;    // cpu6..cpu7 Cortex-A75 @ 2.0GHz
    public static final int MAX_CPU_INDEX = 7;

    // Thermal & RAM tuning thresholds for Helio G85 on 3GB/4GB/6GB SKUs
    public static final float TEMP_WARN_C = 41.0f;
    public static final float TEMP_CRITICAL_C = 44.0f;

    private Redmi12CProfile() {}

    public static boolean isRedmi12C() {
        String model = safeUpper(Build.MODEL);
        String device = safeLower(Build.DEVICE);
        String product = safeLower(Build.PRODUCT);
        String hardware = safeLower(Build.HARDWARE);

        if (KNOWN_DEVICES.contains(device) || KNOWN_DEVICES.contains(product)) {
            return true;
        }
        if (KNOWN_MODELS.contains(model) || model.contains("12C")) {
            return true;
        }
        return model.startsWith("22120RN86") && hardware.contains("mt676");
    }

    public static int getRecommendedFreeRamMb(long totalRamMb) {
        if (totalRamMb <= 3600) {
            return 850;  // 3GB variant
        } else if (totalRamMb <= 4800) {
            return 1100; // 4GB variant
        }
        return 1400;     // 6GB variant
    }

    public static String getThermalStatusLabel(float tempC) {
        if (tempC >= TEMP_CRITICAL_C) return "THERMAL: HOT (THROTTLE RISK)";
        if (tempC >= TEMP_WARN_C) return "THERMAL: WARM";
        if (tempC > 0f) return "THERMAL: OPTIMAL";
        return "THERMAL: N/A";
    }

    public static String buildHardwareReport(Context ctx, long totalRamMb, long availRamMb) {
        DisplayMetrics dm = new DisplayMetrics();
        WindowManager wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
        if (wm != null) {
            wm.getDefaultDisplay().getRealMetrics(dm);
        }
        boolean matched = isRedmi12C();
        String sku = totalRamMb <= 3600 ? "3GB SKU" : (totalRamMb <= 4800 ? "4GB SKU" : "6GB+ SKU");

        return "MATCH STATUS : " + (matched ? "VERIFIED REDMI 12C [EARTH]" : "NON-TARGET / LAB MODE") + "\n"
                + "MODEL        : " + Build.MANUFACTURER + " " + Build.MODEL + "\n"
                + "DEVICE/BOARD : " + Build.DEVICE + " / " + Build.BOARD + "\n"
                + "HARDWARE/SOC : " + Build.HARDWARE + "  (Target: MT6769Z G85)\n"
                + "TARGET GPU   : " + TARGET_GPU + "\n"
                + "ANDROID VER  : Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")\n"
                + "DISPLAY      : " + dm.widthPixels + "x" + dm.heightPixels + " (Target: 720x1650 @ 60Hz)\n"
                + "MEMORY       : " + availRamMb + " MB free / " + totalRamMb + " MB (" + sku + ")\n"
                + "RAM TARGET   : Keep >= " + getRecommendedFreeRamMb(totalRamMb) + " MB free\n"
                + "HEAT ALERT   : Warn >= " + TEMP_WARN_C + "C | Throttle >= " + TEMP_CRITICAL_C + "C";
    }

    public static void openOverlaySettings(Context ctx) {
        try {
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + ctx.getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Exception e) {
            openAppDetails(ctx);
        }
    }

    public static void openMiuiPermissions(Context ctx) {
        try {
            Intent i = new Intent("miui.intent.action.APP_PERM_EDITOR");
            i.setComponent(new ComponentName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.permissions.PermissionsEditorActivity"));
            i.putExtra("extra_pkgname", ctx.getPackageName());
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Exception e) {
            try {
                Intent fallback = new Intent("miui.intent.action.APP_PERM_EDITOR");
                fallback.putExtra("extra_pkgname", ctx.getPackageName());
                fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(fallback);
            } catch (Exception ex) {
                openAppDetails(ctx);
            }
        }
    }

    public static void openDndSettings(Context ctx) {
        try {
            Intent i = new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Exception e) {
            openAppDetails(ctx);
        }
    }

    public static void openWriteSettings(Context ctx) {
        try {
            Intent i = new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    Uri.parse("package:" + ctx.getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Exception e) {
            openAppDetails(ctx);
        }
    }

    public static void openIgnoreBatteryOptimizations(Context ctx) {
        try {
            Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + ctx.getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Exception e) {
            try {
                Intent list = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
                list.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(list);
            } catch (Exception ex) {
                openAppDetails(ctx);
            }
        }
    }

    public static void openAccessibilitySettings(Context ctx) {
        try {
            Intent i = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Exception e) {
            openAppDetails(ctx);
        }
    }

    public static void openPrivateDnsSettings(Context ctx) {
        try {
            Intent i = new Intent("android.settings.PRIVATE_DNS_SETTINGS");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Exception e) {
            try {
                Intent wireless = new Intent(Settings.ACTION_WIRELESS_SETTINGS);
                wireless.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(wireless);
            } catch (Exception ex) {
                Intent settings = new Intent(Settings.ACTION_SETTINGS);
                settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(settings);
            }
        }
    }

    public static void openDeveloperOptions(Context ctx) {
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Exception e) {
            Intent settings = new Intent(Settings.ACTION_SETTINGS);
            settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(settings);
        }
    }

    public static void openAppDetails(Context ctx) {
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + ctx.getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Exception ignored) {
        }
    }

    private static String safeUpper(String s) {
        return s == null ? "" : s.toUpperCase(Locale.US);
    }

    private static String safeLower(String s) {
        return s == null ? "" : s.toLowerCase(Locale.US);
    }
}
