package com.royturbo.redmi12c.core;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Locale;

/**
 * Monitor perangkat non-root untuk Redmi 12C (RAM, suhu baterai, baterai %, storage, frekuensi CPU, dan ping TCP).
 */
public final class DeviceMonitor {

    public static final class DeviceStats {
        public long ramTotalMb;
        public long ramAvailMb;
        public int ramUsedPercent;
        public float batteryTempC;
        public int batteryLevel;
        public float storageFreeGb;
        public int cpuFreqMhz; // -1 bila dibatasi SELinux
    }

    private final Context context;

    public DeviceMonitor(Context context) {
        this.context = context.getApplicationContext();
    }

    public DeviceStats collectStats() {
        DeviceStats stats = new DeviceStats();

        // RAM
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        if (am != null) {
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            stats.ramTotalMb = Math.max(1L, mi.totalMem / (1024L * 1024L));
            stats.ramAvailMb = mi.availMem / (1024L * 1024L);
            long usedMb = Math.max(0L, stats.ramTotalMb - stats.ramAvailMb);
            stats.ramUsedPercent = (int) Math.min(100L, Math.round((usedMb * 100.0) / stats.ramTotalMb));
        }

        // Baterai & Suhu
        Intent batteryIntent = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (batteryIntent != null) {
            int tempTenths = batteryIntent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
            stats.batteryTempC = tempTenths / 10f;
            int level = batteryIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = batteryIntent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            stats.batteryLevel = scale > 0 && level >= 0 ? Math.round((level * 100f) / scale) : 0;
        }

        // Penyimpanan kosong
        try {
            File path = Environment.getDataDirectory();
            StatFs stat = new StatFs(path.getPath());
            long availBytes = stat.getAvailableBytes();
            stats.storageFreeGb = availBytes / (1024f * 1024f * 1024f);
        } catch (Exception ignored) {
            stats.storageFreeGb = 0f;
        }

        // Frekuensi CPU (opsional, tergantung kebijakan SELinux perangkat)
        stats.cpuFreqMhz = readMaxCpuFreqMhz();
        return stats;
    }

    private int readMaxCpuFreqMhz() {
        int maxKhz = -1;
        for (int i = 0; i < 8; i++) {
            File freqFile = new File("/sys/devices/system/cpu/cpu" + i + "/cpufreq/scaling_cur_freq");
            if (!freqFile.canRead()) {
                continue;
            }
            try (BufferedReader br = new BufferedReader(new FileReader(freqFile))) {
                String line = br.readLine();
                if (line != null) {
                    int khz = Integer.parseInt(line.trim());
                    if (khz > maxKhz) {
                        maxKhz = khz;
                    }
                }
            } catch (Exception ignored) {
                // Abaikan bila akses dibatasi
            }
        }
        return maxKhz > 0 ? maxKhz / 1000 : -1;
    }

    /**
     * Mengukur latensi koneksi TCP nyata (ms) ke DNS publik (default Cloudflare 1.1.1.1:443).
     * Mengembalikan -1 jika timeout/offline.
     */
    public int measurePingMs(String host, int port, int timeoutMs) {
        long startNs = System.nanoTime();
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), timeoutMs);
            long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;
            return (int) Math.max(1L, elapsedMs);
        } catch (Exception e) {
            return -1;
        }
    }

    public String getDeviceLabel() {
        String model = Build.MODEL != null ? Build.MODEL : "Android";
        String hw = Build.HARDWARE != null ? Build.HARDWARE : "";
        if (hw.toLowerCase(Locale.US).contains("mt6768") || model.toLowerCase(Locale.US).contains("12c")) {
            return model + " • Helio G85 Ready";
        }
        return model + " • Android " + Build.VERSION.RELEASE;
    }
}
