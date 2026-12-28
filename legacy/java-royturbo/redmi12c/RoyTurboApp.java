package com.royturbo.redmi12c;

import android.app.Application;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.os.Build;

import com.royturbo.redmi12c.core.TurboPrefs;

public class RoyTurboApp extends Application {

    public static final String CHANNEL_OVERLAY = "turbo_overlay_channel";
    public static final String CHANNEL_VPN = "turbo_vpn_channel";

    private static RoyTurboApp instance;
    private TurboPrefs prefs;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        prefs = new TurboPrefs(this);
        createNotificationChannels();
    }

    public static RoyTurboApp getInstance() {
        return instance;
    }

    public TurboPrefs getPrefs() {
        return prefs;
    }

    private void createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm == null) return;

            NotificationChannel overlayChannel = new NotificationChannel(
                    CHANNEL_OVERLAY,
                    getString(R.string.notif_channel_overlay),
                    NotificationManager.IMPORTANCE_LOW
            );
            overlayChannel.setDescription("Keeps the Game Turbo floating sidebar active during gameplay.");
            overlayChannel.setShowBadge(false);
            nm.createNotificationChannel(overlayChannel);

            NotificationChannel vpnChannel = new NotificationChannel(
                    CHANNEL_VPN,
                    getString(R.string.notif_channel_vpn),
                    NotificationManager.IMPORTANCE_LOW
            );
            vpnChannel.setDescription("Keeps the zero-latency local gaming firewall active.");
            vpnChannel.setShowBadge(false);
            nm.createNotificationChannel(vpnChannel);
        }
    }
}
