package com.example.emergency_blood_donation_app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.animation.BounceInterpolator;

import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polygon;

public class LocationSpotlightHelper {

    public static void highlightUserLocation(Context context, MapView mapView, GeoPoint targetPoint) {
        if (context == null || mapView == null || targetPoint == null) return;

        // 1. Gelombang cincin radar kecil di sekitar titik pengguna
        Polygon pulseRing = new Polygon(mapView);
        pulseRing.setPoints(Polygon.pointsAsCircle(targetPoint, 15.0));
        pulseRing.setFillColor(Color.argb(65, 211, 47, 47));
        pulseRing.setStrokeColor(Color.parseColor("#D32F2F"));
        pulseRing.setStrokeWidth(4f);
        mapView.getOverlays().add(pulseRing);

        // 2. Marker Panah Penunjuk tepat di atas ikon pengguna
        Marker arrowMarker = new Marker(mapView);
        arrowMarker.setPosition(targetPoint);
        arrowMarker.setIcon(buildDownArrowDrawable(context));
        arrowMarker.setAnchor(Marker.ANCHOR_CENTER, 1.85f); // Mengambang tepat di atas pin utama
        arrowMarker.setInfoWindow(null);
        mapView.getOverlays().add(arrowMarker);

        // Animasi gelombang membesar + panah memantul
        ValueAnimator pulseAnim = ValueAnimator.ofFloat(15f, 220f);
        pulseAnim.setDuration(1200);
        pulseAnim.setRepeatCount(2);
        pulseAnim.addUpdateListener(anim -> {
            float r = (float) anim.getAnimatedValue();
            pulseRing.setPoints(Polygon.pointsAsCircle(targetPoint, r));
            mapView.invalidate();
        });
        pulseAnim.start();

        ValueAnimator bounceAnim = ValueAnimator.ofFloat(1.75f, 2.35f, 1.85f);
        bounceAnim.setDuration(900);
        bounceAnim.setRepeatCount(3);
        bounceAnim.setInterpolator(new BounceInterpolator());
        bounceAnim.addUpdateListener(anim -> {
            float anchorY = (float) anim.getAnimatedValue();
            arrowMarker.setAnchor(Marker.ANCHOR_CENTER, anchorY);
            mapView.invalidate();
        });
        bounceAnim.start();

        // Bersihkan penanda setelah 3.6 detik agar peta tetap rapi
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            mapView.getOverlays().remove(pulseRing);
            mapView.getOverlays().remove(arrowMarker);
            mapView.invalidate();
        }, 3600);
    }

    private static Drawable buildDownArrowDrawable(Context context) {
        int size = Math.round(38 * context.getResources().getDisplayMetrics().density);
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);

        float cx = size / 2f;
        Path arrow = new Path();
        arrow.moveTo(cx - size * 0.24f, size * 0.14f);
        arrow.lineTo(cx + size * 0.24f, size * 0.14f);
        arrow.lineTo(cx + size * 0.24f, size * 0.48f);
        arrow.lineTo(cx + size * 0.40f, size * 0.48f);
        arrow.lineTo(cx, size * 0.88f);
        arrow.lineTo(cx - size * 0.40f, size * 0.48f);
        arrow.lineTo(cx - size * 0.24f, size * 0.48f);
        arrow.close();

        Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        shadow.setColor(Color.WHITE);
        shadow.setStyle(Paint.Style.STROKE);
        shadow.setStrokeWidth(6f);
        canvas.drawPath(arrow, shadow);

        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(Color.parseColor("#D32F2F"));
        fill.setStyle(Paint.Style.FILL);
        canvas.drawPath(arrow, fill);

        return new BitmapDrawable(context.getResources(), bmp);
    }
}