package com.royvan.royturbo12c.service

import android.annotation.SuppressLint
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
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.AlphaAnimation
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.royvan.royturbo12c.ui.TurboFan3DView
import com.royvan.royturbo12c.utils.DndManager
import com.royvan.royturbo12c.utils.FreeformLauncher
import com.royvan.royturbo12c.utils.GameSpacePrefs
import com.royvan.royturbo12c.utils.OverlayPrefs
import com.royvan.royturbo12c.utils.StatsPrefs
import com.royvan.royturbo12c.utils.SystemUtils
import com.royvan.royturbo12c.utils.ThemePrefs
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class GameTurboOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private val handler = Handler(Looper.getMainLooper())

    private var fanBannerView: View? = null
    private var miniHudView: View? = null
    private var miniHudText: TextView? = null
    private var miniHudDot: View? = null
    private var sideHandleView: View? = null
    private var sidebarPanelView: View? = null

    private var lastForegroundPkg: String = ""
    private var lastOptimizedPkg: String = ""
    private var lastAutoCoolTimestamp: Long = 0L
    private var lastLowBatteryAlertTimestamp: Long = 0L
    private var isMonitoring = false
    private var isBalancedMode = false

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
        const val ACTION_REFRESH_HUD = "com.royvan.royturbo12c.ACTION_REFRESH_HUD"
        const val ACTION_REFRESH_THEME = "com.royvan.royturbo12c.ACTION_REFRESH_THEME"
        const val EXTRA_GAME_PACKAGE = "extra_game_package"
        private const val OVERHEAT_THRESHOLD_C = 40.0f
        private const val AUTO_COOL_COOLDOWN_MS = 60_000L
        private const val LOW_BATTERY_THRESHOLD_PCT = 20
        private const val LOW_BATTERY_COOLDOWN_MS = 180_000L
    }

    private fun getAllTrackedGamePackages(): Set<String> {
        return try {
            defaultGamePackages + GameSpacePrefs.getSavedGamePackages(this)
        } catch (_: Exception) {
            defaultGamePackages
        }
    }

    private val monitorRunnable = object : Runnable {
        override fun run() {
            if (!isMonitoring) return
            val trackedGames = getAllTrackedGamePackages()
            val fgPkg = getForegroundPackageName()
            if (fgPkg.isNotEmpty() && fgPkg != lastForegroundPkg) {
                lastForegroundPkg = fgPkg
                if (trackedGames.contains(fgPkg)) {
                    if (lastOptimizedPkg != fgPkg && !isBalancedMode) {
                        lastOptimizedPkg = fgPkg
                        triggerAutoOptimizeAndFanOverlay(fgPkg)
                    }
                    DndManager.enableDndIfPermitted(this@GameTurboOverlayService)
                    if (OverlayPrefs.isMiniHudEnabled(this@GameTurboOverlayService)) {
                        showMiniHud()
                    } else {
                        hideMiniHud()
                    }
                    showSideHandle()
                } else if (fgPkg != packageName) {
                    hideSidebarPanel()
                    hideMiniHud()
                    DndManager.restoreDndIfChanged(this@GameTurboOverlayService)
                }
            }

            if (!OverlayPrefs.isMiniHudEnabled(this@GameTurboOverlayService) && miniHudView != null) {
                hideMiniHud()
            }

            val tel = SystemUtils.getDeviceTelemetry(this@GameTurboOverlayService)
            if (lastForegroundPkg.isNotEmpty() && trackedGames.contains(lastForegroundPkg)) {
                StatsPrefs.recordGamePeakTemp(this@GameTurboOverlayService, lastForegroundPkg, tel.batteryTempC)
            }
            if (miniHudView != null) {
                updateMiniHud(tel.batteryTempC, tel.usedRamPercent)
            }

            val now = System.currentTimeMillis()
            // Auto Dinginkan saat suhu >= 40°C
            if (tel.batteryTempC >= OVERHEAT_THRESHOLD_C && (now - lastAutoCoolTimestamp >= AUTO_COOL_COOLDOWN_MS)) {
                lastAutoCoolTimestamp = now
                triggerAutoCoolDown(tel.batteryTempC)
            }

            // Mode Hemat Daya Darurat saat baterai < 20%
            if (ThemePrefs.isLowBatteryGuardEnabled(this@GameTurboOverlayService) &&
                tel.batteryLevel in 1 until LOW_BATTERY_THRESHOLD_PCT &&
                (now - lastLowBatteryAlertTimestamp >= LOW_BATTERY_COOLDOWN_MS)
            ) {
                lastLowBatteryAlertTimestamp = now
                isBalancedMode = true
                showFanTurbo3DBanner(
                    titleText = "BATERAI LEMAH (${tel.batteryLevel}%)",
                    subtitleText = "Mode Hemat Daya Darurat aktif",
                    badgeText = "Balanced Mode • Auto-Boost dijeda",
                    accentColor = "#FFD700"
                )
            } else if (tel.batteryLevel >= LOW_BATTERY_THRESHOLD_PCT + 5) {
                isBalancedMode = false
            }

            handler.postDelayed(this, 3000L)
        }
    }

    private fun Int.dp(): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, this.toFloat(), resources.displayMetrics).toInt()

    private fun Float.dp(): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, this, resources.displayMetrics).toInt()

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

        when (intent?.action) {
            ACTION_REFRESH_THEME -> {
                removeViewSafe(sideHandleView)
                sideHandleView = null
                showSideHandle()
                if (miniHudView != null) {
                    hideMiniHud()
                    if (OverlayPrefs.isMiniHudEnabled(this)) showMiniHud()
                }
            }
            ACTION_REFRESH_HUD -> {
                if (OverlayPrefs.isMiniHudEnabled(this) &&
                    getAllTrackedGamePackages().contains(lastForegroundPkg)
                ) {
                    showMiniHud()
                } else {
                    hideMiniHud()
                }
            }
            ACTION_TRIGGER_TURBO -> {
                val gamePkg = intent.getStringExtra(EXTRA_GAME_PACKAGE) ?: ""
                lastOptimizedPkg = gamePkg
                lastForegroundPkg = gamePkg
                DndManager.enableDndIfPermitted(this)
                if (OverlayPrefs.isMiniHudEnabled(this)) showMiniHud() else hideMiniHud()
                triggerAutoOptimizeAndFanOverlay(gamePkg)
            }
        }

        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        isMonitoring = false
        handler.removeCallbacksAndMessages(null)
        DndManager.restoreDndIfChanged(this)
        removeViewSafe(fanBannerView)
        removeViewSafe(miniHudView)
        removeViewSafe(sideHandleView)
        removeViewSafe(sidebarPanelView)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startForegroundNotification() {
        val channelId = "royturbo_overlay_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "RoyTurbo 12C Overlay", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
                .setContentTitle("RoyTurbo 12C Aktif")
                .setContentText("Mini HUD, Auto-Cool, Hemat Daya & Fan Turbo 3D siap")
                .setSmallIcon(android.R.drawable.ic_menu_manage)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setContentTitle("RoyTurbo 12C Aktif")
                .setContentText("Mini HUD, Auto-Cool, Hemat Daya & Fan Turbo 3D siap")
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
        val theme = ThemePrefs.getAccentTheme(this)
        val (killed, freedMb) = SystemUtils.clearAllBackgroundApps(
            this,
            excludePackage = gamePkg.ifEmpty { null }
        )
        System.gc()
        StatsPrefs.recordBoostSession(this, freedMb)
        showFanTurbo3DBanner(
            titleText = "ROYTURBO 3D • ACTIVE",
            subtitleText = "Auto-Optimize: $killed apps • +${freedMb}MB RAM",
            badgeText = "${theme.displayName.uppercase()} • HELIO G85",
            accentColor = theme.primaryHex
        )
    }

    private fun triggerAutoCoolDown(tempC: Float) {
        val (killed, freedMb) = SystemUtils.clearAllBackgroundApps(
            this,
            excludePackage = lastForegroundPkg.ifEmpty { null }
        )
        System.gc()
        StatsPrefs.recordBoostSession(this, freedMb)

        var brightnessNote = "Turunkan kecerahan layar manual"
        if (Settings.System.canWrite(this)) {
            try {
                Settings.System.putInt(
                    contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
                Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 102)
                brightnessNote = "Kecerahan diturunkan ke 40%"
            } catch (_: Exception) {
            }
        }

        showFanTurbo3DBanner(
            titleText = "SUHU TINGGI (${String.format(Locale.US, "%.1f", tempC)}°C)",
            subtitleText = "Auto Dinginkan: $killed apps • +${freedMb}MB",
            badgeText = brightnessNote,
            accentColor = "#FF5252"
        )
    }

    private fun overlayLayoutType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showMiniHud() {
        if (miniHudView != null) return
        val theme = ThemePrefs.getAccentTheme(this)

        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(10.dp(), 5.dp(), 10.dp(), 5.dp())
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#B80D1117"))
                cornerRadius = 20.dp().toFloat()
                setStroke(1.dp(), Color.parseColor(theme.primaryHex))
            }
        }

        val dot = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#00E676"))
            }
        }
        val tv = TextView(this).apply {
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F0F6FC"))
            text = "--°C  •  RAM --%  •  --:--"
        }

        pill.addView(dot, LinearLayout.LayoutParams(7.dp(), 7.dp()).apply { marginEnd = 6.dp() })
        pill.addView(tv)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayLayoutType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 12.dp()
            y = 14.dp()
        }

        pill.setOnTouchListener(object : View.OnTouchListener {
            private var initX = 0
            private var initY = 0
            private var touchX = 0f
            private var touchY = 0f

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initX = params.x
                        initY = params.y
                        touchX = event.rawX
                        touchY = event.rawY
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        params.x = initX - (event.rawX - touchX).toInt()
                        params.y = initY + (event.rawY - touchY).toInt()
                        try {
                            windowManager.updateViewLayout(pill, params)
                        } catch (_: Exception) {
                        }
                        return true
                    }
                }
                return false
            }
        })

        try {
            windowManager.addView(pill, params)
            miniHudView = pill
            miniHudText = tv
            miniHudDot = dot
            val tel = SystemUtils.getDeviceTelemetry(this)
            updateMiniHud(tel.batteryTempC, tel.usedRamPercent)
        } catch (_: Exception) {
        }
    }

    private fun updateMiniHud(tempC: Float, ramPercent: Int) {
        val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val colorHex = when {
            tempC >= 40f -> "#FF5252"
            tempC >= 37f -> "#FFD740"
            else -> "#00E676"
        }
        (miniHudDot?.background as? GradientDrawable)?.setColor(Color.parseColor(colorHex))
        miniHudText?.text = "${String.format(Locale.US, "%.1f", tempC)}°C  •  RAM $ramPercent%  •  $time"
    }

    private fun hideMiniHud() {
        removeViewSafe(miniHudView)
        miniHudView = null
        miniHudText = null
        miniHudDot = null
    }

    private fun showFanTurbo3DBanner(
        titleText: String,
        subtitleText: String,
        badgeText: String,
        accentColor: String
    ) {
        removeViewSafe(fanBannerView)

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(12.dp(), 10.dp(), 20.dp(), 10.dp())
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.parseColor("#EE0B0E14"), Color.parseColor("#EE141A26"))
            ).apply {
                cornerRadius = 32.dp().toFloat()
                setStroke(1.5f.dp(), Color.parseColor(accentColor))
            }
        }

        val fan3D = TurboFan3DView(this)
        container.addView(fan3D, LinearLayout.LayoutParams(54.dp(), 54.dp()).apply { marginEnd = 12.dp() })

        val textGroup = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        textGroup.addView(TextView(this).apply {
            text = titleText
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(accentColor))
        })
        textGroup.addView(TextView(this).apply {
            text = subtitleText
            textSize = 10.5f
            setTextColor(Color.parseColor("#F0F6FC"))
        })
        textGroup.addView(TextView(this).apply {
            text = badgeText
            textSize = 9f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#CBD5E1"))
        })
        container.addView(textGroup)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayLayoutType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 48.dp()
        }

        try {
            windowManager.addView(container, params)
            fanBannerView = container
            container.startAnimation(AlphaAnimation(0f, 1f).apply { duration = 260L })
            handler.postDelayed({
                fan3D.stopTurboAnimation()
                removeViewSafe(fanBannerView)
                fanBannerView = null
            }, 3200L)
        } catch (_: Exception) {
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showSideHandle() {
        if (sideHandleView != null) return
        val theme = ThemePrefs.getAccentTheme(this)
        val (savedX, savedY) = OverlayPrefs.getHandlePosition(this, 4.dp(), 0)

        val handle = View(this).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor(theme.primaryHex))
                cornerRadius = 6.dp().toFloat()
                setStroke(1.dp(), Color.parseColor("#88FFFFFF"))
            }
        }

        val params = WindowManager.LayoutParams(
            10.dp(), 60.dp(), overlayLayoutType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            x = savedX
            y = savedY
        }

        handle.setOnTouchListener(object : View.OnTouchListener {
            private var initX = 0
            private var initY = 0
            private var touchX = 0f
            private var touchY = 0f
            private var isDragging = false

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initX = params.x
                        initY = params.y
                        touchX = event.rawX
                        touchY = event.rawY
                        isDragging = false
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - touchX).toInt()
                        val dy = (event.rawY - touchY).toInt()
                        if (abs(dx) > 10 || abs(dy) > 10) {
                            isDragging = true
                            params.x = (initX + dx).coerceAtLeast(0)
                            params.y = initY + dy
                            try {
                                windowManager.updateViewLayout(handle, params)
                            } catch (_: Exception) {
                            }
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (isDragging) {
                            OverlayPrefs.saveHandlePosition(this@GameTurboOverlayService, params.x, params.y)
                        } else {
                            if (sidebarPanelView == null) showSidebarPanel() else hideSidebarPanel()
                        }
                        return true
                    }
                }
                return false
            }
        })

        try {
            windowManager.addView(handle, params)
            sideHandleView = handle
        } catch (_: Exception) {
        }
    }

    private fun showSidebarPanel() {
        if (sidebarPanelView != null) return
        val theme = ThemePrefs.getAccentTheme(this)
        val tel = SystemUtils.getDeviceTelemetry(this)
        val currentTime = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(8.dp(), 8.dp(), 10.dp(), 8.dp())
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E8111318"))
                cornerRadius = 18.dp().toFloat()
                setStroke(1.dp(), Color.parseColor(theme.primaryHex))
            }
        }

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
                    val (_, msg) = FreeformLauncher.launchInFreeformWindow(this@GameTurboOverlayService, app.packages)
                    Toast.makeText(this@GameTurboOverlayService, msg, Toast.LENGTH_SHORT).show()
                    hideSidebarPanel()
                }
            }
            if (installedPkg != null) {
                try {
                    val iv = ImageView(this).apply {
                        setImageDrawable(packageManager.getApplicationIcon(installedPkg))
                        scaleType = ImageView.ScaleType.FIT_CENTER
                    }
                    iconContainer.addView(iv, LinearLayout.LayoutParams(26.dp(), 26.dp()))
                } catch (_: Exception) {
                }
            } else {
                iconContainer.addView(TextView(this).apply {
                    text = app.label.take(2)
                    textSize = 11f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#8B949E"))
                })
            }
            appDock.addView(iconContainer, LinearLayout.LayoutParams(38.dp(), 38.dp()).apply { bottomMargin = 6.dp() })
        }
        root.addView(appDock, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = 10.dp() })

        val rightPanel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(2.dp(), 0, 2.dp(), 6.dp())
        }
        headerRow.addView(TextView(this).apply {
            text = if (isBalancedMode) "Gaming • Hemat Daya" else "Gaming tools"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        headerRow.addView(TextView(this).apply {
            text = "$currentTime • ${tel.batteryLevel}%"
            textSize = 10f
            setTextColor(Color.parseColor("#B0B7C3"))
        })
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
        hudRow.addView(TextView(this).apply {
            text = "SUHU\n${String.format(Locale.US, "%.1f", tel.batteryTempC)}°C"
            textSize = 10f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#E6EDF3"))
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        hudRow.addView(TurboFan3DView(this), LinearLayout.LayoutParams(48.dp(), 48.dp()))
        hudRow.addView(TextView(this).apply {
            text = "RAM\n${tel.usedRamPercent}%"
            textSize = 10f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#E6EDF3"))
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        rightPanel.addView(hudRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 6.dp() })

        val footerRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val boostBtn = TextView(this).apply {
            text = "Boost & Auto-Cool"
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0A0E14"))
            gravity = Gravity.CENTER
            setPadding(8.dp(), 7.dp(), 8.dp(), 7.dp())
            background = GradientDrawable().apply {
                setColor(Color.parseColor(theme.primaryHex))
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
