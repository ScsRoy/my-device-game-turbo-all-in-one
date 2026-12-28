package com.royturbo.redmi12c.services;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.royturbo.redmi12c.R;
import com.royturbo.redmi12c.core.BoosterEngine;
import com.royturbo.redmi12c.core.DeviceMonitor;
import com.royturbo.redmi12c.core.TurboPrefs;
import com.royturbo.redmi12c.ui.MainActivity;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Floating HUD Sidebar Overlay (No-Root).
 * FPS dihitung menggunakan Choreographer.FrameCallback (estimasi frame rate compositor di lapisan app/overlay).
 */
public class OverlayService extends Service {
    public static final String ACTION_START = "com.royturbo.redmi12c.HUD_START";
    public static final String ACTION_STOP = "com.royturbo.redmi12c.HUD_STOP";

    private static final String CHANNEL_ID = "royturbo_hud_channel";
    private static final int NOTIF_ID = 2001;

    public static volatile boolean isRunning = false;

    private WindowManager windowManager;
    private View bubbleView;
    private View sidebarView;
    private WindowManager.LayoutParams bubbleParams;
    private WindowManager.LayoutParams sidebarParams;

    private TextView tvBubbleFps;
    private TextView tvHudFps;
    private TextView tvHudPing;
    private TextView tvHudTemp;
    private TextView tvHudRam;
    private Button btnHudDnd;
    private Button btnHudBright;

    private DeviceMonitor monitor;
    private BoosterEngine booster;
    private TurboPrefs prefs;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();

    private int frameCount = 0;
    private long lastFpsTimestampNs = 0L;
    private volatile int currentFps = 60;
    private volatile int currentPingMs = -1;
    private boolean dndActive = false;
    private boolean brightLocked = false;
    private boolean sidebarVisible = false;

    private final Choreographer.FrameCallback frameCallback = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            if (!isRunning) {
                return;
            }
            if (lastFpsTimestampNs == 0L) {
                lastFpsTimestampNs = frameTimeNanos;
            }
            frameCount++;
            long elapsedNs = frameTimeNanos - lastFpsTimestampNs;
            if (elapsedNs >= 1_000_000_000L) {
                currentFps = Math.min(120, Math.round((frameCount * 1_000_000_000f) / elapsedNs));
                frameCount = 0;
                lastFpsTimestampNs = frameTimeNanos;
            }
            Choreographer.getInstance().postFrameCallback(this);
        }
    };

    private final Runnable uiRefreshRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isRunning) {
                return;
            }
            updateHudStats();
            mainHandler.postDelayed(this, 1500L);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        monitor = new DeviceMonitor(this);
        booster = new BoosterEngine(this);
        prefs = new TurboPrefs(this);
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : ACTION_START;
        if (ACTION_STOP.equals(action)) {
            stopSelf();
            return START_NOT_STICKY;
        }

        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Aktifkan izin 'Tampil di atas aplikasi' dulu.", Toast.LENGTH_SHORT).show();
            stopSelf();
            return START_NOT_STICKY;
        }

        ensureNotificationChannel();
        startAsForeground(buildNotification());

        if (!isRunning) {
            isRunning = true;
            createOverlayViews();
            Choreographer.getInstance().postFrameCallback(frameCallback);
            mainHandler.post(uiRefreshRunnable);
        }
        return START_STICKY;
    }

    private void startAsForeground(Notification notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIF_ID, notification);
        }
    }

    private void createOverlayViews() {
        LayoutInflater inflater = LayoutInflater.from(this);
        int overlayType = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        bubbleView = inflater.inflate(R.layout.overlay_floating_bubble, null);
        sidebarView = inflater.inflate(R.layout.overlay_turbo_sidebar, null);

        tvBubbleFps = bubbleView.findViewById(R.id.tv_bubble_fps);
        tvHudFps = sidebarView.findViewById(R.id.tv_hud_fps);
        tvHudPing = sidebarView.findViewById(R.id.tv_hud_ping);
        tvHudTemp = sidebarView.findViewById(R.id.tv_hud_temp);
        tvHudRam = sidebarView.findViewById(R.id.tv_hud_ram);
        btnHudDnd = sidebarView.findViewById(R.id.btn_hud_dnd);
        btnHudBright = sidebarView.findViewById(R.id.btn_hud_bright);

        bubbleParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
        );
        bubbleParams.gravity = Gravity.TOP | Gravity.START;
        bubbleParams.x = 16;
        bubbleParams.y = 260;

        sidebarParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
        );
        sidebarParams.gravity = Gravity.TOP | Gravity.START;
        sidebarParams.x = 16;
        sidebarParams.y = 220;

        attachBubbleDragHandler();
        attachSidebarActions();

        if (windowManager != null) {
            windowManager.addView(bubbleView, bubbleParams);
        }
        sidebarVisible = false;
    }

    private void attachBubbleDragHandler() {
        bubbleView.setOnTouchListener(new View.OnTouchListener() {
            private int initialX;
            private int initialY;
            private float initialTouchX;
            private float initialTouchY;
            private boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        initialX = bubbleParams.x;
                        initialY = bubbleParams.y;
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx = (int) (event.getRawX() - initialTouchX);
                        int dy = (int) (event.getRawY() - initialTouchY);
                        if (Math.abs(dx) > 10 || Math.abs(dy) > 10) {
                            moved = true;
                        }
                        bubbleParams.x = initialX + dx;
                        bubbleParams.y = Math.max(40, initialY + dy);
                        if (windowManager != null) {
                            windowManager.updateViewLayout(bubbleView, bubbleParams);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) {
                            showSidebar();
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });
    }

    private void attachSidebarActions() {
        ImageButton btnCollapse = sidebarView.findViewById(R.id.btn_hud_collapse);
        Button btnBoost = sidebarView.findViewById(R.id.btn_hud_boost);
        Button btnDashboard = sidebarView.findViewById(R.id.btn_hud_dashboard);
        Button btnStop = sidebarView.findViewById(R.id.btn_hud_stop);

        btnCollapse.setOnClickListener(v -> hideSidebar());

        btnBoost.setOnClickListener(v -> ioExecutor.execute(() -> {
            BoosterEngine.BoostResult res = booster.performBoost(prefs.getProfile());
            mainHandler.post(() -> Toast.makeText(
                    this,
                    "Boost selesai • " + res.killedAttempts + " proses dirapikan",
                    Toast.LENGTH_SHORT
            ).show());
        }));

        btnHudDnd.setOnClickListener(v -> {
            boolean target = !dndActive;
            if (booster.applyDnd(target)) {
                dndActive = target;
                btnHudDnd.setBackgroundResource(dndActive ? R.drawable.bg_chip_selected_cyan : R.drawable.bg_chip_unselected);
            } else {
                Toast.makeText(this, "Aktifkan izin DND di RoyTurbo.", Toast.LENGTH_SHORT).show();
            }
        });

        btnHudBright.setOnClickListener(v -> {
            boolean target = !brightLocked;
            if (booster.applyBrightnessLock(target)) {
                brightLocked = target;
                btnHudBright.setBackgroundResource(brightLocked ? R.drawable.bg_chip_selected_orange : R.drawable.bg_chip_unselected);
            } else {
                Toast.makeText(this, "Aktifkan izin Ubah Setelan Sistem.", Toast.LENGTH_SHORT).show();
            }
        });

        btnDashboard.setOnClickListener(v -> {
            Intent open = new Intent(this, MainActivity.class);
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(open);
            hideSidebar();
        });

        btnStop.setOnClickListener(v -> stopSelf());
    }

    private void showSidebar() {
        if (windowManager == null || sidebarVisible) {
            return;
        }
        try {
            windowManager.removeView(bubbleView);
            sidebarParams.y = bubbleParams.y;
            windowManager.addView(sidebarView, sidebarParams);
            sidebarVisible = true;
            updateHudStats();
        } catch (Exception ignored) {
        }
    }

    private void hideSidebar() {
        if (windowManager == null || !sidebarVisible) {
            return;
        }
        try {
            windowManager.removeView(sidebarView);
            windowManager.addView(bubbleView, bubbleParams);
            sidebarVisible = false;
        } catch (Exception ignored) {
        }
    }

    private void updateHudStats() {
        ioExecutor.execute(() -> {
            DeviceMonitor.DeviceStats stats = monitor.collectStats();
            currentPingMs = monitor.measurePingMs("1.1.1.1", 443, 900);
            mainHandler.post(() -> {
                if (!isRunning) {
                    return;
                }
                if (tvBubbleFps != null) {
                    tvBubbleFps.setText(currentFps + " FPS");
                }
                if (tvHudFps != null) {
                    tvHudFps.setText(String.valueOf(currentFps));
                }
                if (tvHudPing != null) {
                    tvHudPing.setText(currentPingMs > 0 ? String.valueOf(currentPingMs) : "--");
                }
                if (tvHudTemp != null) {
                    tvHudTemp.setText(String.format(Locale.US, "%.0f°", stats.batteryTempC));
                }
                if (tvHudRam != null) {
                    tvHudRam.setText(String.format(Locale.US, "RAM FREE: %d MB • BAT: %d%%",
                            stats.ramAvailMb, stats.batteryLevel));
                }
            });
        });
    }

    @Override
    public void onDestroy() {
        isRunning = false;
        mainHandler.removeCallbacksAndMessages(null);
        Choreographer.getInstance().removeFrameCallback(frameCallback);
        ioExecutor.shutdownNow();
        if (windowManager != null) {
            try {
                if (sidebarVisible && sidebarView != null) {
                    windowManager.removeView(sidebarView);
                } else if (!sidebarVisible && bubbleView != null) {
                    windowManager.removeView(bubbleView);
                }
            } catch (Exception ignored) {
            }
        }
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notif_channel_hud),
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
                .setSmallIcon(R.drawable.ic_hud)
                .setContentTitle(getString(R.string.notif_hud_title))
                .setContentText(getString(R.string.notif_hud_text))
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
    }
}
