package com.example.emergency_blood_donation_app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;

public class MapMarkerIconHelper {

    /** Ikon Pin Rumah Sakit bergaya Google Maps: pin merah menyatu mulus + palang medis (+) */
    public static Drawable createHospitalPin(Context context) {
        float d = context.getResources().getDisplayMetrics().density;
        int w = Math.round(52 * d);
        int h = Math.round(62 * d);
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);

        float cx = w / 2f;
        float r = 18f * d;
        float cy = r + 5f * d;

        // 1. Bayangan bawah pin
        Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        shadow.setColor(Color.argb(65, 0, 0, 0));
        c.drawOval(cx - r * 0.55f, h - 6 * d, cx + r * 0.55f, h - 1.5f * d, shadow);

        // 2. Satu bentuk pin utuh menyatu (lingkaran + ekor bawah)
        Path pinPath = buildTeardropPath(cx, cy, r, h - 4.5f * d);

        Paint pinPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        pinPaint.setColor(Color.parseColor("#C62828"));
        pinPaint.setStyle(Paint.Style.FILL);
        c.drawPath(pinPath, pinPaint);

        Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(2.2f * d);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        stroke.setColor(Color.WHITE);
        c.drawPath(pinPath, stroke);

        // 3. Lingkaran putih dalam
        Paint innerWhite = new Paint(Paint.ANTI_ALIAS_FLAG);
        innerWhite.setColor(Color.WHITE);
        c.drawCircle(cx, cy, r * 0.65f, innerWhite);

        // 4. Palang medis (+) merah
        Paint cross = new Paint(Paint.ANTI_ALIAS_FLAG);
        cross.setColor(Color.parseColor("#D32F2F"));
        float barW = r * 0.28f;
        float barL = r * 0.84f;
        c.drawRoundRect(new RectF(cx - barW / 2f, cy - barL / 2f, cx + barW / 2f, cy + barL / 2f), 2 * d, 2 * d, cross);
        c.drawRoundRect(new RectF(cx - barL / 2f, cy - barW / 2f, cx + barL / 2f, cy + barW / 2f), 2 * d, 2 * d, cross);

        return new BitmapDrawable(context.getResources(), bmp);
    }

    /** Ikon Pin Pendonor Estetik: pin biru menyatu mulus + siluet orang + lencana golongan darah */
    public static Drawable createDonorPin(Context context, String bloodType) {
        float d = context.getResources().getDisplayMetrics().density;
        int w = Math.round(58 * d);
        int h = Math.round(66 * d);
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);

        float cx = w / 2f - 2f * d;
        float r = 17.5f * d;
        float cy = r + 9f * d;

        // 1. Bayangan bawah
        Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        shadow.setColor(Color.argb(65, 0, 0, 0));
        c.drawOval(cx - r * 0.5f, h - 6 * d, cx + r * 0.5f, h - 1.5f * d, shadow);

        // 2. Satu bentuk pin biru utuh menyatu
        Path pinPath = buildTeardropPath(cx, cy, r, h - 4.5f * d);

        Paint pinPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        pinPaint.setColor(Color.parseColor("#1565C0"));
        pinPaint.setStyle(Paint.Style.FILL);
        c.drawPath(pinPath, pinPaint);

        Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(2.2f * d);
        border.setStrokeJoin(Paint.Join.ROUND);
        border.setColor(Color.WHITE);
        c.drawPath(pinPath, border);

        // 3. Ikon profil orang di tengah pin
        Paint person = new Paint(Paint.ANTI_ALIAS_FLAG);
        person.setColor(Color.WHITE);
        c.drawCircle(cx, cy - r * 0.24f, r * 0.24f, person);
        c.drawArc(new RectF(cx - r * 0.46f, cy + r * 0.04f, cx + r * 0.46f, cy + r * 0.72f), 180, 180, true, person);

        // 4. Badge golongan darah di pojok kanan atas pin
        if (bloodType != null && !bloodType.isEmpty()) {
            float br = 9.5f * d;
            float bx = cx + r * 0.72f;
            float by = cy - r * 0.68f;

            Paint badgeBg = new Paint(Paint.ANTI_ALIAS_FLAG);
            badgeBg.setColor(Color.parseColor("#D32F2F"));
            c.drawCircle(bx, by, br, badgeBg);

            Paint badgeStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
            badgeStroke.setStyle(Paint.Style.STROKE);
            badgeStroke.setStrokeWidth(1.6f * d);
            badgeStroke.setColor(Color.WHITE);
            c.drawCircle(bx, by, br, badgeStroke);

            Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
            txt.setColor(Color.WHITE);
            txt.setTextSize(8f * d);
            txt.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            txt.setTextAlign(Paint.Align.CENTER);
            c.drawText(bloodType, bx, by + 2.8f * d, txt);
        }

        return new BitmapDrawable(context.getResources(), bmp);
    }

    /** Membuat bentuk tetesan air (pin) yang menyatu mulus tanpa garis potong di tengah */
    private static Path buildTeardropPath(float cx, float cy, float r, float tipY) {
        Path path = new Path();
        RectF oval = new RectF(cx - r, cy - r, cx + r, cy + r);
        // Busur dimulai dari kiri bawah (130°) memutar lewat atas hingga kanan bawah (50°)
        path.arcTo(oval, 130f, 280f, true);
        path.lineTo(cx, tipY);
        path.close();
        return path;
    }
}