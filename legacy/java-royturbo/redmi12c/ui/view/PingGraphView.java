package com.royturbo.redmi12c.ui.view;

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

import java.util.ArrayList;
import java.util.List;

/**
 * Live latency sparkline chart rendered natively on Canvas.
 */
public class PingGraphView extends View {

    private static final int MAX_SAMPLES = 28;
    private final List<Integer> samples = new ArrayList<>();

    private Paint gridPaint;
    private Paint linePaint;
    private Paint fillPaint;
    private Paint dotPaint;
    private Paint axisPaint;
    private final Path linePath = new Path();
    private final Path fillPath = new Path();
    private int currentAccent = Color.parseColor("#00E5FF");

    public PingGraphView(Context context) {
        super(context);
        init();
    }

    public PingGraphView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        float d = getResources().getDisplayMetrics().density;

        gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        gridPaint.setColor(Color.parseColor("#1A2940"));
        gridPaint.setStrokeWidth(1f * d);

        linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(2.2f * d);
        linePaint.setStrokeJoin(Paint.Join.ROUND);
        linePaint.setColor(currentAccent);

        fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        fillPaint.setStyle(Paint.Style.FILL);

        dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        dotPaint.setStyle(Paint.Style.FILL);
        dotPaint.setColor(currentAccent);

        axisPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        axisPaint.setColor(Color.parseColor("#526580"));
        axisPaint.setTextSize(9f * d);
    }

    public void addSample(int pingMs) {
        if (samples.size() >= MAX_SAMPLES) {
            samples.remove(0);
        }
        samples.add(pingMs);

        if (pingMs < 0) {
            currentAccent = Color.parseColor("#FF2E54");
        } else if (pingMs < 55) {
            currentAccent = Color.parseColor("#00FF88");
        } else if (pingMs < 100) {
            currentAccent = Color.parseColor("#00E5FF");
        } else if (pingMs < 160) {
            currentAccent = Color.parseColor("#FFB300");
        } else {
            currentAccent = Color.parseColor("#FF2E54");
        }
        linePaint.setColor(currentAccent);
        dotPaint.setColor(currentAccent);
        invalidate();
    }

    public int getAverageMs() {
        int sum = 0;
        int n = 0;
        for (int s : samples) {
            if (s > 0) {
                sum += s;
                n++;
            }
        }
        return n > 0 ? sum / n : -1;
    }

    public int getJitterMs() {
        int diffSum = 0;
        int count = 0;
        int prev = -1;
        for (int s : samples) {
            if (s > 0) {
                if (prev > 0) {
                    diffSum += Math.abs(s - prev);
                    count++;
                }
                prev = s;
            }
        }
        return count > 0 ? diffSum / count : 0;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float padLeft = 34f;
        float padRight = 10f;
        float padTop = 12f;
        float padBottom = 10f;
        float graphW = w - padLeft - padRight;
        float graphH = h - padTop - padBottom;

        // Compute dynamic scale
        int maxVal = 120;
        for (int s : samples) {
            if (s > maxVal) maxVal = Math.min(400, s + 25);
        }

        // Gridlines (0%, 50%, 100%)
        for (int i = 0; i <= 2; i++) {
            float y = padTop + (graphH * i / 2f);
            canvas.drawLine(padLeft, y, w - padRight, y, gridPaint);
            int labelVal = maxVal - (maxVal * i / 2);
            canvas.drawText(labelVal + "", 2f, y + 4f, axisPaint);
        }

        if (samples.size() < 2) {
            canvas.drawText("Awaiting latency samples...", padLeft + 16f, padTop + graphH / 2f, axisPaint);
            return;
        }

        linePath.reset();
        fillPath.reset();
        float stepX = graphW / (MAX_SAMPLES - 1);
        float offsetX = padLeft + (MAX_SAMPLES - samples.size()) * stepX;

        float lastX = offsetX;
        float lastY = padTop + graphH;
        for (int i = 0; i < samples.size(); i++) {
            int val = samples.get(i);
            float clamped = val < 0 ? maxVal : Math.min(maxVal, val);
            float x = offsetX + i * stepX;
            float y = padTop + graphH - (clamped / maxVal) * graphH;

            if (i == 0) {
                linePath.moveTo(x, y);
                fillPath.moveTo(x, padTop + graphH);
                fillPath.lineTo(x, y);
            } else {
                linePath.lineTo(x, y);
                fillPath.lineTo(x, y);
            }
            lastX = x;
            lastY = y;
        }
        fillPath.lineTo(lastX, padTop + graphH);
        fillPath.close();

        int transparentAccent = Color.argb(0, Color.red(currentAccent), Color.green(currentAccent), Color.blue(currentAccent));
        int softAccent = Color.argb(72, Color.red(currentAccent), Color.green(currentAccent), Color.blue(currentAccent));
        fillPaint.setShader(new LinearGradient(0, padTop, 0, padTop + graphH, softAccent, transparentAccent, Shader.TileMode.CLAMP));

        canvas.drawPath(fillPath, fillPaint);
        canvas.drawPath(linePath, linePaint);
        canvas.drawCircle(lastX, lastY, 4.5f, dotPaint);
    }
}
