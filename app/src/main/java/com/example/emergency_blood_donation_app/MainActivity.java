package com.example.emergency_blood_donation_app;

import android.Manifest;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends AppCompatActivity {

    private FirebaseAuth mAuth;
    private DatabaseReference dbRef;

    private TextView tvWelcome, tvSubInfo, tvTotalDonation, tvLastDonation, tvEligibilityStatus;
    private LinearLayout requestListContainer;
    private LinearLayout normalRequestContainer;
    private LinearLayout ongoingContainer;
    private LinearLayout ongoingSection;

    // ===== GPS =====
    private String currentName = null;
    private String currentBloodType = null;
    private String currentStatusVerif = null;
    private double currentLat = Double.NaN;
    private double currentLng = Double.NaN;
    private boolean locationRequestInFlight = false;
    /** Pelacakan lokasi real-time di layar beranda. */
    private LocationHelper.LiveTracker homeLocationTracker;

    /** Hasil dialog izin: kalau user setuju, langsung coba ambil lokasi (dulu tidak pernah di-retry). */
    private final ActivityResultLauncher<String[]> locationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                Boolean fine   = result.get(Manifest.permission.ACCESS_FINE_LOCATION);
                Boolean coarse = result.get(Manifest.permission.ACCESS_COARSE_LOCATION);
                boolean granted = Boolean.TRUE.equals(fine) || Boolean.TRUE.equals(coarse);
                if (granted) {
                    if (!Boolean.TRUE.equals(fine)) promptPrecisionPermission();
                    refreshLocation();
                } else if (currentBloodType != null) {
                    setSubInfo("Izin lokasi ditolak", false);
                    if (LocationHelper.isPermanentlyDenied(MainActivity.this)) {
                        new androidx.appcompat.app.AlertDialog.Builder(MainActivity.this)
                                .setTitle("Izin lokasi diblokir")
                                .setMessage("Aktifkan izin Lokasi di pengaturan aplikasi.")
                                .setPositiveButton("Buka pengaturan", (d, w) -> {
                                    try { startActivity(LocationHelper.appSettingsIntent(MainActivity.this)); }
                                    catch (Exception ignored) { }
                                })
                                .setNegativeButton("Nanti", null)
                                .show();
                    }
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance("https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app").getReference();

        // Inisialisasi UI
        tvWelcome = findViewById(R.id.tv_welcome);
        tvSubInfo = findViewById(R.id.tv_sub_info);
        tvTotalDonation = findViewById(R.id.tv_total_donation);
        tvLastDonation = findViewById(R.id.tv_last_donation);
        tvEligibilityStatus = findViewById(R.id.tv_eligibility_status);
        requestListContainer   = findViewById(R.id.emergency_request_container);
        normalRequestContainer = findViewById(R.id.non_emergency_request_container);
        ongoingContainer       = findViewById(R.id.ongoing_container);
        ongoingSection         = findViewById(R.id.ongoing_section);

        // ===== DEMO MODE =====
        if (DemoSessionManager.isDemoMode()) {
            String role = DemoSessionManager.getCurrentRole();
            if ("HOSPITAL".equals(role)) {
                startActivity(new Intent(MainActivity.this, HospitalHomeActivity.class));
                finish();
                return;
            }
            tvWelcome.setText("Halo, " + DemoSessionManager.getCurrentName() + " (Demo)");
            tvSubInfo.setText(DemoSessionManager.DEMO_DONOR_BLOOD + " · Demo · Terverifikasi");
            tvTotalDonation.setText("6×");
            tvLastDonation.setText("12 Sep 2026");
            tvEligibilityStatus.setText("Layak donor");
            loadDemoEmergencyRequests();
            setupBottomNav();
            return;
        }
        // ===== AKHIR DEMO MODE =====

        if (mAuth.getCurrentUser() == null) {
            startActivity(new Intent(MainActivity.this, LoginActivity.class));
            finish();
            return;
        }

        // Minta izin lokasi SEDINI MUNGKIN — jangan menunggu profil Firebase selesai dimuat,
        // supaya dialog izin tetap muncul walau data profil belum lengkap.
        ensureLocationPermission();

        String userId = mAuth.getCurrentUser().getUid();
        dbRef.child("Users").child(userId).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (snapshot.exists()) {
                    String name = snapshot.child("name").getValue(String.class);
                    String role = snapshot.child("role").getValue(String.class);
                    String bloodType = snapshot.child("bloodType").getValue(String.class);
                    String isVerified = snapshot.child("isVerified").getValue(String.class);
                    Long totalDonor = snapshot.child("totalDonation").getValue(Long.class);
                    String lastDonation = snapshot.child("lastDonationDate").getValue(String.class);

                    if ("DONOR".equals(role)) {
                        tvWelcome.setText("Halo, " + name);

                        // Status verifikasi
                        String statusVerif = (isVerified != null && isVerified.equals("true")) ? "Terverifikasi" : "Menunggu Verifikasi";

                        currentName = name;
                        currentBloodType = (bloodType != null && !bloodType.isEmpty()) ? bloodType : "Gol. darah";
                        currentStatusVerif = statusVerif;

                        // Set Sub Info awal (Gol Darah • Mencari Lokasi... • Status)
                        setSubInfo("Mencari lokasi...", false);

                        // Minta izin kalau belum ada, lalu ambil GPS; kalau izin sudah ada langsung ambil
                        ensureLocationPermission();

                        tvTotalDonation.setText((totalDonor != null ? totalDonor : 0) + "x");
                        tvLastDonation.setText(lastDonation != null && !lastDonation.isEmpty() ? lastDonation : "-");
                        tvEligibilityStatus.setText("Layak donor");

                        loadOngoingDonations(userId);
                        loadEmergencyRequests();
                    } else {
                        startActivity(new Intent(MainActivity.this, HospitalHomeActivity.class));
                        finish();
                    }
                }
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        });

        // Setup Bottom Navigation
        BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation);
        bottomNav.setSelectedItemId(R.id.nav_home);
        bottomNav.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_home) {
                return true;
            } else if (itemId == R.id.nav_map) {
                startActivity(new Intent(MainActivity.this, DonorMapActivity.class));
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                return true;
            } else if (itemId == R.id.nav_chat) {
                startActivity(new Intent(MainActivity.this, ChatListActivity.class));
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                return true;
            } else if (itemId == R.id.nav_profile) {
                startActivity(new Intent(MainActivity.this, ProfileActivity.class));
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                return true;
            }
            return false;
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Kembali dari pengaturan lokasi / layar lain: lanjutkan pelacakan real-time
        if (DemoSessionManager.isDemoMode()) return;
        if (currentBloodType == null) return;
        if (LocationHelper.hasPermission(this)) {
            refreshLocation();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        // Hemat baterai: hentikan GPS saat layar tidak terlihat
        if (homeLocationTracker != null) {
            homeLocationTracker.stop();
            homeLocationTracker = null;
        }
    }

    private void setupBottomNav() {
        com.google.android.material.bottomnavigation.BottomNavigationView bottomNav =
                findViewById(R.id.bottom_navigation);
        if (bottomNav == null) return;
        bottomNav.setSelectedItemId(R.id.nav_home);
        bottomNav.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_home) {
                return true;
            } else if (itemId == R.id.nav_map) {
                startActivity(new Intent(MainActivity.this, DonorMapActivity.class));
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                return true;
            } else if (itemId == R.id.nav_chat) {
                startActivity(new Intent(MainActivity.this, ChatListActivity.class));
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                return true;
            } else if (itemId == R.id.nav_profile) {
                startActivity(new Intent(MainActivity.this, ProfileActivity.class));
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                return true;
            }
            return false;
        });
    }

    // =====================================================================
    // GPS: izin + ambil lokasi + tampilkan
    // =====================================================================

    private void ensureLocationPermission() {
        if (LocationHelper.hasPermission(this)) {
            if (!LocationHelper.hasFinePermission(this)) {
                // Hanya "perkiraan" → posisi bisa meleset kilometer
                promptPrecisionPermission();
            }
            refreshLocation();
            return;
        }

        if (LocationHelper.isPermanentlyDenied(this)) {
            new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("Izin lokasi diblokir")
                    .setMessage("Aktifkan izin Lokasi untuk aplikasi ini supaya posisi Anda bisa ditampilkan.")
                    .setPositiveButton("Buka pengaturan", (d, w) -> {
                        try { startActivity(LocationHelper.appSettingsIntent(this)); } catch (Exception ignored) { }
                    })
                    .setNegativeButton("Nanti", null)
                    .show();
            return;
        }

        LocationHelper.markPermissionAsked(this);
        locationPermissionLauncher.launch(new String[]{
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
        });
    }

    /** Minta naik dari izin "perkiraan" (COARSE) ke "presisi" (FINE). */
    private void promptPrecisionPermission() {
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Aktifkan lokasi presisi")
                .setMessage("Lokasi Anda saat ini hanya perkiraan (bisa meleset beberapa kilometer). "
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

    /** Tulis sub info: "O+ • <lokasi> • Terverifikasi". */
    private void setSubInfo(String locationText, boolean clickableRetry) {
        if (tvSubInfo == null) return;
        String blood = (currentBloodType != null) ? currentBloodType : "Darah";
        String verif = (currentStatusVerif != null) ? currentStatusVerif : "";
        tvSubInfo.setText(verif.isEmpty()
                ? blood + " • " + locationText
                : blood + " • " + locationText + " • " + verif);
        tvSubInfo.setOnClickListener(clickableRetry ? v -> refreshLocation() : null);
    }

    private void refreshLocation() {
        if (currentBloodType == null) return;
        if (isFinishing() || isDestroyed()) return;

        if (!LocationHelper.hasPermission(this)) {
            setSubInfo("Izin lokasi ditolak", false);
            return;
        }

        if (!LocationHelper.isLocationEnabled(this)) {
            setSubInfo("GPS nonaktif — ketuk untuk aktifkan", false);
            tvSubInfo.setOnClickListener(v -> openLocationSettings());
            return;
        }

        if (homeLocationTracker != null && homeLocationTracker.isRunning()) return;

        locationRequestInFlight = true;
        setSubInfo("Mencari lokasi...", false);

        homeLocationTracker = LocationHelper.watch(this, new LocationHelper.LiveListener() {
            @Override
            public void onLocation(double lat, double lng, String label, long timeMs, float accuracyM) {
                if (isFinishing() || isDestroyed()) return;
                locationRequestInFlight = false;

                currentLat = lat;
                currentLng = lng;
                String shown = (label != null && !label.isEmpty())
                        ? label
                        : LocationHelper.formatCoordinates(lat, lng);
                setSubInfo(shown, false);

                publishDonorLocation(lat, lng);
            }

            @Override
            public void onUnavailable(String reason) {
                if (isFinishing() || isDestroyed()) return;
                locationRequestInFlight = false;

                if (LocationHelper.REASON_PERMISSION_DENIED.equals(reason)) {
                    setSubInfo("Izin lokasi ditolak", false);
                } else if (LocationHelper.REASON_GPS_DISABLED.equals(reason)) {
                    setSubInfo("GPS nonaktif — ketuk untuk aktifkan", true);
                    tvSubInfo.setOnClickListener(v -> openLocationSettings());
                } else {
                    setSubInfo("Lokasi tidak tersedia — ketuk untuk coba lagi", true);
                }
            }
        });
    }

    private void openLocationSettings() {
        try {
            startActivity(LocationHelper.locationSettingsIntent(this));
        } catch (Exception e) {
            Toast.makeText(this, "Tidak bisa membuka pengaturan lokasi", Toast.LENGTH_SHORT).show();
        }
    }

    /** Simpan lat/lng pendonor ke Firebase (dipakai peta rumah sakit). */
    private void publishDonorLocation(double lat, double lng) {
        if (mAuth == null || mAuth.getCurrentUser() == null) return;
        if (DemoSessionManager.isDemoMode()) return;
        try {
            String uid = mAuth.getCurrentUser().getUid();
            Map<String, Object> data = new HashMap<>();
            if (currentName != null) data.put("name", currentName);
            if (currentBloodType != null) data.put("bloodType", currentBloodType);
            data.put("lat", lat);
            data.put("lng", lng);
            data.put("updatedAt", System.currentTimeMillis());
            dbRef.child("available_donors").child(uid).updateChildren(data);
        } catch (Exception e) {
            // Gagal menyimpan posisi tidak boleh mengganggu tampilan utama
        }

    }

    private void loadDemoEmergencyRequests() {
        List<RequestData> demoList = new ArrayList<>();

        RequestData r1 = new RequestData();
        r1.id = "demo-req-1"; r1.bloodType = "O+"; r1.bagsNeeded = 4;
        r1.hospitalName = "RS Siloam Cikarang"; r1.isEmergency = true;
        r1.urgencyLevel = 1; r1.timestamp = System.currentTimeMillis() - 3600000L;
        r1.status = "ACTIVE";
        demoList.add(r1);

        RequestData r2 = new RequestData();
        r2.id = "demo-req-2"; r2.bloodType = "A+"; r2.bagsNeeded = 2;
        r2.hospitalName = "RS Mitra Keluarga"; r2.isEmergency = true;
        r2.urgencyLevel = 1; r2.timestamp = System.currentTimeMillis() - 1800000L;
        r2.status = "ACTIVE";
        demoList.add(r2);

        RequestData r3 = new RequestData();
        r3.id = "demo-req-3"; r3.bloodType = "B-"; r3.bagsNeeded = 3;
        r3.hospitalName = "PMI Bekasi"; r3.isEmergency = true;
        r3.urgencyLevel = 1; r3.timestamp = System.currentTimeMillis() - 900000L;
        r3.status = "ACTIVE";
        demoList.add(r3);

        requestListContainer.removeAllViews();
        normalRequestContainer.removeAllViews();
        for (RequestData req : demoList) {
            addRequestToView(req, req.isEmergency);
        }
    }

    private void loadEmergencyRequests() {
        // Tampilkan loading state di kedua container
        requestListContainer.removeAllViews();
        normalRequestContainer.removeAllViews();
        TextView tvLoading = new TextView(this);
        tvLoading.setText("Memuat permintaan...");
        tvLoading.setTextColor(getResources().getColor(R.color.ink_soft, getTheme()));
        tvLoading.setPadding(0, 8, 0, 8);
        requestListContainer.addView(tvLoading);

        dbRef.child("emergency_requests").addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<RequestData> requestList = new ArrayList<>();

                for (DataSnapshot child : snapshot.getChildren()) {
                    String status = child.child("status").getValue(String.class);

                    // Hanya tampilkan yang ACTIVE
                    if (!"ACTIVE".equals(status)) continue;

                    RequestData req = new RequestData();
                    req.id          = child.getKey();
                    req.bloodType   = child.child("bloodType").getValue(String.class);
                    req.message     = child.child("message").getValue(String.class);
                    req.status      = status;
                    req.hospitalName = child.child("hospitalName").getValue(String.class);
                    if (req.hospitalName == null || req.hospitalName.isEmpty()) {
                        req.hospitalName = "Rumah Sakit";
                    }

                    Long bags = child.child("bagsNeeded").getValue(Long.class);
                    req.bagsNeeded = (bags != null) ? bags : 1;

                    Long ts = child.child("timestamp").getValue(Long.class);
                    req.timestamp = (ts != null) ? ts : 0;

                    // Urgency: gunakan field urgencyLevel dari Firebase jika ada,
                    // fallback ke bagsNeeded >= 3 untuk request lama
                    req.urgencyLabel = child.child("urgencyLabel").getValue(String.class);
                    Long urgLvl = child.child("urgencyLevel").getValue(Long.class);
                    if (urgLvl != null) {
                        req.urgencyLevel = urgLvl.intValue();
                        req.isEmergency  = (urgLvl <= 2); // HIGH=1, MID=2 → darurat; LOW=3 → biasa
                    } else {
                        // request lama tanpa field urgencyLevel
                        if (req.bagsNeeded >= 3) {
                            req.urgencyLevel = 1;
                            req.isEmergency  = true;
                        } else {
                            req.urgencyLevel = 3;
                            req.isEmergency  = false;
                        }
                    }

                    requestList.add(req);
                }

                // Urutkan: emergency dulu, lalu urgencyLevel, lalu timestamp terbaru
                Collections.sort(requestList, (r1, r2) -> {
                    if (r1.isEmergency != r2.isEmergency) return r1.isEmergency ? -1 : 1;
                    if (r1.urgencyLevel != r2.urgencyLevel) return Integer.compare(r1.urgencyLevel, r2.urgencyLevel);
                    // timestamp lebih besar = lebih baru = tampil lebih atas
                    return Long.compare(r2.timestamp, r1.timestamp);
                });

                requestListContainer.removeAllViews();
                normalRequestContainer.removeAllViews();

                List<RequestData> emergencyList = new ArrayList<>();
                List<RequestData> normalList    = new ArrayList<>();
                for (RequestData req : requestList) {
                    if (req.isEmergency) emergencyList.add(req);
                    else normalList.add(req);
                }

                if (emergencyList.isEmpty()) {
                    TextView empty = new TextView(MainActivity.this);
                    empty.setText("Tidak ada permintaan darurat saat ini.");
                    empty.setTextColor(getResources().getColor(R.color.ink_soft, getTheme()));
                    empty.setPadding(0, 8, 0, 8);
                    requestListContainer.addView(empty);
                } else {
                    for (RequestData req : emergencyList) addRequestToView(req, true);
                }

                if (normalList.isEmpty()) {
                    TextView empty = new TextView(MainActivity.this);
                    empty.setText("Tidak ada permintaan biasa saat ini.");
                    empty.setTextColor(getResources().getColor(R.color.ink_soft, getTheme()));
                    empty.setPadding(0, 8, 0, 8);
                    normalRequestContainer.addView(empty);
                } else {
                    for (RequestData req : normalList) addRequestToView(req, false);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                requestListContainer.removeAllViews();
                normalRequestContainer.removeAllViews();
                TextView tvError = new TextView(MainActivity.this);
                tvError.setText("Gagal memuat permintaan: " + error.getMessage());
                tvError.setTextColor(getResources().getColor(R.color.urgent, getTheme()));
                requestListContainer.addView(tvError);
            }
        });
    }

    private void addRequestToView(RequestData req, boolean toEmergencyContainer) {
        LinearLayout targetContainer = toEmergencyContainer
                ? requestListContainer : normalRequestContainer;
        View view = LayoutInflater.from(this).inflate(
                R.layout.item_emergency_request, targetContainer, false);

        TextView tvPriority = view.findViewById(R.id.tv_item_priority);
        TextView tvBlood    = view.findViewById(R.id.tv_item_blood);
        TextView tvHospital = view.findViewById(R.id.tv_item_hospital);
        TextView tvTimer    = view.findViewById(R.id.tv_item_timer);
        Button   btnAccept  = view.findViewById(R.id.btn_item_accept);
        com.google.android.material.card.MaterialCardView card =
                view.findViewById(R.id.card_request);

        // Gunakan resource color agar dark mode berfungsi sesuai tingkat urgensi
        int colorUrgent       = getResources().getColor(R.color.urgent,        getTheme());
        int colorUrgentSoft   = getResources().getColor(R.color.urgent_soft,   getTheme());
        int colorAmber        = getResources().getColor(R.color.amber,         getTheme());
        int colorAmberSoft    = getResources().getColor(R.color.amber_soft,    getTheme());
        int colorVerified     = getResources().getColor(R.color.verified,      getTheme());
        int colorVerifiedSoft = getResources().getColor(R.color.verified_soft, getTheme());
        int colorWhite        = getResources().getColor(android.R.color.white, getTheme());

        final String badgeText;
        final int accentColor;
        final int softColor;
        if (req.urgencyLevel == 1) {
            badgeText   = (req.urgencyLabel != null && !req.urgencyLabel.isEmpty())
                    ? "● " + req.urgencyLabel : "● SANGAT URGENT";
            accentColor = colorUrgent;
            softColor   = colorUrgentSoft;
        } else if (req.urgencyLevel == 2) {
            badgeText   = (req.urgencyLabel != null && !req.urgencyLabel.isEmpty())
                    ? "● " + req.urgencyLabel : "● URGENT BIASA";
            accentColor = colorAmber;
            softColor   = colorAmberSoft;
        } else {
            badgeText   = (req.urgencyLabel != null && !req.urgencyLabel.isEmpty())
                    ? "● " + req.urgencyLabel : "● KEBUTUHAN DARAH BIASA";
            accentColor = colorVerified;
            softColor   = colorVerifiedSoft;
        }

        tvPriority.setText(badgeText);
        tvPriority.setBackgroundColor(softColor);
        tvPriority.setTextColor(accentColor);
        if (tvTimer != null) tvTimer.setTextColor(accentColor);
        card.setCardBackgroundColor(softColor);
        btnAccept.setBackgroundColor(accentColor);
        btnAccept.setTextColor(colorWhite);
        tvBlood.setText(req.bloodType + " · " + req.bagsNeeded + " kantong dibutuhkan");
        tvHospital.setText(req.hospitalName);

        // Bug 3 fix: tampilkan waktu elapsed sejak request dibuat, atau kosongkan jika tidak ada
        if (tvTimer != null) {
            if (req.timestamp > 0) {
                long elapsed = (System.currentTimeMillis() - req.timestamp) / 1000;
                long h = elapsed / 3600;
                long m = (elapsed % 3600) / 60;
                long se = elapsed % 60;
                tvTimer.setText(String.format(Locale.getDefault(), "%02d:%02d:%02d", h, m, se));
            } else {
                tvTimer.setVisibility(android.view.View.GONE);
            }
        }

        btnAccept.setOnClickListener(v -> {
            Intent intent = new Intent(MainActivity.this, RequestDetailActivity.class);
            intent.putExtra(RequestDetailActivity.EXTRA_HOSPITAL_NAME, req.hospitalName);
            intent.putExtra(RequestDetailActivity.EXTRA_BLOOD_TYPE,    req.bloodType);
            intent.putExtra(RequestDetailActivity.EXTRA_BAGS_NEEDED,   req.bagsNeeded);
            intent.putExtra(RequestDetailActivity.EXTRA_MESSAGE,       req.message);
            intent.putExtra(RequestDetailActivity.EXTRA_TIMESTAMP,     req.timestamp);
            intent.putExtra(RequestDetailActivity.EXTRA_BAGS_URGENT,   req.isEmergency);
            intent.putExtra(RequestDetailActivity.EXTRA_URGENCY_LEVEL, req.urgencyLevel);
            intent.putExtra(RequestDetailActivity.EXTRA_URGENCY_LABEL, req.urgencyLabel);
            intent.putExtra(RequestDetailActivity.EXTRA_REQUEST_ID,    req.id);
            startActivity(intent);
        });

        targetContainer.addView(view);
    }

    private static class RequestData {
        String id, bloodType, message, status, hospitalName, urgencyLabel;
        long bagsNeeded;
        long timestamp;
        boolean isEmergency;
        int urgencyLevel;
        float distanceMeters;
    }
}
