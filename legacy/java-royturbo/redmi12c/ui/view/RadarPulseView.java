package com.royturbo.redmi12c.ui.view;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

import androidx.annotation.Nullable;

/**
 * Lightweight animated pulse ring behind the central Boost button.
 */
public class RadarPulseView extends View {

    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int accentColor = Color.parseColor("#00E5FF");
    private float phase = 0f;
    private ValueAnimator animator;

    public RadarPulseView(Context context) {
        super(context);
        init();
    }

    public RadarPulseView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(2f * getResources().getDisplayMetrics().density);
    }

    public void setAccentColor(int color) {
        this.accentColor = color;
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (animator == null) {
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(2400);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(a -> {
                phase = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float maxR = Math.min(getWidth(), getHeight()) * 0.48f;

        for (int i = 0; i < 2; i++) {
            float p = (phase + i * 0.5f) % 1f;
            float r = maxR * (0.42f + 0.58f * p);
            int alpha = Math.round((1f - p) * 110f);
            ringPaint.setColor(accentColor);
            ringPaint.setAlpha(alpha);
            canvas.drawCircle(cx, cy, r, ringPaint);
        }
    }
}
