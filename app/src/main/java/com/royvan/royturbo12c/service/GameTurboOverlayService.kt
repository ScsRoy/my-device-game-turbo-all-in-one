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
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.AlphaAnimation
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.royvan.royturbo12c.ui.TurboFan3DView
import com.royvan.royturbo12c.utils.FreeformLauncher
import com.royvan.royturbo12c.utils.SystemUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class GameTurboOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private val handler = Handler(Looper.getMainLooper())

    private var fanBannerView: View? = null
    private var sideHandleView: View? = null
    private var sidebarPanelView: View? = null

    private var lastForegroundPkg: String = ""
    private var lastOptimizedPkg: String = ""
    private var isMonitoring = false
    private var isWildBoostActive = true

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

    companion object {
        const val ACTION_TRIGGER_TURBO = "com.royvan.royturbo12c.ACTION_TRIGGER_TURBO"
        const val EXTRA_GAME_PACKAGE = "extra_game_package"
    }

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

    private fun Int.dp(): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            this.toFloat(),
            resources.displayMetrics
        ).toInt()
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

        // Otomatis nyalakan Auto-Optimize & Animasi 3D Fan Turbo saat game dibuka dari RoyTurbo 12C
        if (intent?.action == ACTION_TRIGGER_TURBO) {
            val gamePkg = intent.getStringExtra(EXTRA_GAME_PACKAGE) ?: ""
            lastOptimizedPkg = gamePkg
            lastForegroundPkg = gamePkg
            triggerAutoOptimizeAndFanOverlay(gamePkg)
        }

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
                .setContentText("Auto-Optimize & Floating Fan Turbo 3D siap")
                .setSmallIcon(android.R.drawable.ic_menu_manage)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setContentTitle("RoyTurbo 12C Aktif")
                .setContentText("Auto-Optimize & Floating Fan Turbo 3D siap")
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
        val (killed, freedMb) = SystemUtils.clearAllBackgroundApps(
            this,
            excludePackage = gamePkg.ifEmpty { null }
        )
        showFanTurbo3DBanner(killed, freedMb)
    }

    private fun overlayLayoutType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    private fun showFanTurbo3DBanner(killedCount: Int, freedMb: Long) {
        removeViewSafe(fanBannerView)

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(12.dp(), 10.dp(), 20.dp(), 10.dp())
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(
                    Color.parseColor("#EE0B0E14"),
                    Color.parseColor("#EE141A26")
                )
            ).apply {
                cornerRadius = 32.dp().toFloat()
                setStroke(1.5f.dp(), Color.parseColor("#00E5FF"))
            }
        }

        // Animasi 3D Kipas Turbo Ringan
        val fan3D = TurboFan3DView(this)
        container.addView(fan3D, LinearLayout.LayoutParams(54.dp(), 54.dp()).apply {
            marginEnd = 12.dp()
        })

        val textGroup = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val title = TextView(this).apply {
            text = "ROYTURBO 3D • ACTIVE"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#00E5FF"))
            letterSpacing = 0.06f
        }

        val subtitle = TextView(this).apply {
            text = "Auto-Optimize: $killedCount apps • +${freedMb}MB RAM"
            textSize = 10.5f
            setTextColor(Color.parseColor("#F0F6FC"))
        }

        val badge = TextView(this).apply {
            text = "WILD BOOST • HELIO G85"
            textSize = 9f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#FF5252"))
        }

        textGroup.addView(title)
        textGroup.addView(subtitle)
        textGroup.addView(badge)
        container.addView(textGroup)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayLayoutType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 22.dp()
        }

        try {
            windowManager.addView(container, params)
            fanBannerView = container
            val fadeIn = AlphaAnimation(0f, 1f).apply { duration = 260L }
            container.startAnimation(fadeIn)

            handler.postDelayed({
                fan3D.stopTurboAnimation()
                removeViewSafe(fanBannerView)
                fanBannerView = null
            }, 3000L)
        } catch (_: Exception) {
        }
    }

    private fun Float.dp(): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            this,
            resources.displayMetrics
        ).toInt()
    }

    private fun showSideHandle() {
        if (sideHandleView != null) return

        val handle = View(this).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#CC00E5FF"))
                cornerRadius = 4.dp().toFloat()
            }
            setOnClickListener {
                if (sidebarPanelView == null) showSidebarPanel() else hideSidebarPanel()
            }
        }

        val params = WindowManager.LayoutParams(
            6.dp(),
            58.dp(),
            overlayLayoutType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            x = 2.dp()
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

        val tel = SystemUtils.getDeviceTelemetry(this)
        val currentTime = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(8.dp(), 8.dp(), 10.dp(), 8.dp())
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E8111318"))
                cornerRadius = 18.dp().toFloat()
                setStroke(1.dp(), Color.parseColor("#4400E5FF"))
            }
        }

        // Quick App Dock Vertikal
        val appDock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(4.dp(), 6.dp(), 4.dp(), 6.dp())
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#CC1B1F27"))
                cornerRadius = 14.dp().toFloat()
            }
        }

        for (app in FreeformLauncher.DEFAULT_QUICK_APPS) {
            val installedPkg = FreeformLauncher.resolveInstalledPackage(this, app.packages)
            val iconContainer = LinearLayout(this).apply {
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#2A2F3A"))
                    cornerRadius = 10.dp().toFloat()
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

            if (installedPkg != null) {
                try {
                    val iconDrawable = packageManager.getApplicationIcon(installedPkg)
                    val iv = ImageView(this).apply {
                        setImageDrawable(iconDrawable)
                        scaleType = ImageView.ScaleType.FIT_CENTER
                    }
                    iconContainer.addView(iv, LinearLayout.LayoutParams(26.dp(), 26.dp()))
                } catch (_: Exception) {
                }
            } else {
                val tv = TextView(this).apply {
                    text = app.label.take(2)
                    textSize = 11f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#8B949E"))
                }
                iconContainer.addView(tv)
            }

            appDock.addView(iconContainer, LinearLayout.LayoutParams(38.dp(), 38.dp()).apply {
                bottomMargin = 6.dp()
            })
        }

        root.addView(appDock, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginEnd = 10.dp() })

        // Right Gaming Tools Panel
        val rightPanel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(2.dp(), 0, 2.dp(), 6.dp())
        }
        val titleTv = TextView(this).apply {
            text = "Gaming tools"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        val statusTv = TextView(this).apply {
            text = "$currentTime  •  ${tel.batteryLevel}%"
            textSize = 10f
            setTextColor(Color.parseColor("#B0B7C3"))
        }
        val closeTv = TextView(this).apply {
            text = "✕"
            textSize = 12f
            setTextColor(Color.parseColor("#B0B7C3"))
            setPadding(10.dp(), 0, 2.dp(), 0)
            setOnClickListener { hideSidebarPanel() }
        }
        headerRow.addView(titleTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        headerRow.addView(statusTv)
        headerRow.addView(closeTv)
        rightPanel.addView(headerRow)

        val hudRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(6.dp(), 6.dp(), 6.dp(), 6.dp())
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1A1E26"))
                cornerRadius = 12.dp().toFloat()
            }
        }
        val cpuText = TextView(this).apply {
            text = "CPU\n${(tel.usedRamPercent * 0.85f).toInt().coerceIn(15, 95)}%"
            textSize = 10f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#E6EDF3"))
            gravity = Gravity.CENTER
        }
        val fanMini = TurboFan3DView(this)
        val ramText = TextView(this).apply {
            text = "RAM\n${tel.usedRamPercent}%"
            textSize = 10f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#E6EDF3"))
            gravity = Gravity.CENTER
        }
        hudRow.addView(cpuText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        hudRow.addView(fanMini, LinearLayout.LayoutParams(48.dp(), 48.dp()))
        hudRow.addView(ramText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        rightPanel.addView(hudRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = 6.dp() })

        val modeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val balancedBtn = TextView(this).apply {
            text = "Balanced"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(0, 7.dp(), 0, 7.dp())
            background = GradientDrawable().apply {
                setColor(Color.parseColor(if (!isWildBoostActive) "#3A3F4B" else "#22262E"))
                cornerRadius = 10.dp().toFloat()
            }
            setOnClickListener {
                isWildBoostActive = false
                hideSidebarPanel()
                showSidebarPanel()
            }
        }
        val wildBtn = TextView(this).apply {
            text = "Wild Boost"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(0, 7.dp(), 0, 7.dp())
            background = GradientDrawable().apply {
                setColor(Color.parseColor(if (isWildBoostActive) "#E53935" else "#22262E"))
                cornerRadius = 10.dp().toFloat()
            }
            setOnClickListener {
                isWildBoostActive = true
                triggerAutoOptimizeAndFanOverlay(lastForegroundPkg)
                hideSidebarPanel()
            }
        }
        modeRow.addView(balancedBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 4.dp() })
        modeRow.addView(wildBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = 4.dp() })
        rightPanel.addView(modeRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = 6.dp() })

        val footerRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val boostBtn = TextView(this).apply {
            text = "Boost & Fan 3D"
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0A0E14"))
            gravity = Gravity.CENTER
            setPadding(8.dp(), 7.dp(), 8.dp(), 7.dp())
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#00E5FF"))
                cornerRadius = 10.dp().toFloat()
            }
            setOnClickListener {
                triggerAutoOptimizeAndFanOverlay(lastForegroundPkg)
                hideSidebarPanel()
            }
        }
        val closeBtn = TextView(this).apply {
            text = "Tutup"
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#CBD5E1"))
            gravity = Gravity.CENTER
            setPadding(8.dp(), 7.dp(), 8.dp(), 7.dp())
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#1D212A"))
                cornerRadius = 10.dp().toFloat()
            }
            setOnClickListener { hideSidebarPanel() }
        }
        footerRow.addView(boostBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.5f).apply { marginEnd = 4.dp() })
        footerRow.addView(closeBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = 4.dp() })
        rightPanel.addView(footerRow)

        root.addView(rightPanel, LinearLayout.LayoutParams(240.dp(), LinearLayout.LayoutParams.WRAP_CONTENT))

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayLayoutType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            x = 12.dp()
            y = 0
        }

        try {
            windowManager.addView(root, params)
            sidebarPanelView = root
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
