package com.royturbo.redmi12c.ui.views;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.Nullable;

/**
 * Custom View gauge melingkar bergaya Cyber/Robotik (Electric Cyan -> Wild Boost Orange).
 */
public class CyberGaugeView extends View {
    private static final float START_ANGLE = 135f;
    private static final float MAX_SWEEP = 270f;

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arcBounds = new RectF();

    private float animatedPercent = 0f;
    private String centerLabel = "RAM USED";
    private ValueAnimator animator;

    public CyberGaugeView(Context context) {
        super(context);
        init();
    }

    public CyberGaugeView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public CyberGaugeView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeCap(Paint.Cap.ROUND);
        trackPaint.setColor(Color.parseColor("#1B2A44"));

        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeCap(Paint.Cap.ROUND);

        tickPaint.setStyle(Paint.Style.STROKE);
        tickPaint.setColor(Color.parseColor("#2A4166"));

        valuePaint.setColor(Color.parseColor("#F2F7FF"));
        valuePaint.setTextAlign(Paint.Align.CENTER);
        valuePaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));

        labelPaint.setColor(Color.parseColor("#00E5FF"));
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
    }

    public void setPercent(int percent, boolean animate) {
        float clamped = Math.max(0f, Math.min(100f, percent));
        if (animator != null) {
            animator.cancel();
        }
        if (animate) {
            animator = ValueAnimator.ofFloat(animatedPercent, clamped);
            animator.setDuration(550L);
            animator.setInterpolator(new DecelerateInterpolator());
            animator.addUpdateListener(a -> {
                animatedPercent = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
        } else {
            animatedPercent = clamped;
            invalidate();
        }
    }

    public void setCenterLabel(String label) {
        this.centerLabel = label;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w <= 0 || h <= 0) {
            return;
        }
        float size = Math.min(w, h);
        float stroke = size * 0.085f;
        trackPaint.setStrokeWidth(stroke);
        arcPaint.setStrokeWidth(stroke);
        tickPaint.setStrokeWidth(Math.max(2f, size * 0.01f));

        float pad = stroke * 1.1f;
        arcBounds.set(
                (w - size) / 2f + pad,
                (h - size) / 2f + pad,
                (w + size) / 2f - pad,
                (h + size) / 2f - pad
        );

        SweepGradient gradient = new SweepGradient(
                w / 2f,
                h / 2f,
                new int[]{
                        Color.parseColor("#00E5FF"),
                        Color.parseColor("#00FF9D"),
                        Color.parseColor("#FF6B00"),
                        Color.parseColor("#00E5FF")
                },
                new float[]{0f, 0.35f, 0.72f, 1f}
        );
        arcPaint.setShader(gradient);

        valuePaint.setTextSize(size * 0.22f);
        labelPaint.setTextSize(size * 0.07f);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        // Tick marks tipis di sekitar busur
        float cx = w / 2f;
        float cy = h / 2f;
        float outerR = Math.min(w, h) / 2f - 4f;
        float innerR = outerR - 8f;
        for (int i = 0; i <= 18; i++) {
            double angleRad = Math.toRadians(START_ANGLE + (MAX_SWEEP * i / 18f));
            float sx = (float) (cx + Math.cos(angleRad) * innerR);
            float sy = (float) (cy + Math.sin(angleRad) * innerR);
            float ex = (float) (cx + Math.cos(angleRad) * outerR);
            float ey = (float) (cy + Math.sin(angleRad) * outerR);
            canvas.drawLine(sx, sy, ex, ey, tickPaint);
        }

        // Jalur latar belakang & busur aktif
        canvas.drawArc(arcBounds, START_ANGLE, MAX_SWEEP, false, trackPaint);
        float sweep = (animatedPercent / 100f) * MAX_SWEEP;
        if (sweep > 0.5f) {
            canvas.drawArc(arcBounds, START_ANGLE, sweep, false, arcPaint);
        }

        // Nilai persentase & label
        String pctText = Math.round(animatedPercent) + "%";
        canvas.drawText(pctText, cx, cy + (valuePaint.getTextSize() * 0.22f), valuePaint);
        canvas.drawText(centerLabel, cx, cy + (valuePaint.getTextSize() * 0.72f), labelPaint);
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) {
            animator.cancel();
        }
        super.onDetachedFromWindow();
    }
}
