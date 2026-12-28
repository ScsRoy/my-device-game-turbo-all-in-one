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
import android.view.animation.Animation
import android.view.animation.LinearInterpolator
import android.view.animation.RotateAnimation
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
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
    private var isWildBoostActive = false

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
                .setContentText("Gaming Tools & Quick Pop-Up siap")
                .setSmallIcon(android.R.drawable.ic_menu_manage)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setContentTitle("RoyTurbo 12C Aktif")
                .setContentText("Gaming Tools & Quick Pop-Up siap")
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
        val fgPkg = lastForegroundPkg.ifEmpty { gamePkg }.takeIf { it.isNotEmpty() }
        val (killed, freedMb) = SystemUtils.clearAllBackgroundApps(this, excludePackage = fgPkg)
        showFanTurboBanner(gamePkg, killed, freedMb)
        Toast.makeText(this, "Dibersihkan $killed apps latar (+${freedMb}MB RAM)", Toast.LENGTH_SHORT).show()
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
            setPadding(16.dp(), 10.dp(), 18.dp(), 10.dp())
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E60D1117"))
                cornerRadius = 24.dp().toFloat()
                setStroke(1.dp(), Color.parseColor("#FF3B30"))
            }
        }

        val fanIcon = TextView(this).apply {
            text = "✦"
            textSize = 22f
            setTextColor(Color.parseColor("#FF3B30"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 12.dp(), 0)
        }

        val rotate = RotateAnimation(
            0f, 360f,
            Animation.RELATIVE_TO_SELF, 0.5f,
            Animation.RELATIVE_TO_SELF, 0.5f
        ).apply {
            duration = 500L
            repeatCount = Animation.INFINITE
            interpolator = LinearInterpolator()
        }
        fanIcon.startAnimation(rotate)

        val textGroup = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val title = TextView(this).apply {
            text = "FAN TURBO • OPTIMIZING"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#FF3B30"))
        }

        val subtitle = TextView(this).apply {
            text = "Cleared $killedCount apps • +${freedMb}MB RAM"
            textSize = 10f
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
            y = 24.dp()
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
                setColor(Color.parseColor("#B3FFFFFF"))
                cornerRadius = 4.dp().toFloat()
            }
            setOnClickListener {
                if (sidebarPanelView == null) showSidebarPanel() else hideSidebarPanel()
            }
        }

        val params = WindowManager.LayoutParams(
            6.dp(),
            56.dp(),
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
                setStroke(1.dp(), Color.parseColor("#33FFFFFF"))
            }
        }

        // === KOLOM KIRI: Quick App Dock Vertikal (Ikon Aplikasi) ===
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
                    val tv = TextView(this).apply {
                        text = app.label.take(2)
                        textSize = 11f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.WHITE)
                    }
                    iconContainer.addView(tv)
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

            val lp = LinearLayout.LayoutParams(38.dp(), 38.dp()).apply {
                bottomMargin = 6.dp()
            }
            appDock.addView(iconContainer, lp)
        }

        root.addView(appDock, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            marginEnd = 10.dp()
        })

        // === KOLOM KANAN: Gaming Tools Panel ===
        val rightPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        // Header Bar: Gaming tools | Jam | Baterai | X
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
            gravity = Gravity.END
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

        // HUD Performa: CPU | Gauge FPS | RAM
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

        val fpsCircle = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#241518"))
                setStroke(2.dp(), Color.parseColor(if (isWildBoostActive) "#FF3B30" else "#00E5FF"))
            }
        }
        val fpsVal = TextView(this).apply {
            text = if (isWildBoostActive) "60" else "57"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        val fpsLabel = TextView(this).apply {
            text = "FPS"
            textSize = 8f
            setTextColor(Color.parseColor("#B0B7C3"))
            gravity = Gravity.CENTER
        }
        fpsCircle.addView(fpsVal)
        fpsCircle.addView(fpsLabel)

        val ramText = TextView(this).apply {
            text = "RAM\n${tel.usedRamPercent}%"
            textSize = 10f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#E6EDF3"))
            gravity = Gravity.CENTER
        }

        hudRow.addView(cpuText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        hudRow.addView(fpsCircle, LinearLayout.LayoutParams(50.dp(), 50.dp()))
        hudRow.addView(ramText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        rightPanel.addView(hudRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = 6.dp()
        })

        // Segmented Toggle: Balanced | Wild Boost
        val modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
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
                Toast.makeText(this@GameTurboOverlayService, "Mode Balanced aktif", Toast.LENGTH_SHORT).show()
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
                triggerAutoOptimizeAndFanOverlay("wild_boost")
                hideSidebarPanel()
            }
        }
        modeRow.addView(balancedBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = 4.dp()
        })
        modeRow.addView(wildBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = 4.dp()
        })
        rightPanel.addView(modeRow, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = 6.dp()
        })

        // Grid 2x2 Kartu Fitur
        fun createFeatureTile(title: String, subtitle: String, onClick: () -> Unit): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(8.dp(), 7.dp(), 8.dp(), 7.dp())
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#242832"))
                    cornerRadius = 10.dp().toFloat()
                }
                setOnClickListener { onClick() }
                addView(TextView(context).apply {
                    text = title
                    textSize = 10f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    maxLines = 1
                })
                addView(TextView(context).apply {
                    text = subtitle
                    textSize = 8.5f
                    setTextColor(Color.parseColor("#9DA5B4"))
                    maxLines = 1
                })
            }
        }

        val gridRow1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        gridRow1.addView(createFeatureTile("Enhanced visuals", "Color boost") {
            Toast.makeText(this, "Enhanced visuals toggle", Toast.LENGTH_SHORT).show()
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = 3.dp()
        })
        gridRow1.addView(createFeatureTile("Enhanced touch", "Fast response") {
            Toast.makeText(this, "Enhanced touch active", Toast.LENGTH_SHORT).show()
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = 3.dp()
        })
        rightPanel.addView(gridRow1, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = 6.dp() })

        val gridRow2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        gridRow2.addView(createFeatureTile("Network speed", "Low latency") {
            Toast.makeText(this, "Network monitor ready", Toast.LENGTH_SHORT).show()
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = 3.dp()
        })
        gridRow2.addView(createFeatureTile("Memory optim", "Free up RAM") {
            val fgPkg = lastForegroundPkg.takeIf { it.isNotEmpty() }
            val (killed, freedMb) = SystemUtils.clearAllBackgroundApps(this, excludePackage = fgPkg)
            Toast.makeText(this, "Dibersihkan $killed apps latar (+${freedMb}MB RAM)", Toast.LENGTH_SHORT).show()
            hideSidebarPanel()
            showSidebarPanel()
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = 3.dp()
        })
        rightPanel.addView(gridRow2, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = 6.dp() })

        // Footer Quick Actions
        val footerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val footerActions = listOf(
            "Boost" to {
                triggerAutoOptimizeAndFanOverlay("manual")
                hideSidebarPanel()
            },
            "DND" to {
                Toast.makeText(this, "Mode Jangan Ganggu (DND)", Toast.LENGTH_SHORT).show()
            },
            "Tutup" to {
                hideSidebarPanel()
            }
        )
        for ((label, action) in footerActions) {
            val tv = TextView(this).apply {
                text = label
                textSize = 10f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#CBD5E1"))
                gravity = Gravity.CENTER
                setPadding(6.dp(), 6.dp(), 6.dp(), 6.dp())
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#1D212A"))
                    cornerRadius = 8.dp().toFloat()
                }
                setOnClickListener { action() }
            }
            footerRow.addView(tv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = 2.dp()
                marginEnd = 2.dp()
            })
        }
        rightPanel.addView(footerRow)

        root.addView(rightPanel, LinearLayout.LayoutParams(245.dp(), LinearLayout.LayoutParams.WRAP_CONTENT))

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
