package com.royturbo.redmi12c.ui.view;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.Nullable;

/**
 * Futuristic segmented arc gauge rendered on Canvas (RAM / CPU Freq / Battery Temp).
 */
public class CyberGaugeView extends View {

    private Paint trackPaint;
    private Paint arcPaint;
    private Paint glowPaint;
    private Paint tickPaint;
    private Paint valuePaint;
    private Paint labelPaint;
    private Paint subPaint;
    private RectF oval = new RectF();

    private float targetPct = 0f;
    private float animatedPct = 0f;
    private int accentColor = Color.parseColor("#00E5FF");
    private String valueText = "--";
    private String labelText = "METRIC";
    private String subText = "";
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
        float density = getResources().getDisplayMetrics().density;

        trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeWidth(7f * density);
        trackPaint.setStrokeCap(Paint.Cap.BUTT);
        trackPaint.setColor(Color.parseColor("#18253A"));

        arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeWidth(7f * density);
        arcPaint.setStrokeCap(Paint.Cap.ROUND);
        arcPaint.setColor(accentColor);

        glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        glowPaint.setStyle(Paint.Style.STROKE);
        glowPaint.setStrokeWidth(13f * density);
        glowPaint.setStrokeCap(Paint.Cap.ROUND);
        glowPaint.setColor(accentColor);
        glowPaint.setAlpha(45);

        tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        tickPaint.setStyle(Paint.Style.STROKE);
        tickPaint.setStrokeWidth(1.5f * density);
        tickPaint.setColor(Color.parseColor("#2A4162"));

        valuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        valuePaint.setColor(Color.parseColor("#EAF4FF"));
        valuePaint.setTextAlign(Paint.Align.CENTER);
        valuePaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));

        labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        labelPaint.setColor(accentColor);
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));

        subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        subPaint.setColor(Color.parseColor("#8CA0BD"));
        subPaint.setTextAlign(Paint.Align.CENTER);
        subPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL));
    }

    public void setAccentColor(int color) {
        this.accentColor = color;
        arcPaint.setColor(color);
        glowPaint.setColor(color);
        glowPaint.setAlpha(48);
        labelPaint.setColor(color);
        invalidate();
    }

    public void setData(float pct, String valueText, String labelText, String subText) {
        this.valueText = valueText != null ? valueText : "--";
        this.labelText = labelText != null ? labelText : "";
        this.subText = subText != null ? subText : "";

        float clamped = Math.max(0f, Math.min(100f, pct));
        if (Math.abs(clamped - targetPct) > 0.5f) {
            if (animator != null) animator.cancel();
            animator = ValueAnimator.ofFloat(animatedPct, clamped);
            animator.setDuration(420);
            animator.setInterpolator(new DecelerateInterpolator());
            animator.addUpdateListener(a -> {
                animatedPct = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
        }
        targetPct = clamped;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        int size = Math.min(w, h);
        if (size <= 0) return;

        float pad = size * 0.14f;
        float cx = w / 2f;
        float cy = h / 2f + size * 0.03f;
        float radius = (size / 2f) - pad;

        oval.set(cx - radius, cy - radius, cx + radius, cy + radius);

        float startAngle = 135f;
        float maxSweep = 270f;
        float sweep = (animatedPct / 100f) * maxSweep;

        // Subtle inner cyber ticks
        float innerR = radius - size * 0.085f;
        float outerR = radius - size * 0.055f;
        for (int i = 0; i <= 12; i++) {
            double rad = Math.toRadians(startAngle + (maxSweep * i / 12f));
            float x1 = cx + (float) Math.cos(rad) * innerR;
            float y1 = cy + (float) Math.sin(rad) * innerR;
            float x2 = cx + (float) Math.cos(rad) * outerR;
            float y2 = cy + (float) Math.sin(rad) * outerR;
            canvas.drawLine(x1, y1, x2, y2, tickPaint);
        }

        // Background track + glow + progress arc
        float strokeScale = Math.max(4f, size * 0.055f);
        trackPaint.setStrokeWidth(strokeScale);
        arcPaint.setStrokeWidth(strokeScale);
        glowPaint.setStrokeWidth(strokeScale * 1.9f);

        canvas.drawArc(oval, startAngle, maxSweep, false, trackPaint);
        if (sweep > 1f) {
            canvas.drawArc(oval, startAngle, sweep, false, glowPaint);
            canvas.drawArc(oval, startAngle, sweep, false, arcPaint);
        }

        // Center text stack
        valuePaint.setTextSize(size * 0.19f);
        labelPaint.setTextSize(size * 0.095f);
        subPaint.setTextSize(size * 0.082f);

        canvas.drawText(labelText, cx, cy - size * 0.11f, labelPaint);
        canvas.drawText(valueText, cx, cy + size * 0.07f, valuePaint);
        if (!subText.isEmpty()) {
            canvas.drawText(subText, cx, cy + size * 0.25f, subPaint);
        }
    }
}
