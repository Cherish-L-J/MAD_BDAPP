package com.example.emergency_blood_donation_app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

public class DottedWaveformView extends View {

    private float[] amplitudes = new float[36];
    private Paint paint;
    private float progress = 0f;
    private boolean isPlaybackMode = false;

    private int activeColor = Color.parseColor("#388E3C");
    private int inactiveColor = Color.parseColor("#BDBDBD");

    public DottedWaveformView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        resetWaveform();
    }

    public void setBubbleColors() {
        this.activeColor = Color.parseColor("#FFFFFF");
        this.inactiveColor = Color.parseColor("#80FFFFFF");
        this.isPlaybackMode = true;
        this.progress = 0f;
        invalidate();
    }

    public void setAmplitudes(float[] data) {
        if (data != null && data.length == amplitudes.length) {
            System.arraycopy(data, 0, amplitudes, 0, amplitudes.length);
            invalidate();
        }
    }

    public float[] getAmplitudes() {
        return amplitudes.clone();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width == 0 || height == 0) return;

        float spacing = (float) width / amplitudes.length;
        float centerY = height / 2f;
        float barWidth = Math.max(4f, spacing * 0.45f);

        for (int i = 0; i < amplitudes.length; i++) {
            float x = i * spacing + (spacing / 2f);

            if (isPlaybackMode) {
                float itemPos = (float) i / amplitudes.length;
                paint.setColor(itemPos <= progress && progress > 0f ? activeColor : inactiveColor);
            } else {
                paint.setColor(activeColor);
            }

            float amp = Math.max(0.16f, Math.min(1.0f, amplitudes[i]));
            float barHeight = amp * (height * 0.85f);

            float top = centerY - (barHeight / 2f);
            float bottom = centerY + (barHeight / 2f);

            RectF rect = new RectF(x - (barWidth / 2f), top, x + (barWidth / 2f), bottom);
            canvas.drawRoundRect(rect, barWidth / 2f, barWidth / 2f, paint);
        }
    }

    public void addAmplitude(float amplitude) {
        System.arraycopy(amplitudes, 1, amplitudes, 0, amplitudes.length - 1);

        // Sensitivitas tinggi agar suara pelan atau mikrofon emulator tetap terbaca dinamis
        float base = (float) Math.pow(amplitude / 4500.0, 0.6);
        float norm = Math.min(1.0f, Math.max(0.18f, base));
        amplitudes[amplitudes.length - 1] = norm;

        invalidate();
    }

    public void setProgress(float progress) {
        this.progress = Math.max(0f, Math.min(1f, progress));
        this.isPlaybackMode = true;
        invalidate();
    }

    public void resetPlayback() {
        this.progress = 0f;
        this.isPlaybackMode = true;
        invalidate();
    }

    public void resetWaveform() {
        for (int i = 0; i < amplitudes.length; i++) {
            amplitudes[i] = 0.16f;
        }
        progress = 0f;
        isPlaybackMode = false;
        invalidate();
    }
}