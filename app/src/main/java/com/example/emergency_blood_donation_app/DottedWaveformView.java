package com.example.emergency_blood_donation_app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

public class DottedWaveformView extends View {

    private float[] amplitudes = new float[40]; // Array untuk menyimpan tinggi batang
    private Paint paint;
    private float progress = 0f; // Progres pemutaran (0.0 - 1.0)
    private boolean isPlayingPreview = false;

    private int activeColor = Color.parseColor("#388E3C"); // Hijau
    private int inactiveColor = Color.parseColor("#BDBDBD"); // Abu-abu

    public DottedWaveformView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        paint = new Paint();
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(6f); // Lebar batang (3dp kira-kira)

        // Inisialisasi tinggi default
        for (int i = 0; i < amplitudes.length; i++) {
            amplitudes[i] = 0.1f;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();

        float spacing = (float) width / amplitudes.length;
        float centerY = height / 2f;

        for (int i = 0; i < amplitudes.length; i++) {
            float x = i * spacing + (spacing / 2);

            // Tentukan warna berdasarkan progress pemutaran
            if (isPlayingPreview) {
                if ((float) i / amplitudes.length <= progress) {
                    paint.setColor(activeColor);
                } else {
                    paint.setColor(inactiveColor);
                }
            } else {
                paint.setColor(activeColor);
            }

            float amp = amplitudes[i];
            float barHeight = amp * height;

            // Gambar batang vertikal (membulat di ujung)
            float top = centerY - (barHeight / 2f);
            float bottom = centerY + (barHeight / 2f);

            // Gunakan drawRoundRect agar ujungnya membulat
            RectF rect = new RectF(x - 3f, top, x + 3f, bottom);
            canvas.drawRoundRect(rect, 3f, 3f, paint);
        }
    }

    // Fungsi untuk menambahkan amplitudo baru (saat merekam)
    public void addAmplitude(float amp) {
        // Geser array ke kiri
        System.arraycopy(amplitudes, 1, amplitudes, 0, amplitudes.length - 1);
        // Masukkan nilai baru di kanan (batasi minimal 0.1 agar tetap terlihat)
        amplitudes[amplitudes.length - 1] = Math.max(amp, 0.1f);
        invalidate();
    }

    // Fungsi untuk update progress (saat play preview)
    public void setProgress(float progress) {
        this.progress = progress;
        this.isPlayingPreview = true;
        invalidate();
    }

    public void resetWaveform() {
        for (int i = 0; i < amplitudes.length; i++) {
            amplitudes[i] = 0.1f;
        }
        progress = 0f;
        isPlayingPreview = false;
        invalidate();
    }
}