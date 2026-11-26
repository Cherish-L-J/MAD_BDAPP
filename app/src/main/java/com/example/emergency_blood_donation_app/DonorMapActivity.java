package com.example.emergency_blood_donation_app;

import android.animation.ValueAnimator;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.animation.LinearInterpolator;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.bottomnavigation.BottomNavigationView;

import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polygon;

import java.util.ArrayList;
import java.util.List;

public class DonorMapActivity extends AppCompatActivity {

    private MapView mMap;
    private GeoPoint donorLocation = new GeoPoint(-6.175392, 106.827153);
    private List<Marker> hospitalMarkers = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Configuration.getInstance().setUserAgentValue("EmergencyBloodDonationApp/1.0 (contact: emailkamu@gmail.com)");
        setContentView(R.layout.activity_donor_map);

        mMap = findViewById(R.id.map_donor);
        mMap.setTileSource(TileSourceFactory.MAPNIK);
        mMap.setMultiTouchControls(true);
        mMap.getController().setZoom(14.0);
        mMap.getController().setCenter(donorLocation);

        loadInitialData();

        findViewById(R.id.btn_refresh_radar).setOnClickListener(v -> {
            startRadarAnimation();
        });

        // Setup Bottom Navigation di halaman ini
        BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation_donor);
        bottomNav.setSelectedItemId(R.id.nav_map); // Set indikator menu ke Cari RS
        bottomNav.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_home) {
                startActivity(new Intent(this, MainActivity.class));
                finish();
                // Panggil file animasi yang baru dibuat
                overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
                return true;
            } else if (itemId == R.id.nav_map) {
                return true; // Sudah di halaman ini
            } else if (itemId == R.id.nav_chat) {
                startActivity(new Intent(this, ChatListActivity.class));
                finish();
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                return true;
            } else if (itemId == R.id.nav_profile) {
                startActivity(new Intent(DonorMapActivity.this, ProfileActivity.class));
                finish(); // (Khusus di MainActivity, jangan pakai finish() jika tidak perlu)
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                return true;
            }
            return false;
        });
        // Animasi saat tombol back ditekan
        getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                finish();
                overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
            }
        });
    }

    private void loadInitialData() {
        // Marker Pendonor
        addMarker(donorLocation, "Lokasi Anda", "Anda berada di sini", "DONOR", false);

        // Bersihkan marker RS lama
        for (Marker m : hospitalMarkers) mMap.getOverlays().remove(m);
        hospitalMarkers.clear();

        // Simulasi RS (Disembunyikan dulu sebelum radar)
        GeoPoint rs1 = new GeoPoint(-6.180000, 106.830000);
        GeoPoint rs2 = new GeoPoint(-6.170000, 106.820000);

        addRSMarker(rs1, "RS Siloam Cikarang", "Butuh Darah O- (Mendesak)");
        addRSMarker(rs2, "RS Mitra Keluarga", "Stok Darah A+ Menipis");

        mMap.invalidate();
    }

    private void startRadarAnimation() {
        Toast.makeText(this, "Memindai area sekitar...", Toast.LENGTH_SHORT).show();

        // 1. Buat lingkaran radar
        final Polygon radarCircle = new Polygon(mMap);
        radarCircle.setPoints(Polygon.pointsAsCircle(donorLocation, 10.0)); // 10 meter awal
        radarCircle.setFillColor(Color.argb(50, 211, 47, 47)); // Merah transparan
        radarCircle.setStrokeColor(Color.parseColor("#D32F2F"));
        radarCircle.setStrokeWidth(4f);
        mMap.getOverlays().add(radarCircle);

        // 2. Animasi memperluas lingkaran (seperti radar)
        ValueAnimator animator = ValueAnimator.ofFloat(10f, 3000f); // Memperluas hingga 3 km
        animator.setDuration(2000); // 2 detik
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(animation -> {
            float radius = (float) animation.getAnimatedValue();
            radarCircle.setPoints(Polygon.pointsAsCircle(donorLocation, radius));
            mMap.invalidate(); // Refresh peta untuk menggambar ulang
        });

        animator.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                // Setelah radar selesai, munculkan marker RS
                loadInitialData();
                Toast.makeText(DonorMapActivity.this, "Rumah sakit ditemukan!", Toast.LENGTH_SHORT).show();

                // Hapus lingkaran radar setelah selesai
                mMap.getOverlays().remove(radarCircle);
                mMap.invalidate();
            }
        });

        animator.start();
    }

    private void addRSMarker(GeoPoint point, String title, String snippet) {
        Marker marker = new Marker(mMap);
        marker.setPosition(point);
        marker.setTitle(title);
        marker.setSnippet(snippet);

        Drawable icon = ContextCompat.getDrawable(this, android.R.drawable.ic_menu_mylocation);
        if (icon != null) {
            icon = icon.mutate();
            icon.setBounds(0, 0, 80, 80);
            marker.setIcon(icon);
        }

        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
        marker.setOnMarkerClickListener((m, mapView) -> {
            m.showInfoWindow();
            return true;
        });

        hospitalMarkers.add(marker);
        mMap.getOverlays().add(marker);
    }

    private void addMarker(GeoPoint point, String title, String snippet, String type, boolean showWindow) {
        Marker marker = new Marker(mMap);
        marker.setPosition(point);
        marker.setTitle(title);
        marker.setSnippet(snippet);

        Drawable icon = ContextCompat.getDrawable(this, android.R.drawable.ic_menu_myplaces);
        if (icon != null) {
            icon = icon.mutate();
            icon.setBounds(0, 0, 80, 80);
            marker.setIcon(icon);
        }

        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
        mMap.getOverlays().add(marker);
    }

    @Override
    public void onResume() {
        super.onResume();
        mMap.onResume();
    }

    @Override
    public void onPause() {
        super.onPause();
        mMap.onPause();
    }
}