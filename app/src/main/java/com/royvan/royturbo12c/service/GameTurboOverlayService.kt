package com.royvan.royturbo12c.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.Animation
import android.view.animation.LinearInterpolator
import android.view.animation.RotateAnimation
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.royvan.royturbo12c.utils.FreeformLauncher
import com.royvan.royturbo12c.utils.ShizukuManager
import com.royvan.royturbo12c.utils.ShizukuStatus
import com.royvan.royturbo12c.utils.SystemUtils

class GameTurboOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private val handler = Handler(Looper.getMainLooper())

    private var fanBannerView: View? = null
    private var sideHandleView: View? = null
    private var sidebarPanelView: View? = null

    private var lastForegroundPkg: String = ""
    private var lastOptimizedPkg: String = ""
    private var isMonitoring = false

    private val defaultGamePackages = setOf(
        "com.mobile.legends",
        "com.tencent.ig",
        "com.pubg.imobile",
        "com.dts.freefireth",
        "com.dts.freefiremax",
        "com.activision.callofduty.shooter",
        "com.miHoYo.GenshinImpact",
        "com.HoYoverse.Nap"
    )

    private val monitorRunnable = object : Runnable {
        override fun run() {
            if (!isMonitoring) return
            val fgPkg = getForegroundPackageName()
            if (fgPkg.isNotEmpty() && fgPkg != lastForegroundPkg) {
                lastForegroundPkg = fgPkg
                if (defaultGamePackages.contains(fgPkg)) {
                    if (lastOptimizedPkg != fgPkg) {
                        lastOptimizedPkg = fgPkg
                        triggerAutoOptimizeAndFanOverlay(fgPkg)
                    }
                    showSideHandle()
                } else if (fgPkg != packageName) {
                    hideSidebarPanel()
                }
            }
            handler.postDelayed(this, 2000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        startForegroundNotification()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Izin Tampilkan di atas aplikasi lain diperlukan", Toast.LENGTH_SHORT).show()
            stopSelf()
            return START_NOT_STICKY
        }

        if (!isMonitoring) {
            isMonitoring = true
            handler.post(monitorRunnable)
        }
        showSideHandle()
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        isMonitoring = false
        handler.removeCallbacksAndMessages(null)
        removeViewSafe(fanBannerView)
        removeViewSafe(sideHandleView)
        removeViewSafe(sidebarPanelView)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startForegroundNotification() {
        val channelId = "royturbo_overlay_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "RoyTurbo 12C Overlay",
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }

        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
                .setContentTitle("RoyTurbo 12C Aktif")
                .setContentText("Auto-Optimize Fan Turbo & Quick Pop-Up siap")
                .setSmallIcon(android.R.drawable.ic_menu_manage)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setContentTitle("RoyTurbo 12C Aktif")
                .setContentText("Auto-Optimize Fan Turbo & Quick Pop-Up siap")
                .setSmallIcon(android.R.drawable.ic_menu_manage)
                .build()
        }
        startForeground(1201, notification)
    }

    private fun getForegroundPackageName(): String {
        return try {
            val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val now = System.currentTimeMillis()
            val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 10_000, now)
            stats?.maxByOrNull { it.lastTimeUsed }?.packageName ?: ""
        } catch (_: Exception) {
            ""
        }
    }

    private fun triggerAutoOptimizeAndFanOverlay(gamePkg: String) {
        val (killed, freedMb) = SystemUtils.boostRamStandard(this)
        if (ShizukuManager.checkStatus() == ShizukuStatus.READY) {
            ShizukuManager.executeShellCommand("pm trim-caches 536870912")
        }
        showFanTurboBanner(gamePkg, killed, freedMb)
    }

    private fun overlayLayoutType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    private fun showFanTurboBanner(gamePkg: String, killedCount: Int, freedMb: Long) {
        removeViewSafe(fanBannerView)

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(36, 24, 40, 24)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E60D1117"))
                cornerRadius = 36f
                setStroke(3, Color.parseColor("#00E5FF"))
            }
        }

        val fanIcon = TextView(this).apply {
            text = "✦"
            textSize = 26f
            setTextColor(Color.parseColor("#00E5FF"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 24, 0)
        }

        val rotate = RotateAnimation(
            0f, 360f,
            Animation.RELATIVE_TO_SELF, 0.5f,
            Animation.RELATIVE_TO_SELF, 0.5f
        ).apply {
            duration = 550L
            repeatCount = Animation.INFINITE
            interpolator = LinearInterpolator()
        }
        fanIcon.startAnimation(rotate)

        val textGroup = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val title = TextView(this).apply {
            text = "FAN TURBO • OPTIMIZING"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#00E5FF"))
        }

        val subtitle = TextView(this).apply {
            text = "Cleared $killedCount apps • +${freedMb}MB RAM"
            textSize = 11f
            setTextColor(Color.parseColor("#F0F6FC"))
        }

        textGroup.addView(title)
        textGroup.addView(subtitle)
        container.addView(fanIcon)
        container.addView(textGroup)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayLayoutType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 70
        }

        try {
            windowManager.addView(container, params)
            fanBannerView = container
            handler.postDelayed({
                fanIcon.clearAnimation()
                removeViewSafe(fanBannerView)
                fanBannerView = null
            }, 2600L)
        } catch (_: Exception) {
        }
    }

    private fun showSideHandle() {
        if (sideHandleView != null) return

        val handle = View(this).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#AA00E5FF"))
                cornerRadius = 12f
            }
            setOnClickListener {
                if (sidebarPanelView == null) showSidebarPanel() else hideSidebarPanel()
            }
        }

        val params = WindowManager.LayoutParams(
            18,
            130,
            overlayLayoutType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            x = 0
            y = 0
        }

        try {
            windowManager.addView(handle, params)
            sideHandleView = handle
        } catch (_: Exception) {
        }
    }

    private fun showSidebarPanel() {
        if (sidebarPanelView != null) return

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F0161B22"))
                cornerRadius = 28f
                setStroke(2, Color.parseColor("#00E5FF"))
            }
        }

        val header = TextView(this).apply {
            text = "RoyTurbo Pop-Up"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#00E5FF"))
            setPadding(4, 0, 4, 16)
        }
        panel.addView(header)

        for (app in FreeformLauncher.DEFAULT_QUICK_APPS) {
            val btn = Button(this).apply {
                text = app.label
                textSize = 12f
                isAllCaps = false
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#21262D"))
                    cornerRadius = 18f
                    setStroke(1, Color.parseColor("#30363D"))
                }
                setOnClickListener {
                    val (_, msg) = FreeformLauncher.launchInFreeformWindow(
                        this@GameTurboOverlayService,
                        app.packages
                    )
                    Toast.makeText(this@GameTurboOverlayService, msg, Toast.LENGTH_SHORT).show()
                    hideSidebarPanel()
                }
            }
            val lp = LinearLayout.LayoutParams(260, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = 10
            }
            panel.addView(btn, lp)
        }

        val boostBtn = Button(this).apply {
            text = "Boost & Fan Turbo"
            textSize = 12f
            isAllCaps = false
            setTextColor(Color.BLACK)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#00E5FF"))
                cornerRadius = 18f
            }
            setOnClickListener {
                triggerAutoOptimizeAndFanOverlay("manual")
                hideSidebarPanel()
            }
        }
        panel.addView(boostBtn, LinearLayout.LayoutParams(260, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = 4
            bottomMargin = 8
        })

        val closeBtn = TextView(this).apply {
            text = "Tutup"
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#8B949E"))
            setPadding(0, 8, 0, 0)
            setOnClickListener { hideSidebarPanel() }
        }
        panel.addView(closeBtn)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayLayoutType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            x = 28
            y = 0
        }

        try {
            windowManager.addView(panel, params)
            sidebarPanelView = panel
        } catch (_: Exception) {
        }
    }

    private fun hideSidebarPanel() {
        removeViewSafe(sidebarPanelView)
        sidebarPanelView = null
    }

    private fun removeViewSafe(view: View?) {
        if (view == null) return
        try {
            windowManager.removeView(view)
        } catch (_: Exception) {
        }
    }
}
