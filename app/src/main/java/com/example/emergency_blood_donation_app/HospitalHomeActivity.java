package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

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
import java.util.List;
import java.util.Locale;

public class HospitalHomeActivity extends AppCompatActivity {

    private FirebaseAuth mAuth;
    private DatabaseReference dbRef;

    private TextView tvHospitalName, tvHospitalStatus;
    private TextView tvTileActiveCount, tvTileDonorOnway;
    private LinearLayout activeRequestsContainer;

    // Handler untuk update timer setiap detik
    private final Handler timerHandler = new Handler(Looper.getMainLooper());
    private Runnable timerRunnable;

    // Simpan data request aktif agar timer bisa update tanpa reload Firebase
    private final List<RequestCard> activeCards = new ArrayList<>();

    private static class RequestCard {
        long timestamp;
        TextView tvTimer;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_hospital_home);

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance(
                "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app")
                .getReference();

        tvHospitalName    = findViewById(R.id.tv_hospital_name);
        tvHospitalStatus  = findViewById(R.id.tv_hospital_status);
        tvTileActiveCount = findViewById(R.id.tv_tile_active_count);
        tvTileDonorOnway  = findViewById(R.id.tv_tile_donor_onway);
        activeRequestsContainer = findViewById(R.id.active_requests_container);

        // Guard null session
        if (mAuth.getCurrentUser() == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        String userId = mAuth.getCurrentUser().getUid();

        // Load nama & status RS dari Firebase
        dbRef.child("Users").child(userId)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (!snapshot.exists()) return;
                        String name       = snapshot.child("name").getValue(String.class);
                        String city       = snapshot.child("addressCity").getValue(String.class);
                        String isVerified = snapshot.child("isVerified").getValue(String.class);

                        tvHospitalName.setText(name != null ? name : "Rumah Sakit");

                        String verif = (isVerified != null && isVerified.equals("true"))
                                ? "Terverifikasi" : "Unit Transfusi";
                        tvHospitalStatus.setText(
                                (city != null && !city.isEmpty() ? city : "RS") + " · " + verif);
                    }
                    @Override public void onCancelled(@NonNull DatabaseError e) {}
                });

        // Tombol Buat Permintaan Darurat
        findViewById(R.id.btn_create_emergency).setOnClickListener(v ->
                startActivity(new Intent(this, CreateRequestActivity.class)));

        // Tombol Scan Tiket Pendonor
        findViewById(R.id.btn_scan_donor).setOnClickListener(v ->
                startActivity(new Intent(this, ScanDonorActivity.class)));

        // Load permintaan aktif secara realtime
        loadActiveRequests(userId);

        // Bottom Navigation RS
        BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation_hospital);
        bottomNav.setSelectedItemId(R.id.nav_home);
        bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_home) {
                return true;
            } else if (id == R.id.nav_requests) {
                startActivity(new Intent(this, HospitalActivity.class));
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                return true;
            } else if (id == R.id.nav_history) {
                startActivity(new Intent(this, HistoryActivity.class));
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                return true;
            } else if (id == R.id.nav_chain) {
                startActivity(new Intent(this, ChatListActivity.class));
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                return true;
            }
            return false;
        });
    }

    private void loadActiveRequests(String hospitalId) {
        dbRef.child("emergency_requests")
                .orderByChild("hospitalId")
                .equalTo(hospitalId)
                .addValueEventListener(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        activeRequestsContainer.removeAllViews();
                        activeCards.clear();
                        stopTimers();

                        int activeCount  = 0;
                        int donorOnWay   = 0;

                        for (DataSnapshot child : snapshot.getChildren()) {
                            String status = child.child("status").getValue(String.class);
                            if (!"ACTIVE".equals(status)) continue;

                            activeCount++;

                            String bloodType = child.child("bloodType").getValue(String.class);
                            Long   bags      = child.child("bagsNeeded").getValue(Long.class);
                            Long   ts        = child.child("timestamp").getValue(Long.class);
                            Long   onWay     = child.child("donorOnWayCount").getValue(Long.class);
                            Long   matched   = child.child("matchedDonorCount").getValue(Long.class);

                            if (onWay != null) donorOnWay += onWay.intValue();

                            long bagsVal    = bags  != null ? bags  : 1;
                            long tsVal      = ts    != null ? ts    : 0;
                            long onWayVal   = onWay != null ? onWay : 0;
                            long matchedVal = matched != null ? matched : 0;

                            addRequestCard(bloodType, bagsVal, tsVal, onWayVal, matchedVal);
                        }

                        // Aggragate dari ticket yang statusnya "confirmed" (pendonor menyetujui)
                        // Untuk sementara, counter diambil dari field donorOnWayCount di request
                        tvTileActiveCount.setText(String.valueOf(activeCount));
                        tvTileDonorOnway.setText(String.valueOf(donorOnWay));

                        if (activeCount == 0) {
                            TextView empty = new TextView(HospitalHomeActivity.this);
                            empty.setText("Belum ada permintaan darurat aktif.");
                            empty.setTextColor(getResources().getColor(R.color.ink_soft, getTheme()));
                            empty.setPadding(0, 24, 0, 0);
                            activeRequestsContainer.addView(empty);
                        }

                        // Mulai timer untuk semua kartu
                        startTimers();
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {}
                });
    }

    private void addRequestCard(String bloodType, long bags, long timestamp,
                                long onWay, long matched) {
        View view = LayoutInflater.from(this).inflate(
                R.layout.item_hospital_request, activeRequestsContainer, false);

        com.google.android.material.card.MaterialCardView card =
                view.findViewById(R.id.card_hosp_request);
        TextView tvBadge       = view.findViewById(R.id.tv_hosp_req_badge);
        TextView tvTimer       = view.findViewById(R.id.tv_hosp_req_timer);
        TextView tvBlood       = view.findViewById(R.id.tv_hosp_req_blood);
        TextView tvBags        = view.findViewById(R.id.tv_hosp_req_bags);
        TextView tvStatusBadge = view.findViewById(R.id.tv_hosp_req_status_badge);
        TextView tvDonors      = view.findViewById(R.id.tv_hosp_req_donors);

        int colorUrgent     = getResources().getColor(R.color.urgent,       getTheme());
        int colorUrgentSoft = getResources().getColor(R.color.urgent_soft,  getTheme());
        int colorAmber      = getResources().getColor(R.color.amber,        getTheme());
        int colorAmberSoft  = getResources().getColor(R.color.amber_soft,   getTheme());
        int colorVerified   = getResources().getColor(R.color.verified,     getTheme());
        int colorVerifSoft  = getResources().getColor(R.color.verified_soft,getTheme());
        int colorChain      = getResources().getColor(R.color.chain,        getTheme());
        int colorChainSoft  = getResources().getColor(R.color.chain_soft,   getTheme());

        // Warna kartu & badge berdasarkan jumlah kantong
        if (bags >= 3) {
            card.setCardBackgroundColor(colorUrgentSoft);
            tvBadge.setText("● SANGAT MENDESAK");
            tvBadge.setTextColor(colorUrgent);
            tvBadge.setBackgroundColor(colorUrgentSoft);
            tvTimer.setTextColor(colorUrgent);
        } else {
            card.setCardBackgroundColor(colorAmberSoft);
            tvBadge.setText("● SEDANG");
            tvBadge.setTextColor(colorAmber);
            tvBadge.setBackgroundColor(colorAmberSoft);
            tvTimer.setTextColor(colorAmber);
        }

        tvBlood.setText(bloodType != null ? bloodType : "?");
        tvBags.setText(bags + " kantong darah");

        // Status pendonor
        if (onWay > 0) {
            tvStatusBadge.setText("Pendonor dikonfirmasi");
            tvStatusBadge.setTextColor(colorVerified);
            tvStatusBadge.setBackgroundColor(colorVerifSoft);
            tvDonors.setText(onWay + " menuju RS");
            tvDonors.setTextColor(colorVerified);
        } else if (matched > 0) {
            tvStatusBadge.setText("Menunggu respons");
            tvStatusBadge.setTextColor(colorAmber);
            tvStatusBadge.setBackgroundColor(colorAmberSoft);
            tvDonors.setText(matched + " cocok");
            tvDonors.setTextColor(getResources().getColor(R.color.ink_soft, getTheme()));
        } else {
            tvStatusBadge.setText("Mencari pendonor…");
            tvStatusBadge.setTextColor(colorChain);
            tvStatusBadge.setBackgroundColor(colorChainSoft);
            tvDonors.setVisibility(View.GONE);
        }

        // Simpan ke list untuk update timer
        RequestCard rc = new RequestCard();
        rc.timestamp = timestamp;
        rc.tvTimer   = tvTimer;
        activeCards.add(rc);

        // Set timer awal
        updateTimer(rc);

        activeRequestsContainer.addView(view);
    }

    private void updateTimer(RequestCard rc) {
        if (rc.timestamp <= 0) {
            rc.tvTimer.setVisibility(View.GONE);
            return;
        }
        long elapsed = (System.currentTimeMillis() - rc.timestamp) / 1000;
        long h = elapsed / 3600;
        long m = (elapsed % 3600) / 60;
        long s = elapsed % 60;
        rc.tvTimer.setText(String.format(Locale.getDefault(), "%02d:%02d:%02d", h, m, s));
    }

    private void startTimers() {
        timerRunnable = new Runnable() {
            @Override
            public void run() {
                for (RequestCard rc : activeCards) {
                    updateTimer(rc);
                }
                timerHandler.postDelayed(this, 1000);
            }
        };
        timerHandler.postDelayed(timerRunnable, 1000);
    }

    private void stopTimers() {
        if (timerRunnable != null) {
            timerHandler.removeCallbacks(timerRunnable);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopTimers();
    }
}
