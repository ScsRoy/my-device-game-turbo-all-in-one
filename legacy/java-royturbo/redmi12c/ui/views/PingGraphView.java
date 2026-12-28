package com.royturbo.redmi12c.ui.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.Arrays;

/**
 * Grafik garis latensi (ping ms) real-time gaya osiloskop Cyber.
 */
public class PingGraphView extends View {
    private static final int MAX_POINTS = 28;

    private final int[] samples = new int[MAX_POINTS];
    private int sampleCount = 0;

    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Path linePath = new Path();
    private final Path fillPath = new Path();

    public PingGraphView(Context context) {
        super(context);
        init();
    }

    public PingGraphView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public PingGraphView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        Arrays.fill(samples, 0);

        gridPaint.setColor(Color.parseColor("#182842"));
        gridPaint.setStrokeWidth(1.5f);

        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(3.5f);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);
        linePaint.setColor(Color.parseColor("#00E5FF"));

        fillPaint.setStyle(Paint.Style.FILL);
        dotPaint.setStyle(Paint.Style.FILL);
        dotPaint.setColor(Color.parseColor("#FF6B00"));
    }

    public void addSample(int pingMs) {
        int value = pingMs < 0 ? 220 : Math.min(250, pingMs);
        if (sampleCount < MAX_POINTS) {
            samples[sampleCount++] = value;
        } else {
            System.arraycopy(samples, 1, samples, 0, MAX_POINTS - 1);
            samples[MAX_POINTS - 1] = value;
        }

        // Warna garis dinamis sesuai kualitas ping
        if (pingMs < 0 || pingMs > 120) {
            linePaint.setColor(Color.parseColor("#FF3B5C"));
            dotPaint.setColor(Color.parseColor("#FF3B5C"));
        } else if (pingMs > 65) {
            linePaint.setColor(Color.parseColor("#FF6B00"));
            dotPaint.setColor(Color.parseColor("#FF6B00"));
        } else {
            linePaint.setColor(Color.parseColor("#00E5FF"));
            dotPaint.setColor(Color.parseColor("#00FF9D"));
        }
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (h > 0) {
            fillPaint.setShader(new LinearGradient(
                    0f, 0f, 0f, h,
                    Color.parseColor("#4400E5FF"),
                    Color.parseColor("#0000E5FF"),
                    Shader.TileMode.CLAMP
            ));
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        // Garis kisi horizontal tipis
        for (int i = 1; i <= 3; i++) {
            float gy = h * (i / 4f);
            canvas.drawLine(0f, gy, w, gy, gridPaint);
        }

        if (sampleCount < 2) {
            return;
        }

        float maxVal = 120f;
        for (int i = 0; i < sampleCount; i++) {
            if (samples[i] > maxVal) {
                maxVal = samples[i];
            }
        }
        maxVal = Math.min(260f, maxVal * 1.15f);

        linePath.reset();
        fillPath.reset();

        float stepX = w / (float) (MAX_POINTS - 1);
        float topPad = 8f;
        float bottomPad = 6f;
        float usableH = Math.max(1f, h - topPad - bottomPad);

        float lastX = 0f;
        float lastY = h - bottomPad;

        for (int i = 0; i < sampleCount; i++) {
            float x = (MAX_POINTS - sampleCount + i) * stepX;
            float norm = Math.min(1f, samples[i] / maxVal);
            float y = (h - bottomPad) - (norm * usableH);
            if (i == 0) {
                linePath.moveTo(x, y);
                fillPath.moveTo(x, h - bottomPad);
                fillPath.lineTo(x, y);
            } else {
                linePath.lineTo(x, y);
                fillPath.lineTo(x, y);
            }
            lastX = x;
            lastY = y;
        }

        fillPath.lineTo(lastX, h - bottomPad);
        fillPath.close();

        canvas.drawPath(fillPath, fillPaint);
        canvas.drawPath(linePath, linePaint);
        canvas.drawCircle(lastX, lastY, 5.5f, dotPaint);
    }
}
