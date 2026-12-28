package com.royturbo.redmi12c.ui.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import com.royturbo.redmi12c.core.TurboPrefs;

/**
 * Custom cyber gaming reticle (pass-through when hosted inside WindowManager).
 */
public class CrosshairOverlayView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int style = TurboPrefs.AIM_BRACKET;
    private int reticleColor = Color.parseColor("#00E5FF");
    private int sizeDp = 22;
    private int alphaPct = 85;

    public CrosshairOverlayView(Context context) {
        super(context);
        init();
    }

    public CrosshairOverlayView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStyle(Paint.Style.STROKE);
    }

    public void configure(int style, int color, int sizeDp, int alphaPct) {
        this.style = style;
        this.reticleColor = color;
        this.sizeDp = sizeDp;
        this.alphaPct = alphaPct;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float d = getResources().getDisplayMetrics().density;
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float r = (sizeDp * d) / 2f;

        paint.setColor(reticleColor);
        paint.setAlpha(Math.round(alphaPct * 2.55f));
        paint.setStrokeWidth(2.0f * d);

        switch (style) {
            case TurboPrefs.AIM_DOT:
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy, Math.max(2.5f * d, r * 0.25f), paint);
                break;

            case TurboPrefs.AIM_CROSS:
                paint.setStyle(Paint.Style.STROKE);
                float gap = r * 0.35f;
                canvas.drawLine(cx - r, cy, cx - gap, cy, paint);
                canvas.drawLine(cx + gap, cy, cx + r, cy, paint);
                canvas.drawLine(cx, cy - r, cx, cy - gap, paint);
                canvas.drawLine(cx, cy + gap, cx, cy + r, paint);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy, 1.6f * d, paint);
                break;

            case TurboPrefs.AIM_RING:
                paint.setStyle(Paint.Style.STROKE);
                canvas.drawCircle(cx, cy, r * 0.85f, paint);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy, 1.8f * d, paint);
                break;

            case TurboPrefs.AIM_BRACKET:
            default:
                paint.setStyle(Paint.Style.STROKE);
                float b = r * 0.9f;
                float arm = r * 0.45f;
                // Left bracket
                canvas.drawLine(cx - b, cy - arm, cx - b, cy + arm, paint);
                canvas.drawLine(cx - b, cy - arm, cx - b + arm * 0.55f, cy - arm, paint);
                canvas.drawLine(cx - b, cy + arm, cx - b + arm * 0.55f, cy + arm, paint);
                // Right bracket
                canvas.drawLine(cx + b, cy - arm, cx + b, cy + arm, paint);
                canvas.drawLine(cx + b, cy - arm, cx + b - arm * 0.55f, cy - arm, paint);
                canvas.drawLine(cx + b, cy + arm, cx + b - arm * 0.55f, cy + arm, paint);
                // Center dot
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(cx, cy, 2.0f * d, paint);
                break;
        }
    }
}
