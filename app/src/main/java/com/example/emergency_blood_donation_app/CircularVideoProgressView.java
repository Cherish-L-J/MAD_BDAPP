package com.example.emergency_blood_donation_app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

public class CircularVideoProgressView extends View {

    private Paint trackPaint;
    private Paint progressPaint;
    private RectF ovalRect = new RectF();
    private float progress = 0f; // 0.0f - 1.0f

    public CircularVideoProgressView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        float strokeWidth = 10f;

        trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeWidth(strokeWidth);
        trackPaint.setColor(Color.parseColor("#4DFFFFFF"));

        progressPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        progressPaint.setStyle(Paint.Style.STROKE);
        progressPaint.setStrokeCap(Paint.Cap.ROUND);
        progressPaint.setStrokeWidth(strokeWidth);
        progressPaint.setColor(Color.WHITE);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float pad = 8f;
        ovalRect.set(pad, pad, getWidth() - pad, getHeight() - pad);

        canvas.drawOval(ovalRect, trackPaint);
        if (progress > 0f) {
            canvas.drawArc(ovalRect, -90f, 360f * progress, false, progressPaint);
        }
    }

    public void setProgress(float progress) {
        this.progress = Math.max(0f, Math.min(1f, progress));
        invalidate();
    }
}