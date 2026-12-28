package com.royturbo.redmi12c.service;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;

import androidx.core.app.NotificationCompat;

import com.royturbo.redmi12c.R;
import com.royturbo.redmi12c.RoyTurboApp;
import com.royturbo.redmi12c.core.NetworkPresets;
import com.royturbo.redmi12c.core.TurboPrefs;
import com.royturbo.redmi12c.ui.MainActivity;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Zero-Latency Local Sinkhole Gaming Firewall.
 *
 * Uses addDisallowedApplication() for:
 *  - RoyTurbo itself
 *  - User's selected Game packages
 *  - Optional Google Play Services (login/auth stability)
 *  - Optional WhatsApp & custom whitelist apps
 *
 * Result: Allowed games bypass the VPN directly at native kernel speed (0ms proxy overhead),
 * while ALL other background apps are routed into the local TUN interface and discarded cleanly
 * so bandwidth & ping remain focused on gameplay.
 */
public class GameFirewallVpnService extends VpnService {

    public static final String ACTION_START = "com.royturbo.redmi12c.VPN_START";
    public static final String ACTION_STOP = "com.royturbo.redmi12c.VPN_STOP";
    private static final int NOTIF_ID = 1201;

    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);
    private static final AtomicLong BLOCKED_PACKETS = new AtomicLong(0L);
    private static volatile int LAST_BYPASS_COUNT = 0;

    private ParcelFileDescriptor vpnInterface;
    private Thread sinkholeThread;
    private volatile boolean loopActive = false;

    public static boolean isRunning() {
        return RUNNING.get();
    }

    public static long getBlockedPackets() {
        return BLOCKED_PACKETS.get();
    }

    public static int getLastBypassCount() {
        return LAST_BYPASS_COUNT;
    }

    public static void start(Context ctx) {
        Intent intent = new Intent(ctx, GameFirewallVpnService.class);
        intent.setAction(ACTION_START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ctx.startForegroundService(intent);
        } else {
            ctx.startService(intent);
        }
    }

    public static void stop(Context ctx) {
        if (!RUNNING.get()) return;
        Intent intent = new Intent(ctx, GameFirewallVpnService.class);
        intent.setAction(ACTION_STOP);
        ctx.startService(intent);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : ACTION_START;
        if (ACTION_STOP.equals(action)) {
            shutdownVpn();
            stopSelf();
            return START_NOT_STICKY;
        }
        startForegroundWithNotification("Zero-Latency Firewall active");
        setupTunnel();
        return START_STICKY;
    }

    private void startForegroundWithNotification(String text) {
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent openPi = PendingIntent.getActivity(
                this, 0, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent stopIntent = new Intent(this, GameFirewallVpnService.class);
        stopIntent.setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(
                this, 1, stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification notif = new NotificationCompat.Builder(this, RoyTurboApp.CHANNEL_VPN)
                .setSmallIcon(R.drawable.ic_shield)
                .setContentTitle("RoyTurbo 12C // Firewall ON")
                .setContentText(text)
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setContentIntent(openPi)
                .addAction(R.drawable.ic_close, getString(R.string.notif_action_stop), stopPi)
                .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIF_ID, notif);
        }
    }

    private void setupTunnel() {
        shutdownVpn();

        TurboPrefs prefs = RoyTurboApp.getInstance().getPrefs();
        List<NetworkPresets.DnsServer> dnsServers = NetworkPresets.createServers();
        int dnsIdx = Math.max(0, Math.min(dnsServers.size() - 1, prefs.getDnsIndex()));
        String chosenDns = dnsServers.get(dnsIdx).ipv4;

        Builder builder = new Builder();
        builder.setSession("RoyTurbo 12C Firewall");
        builder.setMtu(1500);
        builder.addAddress("10.88.12.1", 32);
        builder.addRoute("0.0.0.0", 0);
        try {
            builder.addAddress("fd00:12c::1", 128);
            builder.addRoute("::", 0);
        } catch (Exception ignored) {
        }
        try {
            builder.addDnsServer(chosenDns);
        } catch (Exception ignored) {
        }

        // Build bypass set: these apps run directly outside the VPN with 0ms proxy lag
        Set<String> bypass = new HashSet<>();
        bypass.add(getPackageName());
        bypass.addAll(prefs.getGamePackages());
        bypass.addAll(prefs.getFirewallWhitelist());

        if (prefs.isAllowGms()) {
            bypass.add("com.google.android.gms");
            bypass.add("com.google.android.gsf");
        }
        if (prefs.isAllowWhatsapp()) {
            bypass.add("com.whatsapp");
            bypass.add("com.whatsapp.w4b");
        }

        int appliedBypass = 0;
        for (String pkg : bypass) {
            try {
                builder.addDisallowedApplication(pkg);
                appliedBypass++;
            } catch (PackageManager.NameNotFoundException ignored) {
            }
        }
        LAST_BYPASS_COUNT = appliedBypass;

        try {
            vpnInterface = builder.establish();
            if (vpnInterface == null) {
                RUNNING.set(false);
                stopSelf();
                return;
            }
            BLOCKED_PACKETS.set(0L);
            RUNNING.set(true);
            loopActive = true;
            startSinkholeReader();
        } catch (Exception e) {
            RUNNING.set(false);
            stopSelf();
        }
    }

    private void startSinkholeReader() {
        sinkholeThread = new Thread(() -> {
            if (vpnInterface == null) return;
            FileInputStream in = null;
            try {
                in = new FileInputStream(vpnInterface.getFileDescriptor());
                ByteBuffer buf = ByteBuffer.allocate(32767);
                while (loopActive && !Thread.currentThread().isInterrupted()) {
                    buf.clear();
                    int len = in.read(buf.array());
                    if (len > 0) {
                        // Discard blocked background traffic locally (zero outbound egress)
                        BLOCKED_PACKETS.incrementAndGet();
                    } else if (len < 0) {
                        break;
                    } else {
                        try {
                            Thread.sleep(15);
                        } catch (InterruptedException ie) {
                            break;
                        }
                    }
                }
            } catch (IOException ignored) {
                // Expected when ParcelFileDescriptor is closed on stop
            } finally {
                if (in != null) {
                    try {
                        in.close();
                    } catch (IOException ignored) {
                    }
                }
            }
        }, "RoyTurbo-Sinkhole");
        sinkholeThread.start();
    }

    private void shutdownVpn() {
        loopActive = false;
        RUNNING.set(false);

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

    @Override
    public void onRevoke() {
        shutdownVpn();
        stopSelf();
        super.onRevoke();
    }

    @Override
    public void onDestroy() {
        shutdownVpn();
        super.onDestroy();
    }
}
