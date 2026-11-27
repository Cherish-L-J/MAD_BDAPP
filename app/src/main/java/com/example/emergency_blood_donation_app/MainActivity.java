package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.graphics.Color;
import android.location.Location;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    private FirebaseAuth mAuth;
    private DatabaseReference dbRef;
    private TextView tvWelcome;
    private LinearLayout requestListContainer;

    // Lokasi pendonor sementara (hardcode Monas)
    private double donorLat = -6.175392;
    private double donorLng = 106.827153;

    // Kelas bantuan untuk menampung data permintaan
    private static class RequestData {
        String id;
        String bloodType;
        long bagsNeeded;
        String message;
        String status;
        String hospitalName;
        double hospitalLat = -6.175392; // Hardcode sementara (Monas)
        double hospitalLng = 106.827153;
        boolean isEmergency; // true jika Mendesak
        int urgencyLevel; // 1 = Tinggi, 2 = Sedang, 3 = Rendah
        float distanceMeters;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance("https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app").getReference();

        tvWelcome = findViewById(R.id.tv_welcome);
        requestListContainer = findViewById(R.id.request_list_container);

        // ===== DEMO MODE =====
        if (DemoSessionManager.isDemoMode()) {
            String role = DemoSessionManager.getCurrentRole();
            if ("HOSPITAL".equals(role)) {
                startActivity(new Intent(MainActivity.this, HospitalActivity.class));
                finish();
                return;
            }
            // DONOR demo: tampilkan nama dan request palsu
            tvWelcome.setText("Halo, " + DemoSessionManager.getCurrentName() + " (Demo)");
            loadDemoEmergencyRequests();
            setupBottomNav();
            return;
        }
        // ===== AKHIR DEMO MODE =====

        String userId = mAuth.getCurrentUser().getUid();
        dbRef.child("Users").child(userId).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (snapshot.exists()) {
                    String name = snapshot.child("name").getValue(String.class);
                    String role = snapshot.child("role").getValue(String.class);

                    if ("DONOR".equals(role)) {
                        tvWelcome.setText("Halo, " + name);
                        loadEmergencyRequests();
                    } else {
                        startActivity(new Intent(MainActivity.this, HospitalActivity.class));
                        finish();
                    }
                }
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        });

        setupBottomNav();
    }

    private void setupBottomNav() {
        com.google.android.material.bottomnavigation.BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation);
        bottomNav.setSelectedItemId(R.id.nav_home);
        bottomNav.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_home) {
                startActivity(new Intent(this, MainActivity.class));
                finish();
                // Animasi: Layar baru masuk dari kiri, layar lama keluar ke kanan
                overridePendingTransition(android.R.anim.slide_in_left, android.R.anim.slide_out_right);
                return true;
            } else if (itemId == R.id.nav_map) {
                startActivity(new Intent(MainActivity.this, DonorMapActivity.class));
                // Gunakan nama file animasi yang baru kita buat (tanpa kata android.R)
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                return true;
            } else if (itemId == R.id.nav_chat) {
                startActivity(new Intent(MainActivity.this, ChatListActivity.class));
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                return true;
            } else if (itemId == R.id.nav_profile) {
                startActivity(new Intent(MainActivity.this, ProfileActivity.class));
                finish(); // (Khusus di MainActivity, jangan pakai finish() jika tidak perlu)
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                return true;
            }
            return false;
        });
    }

    // ===== DEMO MODE: data permintaan darurat palsu =====
    private void loadDemoEmergencyRequests() {
        List<RequestData> demoList = new ArrayList<>();

        RequestData r1 = new RequestData();
        r1.id = "demo-req-1";
        r1.bloodType = "O+";
        r1.bagsNeeded = 4;
        r1.message = "Pasien kecelakaan, butuh segera";
        r1.status = "ACTIVE";
        r1.hospitalName = "RS Siloam Cikarang";
        r1.hospitalLat = -6.180000;
        r1.hospitalLng = 106.830000;
        r1.isEmergency = true;
        r1.urgencyLevel = 1;
        float[] res1 = new float[1];
        Location.distanceBetween(donorLat, donorLng, r1.hospitalLat, r1.hospitalLng, res1);
        r1.distanceMeters = res1[0];
        demoList.add(r1);

        RequestData r2 = new RequestData();
        r2.id = "demo-req-2";
        r2.bloodType = "A+";
        r2.bagsNeeded = 2;
        r2.message = "Jadwal operasi besok pagi";
        r2.status = "ACTIVE";
        r2.hospitalName = "RS Mitra Keluarga";
        r2.hospitalLat = -6.170000;
        r2.hospitalLng = 106.820000;
        r2.isEmergency = true;
        r2.urgencyLevel = 1;
        float[] res2 = new float[1];
        Location.distanceBetween(donorLat, donorLng, r2.hospitalLat, r2.hospitalLng, res2);
        r2.distanceMeters = res2[0];
        demoList.add(r2);

        RequestData r3 = new RequestData();
        r3.id = "demo-req-3";
        r3.bloodType = "B-";
        r3.bagsNeeded = 3;
        r3.message = "Stok darah habis, butuh bantuan";
        r3.status = "ACTIVE";
        r3.hospitalName = "PMI Bekasi";
        r3.hospitalLat = -6.168000;
        r3.hospitalLng = 106.835000;
        r3.isEmergency = true;
        r3.urgencyLevel = 1;
        float[] res3 = new float[1];
        Location.distanceBetween(donorLat, donorLng, r3.hospitalLat, r3.hospitalLng, res3);
        r3.distanceMeters = res3[0];
        demoList.add(r3);

        // Urutkan sama seperti logic asli
        Collections.sort(demoList, new Comparator<RequestData>() {
            @Override
            public int compare(RequestData r_1, RequestData r_2) {
                if (r_1.isEmergency != r_2.isEmergency) return r_1.isEmergency ? -1 : 1;
                if (r_1.urgencyLevel != r_2.urgencyLevel) return Integer.compare(r_1.urgencyLevel, r_2.urgencyLevel);
                return Float.compare(r_1.distanceMeters, r_2.distanceMeters);
            }
        });

        requestListContainer.removeAllViews();
        for (RequestData req : demoList) {
            addRequestToView(req);
        }
    }
    // ===== AKHIR DEMO MODE =====

    private void loadEmergencyRequests() {
        dbRef.child("emergency_requests").addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<RequestData> requestList = new ArrayList<>();

                for (DataSnapshot child : snapshot.getChildren()) {
                    RequestData req = new RequestData();
                    req.id = child.getKey();
                    req.bloodType = child.child("bloodType").getValue(String.class);
                    Long bags = child.child("bagsNeeded").getValue(Long.class);
                    req.bagsNeeded = (bags != null) ? bags : 1;
                    req.message = child.child("message").getValue(String.class);
                    req.status = child.child("status").getValue(String.class);

                    // Data simulasi (karena kita belum menyimpan ini di form RS)
                    req.hospitalName = "RS Darurat Terdekat";
                    req.isEmergency = true; // Anggap semua darurat untuk simulasi
                    req.urgencyLevel = 1; // Tinggi

                    if ("ACTIVE".equals(req.status)) {
                        // Hitung Jarak
                        float[] results = new float[1];
                        Location.distanceBetween(donorLat, donorLng, req.hospitalLat, req.hospitalLng, results);
                        req.distanceMeters = results[0];
                        requestList.add(req);
                    }
                }

                // === LOGIKA PENGURUTAN (SSS) ===
                Collections.sort(requestList, new Comparator<RequestData>() {
                    @Override
                    public int compare(RequestData r1, RequestData r2) {
                        // 1. Urutkan berdasarkan Emergency (true didahulukan)
                        if (r1.isEmergency != r2.isEmergency) {
                            return r1.isEmergency ? -1 : 1;
                        }
                        // 2. Urutkan berdasarkan Tingkat Urgensi
                        if (r1.urgencyLevel != r2.urgencyLevel) {
                            return Integer.compare(r1.urgencyLevel, r2.urgencyLevel);
                        }
                        // 3. Urutkan berdasarkan Jarak (terdekat dulu)
                        return Float.compare(r1.distanceMeters, r2.distanceMeters);
                    }
                });

                // Tampilkan ke layar
                requestListContainer.removeAllViews();
                if (requestList.isEmpty()) {
                    TextView empty = new TextView(MainActivity.this);
                    empty.setText("Belum ada permintaan darurat saat ini.");
                    requestListContainer.addView(empty);
                } else {
                    for (RequestData req : requestList) {
                        addRequestToView(req);
                    }
                }
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    private void addRequestToView(RequestData req) {
        View view = LayoutInflater.from(this).inflate(R.layout.item_emergency_request, requestListContainer, false);

        TextView tvPriority = view.findViewById(R.id.tv_item_priority);
        TextView tvBlood = view.findViewById(R.id.tv_item_blood);
        TextView tvHospital = view.findViewById(R.id.tv_item_hospital);
        Button btnAccept = view.findViewById(R.id.btn_item_accept);
        com.google.android.material.card.MaterialCardView card = view.findViewById(R.id.card_request);

        // Logika Warna: Jika butuh >= 3 kantong, anggap Darurat (Merah). Jika kurang, Biasa (Biru).
        boolean isUrgent = req.bagsNeeded >= 3;

        if (isUrgent) {
            tvPriority.setText("SANGAT MENDESAK");
            tvPriority.setBackgroundColor(Color.parseColor("#D32F2F")); // Merah
            btnAccept.setBackgroundColor(Color.parseColor("#D32F2F"));
            card.setCardBackgroundColor(Color.parseColor("#FFEBEE")); // Latar merah muda pudar
        } else {
            tvPriority.setText("PERMINTAAN BIASA");
            tvPriority.setBackgroundColor(Color.parseColor("#1976D2")); // Biru
            btnAccept.setBackgroundColor(Color.parseColor("#1976D2"));
            card.setCardBackgroundColor(Color.parseColor("#E3F2FD")); // Latar biru muda pudar
        }

        tvPriority.setTextColor(Color.WHITE);
        btnAccept.setTextColor(Color.WHITE);

        tvBlood.setText(req.bloodType + " • " + req.bagsNeeded + " kantong dibutuhkan");
        tvHospital.setText(req.hospitalName + " • " + String.format("%.1f", req.distanceMeters / 1000) + " km dari kamu");

        btnAccept.setOnClickListener(v -> {
            Intent intent = new Intent(MainActivity.this, TicketActivity.class);
            intent.putExtra("HOSPITAL_NAME", req.hospitalName);
            startActivity(intent);
        });

        requestListContainer.addView(view);
    }
}
