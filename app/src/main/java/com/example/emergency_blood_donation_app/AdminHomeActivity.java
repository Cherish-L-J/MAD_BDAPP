package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class AdminHomeActivity extends AppCompatActivity {

    private static final String DB_URL = "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app";

    private FirebaseAuth mAuth;
    private DatabaseReference dbRef;

    private TextView tvPendingKyc;
    private LinearLayout emergencyContainer, normalContainer;

    private static class EmergencyItem {
        String id, bloodType, message, hospitalName, urgencyLabel;
        long bagsNeeded, timestamp;
        int urgencyLevel;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_home);

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance(DB_URL).getReference();

        if (mAuth.getCurrentUser() == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        tvPendingKyc = findViewById(R.id.tv_admin_pending_kyc);
        emergencyContainer = findViewById(R.id.admin_emergency_container);
        normalContainer = findViewById(R.id.admin_normal_container);

        findViewById(R.id.btn_admin_open_kyc).setOnClickListener(v -> {
            startActivity(new Intent(this, AdminKycActivity.class));
            overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
        });

        setupBottomNav();
        observeAllData();
    }

    private void setupBottomNav() {
        BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation_admin);
        bottomNav.setSelectedItemId(R.id.nav_home);
        bottomNav.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_home) {
                return true;
            } else if (itemId == R.id.nav_map) {
                startActivity(new Intent(this, AdminMapActivity.class));
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                return true;
            } else if (itemId == R.id.nav_chat) {
                startActivity(new Intent(this, ChatListActivity.class));
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                return true;
            } else if (itemId == R.id.nav_profile) {
                startActivity(new Intent(this, ProfileActivity.class));
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                return true;
            }
            return false;
        });
    }

    private void observeAllData() {
        dbRef.addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot rootSnap) {
                if (isFinishing() || isDestroyed()) return;

                // 1. Hitung antrean KYC
                int pendingCount = 0;
                for (DataSnapshot uSnap : rootSnap.child("Users").getChildren()) {
                    String role = uSnap.child("role").getValue(String.class);
                    if ("ADMIN".equalsIgnoreCase(role)) continue;
                    String isVerified = uSnap.child("isVerified").getValue(String.class);
                    if (!"true".equalsIgnoreCase(isVerified)) {
                        pendingCount++;
                    }
                }
                tvPendingKyc.setText(pendingCount == 0
                        ? "Semua akun sudah terverifikasi"
                        : pendingCount + " akun menunggu verifikasi");

                // 2. Muat semua Permintaan Darurat (hanya tombol Bagikan)
                List<EmergencyItem> emergList = new ArrayList<>();
                for (DataSnapshot child : rootSnap.child("emergency_requests").getChildren()) {
                    String status = child.child("status").getValue(String.class);
                    if (!"ACTIVE".equals(status)) continue;

                    EmergencyItem req = new EmergencyItem();
                    req.id = child.getKey();
                    req.bloodType = child.child("bloodType").getValue(String.class);
                    req.message = child.child("message").getValue(String.class);
                    req.hospitalName = child.child("hospitalName").getValue(String.class);
                    if (req.hospitalName == null || req.hospitalName.isEmpty()) req.hospitalName = "Rumah Sakit";

                    Long bags = child.child("bagsNeeded").getValue(Long.class);
                    req.bagsNeeded = (bags != null) ? bags : 1;

                    Long ts = child.child("timestamp").getValue(Long.class);
                    req.timestamp = (ts != null) ? ts : 0L;

                    req.urgencyLabel = child.child("urgencyLabel").getValue(String.class);
                    Long urgLvl = child.child("urgencyLevel").getValue(Long.class);
                    req.urgencyLevel = (urgLvl != null) ? urgLvl.intValue() : (req.bagsNeeded >= 3 ? 1 : 3);
                    emergList.add(req);
                }

                Collections.sort(emergList, (a, b) -> {
                    if (a.urgencyLevel != b.urgencyLevel) return Integer.compare(a.urgencyLevel, b.urgencyLevel);
                    return Long.compare(b.timestamp, a.timestamp);
                });

                emergencyContainer.removeAllViews();
                if (emergList.isEmpty()) {
                    TextView empty = new TextView(AdminHomeActivity.this);
                    empty.setText("Tidak ada permintaan darurat aktif.");
                    empty.setTextColor(getResources().getColor(R.color.ink_soft, getTheme()));
                    empty.setPadding(0, 8, 0, 8);
                    emergencyContainer.addView(empty);
                } else {
                    for (EmergencyItem req : emergList) {
                        addEmergencyShareCard(req);
                    }
                }

                // 3. Muat semua Permintaan Biasa (hanya tombol Bagikan)
                normalContainer.removeAllViews();
                int normalCount = 0;
                for (DataSnapshot bSnap : rootSnap.child("normal_broadcasts").getChildren()) {
                    String status = bSnap.child("status").getValue(String.class);
                    if (!"ACTIVE".equals(status)) continue;

                    String hospId = bSnap.child("hospitalId").getValue(String.class);
                    if (hospId == null || hospId.isEmpty()) hospId = bSnap.getKey();
                    if (hospId == null) continue;

                    DataSnapshot hospSnap = rootSnap.child("Users").child(hospId);
                    String hospName = bSnap.child("hospitalName").getValue(String.class);
                    if (hospName == null || hospName.isEmpty()) hospName = hospSnap.child("name").getValue(String.class);
                    if (hospName == null || hospName.isEmpty()) hospName = "Rumah Sakit";

                    String locLabel = bSnap.child("locationLabel").getValue(String.class);
                    if (locLabel == null || locLabel.isEmpty()) {
                        String city = hospSnap.child("addressCity").getValue(String.class);
                        locLabel = (city != null && !city.isEmpty()) ? city : "Lokasi Rumah Sakit";
                    }

                    List<String> neededBloods = new ArrayList<>();
                    for (DataSnapshot n : bSnap.child("needs").getChildren()) {
                        if (Boolean.TRUE.equals(n.getValue(Boolean.class)) && n.getKey() != null) {
                            neededBloods.add(n.getKey());
                        }
                    }
                    if (neededBloods.isEmpty()) continue;

                    normalCount++;
                    addNormalShareCard(hospId, hospName, locLabel, neededBloods);
                }

                if (normalCount == 0) {
                    TextView empty = new TextView(AdminHomeActivity.this);
                    empty.setText("Tidak ada permintaan stok darah biasa aktif.");
                    empty.setTextColor(getResources().getColor(R.color.ink_soft, getTheme()));
                    empty.setPadding(0, 8, 0, 8);
                    normalContainer.addView(empty);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    private void addEmergencyShareCard(EmergencyItem req) {
        View view = LayoutInflater.from(this).inflate(R.layout.item_emergency_request, emergencyContainer, false);

        TextView tvPriority = view.findViewById(R.id.tv_item_priority);
        TextView tvBlood    = view.findViewById(R.id.tv_item_blood);
        TextView tvHospital = view.findViewById(R.id.tv_item_hospital);
        TextView tvTimer    = view.findViewById(R.id.tv_item_timer);
        Button btnAction    = view.findViewById(R.id.btn_item_accept);
        MaterialCardView card = view.findViewById(R.id.card_request);

        int colorUrgent       = getResources().getColor(R.color.urgent, getTheme());
        int colorUrgentSoft   = getResources().getColor(R.color.urgent_soft, getTheme());
        int colorAmber        = getResources().getColor(R.color.amber, getTheme());
        int colorAmberSoft    = getResources().getColor(R.color.amber_soft, getTheme());
        int colorVerified     = getResources().getColor(R.color.verified, getTheme());
        int colorVerifiedSoft = getResources().getColor(R.color.verified_soft, getTheme());

        final String badgeText;
        final int accentColor;
        final int softColor;
        if (req.urgencyLevel == 1) {
            badgeText = (req.urgencyLabel != null && !req.urgencyLabel.isEmpty()) ? "● " + req.urgencyLabel : "● SANGAT URGENT";
            accentColor = colorUrgent;
            softColor = colorUrgentSoft;
        } else if (req.urgencyLevel == 2) {
            badgeText = (req.urgencyLabel != null && !req.urgencyLabel.isEmpty()) ? "● " + req.urgencyLabel : "● URGENT BIASA";
            accentColor = colorAmber;
            softColor = colorAmberSoft;
        } else {
            badgeText = (req.urgencyLabel != null && !req.urgencyLabel.isEmpty()) ? "● " + req.urgencyLabel : "● KEBUTUHAN DARAH BIASA";
            accentColor = colorVerified;
            softColor = colorVerifiedSoft;
        }

        tvPriority.setText(badgeText);
        tvPriority.setBackgroundColor(softColor);
        tvPriority.setTextColor(accentColor);
        card.setCardBackgroundColor(softColor);
        tvBlood.setText(req.bloodType + " · " + req.bagsNeeded + " kantong dibutuhkan");
        tvHospital.setText(req.hospitalName);

        if (tvTimer != null) {
            tvTimer.setTextColor(accentColor);
            if (req.timestamp > 0) {
                long elapsed = (System.currentTimeMillis() - req.timestamp) / 1000;
                tvTimer.setText(String.format(Locale.getDefault(), "%02d:%02d:%02d", elapsed / 3600, (elapsed % 3600) / 60, elapsed % 60));
            } else {
                tvTimer.setVisibility(View.GONE);
            }
        }

        btnAction.setText("Bagikan Broadcast");
        btnAction.setBackgroundColor(accentColor);
        btnAction.setTextColor(getResources().getColor(android.R.color.white, getTheme()));
        btnAction.setOnClickListener(v -> {
            String reqId = (req.id != null && !req.id.isEmpty()) ? req.id : "";
            String deepLinkUrl = "https://doomdoomteam-flame.vercel.app/#/broadcast/" + reqId;
            String shareText = "🚨 [INFO DONOR DARAH DARURAT] 🚨\n"
                    + "Status: " + badgeText.replace("● ", "") + "\n"
                    + "Rumah Sakit: " + req.hospitalName + "\n"
                    + "Golongan Darah: " + req.bloodType + " (" + req.bagsNeeded + " kantong)\n"
                    + (req.message != null && !req.message.trim().isEmpty() ? "Catatan: " + req.message.trim() + "\n" : "")
                    + "\n🔗 Tautan Aplikasi:\n" + deepLinkUrl
                    + "\n\nSegera buka aplikasi Donor Darah Darurat untuk membantu!";
            shareTextIntent(shareText);
        });

        emergencyContainer.addView(view);
    }

    private void addNormalShareCard(String broadcastId, String hospName, String locLabel, List<String> neededBloods) {
        View cardView = LayoutInflater.from(this).inflate(R.layout.item_normal_stock_request, normalContainer, false);

        TextView tvHospName = cardView.findViewById(R.id.tv_normal_hospital_name);
        TextView tvNeeded   = cardView.findViewById(R.id.tv_normal_needed_blood);
        TextView tvLoc      = cardView.findViewById(R.id.tv_normal_location);
        TextView tvDist     = cardView.findViewById(R.id.tv_normal_distance);
        Button btnRoute     = cardView.findViewById(R.id.btn_normal_route);
        Button btnChat      = cardView.findViewById(R.id.btn_normal_chat);

        String joinedBloods = android.text.TextUtils.join(", ", neededBloods);
        tvHospName.setText(hospName);
        tvNeeded.setText("Membutuhkan golongan darah: " + joinedBloods);
        tvLoc.setText("Lokasi: " + locLabel);
        tvDist.setText("● Aktif");

        // Admin hanya membagikan (sembunyikan tombol rute, ubah tombol kedua menjadi Bagikan)
        btnRoute.setVisibility(View.GONE);
        btnChat.setText("Bagikan Info Stok");
        btnChat.setOnClickListener(v -> {
            String bId = (broadcastId != null && !broadcastId.isEmpty()) ? broadcastId : "";
            String deepLinkUrl = "https://doomdoomteam-flame.vercel.app/#/broadcast/" + bId;
            String shareText = "[INFO KEBUTUHAN DONOR DARAH]\n"
                    + "Rumah Sakit: " + hospName + "\n"
                    + "Lokasi: " + locLabel + "\n"
                    + "Golongan Darah Dibutuhkan: " + joinedBloods + "\n"
                    + "\n🔗 Tautan Aplikasi:\n" + deepLinkUrl
                    + "\n\nBantu sebarkan informasi ini kepada pendonor terdekat!";
            shareTextIntent(shareText);
        });

        normalContainer.addView(cardView);
    }

    private void shareTextIntent(String message) {
        Intent sendIntent = new Intent(Intent.ACTION_SEND);
        sendIntent.setType("text/plain");
        sendIntent.putExtra(Intent.EXTRA_TEXT, message);
        startActivity(Intent.createChooser(sendIntent, "Bagikan Broadcast Donor Darah"));
    }
}