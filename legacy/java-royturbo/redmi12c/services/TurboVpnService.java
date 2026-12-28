package com.royturbo.redmi12c.services;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;

import androidx.core.app.NotificationCompat;

import com.royturbo.redmi12c.R;
import com.royturbo.redmi12c.core.TurboPrefs;
import com.royturbo.redmi12c.ui.MainActivity;

import java.io.FileInputStream;
import java.io.IOException;
import java.util.Set;

/**
 * Local Firewall berbasis VpnService (No-Root).
 * Hanya mengarahkan paket dari aplikasi latar belakang yang diblokir ke antarmuka sinkhole lokal,
 * sehingga game dan aplikasi utama tetap menggunakan koneksi langsung tanpa tambahan latensi.
 */
public class TurboVpnService extends VpnService {
    public static final String ACTION_START = "com.royturbo.redmi12c.VPN_START";
    public static final String ACTION_STOP = "com.royturbo.redmi12c.VPN_STOP";
    public static final String ACTION_RELOAD = "com.royturbo.redmi12c.VPN_RELOAD";

    private static final String CHANNEL_ID = "royturbo_vpn_channel";
    private static final int NOTIF_ID = 2002;

    public static volatile boolean isRunning = false;

    private ParcelFileDescriptor vpnInterface;
    private Thread sinkholeThread;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : ACTION_START;

        if (ACTION_STOP.equals(action)) {
            stopFirewall();
            stopSelf();
            return START_NOT_STICKY;
        }

        ensureNotificationChannel();
        startAsForeground(buildNotification());

        if (ACTION_RELOAD.equals(action)) {
            closeInterface();
        }
        startFirewallTunnel();
        return START_STICKY;
    }

    private void startAsForeground(Notification notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIF_ID, notification);
        }
    }

    private synchronized void startFirewallTunnel() {
        closeInterface();

        TurboPrefs prefs = new TurboPrefs(this);
        Set<String> blockedApps = prefs.getBlockedApps();

        // Guard penting: bila kosong, jangan jalankan tunnel global agar tidak memutus koneksi game.
        if (blockedApps.isEmpty()) {
            isRunning = false;
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return;
        }

        Builder builder = new Builder()
                .setSession("RoyTurbo 12C Firewall")
                .addAddress("10.12.0.1", 32)
                .addDnsServer("1.1.1.1")
                .addDnsServer("1.0.0.1")
                .addRoute("0.0.0.0", 0)
                .setMtu(1400);

        int addedCount = 0;
        String selfPkg = getPackageName();
        for (String pkg : blockedApps) {
            if (pkg.equals(selfPkg)) {
                continue;
            }
            try {
                builder.addAllowedApplication(pkg);
                addedCount++;
            } catch (PackageManager.NameNotFoundException ignored) {
                // Lewati bila aplikasi sudah dicopot
            }
        }

        if (addedCount == 0) {
            isRunning = false;
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return;
        }

        try {
            vpnInterface = builder.establish();
            if (vpnInterface == null) {
                isRunning = false;
                stopSelf();
                return;
            }
            isRunning = true;
            startSinkholeReader(vpnInterface);
        } catch (Exception e) {
            isRunning = false;
            stopSelf();
        }
    }

    private void startSinkholeReader(ParcelFileDescriptor pfd) {
        sinkholeThread = new Thread(() -> {
            byte[] buffer = new byte[4096];
            try (FileInputStream in = new FileInputStream(pfd.getFileDescriptor())) {
                while (!Thread.currentThread().isInterrupted() && isRunning) {
                    int read = in.read(buffer);
                    if (read < 0) {
                        break;
                    }
                    // Paket aplikasi yang diblokir dibuang di sini (local sinkhole)
                }
            } catch (IOException ignored) {
                // Tunnel ditutup
            }
        }, "RoyTurbo-Firewall-Sinkhole");
        sinkholeThread.start();
    }

    private synchronized void closeInterface() {
        if (sinkholeThread != null) {
            sinkholeThread.interrupt();
            sinkholeThread = null;
        }
        if (vpnInterface != null) {
            try {
                vpnInterface.close();
            } catch (IOException ignored) {
            }
            vpnInterface = null;
        }
    }

    private void stopFirewall() {
        isRunning = false;
        closeInterface();
        stopForeground(STOP_FOREGROUND_REMOVE);
    }

    @Override
    public void onRevoke() {
        stopFirewall();
        super.onRevoke();
    }

    @Override
    public void onDestroy() {
        stopFirewall();
        super.onDestroy();
    }

    private void ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notif_channel_vpn),
                    NotificationManager.IMPORTANCE_LOW
            );
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) {
                nm.createNotificationChannel(channel);
            }
        }
    }

    private Notification buildNotification() {
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(
                this,
                0,
                openIntent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT
        );
        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_shield)
                .setContentTitle(getString(R.string.notif_vpn_title))
                .setContentText(getString(R.string.notif_vpn_text))
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
    }
}
