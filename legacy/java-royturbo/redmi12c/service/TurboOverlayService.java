package com.royturbo.redmi12c.service;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.net.VpnService;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageButton;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.royturbo.redmi12c.R;
import com.royturbo.redmi12c.RoyTurboApp;
import com.royturbo.redmi12c.core.BoosterEngine;
import com.royturbo.redmi12c.core.DeviceMonitor;
import com.royturbo.redmi12c.core.NetworkPresets;
import com.royturbo.redmi12c.core.TurboPrefs;
import com.royturbo.redmi12c.ui.MainActivity;
import com.royturbo.redmi12c.ui.view.CrosshairOverlayView;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Floating Game Turbo Sidebar Overlay + Non-Touchable Crosshair Reticle.
 * Lightweight native Android WindowManager views tailored for Helio G85 / 60Hz IPS.
 */
public class TurboOverlayService extends Service {

    public static final String ACTION_START = "com.royturbo.redmi12c.OVERLAY_START";
    public static final String ACTION_STOP = "com.royturbo.redmi12c.OVERLAY_STOP";
    public static final String ACTION_REFRESH_CROSSHAIR = "com.royturbo.redmi12c.REFRESH_CROSSHAIR";

    private static final int NOTIF_ID = 1202;
    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);

    private WindowManager wm;
    private TurboPrefs prefs;
    private Handler mainHandler;
    private ExecutorService bgExecutor;

    // Edge Handle
    private View handleView;
    private WindowManager.LayoutParams handleParams;

    // Expanded Cyber Panel
    private View panelView;
    private WindowManager.LayoutParams panelParams;
    private boolean isExpanded = false;

    // Crosshair Overlay (pass-through touches)
    private CrosshairOverlayView crosshairView;

    // Panel UI refs
    private TextView tvOvHeader, tvOvTimer, tvOvRam, tvOvTemp, tvOvPing, tvOvFps, tvOvCpuFreq, tvOvStatus;
    private TextView btnOvBal, btnOvPro, btnOvWild;
    private TextView btnOvFirewall, btnOvDnd, btnOvCrosshair;
    private SeekBar sbOvBrightness;

    // Live FPS (Choreographer compositor callback, active only while panel expanded)
    private long lastFrameNs = 0L;
    private int frameCount = 0;
    private int currentFps = 60;
    private boolean fpsTracking = false;

    private final Choreographer.FrameCallback fpsCallback = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            if (!fpsTracking) return;
            if (lastFrameNs == 0L) {
                lastFrameNs = frameTimeNanos;
            }
            frameCount++;
            long delta = frameTimeNanos - lastFrameNs;
            if (delta >= 1_000_000_000L) {
                currentFps = (int) Math.min(120, Math.round((frameCount * 1_000_000_000.0) / delta));
                frameCount = 0;
                lastFrameNs = frameTimeNanos;
                if (tvOvFps != null) {
                    tvOvFps.setText(String.valueOf(currentFps));
                }
            }
            Choreographer.getInstance().postFrameCallback(this);
        }
    };

    private final Runnable telemetryTick = new Runnable() {
        @Override
        public void run() {
            if (!isExpanded || !RUNNING.get()) return;
            pollTelemetry();
            mainHandler.postDelayed(this, 1500);
        }
    };

    public static boolean isRunning() {
        return RUNNING.get();
    }

    public static void start(Context ctx) {
        if (!Settings.canDrawOverlays(ctx)) return;
        Intent i = new Intent(ctx, TurboOverlayService.class);
        i.setAction(ACTION_START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ctx.startForegroundService(i);
        } else {
            ctx.startService(i);
        }
    }

    public static void stop(Context ctx) {
        if (!RUNNING.get()) return;
        Intent i = new Intent(ctx, TurboOverlayService.class);
        i.setAction(ACTION_STOP);
        ctx.startService(i);
    }

    public static void refreshCrosshair(Context ctx) {
        if (!RUNNING.get()) return;
        Intent i = new Intent(ctx, TurboOverlayService.class);
        i.setAction(ACTION_REFRESH_CROSSHAIR);
        ctx.startService(i);
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        prefs = RoyTurboApp.getInstance().getPrefs();
        mainHandler = new Handler(Looper.getMainLooper());
        bgExecutor = Executors.newSingleThreadExecutor();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : ACTION_START;

        if (ACTION_STOP.equals(action)) {
            cleanupViews();
            RUNNING.set(false);
            stopSelf();
            return START_NOT_STICKY;
        }

        if (ACTION_REFRESH_CROSSHAIR.equals(action)) {
            updateCrosshairView();
            return START_STICKY;
        }

        if (!Settings.canDrawOverlays(this)) {
            RUNNING.set(false);
            stopSelf();
            return START_NOT_STICKY;
        }

        startForegroundNotification();
        if (!RUNNING.get()) {
            RUNNING.set(true);
            createHandleView();
            createPanelView();
        }
        updateCrosshairView();
        return START_STICKY;
    }

    private void startForegroundNotification() {
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent openPi = PendingIntent.getActivity(
                this, 10, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent stopIntent = new Intent(this, TurboOverlayService.class);
        stopIntent.setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(
                this, 11, stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification notif = new NotificationCompat.Builder(this, RoyTurboApp.CHANNEL_OVERLAY)
                .setSmallIcon(R.drawable.ic_boost)
                .setContentTitle("RoyTurbo 12C // HUD Active")
                .setContentText("Tap glowing edge handle in-game to open sidebar.")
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

    private int dp(int val) {
        return Math.round(val * getResources().getDisplayMetrics().density);
    }

    @SuppressLint("ClickableViewAccessibility")
    private void createHandleView() {
        if (handleView != null || wm == null) return;

        handleView = new View(this);
        boolean left = prefs.isOverlayLeft();
        handleView.setBackgroundResource(left ? R.drawable.bg_overlay_handle_left : R.drawable.bg_overlay_handle_right);
        handleView.setAlpha(0.72f);

        handleParams = new WindowManager.LayoutParams(
                dp(9),
                dp(68),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
        );
        handleParams.gravity = (left ? Gravity.START : Gravity.END) | Gravity.TOP;
        handleParams.x = 0;
        handleParams.y = prefs.getOverlayY();

        handleView.setOnTouchListener(new View.OnTouchListener() {
            private int initialY;
            private float initialTouchX;
            private float initialTouchY;
            private long downTime;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initialY = handleParams.y;
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        downTime = System.currentTimeMillis();
                        v.setAlpha(1.0f);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int dy = Math.round(event.getRawY() - initialTouchY);
                        DisplayMetrics dm = getResources().getDisplayMetrics();
                        handleParams.y = Math.max(dp(40), Math.min(dm.heightPixels - dp(120), initialY + dy));
                        try {
                            wm.updateViewLayout(handleView, handleParams);
                        } catch (Exception ignored) {
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        v.setAlpha(0.72f);
                        float totalDx = Math.abs(event.getRawX() - initialTouchX);
                        float totalDy = Math.abs(event.getRawY() - initialTouchY);
                        long elapsed = System.currentTimeMillis() - downTime;

                        if (elapsed < 300 && totalDx < dp(16) && totalDy < dp(16)) {
                            togglePanel(true);
                        } else {
                            DisplayMetrics dmUp = getResources().getDisplayMetrics();
                            boolean snapLeft = event.getRawX() < dmUp.widthPixels / 2f;
                            handleParams.gravity = (snapLeft ? Gravity.START : Gravity.END) | Gravity.TOP;
                            handleView.setBackgroundResource(snapLeft
                                    ? R.drawable.bg_overlay_handle_left
                                    : R.drawable.bg_overlay_handle_right);
                            prefs.saveOverlayPosition(handleParams.y, snapLeft);
                            try {
                                wm.updateViewLayout(handleView, handleParams);
                            } catch (Exception ignored) {
                            }
                        }
                        return true;
                }
                return false;
            }
        });

        try {
            wm.addView(handleView, handleParams);
        } catch (Exception ignored) {
        }
    }

    private void createPanelView() {
        if (panelView != null || wm == null) return;

        LayoutInflater inflater = LayoutInflater.from(this);
        panelView = inflater.inflate(R.layout.overlay_turbo_sidebar, null);

        tvOvHeader = panelView.findViewById(R.id.tvOvHeader);
        tvOvTimer = panelView.findViewById(R.id.tvOvTimer);
        tvOvRam = panelView.findViewById(R.id.tvOvRam);
        tvOvTemp = panelView.findViewById(R.id.tvOvTemp);
        tvOvPing = panelView.findViewById(R.id.tvOvPing);
        tvOvFps = panelView.findViewById(R.id.tvOvFps);
        tvOvCpuFreq = panelView.findViewById(R.id.tvOvCpuFreq);
        tvOvStatus = panelView.findViewById(R.id.tvOvStatus);

        btnOvBal = panelView.findViewById(R.id.btnOvBal);
        btnOvPro = panelView.findViewById(R.id.btnOvPro);
        btnOvWild = panelView.findViewById(R.id.btnOvWild);

        btnOvFirewall = panelView.findViewById(R.id.btnOvFirewall);
        btnOvDnd = panelView.findViewById(R.id.btnOvDnd);
        btnOvCrosshair = panelView.findViewById(R.id.btnOvCrosshair);
        sbOvBrightness = panelView.findViewById(R.id.sbOvBrightness);

        ImageButton btnCollapse = panelView.findViewById(R.id.btnOvCollapse);
        btnCollapse.setOnClickListener(v -> togglePanel(false));

        btnOvBal.setOnClickListener(v -> setMode(TurboPrefs.MODE_BALANCED));
        btnOvPro.setOnClickListener(v -> setMode(TurboPrefs.MODE_PRO));
        btnOvWild.setOnClickListener(v -> setMode(TurboPrefs.MODE_WILD));

        panelView.findViewById(R.id.btnOvBoost).setOnClickListener(v -> {
            tvOvStatus.setText("SWEEPING BACKGROUND RAM...");
            bgExecutor.execute(() -> {
                BoosterEngine.BoostResult r = BoosterEngine.performBoost(this, prefs);
                mainHandler.post(() -> {
                    tvOvStatus.setText("BOOSTED: +" + r.freedMb + " MB (" + r.sweptPackages + " apps)");
                    pollTelemetry();
                });
            });
        });

        btnOvFirewall.setOnClickListener(v -> {
            if (GameFirewallVpnService.isRunning()) {
                GameFirewallVpnService.stop(this);
                tvOvStatus.setText("FIREWALL STOPPED");
                mainHandler.postDelayed(this::refreshToggleStyles, 200);
            } else {
                Intent prep = VpnService.prepare(this);
                if (prep != null) {
                    tvOvStatus.setText("OPEN APP ONCE TO GRANT VPN");
                    openMainActivity();
                } else {
                    GameFirewallVpnService.start(this);
                    tvOvStatus.setText("FIREWALL ACTIVE");
                    mainHandler.postDelayed(this::refreshToggleStyles, 350);
                }
            }
        });

        btnOvDnd.setOnClickListener(v -> {
            boolean next = !BoosterEngine.isDndActive(this);
            boolean ok = BoosterEngine.applyDnd(this, prefs, next);
            if (!ok) {
                tvOvStatus.setText("GRANT DND IN RIG TAB");
            } else {
                tvOvStatus.setText(next ? "DND ENGAGED" : "DND RESTORED");
            }
            refreshToggleStyles();
        });

        btnOvCrosshair.setOnClickListener(v -> {
            prefs.setAimEnabled(!prefs.isAimEnabled());
            updateCrosshairView();
            refreshToggleStyles();
            tvOvStatus.setText(prefs.isAimEnabled() ? "CROSSHAIR ENABLED" : "CROSSHAIR HIDDEN");
        });

        panelView.findViewById(R.id.btnOvOpenApp).setOnClickListener(v -> {
            togglePanel(false);
            openMainActivity();
        });

        panelView.findViewById(R.id.btnOvStopAll).setOnClickListener(v -> {
            BoosterEngine.restoreEverything(this, prefs);
            Toast.makeText(this, "RoyTurbo restored & stopped", Toast.LENGTH_SHORT).show();
            cleanupViews();
            RUNNING.set(false);
            stopSelf();
        });

        sbOvBrightness.setProgress(Math.max(0, prefs.getBrightnessLevel() - 10));
        sbOvBrightness.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                int level = progress + 10;
                prefs.setBrightnessLevel(level);
                if (Settings.System.canWrite(TurboOverlayService.this)) {
                    BoosterEngine.applyBrightnessLock(TurboOverlayService.this, prefs, level);
                } else {
                    tvOvStatus.setText("GRANT WRITE SETTINGS IN RIG");
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        panelParams = new WindowManager.LayoutParams(
                dp(268),
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
        );
        panelParams.gravity = Gravity.CENTER;
        panelView.setVisibility(View.GONE);
    }

    private void togglePanel(boolean expand) {
        if (wm == null || panelView == null || handleView == null) return;
        isExpanded = expand;
        if (expand) {
            boolean left = prefs.isOverlayLeft();
            panelParams.gravity = (left ? Gravity.START : Gravity.END) | Gravity.CENTER_VERTICAL;
            panelParams.x = dp(10);
            panelView.setVisibility(View.VISIBLE);
            if (panelView.getParent() == null) {
                try {
                    wm.addView(panelView, panelParams);
                } catch (Exception ignored) {
                }
            } else {
                try {
                    wm.updateViewLayout(panelView, panelParams);
                } catch (Exception ignored) {
                }
            }
            handleView.setVisibility(View.GONE);
            refreshToggleStyles();
            pollTelemetry();
            startFpsTracking();
            mainHandler.removeCallbacks(telemetryTick);
            mainHandler.postDelayed(telemetryTick, 1500);
        } else {
            stopFpsTracking();
            mainHandler.removeCallbacks(telemetryTick);
            if (panelView.getParent() != null) {
                try {
                    wm.removeView(panelView);
                } catch (Exception ignored) {
                }
            }
            handleView.setVisibility(View.VISIBLE);
        }
    }

    private void setMode(int mode) {
        prefs.setMode(mode);
        if (BoosterEngine.isDndActive(this)) {
            BoosterEngine.applyDnd(this, prefs, true);
        }
        refreshToggleStyles();
        tvOvStatus.setText(mode == TurboPrefs.MODE_WILD ? "WILD BOOST ENGAGED"
                : mode == TurboPrefs.MODE_PRO ? "PRO GAMING MODE" : "BALANCED MODE");
    }

    private void refreshToggleStyles() {
        int mode = prefs.getMode();
        btnOvBal.setBackgroundResource(mode == TurboPrefs.MODE_BALANCED ? R.drawable.bg_pill_chip_cyan : R.drawable.bg_pill_chip);
        btnOvPro.setBackgroundResource(mode == TurboPrefs.MODE_PRO ? R.drawable.bg_pill_chip_green : R.drawable.bg_pill_chip);
        btnOvWild.setBackgroundResource(mode == TurboPrefs.MODE_WILD ? R.drawable.bg_pill_chip_wild : R.drawable.bg_pill_chip);

        btnOvBal.setTextColor(Color.parseColor(mode == TurboPrefs.MODE_BALANCED ? "#00E5FF" : "#8CA0BD"));
        btnOvPro.setTextColor(Color.parseColor(mode == TurboPrefs.MODE_PRO ? "#00FF88" : "#8CA0BD"));
        btnOvWild.setTextColor(Color.parseColor(mode == TurboPrefs.MODE_WILD ? "#FF5722" : "#8CA0BD"));

        int accent = mode == TurboPrefs.MODE_WILD ? Color.parseColor("#FF5722")
                : mode == TurboPrefs.MODE_PRO ? Color.parseColor("#00FF88")
                : Color.parseColor("#00E5FF");
        tvOvHeader.setTextColor(accent);

        boolean fwOn = GameFirewallVpnService.isRunning();
        btnOvFirewall.setBackgroundResource(fwOn ? R.drawable.bg_pill_chip_cyan : R.drawable.bg_cyber_tile);
        btnOvFirewall.setTextColor(Color.parseColor(fwOn ? "#00E5FF" : "#8CA0BD"));
        btnOvFirewall.setText(fwOn ? "NET\nON" : "NET\nOFF");

        boolean dndOn = BoosterEngine.isDndActive(this);
        btnOvDnd.setBackgroundResource(dndOn ? R.drawable.bg_pill_chip_green : R.drawable.bg_cyber_tile);
        btnOvDnd.setTextColor(Color.parseColor(dndOn ? "#00FF88" : "#8CA0BD"));
        btnOvDnd.setText(dndOn ? "DND\nON" : "DND\nOFF");

        boolean aimOn = prefs.isAimEnabled();
        btnOvCrosshair.setBackgroundResource(aimOn ? R.drawable.bg_pill_chip_wild : R.drawable.bg_cyber_tile);
        btnOvCrosshair.setTextColor(Color.parseColor(aimOn ? "#FF5722" : "#8CA0BD"));
        btnOvCrosshair.setText(aimOn ? "AIM\nON" : "AIM\nOFF");
    }

    private void pollTelemetry() {
        bgExecutor.execute(() -> {
            DeviceMonitor.Snapshot s = DeviceMonitor.read(this);
            List<NetworkPresets.DnsServer> dns = NetworkPresets.createServers();
            int idx = Math.max(0, Math.min(dns.size() - 1, prefs.getDnsIndex()));
            int ping = NetworkPresets.probeLatencyMs(dns.get(idx).ipv4, 800);

            mainHandler.post(() -> {
                if (!isExpanded || panelView == null) return;
                tvOvRam.setText(s.ramUsedPct + "%");
                tvOvTemp.setText(String.format(Locale.US, "%.0f°", s.batteryTempC));
                tvOvTemp.setTextColor(s.batteryTempC >= 41f
                        ? Color.parseColor("#FF5722")
                        : Color.parseColor("#00FF88"));
                tvOvPing.setText(ping > 0 ? ping + "ms" : "--");
                tvOvCpuFreq.setText(String.format(Locale.US,
                        "G85  A55: %s  |  A75: %s",
                        s.cpuA55Mhz > 0 ? s.cpuA55Mhz + " MHz" : "N/A",
                        s.cpuA75Mhz > 0 ? s.cpuA75Mhz + " MHz" : "N/A"));

                long start = prefs.getSessionStartMs();
                if (start > 0L) {
                    long sec = Math.max(0L, (System.currentTimeMillis() - start) / 1000L);
                    tvOvTimer.setText(String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60));
                }
                refreshToggleStyles();
            });
        });
    }

    private void updateCrosshairView() {
        if (wm == null) return;
        if (!prefs.isAimEnabled()) {
            if (crosshairView != null && crosshairView.getParent() != null) {
                try {
                    wm.removeView(crosshairView);
                } catch (Exception ignored) {
                }
            }
            return;
        }
        if (crosshairView == null) {
            crosshairView = new CrosshairOverlayView(this);
        }
        crosshairView.configure(
                prefs.getAimStyle(),
                prefs.getAimColor(),
                prefs.getAimSizeDp(),
                prefs.getAimAlpha()
        );
        if (crosshairView.getParent() == null) {
            int sizePx = dp(120);
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    sizePx,
                    sizePx,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
            );
            lp.gravity = Gravity.CENTER;
            try {
                wm.addView(crosshairView, lp);
            } catch (Exception ignored) {
            }
        }
    }

    private void startFpsTracking() {
        if (fpsTracking) return;
        fpsTracking = true;
        lastFrameNs = 0L;
        frameCount = 0;
        Choreographer.getInstance().postFrameCallback(fpsCallback);
    }

    private void stopFpsTracking() {
        fpsTracking = false;
        Choreographer.getInstance().removeFrameCallback(fpsCallback);
    }

    private void openMainActivity() {
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(i);
    }

    private void cleanupViews() {
        stopFpsTracking();
        mainHandler.removeCallbacks(telemetryTick);
        if (wm != null) {
            if (panelView != null && panelView.getParent() != null) {
                try { wm.removeView(panelView); } catch (Exception ignored) {}
            }
            if (handleView != null && handleView.getParent() != null) {
                try { wm.removeView(handleView); } catch (Exception ignored) {}
            }
            if (crosshairView != null && crosshairView.getParent() != null) {
                try { wm.removeView(crosshairView); } catch (Exception ignored) {}
            }
        }
        panelView = null;
        handleView = null;
        crosshairView = null;
    }

    @Override
    public void onDestroy() {
        cleanupViews();
        RUNNING.set(false);
        if (bgExecutor != null) {
            bgExecutor.shutdownNow();
        }
        super.onDestroy();
    }
}
