    package com.example.emergency_blood_donation_app;

    import android.content.Intent;
    import android.graphics.drawable.Drawable;
    import android.location.Location;
    import android.os.Bundle;
    import android.widget.Button;
    import android.widget.Toast;

    import androidx.annotation.NonNull;
    import androidx.appcompat.app.AppCompatActivity;
    import androidx.core.content.ContextCompat;

    import com.google.android.material.bottomnavigation.BottomNavigationView;
    import com.google.firebase.database.DataSnapshot;
    import com.google.firebase.database.DatabaseError;
    import com.google.firebase.database.DatabaseReference;
    import com.google.firebase.database.FirebaseDatabase;
    import com.google.firebase.database.ValueEventListener;

    import org.osmdroid.config.Configuration;
    import org.osmdroid.util.GeoPoint;
    import org.osmdroid.views.MapView;
    import org.osmdroid.views.overlay.Marker;

    public class HospitalActivity extends AppCompatActivity {

        private MapView mMap;
        private DatabaseReference donorsRef;
        private String neededBloodType = "";
        private GeoPoint hospitalLocation = new GeoPoint(-6.175392, 106.827153);

        private Button[] bloodButtons;
        private String[] bloodTypes = {"A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"};
        private int[] buttonIds = {
                R.id.btn_a_plus, R.id.btn_a_minus, R.id.btn_b_plus, R.id.btn_b_minus,
                R.id.btn_ab_plus, R.id.btn_ab_minus, R.id.btn_o_plus, R.id.btn_o_minus
        };

        @Override
        protected void onCreate(Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);

            // Konfigurasi osmdroid (diperlukan agar peta bisa memuat ubin)
            Configuration.getInstance().load(
                    getApplicationContext(),
                    getSharedPreferences("osmdroid", MODE_PRIVATE));
            Configuration.getInstance().setUserAgentValue(App.OSM_USER_AGENT);

            setContentView(R.layout.activity_hospital);

            mMap = findViewById(R.id.map);
            mMap.setTileSource(new EsriStreetTileSource());
            mMap.setMultiTouchControls(true); // Bisa di-zoom dengan dua jari
            mMap.getController().setZoom(14.0);
            mMap.getController().setCenter(hospitalLocation);

            donorsRef = FirebaseDatabase.getInstance("https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app").getReference("available_donors");

            bloodButtons = new Button[buttonIds.length];
            for (int i = 0; i < buttonIds.length; i++) {
                bloodButtons[i] = findViewById(buttonIds[i]);
                final int index = i;
                bloodButtons[i].setOnClickListener(v -> {
                    neededBloodType = bloodTypes[index];
                    updateBloodButtonsUI();
                });
            }

            findViewById(R.id.btn_search_donor).setOnClickListener(v -> {
                if (neededBloodType.isEmpty()) {
                    Toast.makeText(this, "Pilih golongan darah terlebih dahulu", Toast.LENGTH_SHORT).show();
                    return;
                }

                // 1. Jalankan animasi radar
                startRadarAnimation();

                // 2. Tunda pemuatan pin pendonor selama 2 detik (sesuai durasi animasi)
                // agar pin tidak langsung muncul dan menutupi radar
                new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                    loadDonorsOnMap();
                }, 2000);
            });

            // --- NAVIGASI BAR (MENUJU HALAMAN RS, BUKAN PENDONOR) ---
            BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation_hospital);
            bottomNav.setSelectedItemId(R.id.nav_map);
            bottomNav.setOnItemSelectedListener(item -> {
                int itemId = item.getItemId();
                if (itemId == R.id.nav_home) {
                    // Kembali ke Beranda RS
                    startActivity(new Intent(HospitalActivity.this, HospitalHomeActivity.class));
                    overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                    finish();
                    return true;
                } else if (itemId == R.id.nav_map) {
                    return true;
                } else if (itemId == R.id.nav_chat) {
                    startActivity(new Intent(HospitalActivity.this, ChatListActivity.class));
                    overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                    finish();
                    return true;
                } else if (itemId == R.id.nav_profile) {
                    startActivity(new Intent(HospitalActivity.this, ProfileActivity.class));
                    overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                    finish();
                    return true;
                }
                return false;
            });
        }

        private void startRadarAnimation() {
            // Pastikan peta bersih dari overlay lama, TAPI jangan hapus marker RS
            // Kita hanya akan menambahkan lingkaran radar

            final org.osmdroid.views.overlay.Polygon radarCircle = new org.osmdroid.views.overlay.Polygon(mMap);
            radarCircle.setPoints(org.osmdroid.views.overlay.Polygon.pointsAsCircle(hospitalLocation, 10.0));
            radarCircle.setFillColor(android.graphics.Color.argb(50, 211, 47, 47));
            radarCircle.setStrokeColor(android.graphics.Color.parseColor("#D32F2F"));
            radarCircle.setStrokeWidth(4f);

            // Tambahkan radar ke peta
            mMap.getOverlays().add(radarCircle);
            mMap.invalidate();

            android.animation.ValueAnimator animator = android.animation.ValueAnimator.ofFloat(10f, 3000f);
            animator.setDuration(2000);
            animator.setInterpolator(new android.view.animation.LinearInterpolator());
            animator.addUpdateListener(animation -> {
                float radius = (float) animation.getAnimatedValue();
                radarCircle.setPoints(org.osmdroid.views.overlay.Polygon.pointsAsCircle(hospitalLocation, radius));
                mMap.invalidate();
            });

            animator.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(android.animation.Animator animation) {
                    // Hapus lingkaran radar setelah selesai
                    mMap.getOverlays().remove(radarCircle);
                    mMap.invalidate();
                }
            });

            animator.start();
        }
        private void updateBloodButtonsUI() {
            for (int i = 0; i < bloodButtons.length; i++) {
                if (bloodTypes[i].equals(neededBloodType)) {
                    bloodButtons[i].setBackgroundTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#D32F2F")));
                    bloodButtons[i].setTextColor(android.graphics.Color.WHITE);
                } else {
                    bloodButtons[i].setBackgroundTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#E0E0E0")));
                    bloodButtons[i].setTextColor(android.graphics.Color.BLACK);
                }
            }
        }

        private void loadDonorsOnMap() {
            if (mMap == null) return;
            mMap.getOverlays().clear();
            addMarker(hospitalLocation, "Rumah Sakit", "Anda Berada di Sini", "HOSPITAL");

            if (DemoSessionManager.isDemoMode()) {
                Donor[] demoDonors = {
                        new Donor("Demo Pendonor", "O+", -6.178000, 106.825000),
                        new Donor("Budi Santoso", "A-", -6.172000, 106.830000),
                        new Donor("Sari Rahayu", "B+", -6.182000, 106.822000),
                        new Donor("Ahmad Fauzi", "O-", -6.165000, 106.818000),
                        new Donor("Dewi Lestari", "AB+", -6.179000, 106.833000)
                };
                int found = 0;
                for (Donor donor : demoDonors) {
                    if (isBloodTypeCompatible(neededBloodType, donor.bloodType)) {
                        GeoPoint donorLocation = new GeoPoint(donor.lat, donor.lng);
                        float[] results = new float[1];
                        Location.distanceBetween(hospitalLocation.getLatitude(), hospitalLocation.getLongitude(), donor.lat, donor.lng, results);
                        float distanceKm = results[0] / 1000;
                        addMarker(donorLocation, donor.name, "Gol: " + donor.bloodType + " | Jarak: " + String.format("%.2f", distanceKm) + " km", "DONOR");
                        found++;
                    }
                }
                mMap.invalidate();
                Toast.makeText(this, found + " pendonor ditemukan (Demo)", Toast.LENGTH_SHORT).show();
                return;
            }

            donorsRef.addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    int found = 0;
                    for (DataSnapshot child : snapshot.getChildren()) {
                        Donor donor = child.getValue(Donor.class);
                        if (donor == null) continue;
                        if (isBloodTypeCompatible(neededBloodType, donor.bloodType)) {
                            GeoPoint donorLocation = new GeoPoint(donor.lat, donor.lng);
                            float[] results = new float[1];
                            Location.distanceBetween(hospitalLocation.getLatitude(), hospitalLocation.getLongitude(), donor.lat, donor.lng, results);
                            float distanceKm = results[0] / 1000;
                            addMarker(donorLocation, donor.name, "Gol: " + donor.bloodType + " | Jarak: " + String.format("%.2f", distanceKm) + " km", "DONOR");
                            found++;
                        }
                    }
                    Toast.makeText(HospitalActivity.this, found + " pendonor ditemukan", Toast.LENGTH_SHORT).show();
                }
                @Override public void onCancelled(@NonNull DatabaseError error) {}
            });
            mMap.invalidate();
        }

        private void addMarker(GeoPoint point, String title, String snippet, String type) {
            Marker marker = new Marker(mMap);
            marker.setPosition(point);
            marker.setTitle(title);
            marker.setSnippet(snippet);

            Drawable icon;
            if (type.equals("HOSPITAL")) {
                icon = ContextCompat.getDrawable(this, android.R.drawable.ic_menu_mylocation);
            } else {
                icon = ContextCompat.getDrawable(this, android.R.drawable.ic_menu_myplaces);
            }

            if (icon != null) {
                icon = icon.mutate();
                icon.setBounds(0, 0, 80, 80);
                marker.setIcon(icon);
            }

            marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
            mMap.getOverlays().add(marker);
        }

        private boolean isBloodTypeCompatible(String recipient, String donor) {
            switch (recipient) {
                case "A+": return donor.equals("A+") || donor.equals("A-") || donor.equals("O+") || donor.equals("O-");
                case "A-": return donor.equals("A-") || donor.equals("O-");
                case "B+": return donor.equals("B+") || donor.equals("B-") || donor.equals("O+") || donor.equals("O-");
                case "B-": return donor.equals("B-") || donor.equals("O-");
                case "AB+": return true;
                case "AB-": return donor.equals("AB-") || donor.equals("A-") || donor.equals("B-") || donor.equals("O-");
                case "O+": return donor.equals("O+") || donor.equals("O-");
                case "O-": return donor.equals("O-");
                default: return false;
            }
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