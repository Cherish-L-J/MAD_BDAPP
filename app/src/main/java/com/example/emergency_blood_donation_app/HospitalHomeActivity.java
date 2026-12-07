package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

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
import java.util.Map;

public class HospitalHomeActivity extends AppCompatActivity {

    private FirebaseAuth mAuth;
    private DatabaseReference dbRef;
    private TextView tvHospitalName, tvHospitalStatus;
    private LinearLayout activeRequestsContainer;

    private EditText etStockAPlus, etStockAMinus, etStockBPlus, etStockBMinus;
    private EditText etStockABPlus, etStockABMinus, etStockOPlus, etStockOMinus;
    private Switch switchAPlus, switchAMinus, switchBPlus, switchBMinus;
    private Switch switchABPlus, switchABMinus, switchOPlus, switchOMinus;
    private TextView tvWarningAPlus, tvWarningAMinus, tvWarningBPlus, tvWarningBMinus;
    private TextView tvWarningABPlus, tvWarningABMinus, tvWarningOPlus, tvWarningOMinus;

    // Menyimpan rata-rata penggunaan harian per golongan darah dari registrasi RS (default 5 kantong)
    private final Map<String, Integer> avgDailyUsageMap = new HashMap<>();
    private final String[] bloodTypes = {"A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"};

    private String currentHospitalName = "Rumah Sakit";
    private String currentHospitalCity = "Lokasi Rumah Sakit";
    private String currentHospitalUid  = "";
    private double hospitalLat = 0.0;
    private double hospitalLng = 0.0;
    private boolean isBindingInitialStock = false;

    // Listener reference untuk dilepas di onDestroy
    private com.google.firebase.database.ValueEventListener activeRequestsListener;
    private com.google.firebase.database.Query activeRequestsQuery;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_hospital_home);

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance("https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app").getReference();

        for (String bt : bloodTypes) avgDailyUsageMap.put(bt, 5);

        tvHospitalName = findViewById(R.id.tv_hospital_name);
        tvHospitalStatus = findViewById(R.id.tv_hospital_status);
        activeRequestsContainer = findViewById(R.id.active_requests_container);
        Button btnCreateEmergency = findViewById(R.id.btn_create_emergency);
        Button btnScanDonorQr = findViewById(R.id.btn_scan_donor_qr);
        Button btnUpdateStock = findViewById(R.id.btn_update_stock);

        initStockComponents();

        if (DemoSessionManager.isDemoMode()) {
            currentHospitalUid  = DemoSessionManager.DEMO_HOSPITAL_UID;
            currentHospitalName = DemoSessionManager.DEMO_HOSPITAL_NAME;
            tvHospitalName.setText("Halo, " + currentHospitalName + " (Demo)");
            tvHospitalStatus.setText("Mode Demo • Terverifikasi");
        } else if (mAuth.getCurrentUser() != null) {
            currentHospitalUid = mAuth.getCurrentUser().getUid();
            dbRef.child("Users").child(currentHospitalUid).addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    if (snapshot.exists()) {
                        String name = snapshot.child("name").getValue(String.class);
                        String city = snapshot.child("addressCity").getValue(String.class);
                        String district = snapshot.child("addressDistrict").getValue(String.class);
                        String isVerified = snapshot.child("isVerified").getValue(String.class);
                        Double lat = snapshot.child("lat").getValue(Double.class);
                        Double lng = snapshot.child("lng").getValue(Double.class);

                        if (lat != null) hospitalLat = lat;
                        if (lng != null) hospitalLng = lng;
                        if (name != null && !name.isEmpty()) currentHospitalName = name;

                        if (district != null && !district.isEmpty() && city != null && !city.isEmpty()) {
                            currentHospitalCity = district + ", " + city;
                        } else if (city != null && !city.isEmpty()) {
                            currentHospitalCity = city;
                        }

                        tvHospitalName.setText("Halo, " + currentHospitalName);
                        String statusVerif = (isVerified != null && isVerified.equals("true")) ? "Terverifikasi" : "Menunggu Verifikasi";
                        tvHospitalStatus.setText(currentHospitalCity + " • " + statusVerif);

                        // Baca rata-rata penggunaan harian per golongan darah dari registrasi
                        DataSnapshot avgSnap = snapshot.child("avgDailyUsage");
                        for (String bt : bloodTypes) {
                            Object raw = avgSnap.child(bt).getValue();
                            int parsed = parsePositiveInt(raw, 5);
                            avgDailyUsageMap.put(bt, parsed);
                        }

                        loadStockAndSetupListeners(snapshot);
                        loadActiveRequests();
                    }
                }
                @Override public void onCancelled(@NonNull DatabaseError error) {}
            });
        }

        currentHospitalUid = mAuth.getCurrentUser().getUid();
        dbRef.child("Users").child(currentHospitalUid).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (snapshot.exists()) {
                    String name = snapshot.child("name").getValue(String.class);
                    String city = snapshot.child("addressCity").getValue(String.class);
                    String isVerified = snapshot.child("isVerified").getValue(String.class);

                    if (name != null && !name.isEmpty()) currentHospitalName = name;
                    tvHospitalName.setText("Halo, " + currentHospitalName);
                    String statusVerif = (isVerified != null && isVerified.equals("true")) ? "Terverifikasi" : "Menunggu Verifikasi";
                    tvHospitalStatus.setText((city != null ? city : "Lokasi belum diatur") + " • " + statusVerif);

                    loadStockAndSetupListeners(snapshot);
                    loadActiveRequests();
                }
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        });

        btnCreateEmergency.setOnClickListener(v -> {
            startActivity(new Intent(HospitalHomeActivity.this, CreateRequestActivity.class));
        });

        btnScanDonorQr.setOnClickListener(v -> {
            startActivity(new Intent(HospitalHomeActivity.this, ScanDonorActivity.class));
        });

        btnUpdateStock.setOnClickListener(v -> {
            if (!currentHospitalUid.isEmpty()) {
                saveStock(currentHospitalUid);
            }
        });

        BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation_hospital);
        bottomNav.setSelectedItemId(R.id.nav_home);
        bottomNav.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_home) {
                return true;
            } else if (itemId == R.id.nav_map) {
                startActivity(new Intent(HospitalHomeActivity.this, HospitalActivity.class));
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                return true;
            } else if (itemId == R.id.nav_chat) {
                startActivity(new Intent(HospitalHomeActivity.this, ChatListActivity.class));
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                return true;
            } else if (itemId == R.id.nav_profile) {
                startActivity(new Intent(HospitalHomeActivity.this, ProfileActivity.class));
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                return true;
            }
            return false;
        });
    }

    private int parsePositiveInt(Object val, int fallback) {
        if (val == null) return fallback;
        try {
            int n = Integer.parseInt(String.valueOf(val).trim());
            return n > 0 ? n : fallback;
        } catch (Exception e) {
            return fallback;
        }
    }

    private void initStockComponents() {
        etStockAPlus = findViewById(R.id.et_stock_a_plus);
        etStockAMinus = findViewById(R.id.et_stock_a_minus);
        etStockBPlus = findViewById(R.id.et_stock_b_plus);
        etStockBMinus = findViewById(R.id.et_stock_b_minus);
        etStockABPlus = findViewById(R.id.et_stock_ab_plus);
        etStockABMinus = findViewById(R.id.et_stock_ab_minus);
        etStockOPlus = findViewById(R.id.et_stock_o_plus);
        etStockOMinus = findViewById(R.id.et_stock_o_minus);

        switchAPlus = findViewById(R.id.switch_a_plus);
        switchAMinus = findViewById(R.id.switch_a_minus);
        switchBPlus = findViewById(R.id.switch_b_plus);
        switchBMinus = findViewById(R.id.switch_b_minus);
        switchABPlus = findViewById(R.id.switch_ab_plus);
        switchABMinus = findViewById(R.id.switch_ab_minus);
        switchOPlus = findViewById(R.id.switch_o_plus);
        switchOMinus = findViewById(R.id.switch_o_minus);

        tvWarningAPlus = findViewById(R.id.tv_warning_a_plus);
        tvWarningAMinus = findViewById(R.id.tv_warning_a_minus);
        tvWarningBPlus = findViewById(R.id.tv_warning_b_plus);
        tvWarningBMinus = findViewById(R.id.tv_warning_b_minus);
        tvWarningABPlus = findViewById(R.id.tv_warning_ab_plus);
        tvWarningABMinus = findViewById(R.id.tv_warning_ab_minus);
        tvWarningOPlus = findViewById(R.id.tv_warning_o_plus);
        tvWarningOMinus = findViewById(R.id.tv_warning_o_minus);
    }

    private void loadStockAndSetupListeners(DataSnapshot snapshot) {
        isBindingInitialStock = true;
        if (snapshot.hasChild("stock")) {
            DataSnapshot stock = snapshot.child("stock");
            etStockAPlus.setText(stock.child("A+").getValue(String.class));
            etStockAMinus.setText(stock.child("A-").getValue(String.class));
            etStockBPlus.setText(stock.child("B+").getValue(String.class));
            etStockBMinus.setText(stock.child("B-").getValue(String.class));
            etStockABPlus.setText(stock.child("AB+").getValue(String.class));
            etStockABMinus.setText(stock.child("AB-").getValue(String.class));
            etStockOPlus.setText(stock.child("O+").getValue(String.class));
            etStockOMinus.setText(stock.child("O-").getValue(String.class));
        }

        DataSnapshot status = snapshot.child("stock_status");
        applySavedOrEvaluatedState(etStockAPlus, switchAPlus, tvWarningAPlus, "A+", status.child("A+").getValue(Boolean.class));
        applySavedOrEvaluatedState(etStockAMinus, switchAMinus, tvWarningAMinus, "A-", status.child("A-").getValue(Boolean.class));
        applySavedOrEvaluatedState(etStockBPlus, switchBPlus, tvWarningBPlus, "B+", status.child("B+").getValue(Boolean.class));
        applySavedOrEvaluatedState(etStockBMinus, switchBMinus, tvWarningBMinus, "B-", status.child("B-").getValue(Boolean.class));
        applySavedOrEvaluatedState(etStockABPlus, switchABPlus, tvWarningABPlus, "AB+", status.child("AB+").getValue(Boolean.class));
        applySavedOrEvaluatedState(etStockABMinus, switchABMinus, tvWarningABMinus, "AB-", status.child("AB-").getValue(Boolean.class));
        applySavedOrEvaluatedState(etStockOPlus, switchOPlus, tvWarningOPlus, "O+", status.child("O+").getValue(Boolean.class));
        applySavedOrEvaluatedState(etStockOMinus, switchOMinus, tvWarningOMinus, "O-", status.child("O-").getValue(Boolean.class));
        isBindingInitialStock = false;

        setupStockListener(etStockAPlus, switchAPlus, tvWarningAPlus, "A+");
        setupStockListener(etStockAMinus, switchAMinus, tvWarningAMinus, "A-");
        setupStockListener(etStockBPlus, switchBPlus, tvWarningBPlus, "B+");
        setupStockListener(etStockBMinus, switchBMinus, tvWarningBMinus, "B-");
        setupStockListener(etStockABPlus, switchABPlus, tvWarningABPlus, "AB+");
        setupStockListener(etStockABMinus, switchABMinus, tvWarningABMinus, "AB-");
        setupStockListener(etStockOPlus, switchOPlus, tvWarningOPlus, "O+");
        setupStockListener(etStockOMinus, switchOMinus, tvWarningOMinus, "O-");
    }

    private void applySavedOrEvaluatedState(EditText etStock, Switch toggle, TextView tvWarning, String bloodType, Boolean savedToggle) {
        String raw = etStock.getText().toString().trim();
        int minUsage = avgDailyUsageMap.getOrDefault(bloodType, 5);
        int maxStock = minUsage * 6;

        if (raw.isEmpty()) {
            toggle.setEnabled(true);
            toggle.setChecked(savedToggle != null ? savedToggle : false);
            tvWarning.setVisibility(View.GONE);
            return;
        }

        int currentStock = parsePositiveIntOrZero(raw);
        if (currentStock > maxStock) {
            toggle.setChecked(false);
            toggle.setEnabled(false);
            tvWarning.setVisibility(View.VISIBLE);
            tvWarning.setTextColor(Color.parseColor("#D32F2F"));
            tvWarning.setText("Stok melebihi batas bank darah (maks. " + maxStock + " kantong). Penerimaan ditutup.");
        } else if (currentStock < minUsage) {
            toggle.setEnabled(true);
            toggle.setChecked(savedToggle != null ? savedToggle : true);
            tvWarning.setVisibility(View.VISIBLE);
            tvWarning.setTextColor(Color.parseColor("#D32F2F"));
            tvWarning.setText("Stok di bawah rata-rata penggunaan harian (min. " + minUsage + " kantong). Butuh donor!");
        } else {
            toggle.setEnabled(true);
            toggle.setChecked(savedToggle != null ? savedToggle : false);
            tvWarning.setVisibility(View.VISIBLE);
            tvWarning.setTextColor(Color.parseColor("#2E7D32"));
            tvWarning.setText("Stok mencukupi rata-rata harian (" + minUsage + "–" + maxStock + " kantong).");
        }
    }

    private int parsePositiveIntOrZero(String s) {
        try {
            return Math.max(0, Integer.parseInt(s.trim()));
        } catch (Exception e) {
            return 0;
        }
    }

    private void setupStockListener(EditText etStock, Switch toggle, TextView tvWarning, String bloodType) {
        etStock.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (isBindingInitialStock) return;
                String stockStr = s.toString().trim();
                if (stockStr.isEmpty()) {
                    tvWarning.setVisibility(View.GONE);
                    toggle.setEnabled(true);
                    return;
                }

                int currentStock = parsePositiveIntOrZero(stockStr);
                int minUsage = avgDailyUsageMap.getOrDefault(bloodType, 5);
                int maxStock = minUsage * 6;

                if (currentStock > maxStock) {
                    // Melebihi batas atas (6x penggunaan harian) -> mati & terkunci
                    toggle.setChecked(false);
                    toggle.setEnabled(false);
                    tvWarning.setVisibility(View.VISIBLE);
                    tvWarning.setTextColor(Color.parseColor("#D32F2F"));
                    tvWarning.setText("Stok melebihi batas bank darah (maks. " + maxStock + " kantong). Tidak bisa menerima donor.");
                } else if (currentStock < minUsage) {
                    // Di bawah batas bawah (< penggunaan 24 jam) -> otomatis menyala
                    toggle.setEnabled(true);
                    toggle.setChecked(true);
                    tvWarning.setVisibility(View.VISIBLE);
                    tvWarning.setTextColor(Color.parseColor("#D32F2F"));
                    tvWarning.setText("Stok di bawah rata-rata penggunaan harian (min. " + minUsage + " kantong). Butuh donor!");
                } else {
                    // Aman (di antara batas bawah dan batas atas) -> otomatis mati, tetapi RS tetap bisa menyalakan manual
                    toggle.setEnabled(true);
                    toggle.setChecked(false);
                    tvWarning.setVisibility(View.VISIBLE);
                    tvWarning.setTextColor(Color.parseColor("#2E7D32"));
                    tvWarning.setText("Stok mencukupi rata-rata harian (" + minUsage + "–" + maxStock + " kantong).");
                }
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        toggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isBindingInitialStock) return;
            saveToggleState(bloodType, isChecked);
            if (!currentHospitalUid.isEmpty()) {
                checkAndCreateNormalBroadcast(currentHospitalUid);
            }
        });
    }

    private void saveToggleState(String bloodType, boolean isChecked) {
        if (mAuth.getCurrentUser() == null) return;
        String userId = mAuth.getCurrentUser().getUid();
        dbRef.child("Users").child(userId).child("stock_status").child(bloodType).setValue(isChecked);
    }

    private void saveStock(String userId) {
        Map<String, Object> stockMap = new HashMap<>();
        stockMap.put("A+", etStockAPlus.getText().toString().trim());
        stockMap.put("A-", etStockAMinus.getText().toString().trim());
        stockMap.put("B+", etStockBPlus.getText().toString().trim());
        stockMap.put("B-", etStockBMinus.getText().toString().trim());
        stockMap.put("AB+", etStockABPlus.getText().toString().trim());
        stockMap.put("AB-", etStockABMinus.getText().toString().trim());
        stockMap.put("O+", etStockOPlus.getText().toString().trim());
        stockMap.put("O-", etStockOMinus.getText().toString().trim());

        dbRef.child("Users").child(userId).child("stock").setValue(stockMap)
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(this, "Stok darah & kebutuhan donor diperbarui", Toast.LENGTH_SHORT).show();
                    checkAndCreateNormalBroadcast(userId);
                })
                .addOnFailureListener(e -> Toast.makeText(this, "Gagal: " + e.getMessage(), Toast.LENGTH_SHORT).show());
    }

    private void checkAndCreateNormalBroadcast(String hospitalId) {
        Map<String, Boolean> statusMap = new HashMap<>();
        statusMap.put("A+", switchAPlus.isChecked());
        statusMap.put("A-", switchAMinus.isChecked());
        statusMap.put("B+", switchBPlus.isChecked());
        statusMap.put("B-", switchBMinus.isChecked());
        statusMap.put("AB+", switchABPlus.isChecked());
        statusMap.put("AB-", switchABMinus.isChecked());
        statusMap.put("O+", switchOPlus.isChecked());
        statusMap.put("O-", switchOMinus.isChecked());

        boolean anyNeeded = false;
        for (Boolean b : statusMap.values()) {
            if (Boolean.TRUE.equals(b)) {
                anyNeeded = true;
                break;
            }
        }

        if (!anyNeeded) {
            dbRef.child("normal_broadcasts").child(hospitalId).removeValue();
            return;
        }

        Map<String, Object> broadcastData = new HashMap<>();
        broadcastData.put("hospitalId", hospitalId);
        broadcastData.put("hospitalName", currentHospitalName);
        broadcastData.put("locationLabel", currentHospitalCity);
        broadcastData.put("lat", hospitalLat);
        broadcastData.put("lng", hospitalLng);
        broadcastData.put("timestamp", System.currentTimeMillis());
        broadcastData.put("status", "ACTIVE");
        broadcastData.put("needs", statusMap);

        dbRef.child("normal_broadcasts").child(hospitalId).setValue(broadcastData);
    }

    private void loadActiveRequests() {
        if (currentHospitalUid == null || currentHospitalUid.isEmpty()) return;
        if (activeRequestsQuery != null && activeRequestsListener != null) {
            activeRequestsQuery.removeEventListener(activeRequestsListener);
        }
        activeRequestsQuery = dbRef.child("emergency_requests").orderByChild("hospitalId").equalTo(currentHospitalUid);
        activeRequestsListener = new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        activeRequestsContainer.removeAllViews();
                        java.util.List<DataSnapshot> activeSnapshots = new java.util.ArrayList<>();

                        for (DataSnapshot child : snapshot.getChildren()) {
                            String status = child.child("status").getValue(String.class);
                            if ("ACTIVE".equals(status) && child.getKey() != null) {
                                activeSnapshots.add(child);
                            }
                        }

                        java.util.Collections.sort(activeSnapshots, (a, b) -> {
                            int lvlA = getUrgencyLevelFromSnapshot(a);
                            int lvlB = getUrgencyLevelFromSnapshot(b);
                            if (lvlA != lvlB) return Integer.compare(lvlA, lvlB);
                            Long tsA = a.child("timestamp").getValue(Long.class);
                            Long tsB = b.child("timestamp").getValue(Long.class);
                            return Long.compare(tsB != null ? tsB : 0L, tsA != null ? tsA : 0L);
                        });

                        for (DataSnapshot child : activeSnapshots) {
                            String reqId     = child.getKey();
                            String bloodType = child.child("bloodType").getValue(String.class);
                            Long   bags      = child.child("bagsNeeded").getValue(Long.class);
                            int    urgLevel  = getUrgencyLevelFromSnapshot(child);

                            View view = LayoutInflater.from(HospitalHomeActivity.this)
                                    .inflate(R.layout.item_hospital_request, activeRequestsContainer, false);

                            com.google.android.material.card.MaterialCardView card =
                                    view.findViewById(R.id.card_hospital_request);
                            TextView tvTitle  = view.findViewById(R.id.tv_req_urgency_title);
                            TextView tvStatus = view.findViewById(R.id.tv_req_status);
                            TextView tvId     = view.findViewById(R.id.tv_req_id);
                            TextView tvBlood  = view.findViewById(R.id.tv_req_blood);
                            Button   btnDetail = view.findViewById(R.id.btn_req_action);

                            int cardColor;
                            String headerText;
                            if (urgLevel == 1) {
                                cardColor  = getResources().getColor(R.color.urgent, getTheme());
                                headerText = "🔴 SANGAT URGENT";
                            } else if (urgLevel == 2) {
                                cardColor  = getResources().getColor(R.color.amber, getTheme());
                                headerText = "🟡 URGENT BIASA";
                            } else {
                                cardColor  = getResources().getColor(R.color.verified, getTheme());
                                headerText = "🟢 KEBUTUHAN DARAH BIASA";
                            }

                            card.setCardBackgroundColor(cardColor);
                            tvTitle.setText(headerText);
                            tvStatus.setTextColor(cardColor);
                            btnDetail.setTextColor(cardColor);

                            tvId.setText("ID: " + reqId);
                            tvBlood.setText("Butuh Darah " + bloodType + " (" + (bags != null ? bags : 1) + " Kantong)");

                            btnDetail.setOnClickListener(v -> {
                                Intent intent = new Intent(HospitalHomeActivity.this, DonorApplicantsActivity.class);
                                intent.putExtra("BROADCAST_ID", reqId);
                                startActivity(intent);
                            });

                            activeRequestsContainer.addView(view);
                        }

                        if (activeSnapshots.isEmpty()) {
                            TextView empty = new TextView(HospitalHomeActivity.this);
                            empty.setText("Tidak ada permintaan aktif.");
                            empty.setPadding(0, 16, 0, 16);
                            activeRequestsContainer.addView(empty);
                        }
                    }
                    @Override public void onCancelled(@NonNull DatabaseError error) {}
                };
        activeRequestsQuery.addValueEventListener(activeRequestsListener);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (activeRequestsQuery != null && activeRequestsListener != null) {
            activeRequestsQuery.removeEventListener(activeRequestsListener);
        }
    }

    private int getUrgencyLevelFromSnapshot(DataSnapshot child) {
        Long urgLvl = child.child("urgencyLevel").getValue(Long.class);
        if (urgLvl != null) return urgLvl.intValue();
        // Fallback untuk request lama: hanya anggap HIGH jika isEmergency benar-benar true,
        // bukan saat field-nya tidak ada (null)
        Boolean isEmerg = child.child("isEmergency").getValue(Boolean.class);
        return Boolean.TRUE.equals(isEmerg) ? 1 : 3;
    }
}