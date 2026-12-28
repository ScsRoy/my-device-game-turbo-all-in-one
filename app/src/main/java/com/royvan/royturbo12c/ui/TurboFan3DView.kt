package com.royvan.royturbo12c.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class TurboFan3DView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var rotationAngle = 0f
    private var pulsePhase = 0f
    private var sweepAngle = 0f

    private var animator: ValueAnimator? = null

    private val bgGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val bladePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val bladeHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = Color.parseColor("#80E0FFFF")
    }
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val rectF = RectF()
    private val bladePath = Path()

    init {
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    fun startTurboAnimation() {
        if (animator?.isRunning == true) return
        animator = ValueAnimator.ofFloat(0f, 360f).apply {
            duration = 900L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { anim ->
                val v = anim.animatedValue as Float
                rotationAngle = v
                sweepAngle = (v * 0.5f) % 360f
                pulsePhase = (sin(Math.toRadians((v * 2).toDouble())).toFloat() + 1f) / 2f
                invalidate()
            }
            start()
        }
    }

    fun stopTurboAnimation() {
        animator?.cancel()
        animator = null
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startTurboAnimation()
    }

    override fun onDetachedFromWindow() {
        stopTurboAnimation()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = min(cx, cy) * 0.90f
        if (radius <= 0f) return

        // 1. Ambient 3D Neon Glow Backdrop
        bgGlowPaint.shader = RadialGradient(
            cx, cy, radius * (0.95f + pulsePhase * 0.08f),
            intArrayOf(
                Color.parseColor("#6600E5FF"),
                Color.parseColor("#33FF3B30"),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, radius, bgGlowPaint)

        // 2. Outer Rotating Cyber Ring (Metallic Sweep)
        ringPaint.strokeWidth = radius * 0.06f
        ringPaint.shader = SweepGradient(
            cx, cy,
            intArrayOf(
                Color.parseColor("#00E5FF"),
                Color.parseColor("#2979FF"),
                Color.parseColor("#FF3B30"),
                Color.parseColor("#00E5FF")
            ),
            null
        )
        canvas.save()
        canvas.rotate(-sweepAngle, cx, cy)
        val ringR = radius * 0.86f
        rectF.set(cx - ringR, cy - ringR, cx + ringR, cy + ringR)
        canvas.drawArc(rectF, 0f, 290f, false, ringPaint)
        canvas.restore()

        // 3. Inner Bezel Ring (3D Depth)
        ringPaint.shader = null
        ringPaint.strokeWidth = radius * 0.03f
        ringPaint.color = Color.parseColor("#55FFFFFF")
        canvas.drawCircle(cx, cy, radius * 0.78f, ringPaint)

        // 4. 3D Sculpted Turbine Blades (7 Blades with Perspective Shading)
        canvas.save()
        canvas.rotate(rotationAngle, cx, cy)
        val bladeCount = 7
        val bladeInnerR = radius * 0.22f
        val bladeOuterR = radius * 0.74f

        for (i in 0 until bladeCount) {
            canvas.save()
            canvas.rotate((360f / bladeCount) * i, cx, cy)

            bladePath.reset()
            bladePath.moveTo(cx + bladeInnerR, cy - radius * 0.06f)
            bladePath.cubicTo(
                cx + radius * 0.42f, cy - radius * 0.28f,
                cx + radius * 0.68f, cy - radius * 0.18f,
                cx + bladeOuterR, cy + radius * 0.05f
            )
            bladePath.cubicTo(
                cx + radius * 0.56f, cy + radius * 0.02f,
                cx + radius * 0.36f, cy + radius * 0.14f,
                cx + bladeInnerR, cy + radius * 0.09f
            )
            bladePath.close()

            // Gradient giving 3D curved metallic blade look
            bladePaint.shader = LinearGradient(
                cx + bladeInnerR, cy - radius * 0.2f,
                cx + bladeOuterR, cy + radius * 0.1f,
                if (i % 2 == 0)
                    intArrayOf(Color.parseColor("#E61C2538"), Color.parseColor("#00E5FF"))
                else
                    intArrayOf(Color.parseColor("#E61C2538"), Color.parseColor("#FF5252")),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(bladePath, bladePaint)
            canvas.drawPath(bladePath, bladeHighlightPaint)
            canvas.restore()
        }
        canvas.restore()

        // 5. Center 3D Metallic Hub Cap
        corePaint.shader = RadialGradient(
            cx - radius * 0.07f, cy - radius * 0.07f, radius * 0.26f,
            intArrayOf(
                Color.parseColor("#FFFFFF"),
                Color.parseColor("#00E5FF"),
                Color.parseColor("#111318")
            ),
            floatArrayOf(0f, 0.38f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, radius * 0.23f, corePaint)

        // Core outer trim
        ringPaint.strokeWidth = radius * 0.025f
        ringPaint.color = Color.parseColor("#E6FFFFFF")
        canvas.drawCircle(cx, cy, radius * 0.23f, ringPaint)
    }
}
