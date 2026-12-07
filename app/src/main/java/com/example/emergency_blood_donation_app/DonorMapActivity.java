package com.example.emergency_blood_donation_app;

import android.Manifest;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.animation.LinearInterpolator;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.bottomnavigation.BottomNavigationView;

import org.osmdroid.config.Configuration;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polygon;

import java.util.ArrayList;
import java.util.List;

public class DonorMapActivity extends AppCompatActivity {

    /** Titik cadangan (Monas) hanya dipakai kalau GPS benar-benar tidak bisa dipakai. */
    private static final GeoPoint FALLBACK_CENTER = new GeoPoint(-6.175392, 106.827153);
    private static final double DEFAULT_ZOOM = 15.0;

    private MapView mMap;

    /** Lokasi asli perangkat; null selama belum ada fix GPS. */
    private GeoPoint donorLocation = null;

    private Marker myLocationMarker;
    private Polygon radarCircle;
    private boolean radarRunning = false;
    private ValueAnimator radarAnimator;
    private String myLocationLabel = null;
    private final List<Marker> hospitalMarkers = new ArrayList<>();

    /** Pelacakan real-time: tetap menyala selama layar peta terbuka. */
    private LocationHelper.LiveTracker locationTracker;
    /** Fix pertama sudah diterima (untuk memusatkan peta sekali saja). */
    private boolean firstFixDone = false;
    /** Ikuti pergerakan pengguna; mati kalau pengguna menggeser peta sendiri. */
    private boolean followMe = true;
    /** Akurasi fix terakhir (meter); -1 = belum diketahui. */
    private float lastAccuracyM = -1f;

    // UI lokasi saya
    private TextView tvLocationState;
    private TextView tvLocationLabel;
    private TextView tvLocationCoords;
    private android.view.View btnLocateMe;

    /** Hasil dialog izin lokasi → langsung mulai tracking setelah disetujui. */
    private final ActivityResultLauncher<String[]> locationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                Boolean fine   = result.get(Manifest.permission.ACCESS_FINE_LOCATION);
                Boolean coarse = result.get(Manifest.permission.ACCESS_COARSE_LOCATION);
                if (Boolean.TRUE.equals(fine)) {
                    startLocationTracking(false);
                } else if (Boolean.TRUE.equals(coarse)) {
                    // Hanya "perkiraan" yang diizinkan → posisi bisa meleset 1–3 km
                    startLocationTracking(false);
                    showPrecisionDialog();
                } else {
                    Toast.makeText(this,
                            "Izin lokasi ditolak — peta tidak bisa menampilkan posisi Anda",
                            Toast.LENGTH_LONG).show();
                    if (LocationHelper.isPermanentlyDenied(this)) showPermissionBlockedDialog();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // osmdroid WAJIB punya User-Agent yang jelas, kalau tidak tile peta ditolak server
        Configuration.getInstance().load(
                getApplicationContext(),
                getSharedPreferences("osmdroid", MODE_PRIVATE));
        Configuration.getInstance().setUserAgentValue(App.OSM_USER_AGENT);

        setContentView(R.layout.activity_donor_map);

        mMap = findViewById(R.id.map_donor);
        mMap.setTileSource(new EsriStreetTileSource());
        mMap.setMultiTouchControls(true);
        mMap.getController().setZoom(DEFAULT_ZOOM);
        mMap.getController().setCenter(FALLBACK_CENTER);

        // Gambar dulu kerangka peta (marker "Lokasi Anda" menyusul setelah GPS dapat)
        drawContent();

        findViewById(R.id.btn_refresh_radar).setOnClickListener(v -> {
            if (donorLocation == null) {
                Toast.makeText(this, "Mencari lokasi GPS...", Toast.LENGTH_SHORT).show();
                startLocationTracking(true);
                return;
            }
            followMe = true;
            mMap.getController().animateTo(donorLocation);
            startRadarAnimation();
        });

        // Mulai pelacakan real-time (sekaligus minta izin kalau belum ada)
        startLocationTracking(true);

        // ===== UI: Kartu Lokasi Saya (pojok kiri atas) =====
        tvLocationState = findViewById(R.id.tv_location_state);
        tvLocationLabel = findViewById(R.id.tv_location_label);
        tvLocationCoords = findViewById(R.id.tv_location_coords);

        // ===== UI: Tombol "Lokasi Saya" (pojok kanan atas) =====
        btnLocateMe = findViewById(R.id.btn_locate_me);
        btnLocateMe.setOnClickListener(v -> {
            followMe = true; // mulai mengikuti pergerakan lagi
            if (donorLocation != null) {
                mMap.getController().animateTo(donorLocation);
                mMap.getController().setZoom(DEFAULT_ZOOM);
                Toast.makeText(this, "Lokasi Anda: " + myLocationLabel, Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Mencari lokasi GPS...", Toast.LENGTH_SHORT).show();
                startLocationTracking(true);
            }
        });

        // Pengguna menggeser peta sendiri → berhenti mengikuti, supaya peta tidak "melawan"
        mMap.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
                followMe = false;
            }
            return false; // jangan konsumsi; MapView tetap menangani gesture
        });

        // Kartu lokasi bisa diketuk: minta izin / nyalakan GPS / pusatkan peta
        android.view.View cardLocation = findViewById(R.id.card_my_location);
        if (cardLocation != null) {
            cardLocation.setOnClickListener(v -> {
                if (!LocationHelper.hasPermission(this) || !LocationHelper.isLocationEnabled(this)) {
                    startLocationTracking(true);
                } else if (donorLocation != null) {
                    followMe = true;
                    mMap.getController().animateTo(donorLocation);
                    mMap.getController().setZoom(DEFAULT_ZOOM);
                } else {
                    startLocationTracking(true);
                }
            });
        }

        // Update UI awal
        updateMyLocationUI();

        // Setup Bottom Navigation di halaman ini
        BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation_donor);
        if (bottomNav == null) return;
        bottomNav.setSelectedItemId(R.id.nav_map); // halaman ini = Cari RS
        bottomNav.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_home) {
                Intent intent = new Intent(this, MainActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(intent);
                finish();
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

    @Override
    protected void onResume() {
        super.onResume();
        mMap.onResume();
        // Lanjutkan pelacakan real-time (mis. kembali dari pengaturan lokasi)
        startLocationTracking(false);
    }

    @Override
    public void onPause() {
        super.onPause();
        mMap.onPause();
        stopLocationTracking();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (radarAnimator != null) {
            radarAnimator.cancel();
            radarAnimator = null;
        }
    }

    // =====================================================================
    // Lokasi perangkat (real-time)
    // =====================================================================

    /**
     * Mulai/ lanjutkan pelacakan lokasi REAL-TIME.
     * Callback dipanggil terus-menerus selama layar terbuka, jadi titik merah ikut bergerak.
     *
     * @param fromUser true kalau dipicu tombol (boleh tampilkan Toast)
     */
    private void startLocationTracking(boolean fromUser) {
        // 1. Izin belum ada → minta ke sistem (dialog Android asli)
        if (!LocationHelper.hasPermission(this)) {
            // Hanya minta saat dipicu user / pembukaan layar; onResume tidak boleh memaksa,
            // karena sesaat setelah dialog ditutup status izin belum tentu sudah ter-update.
            if (fromUser) {
                if (LocationHelper.isPermanentlyDenied(this)) {
                    showPermissionBlockedDialog();
                } else {
                    LocationHelper.markPermissionAsked(this);
                    locationPermissionLauncher.launch(new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                    });
                }
            }
            return;
        }

        // 2. GPS mati → arahkan ke pengaturan lokasi
        if (!LocationHelper.isLocationEnabled(this)) {
            if (fromUser) {
                Toast.makeText(this, "GPS nonaktif — aktifkan lokasi di pengaturan", Toast.LENGTH_LONG).show();
                try {
                    startActivity(LocationHelper.locationSettingsIntent(this));
                } catch (Exception ignored) { }
            } else {
                new AlertDialog.Builder(this)
                        .setTitle("Lokasi belum aktif")
                        .setMessage("Aktifkan GPS/lokasi agar peta bisa menampilkan posisi Anda saat ini.")
                        .setPositiveButton("Buka pengaturan", (d, w) -> {
                            try { startActivity(LocationHelper.locationSettingsIntent(this)); } catch (Exception ignored) { }
                        })
                        .setNegativeButton("Nanti", null)
                        .show();
            }
            return;
        }

        if (locationTracker != null && locationTracker.isRunning()) return;

        locationTracker = LocationHelper.watch(this, new LocationHelper.LiveListener() {
            @Override
            public void onLocation(double lat, double lng, String label, long timeMs, float accuracyM) {
                if (isFinishing() || isDestroyed()) return;

                donorLocation = new GeoPoint(lat, lng);
                lastAccuracyM = accuracyM;

                // Nama daerah hanya menimpa label kalau geocoder sudah menjawab
                if (label != null && !label.isEmpty()) {
                    myLocationLabel = label;
                } else if (myLocationLabel == null) {
                    myLocationLabel = LocationHelper.formatCoordinates(lat, lng);
                }

                android.util.Log.d("GPS-MAP", "fix realtime: lat=" + lat + " lng=" + lng
                        + " acc=" + accuracyM + "m label=" + myLocationLabel);

                // Titik merah digeser, bukan dibuat ulang
                if (myLocationMarker != null) {
                    myLocationMarker.setPosition(donorLocation);
                    myLocationMarker.setSnippet(myLocationLabel);
                }

                updateMyLocationUI();

                if (!firstFixDone) {
                    firstFixDone = true;
                    drawContent(); // marker "Lokasi Anda" + RS di sekitar posisi asli
                    mMap.getController().animateTo(donorLocation);
                    mMap.getController().setZoom(DEFAULT_ZOOM);
                } else if (followMe) {
                    mMap.getController().animateTo(donorLocation);
                }
                mMap.invalidate();

                if (fromUser) {
                    Toast.makeText(DonorMapActivity.this,
                            "Lokasi: " + myLocationLabel, Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onUnavailable(String reason) {
                if (isFinishing() || isDestroyed()) return;
                android.util.Log.w("GPS-MAP", "lokasi gagal: " + reason);
                String pesan;
                if (LocationHelper.REASON_PERMISSION_DENIED.equals(reason)) {
                    pesan = "Izin lokasi ditolak";
                } else if (LocationHelper.REASON_GPS_DISABLED.equals(reason)) {
                    pesan = "GPS nonaktif — nyalakan lokasi";
                } else {
                    pesan = "Lokasi belum tersedia";
                }
                Toast.makeText(DonorMapActivity.this, pesan, Toast.LENGTH_LONG).show();
                updateMyLocationUI();
            }
        });
    }

    private void stopLocationTracking() {
        if (locationTracker != null) {
            locationTracker.stop();
            locationTracker = null;
        }
    }

    /** Izin ditolak permanen: dialog sistem tidak muncul lagi → arahkan ke pengaturan aplikasi. */
    private void showPermissionBlockedDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Izin lokasi diblokir")
                .setMessage("Aplikasi butuh izin lokasi untuk menampilkan posisi Anda. "
                        + "Buka Pengaturan → Izin → Lokasi, lalu pilih \"Izinkan\".")
                .setPositiveButton("Buka pengaturan", (d, w) -> {
                    try { startActivity(LocationHelper.appSettingsIntent(this)); } catch (Exception ignored) { }
                })
                .setNegativeButton("Nanti", null)
                .show();
    }

    /** Hanya izin "perkiraan" (COARSE) yang diberikan → minta naik ke presisi. */
    private void showPrecisionDialog() {
        if (isFinishing() || isDestroyed()) return;
        new AlertDialog.Builder(this)
                .setTitle("Aktifkan lokasi presisi")
                .setMessage("Saat ini aplikasi hanya diizinkan memakai lokasi perkiraan, "
                        + "sehingga titik Anda bisa meleset beberapa kilometer. "
                        + "Pilih \"Lokasi presisi\" agar posisi akurat.")
                .setPositiveButton("Aktifkan", (d, w) -> {
                    LocationHelper.markPermissionAsked(this);
                    locationPermissionLauncher.launch(new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                    });
                })
                .setNegativeButton("Buka pengaturan", (d, w) -> {
                    try { startActivity(LocationHelper.appSettingsIntent(this)); } catch (Exception ignored) { }
                })
                .show();
    }

    /** Marker "Lokasi Anda" selalu satu (dulu menumpuk setiap refresh). */
    private void updateMyLocationMarker(GeoPoint point, String title, String snippet) {
        if (myLocationMarker != null) {
            mMap.getOverlays().remove(myLocationMarker);
        }
        myLocationMarker = new Marker(mMap);
        myLocationMarker.setPosition(point);
        myLocationMarker.setTitle(title);
        myLocationMarker.setSnippet(snippet);
        myLocationMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER);

        // Ikon dibuat sebagai Bitmap supaya punya intrinsic size —
        // shape/layer-list drawable intrinsiknya -1 sehingga Marker tidak menggambar apa pun.
        myLocationMarker.setIcon(buildMyLocationIcon());
        myLocationMarker.setOnMarkerClickListener((m, mapView) -> {
            m.showInfoWindow();
            return true;
        });

        mMap.getOverlays().add(myLocationMarker);
    }

    /**
     * Ikon titik "Lokasi Saya": lingkaran putih bertepi merah + inti merah.
     * Dibuat manual sebagai Bitmap karena intrinsic size drawable shape = -1,
     * dan osmdroid Marker butuh ukuran intrinsik untuk bisa menggambar.
     */
    private Drawable buildMyLocationIcon() {
        final int size = Math.round(30 * getResources().getDisplayMetrics().density); // ~30dp
        final float c = size / 2f;

        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);

        // halo luar (merah sangat transparan)
        Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
        halo.setColor(Color.argb(48, 200, 30, 58));
        canvas.drawCircle(c, c, c, halo);

        // cakram putih
        Paint white = new Paint(Paint.ANTI_ALIAS_FLAG);
        white.setColor(Color.WHITE);
        canvas.drawCircle(c, c, c * 0.78f, white);

        // cincin merah tipis
        Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(Math.max(2f, size * 0.045f));
        ring.setColor(Color.argb(90, 200, 30, 58));
        canvas.drawCircle(c, c, c * 0.78f - ring.getStrokeWidth() / 2f, ring);

        // inti merah
        Paint core = new Paint(Paint.ANTI_ALIAS_FLAG);
        core.setColor(Color.parseColor("#C81E3A"));
        canvas.drawCircle(c, c, c * 0.5f, core);

        return new BitmapDrawable(getResources(), bmp);
    }

    /** 更新左上角"我的位置"卡片文本 */
    private void updateMyLocationUI() {
        if (donorLocation == null) {
            if (tvLocationState != null) tvLocationState.setText("Mencari lokasi…");
            if (tvLocationLabel != null) tvLocationLabel.setText("GPS belum aktif");
            if (tvLocationCoords != null) tvLocationCoords.setText("—");
            return;
        }

        String akurasi = "";
        if (lastAccuracyM >= 0) {
            akurasi = lastAccuracyM < 1000f
                    ? " · ±" + Math.round(lastAccuracyM) + " m"
                    : " · ±" + String.format(java.util.Locale.getDefault(), "%.1f", lastAccuracyM / 1000f) + " km";
        }

        boolean presisiRendah = lastAccuracyM > 500f || !LocationHelper.hasFinePermission(this);
        if (tvLocationState != null) {
            tvLocationState.setText(presisiRendah ? "Lokasi perkiraan" : "Lokasi ditemukan");
        }
        if (tvLocationLabel != null) {
            tvLocationLabel.setText(myLocationLabel != null ? myLocationLabel : "Anda berada di sini");
        }
        if (tvLocationCoords != null) {
            tvLocationCoords.setText(
                    LocationHelper.formatCoordinates(donorLocation.getLatitude(), donorLocation.getLongitude())
                            + akurasi);
        }
    }

    // =====================================================================
    // Konten peta
    // =====================================================================

    private void drawContent() {
        // Bersihkan marker rumah sakit lama
        for (Marker m : hospitalMarkers) mMap.getOverlays().remove(m);
        hospitalMarkers.clear();

        // Marker "Lokasi Anda" hanya kalau GPS sudah dapat
        if (donorLocation != null) {
            String snippet = (myLocationLabel != null && !myLocationLabel.isEmpty())
                    ? myLocationLabel
                    : "Anda berada di sini";
            updateMyLocationMarker(donorLocation, "Lokasi Anda", snippet);
        }

        // Simulasi RS di sekitar titik pengguna
        GeoPoint base = (donorLocation != null) ? donorLocation : FALLBACK_CENTER;
        GeoPoint rs1 = new GeoPoint(base.getLatitude() + 0.0046, base.getLongitude() + 0.0028);
        GeoPoint rs2 = new GeoPoint(base.getLatitude() - 0.0054, base.getLongitude() - 0.0072);

        addRSMarker(rs1, "RS Siloam Cikarang", "Butuh Darah O- (Mendesak)", base);
        addRSMarker(rs2, "RS Mitra Keluarga", "Stok Darah A+ Menipis", base);

        mMap.invalidate();
    }

    private void startRadarAnimation() {
        if (donorLocation == null) return;
        if (radarRunning) return;
        radarRunning = true;

        Toast.makeText(this, "Memindai area sekitar...", Toast.LENGTH_SHORT).show();

        // 1. Buat lingkaran radar di posisi pengguna yang sebenarnya
        final GeoPoint origin = donorLocation;
        radarCircle = new Polygon(mMap);
        radarCircle.setPoints(Polygon.pointsAsCircle(origin, 10.0)); // 10 meter awal
        radarCircle.setFillColor(Color.argb(50, 211, 47, 47)); // Merah transparan
        radarCircle.setStrokeColor(Color.parseColor("#D32F2F"));
        radarCircle.setStrokeWidth(4f);
        mMap.getOverlays().add(radarCircle);

        // 2. Animasi memperluas lingkaran (seperti radar)
        radarAnimator = ValueAnimator.ofFloat(10f, 3000f); // Memperluas hingga 3 km
        radarAnimator.setDuration(2000); // 2 detik
        radarAnimator.setInterpolator(new LinearInterpolator());
        radarAnimator.addUpdateListener(animation -> {
            if (isFinishing() || isDestroyed() || radarCircle == null) return;
            float radius = (float) animation.getAnimatedValue();
            radarCircle.setPoints(Polygon.pointsAsCircle(origin, radius));
            mMap.invalidate(); // Refresh peta untuk menggambar ulang
        });

        radarAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                radarRunning = false;
                if (isFinishing() || isDestroyed()) return;
                // Setelah radar selesai, munculkan marker RS
                drawContent();
                Toast.makeText(DonorMapActivity.this, "Rumah sakit ditemukan!", Toast.LENGTH_SHORT).show();

                // Hapus lingkaran radar setelah selesai
                if (radarCircle != null) {
                    mMap.getOverlays().remove(radarCircle);
                    radarCircle = null;
                    mMap.invalidate();
                }
            }
        });

        radarAnimator.start();
    }

    private void addRSMarker(GeoPoint point, String title, String snippet, GeoPoint from) {
        Marker marker = new Marker(mMap);
        marker.setPosition(point);
        marker.setTitle(title);

        // Jarak nyata dari posisi pengguna
        String jarak;
        try {
            float[] results = new float[1];
            android.location.Location.distanceBetween(
                    from.getLatitude(), from.getLongitude(),
                    point.getLatitude(), point.getLongitude(), results);
            jarak = String.format(java.util.Locale.getDefault(), "%.2f km", results[0] / 1000f);
        } catch (Exception e) {
            jarak = "-";
        }
        marker.setSnippet(snippet + " · " + jarak);

        Drawable icon = ContextCompat.getDrawable(this, android.R.drawable.ic_menu_compass);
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
}
