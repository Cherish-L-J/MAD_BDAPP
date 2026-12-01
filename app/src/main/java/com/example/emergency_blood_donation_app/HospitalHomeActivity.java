package com.example.emergency_blood_donation_app;

import android.content.Intent;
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

import java.util.HashMap;
import java.util.Map;

public class HospitalHomeActivity extends AppCompatActivity {

    private FirebaseAuth mAuth;
    private DatabaseReference dbRef;
    private TextView tvHospitalName, tvHospitalStatus;
    private LinearLayout activeRequestsContainer;

    // Komponen Stok Darah
    private EditText etStockAPlus, etStockAMinus, etStockBPlus, etStockBMinus;
    private EditText etStockABPlus, etStockABMinus, etStockOPlus, etStockOMinus;
    private Switch switchAPlus, switchAMinus, switchBPlus, switchBMinus;
    private Switch switchABPlus, switchABMinus, switchOPlus, switchOMinus;
    private TextView tvWarningAPlus, tvWarningAMinus, tvWarningBPlus, tvWarningBMinus;
    private TextView tvWarningABPlus, tvWarningABMinus, tvWarningOPlus, tvWarningOMinus;

    private int avgUsage = 5;
    private int maxStock = avgUsage * 6;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_hospital_home);

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance("https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app").getReference();

        tvHospitalName = findViewById(R.id.tv_hospital_name);
        tvHospitalStatus = findViewById(R.id.tv_hospital_status);
        activeRequestsContainer = findViewById(R.id.active_requests_container);
        Button btnCreateEmergency = findViewById(R.id.btn_create_emergency);
        Button btnUpdateStock = findViewById(R.id.btn_update_stock);

        initStockComponents();

        // null-check: redirect ke login jika sesi expired
        if (mAuth.getCurrentUser() == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        final String userId = mAuth.getCurrentUser().getUid();
        dbRef.child("Users").child(userId).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (snapshot.exists()) {
                    String name = snapshot.child("name").getValue(String.class);
                    String city = snapshot.child("addressCity").getValue(String.class);
                    String isVerified = snapshot.child("isVerified").getValue(String.class);

                    tvHospitalName.setText("Halo, " + (name != null ? name : "Rumah Sakit"));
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

        btnUpdateStock.setOnClickListener(v -> {
            saveStock(userId);
        });

        BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation_hospital);
        bottomNav.setSelectedItemId(R.id.nav_home);
        bottomNav.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_home) {
                return true;
            } else if (itemId == R.id.nav_requests) {
                // Permintaan → Peta cari pendonor
                startActivity(new Intent(HospitalHomeActivity.this, HospitalActivity.class));
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                return true;
            } else if (itemId == R.id.nav_history) {
                // Riwayat
                startActivity(new Intent(HospitalHomeActivity.this, HistoryActivity.class));
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                return true;
            } else if (itemId == R.id.nav_chain) {
                // Rantai → Chat/Scan
                startActivity(new Intent(HospitalHomeActivity.this, ChatListActivity.class));
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                return true;
            }
            return false;
        });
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

        if (snapshot.hasChild("stock_status")) {
            DataSnapshot status = snapshot.child("stock_status");
            switchAPlus.setChecked(status.child("A+").getValue(Boolean.class) != null ? status.child("A+").getValue(Boolean.class) : true);
            switchAMinus.setChecked(status.child("A-").getValue(Boolean.class) != null ? status.child("A-").getValue(Boolean.class) : true);
            switchBPlus.setChecked(status.child("B+").getValue(Boolean.class) != null ? status.child("B+").getValue(Boolean.class) : true);
            switchBMinus.setChecked(status.child("B-").getValue(Boolean.class) != null ? status.child("B-").getValue(Boolean.class) : true);
            switchABPlus.setChecked(status.child("AB+").getValue(Boolean.class) != null ? status.child("AB+").getValue(Boolean.class) : true);
            switchABMinus.setChecked(status.child("AB-").getValue(Boolean.class) != null ? status.child("AB-").getValue(Boolean.class) : true);
            switchOPlus.setChecked(status.child("O+").getValue(Boolean.class) != null ? status.child("O+").getValue(Boolean.class) : true);
            switchOMinus.setChecked(status.child("O-").getValue(Boolean.class) != null ? status.child("O-").getValue(Boolean.class) : true);
        }

        setupStockListener(etStockAPlus, switchAPlus, tvWarningAPlus, "A+");
        setupStockListener(etStockAMinus, switchAMinus, tvWarningAMinus, "A-");
        setupStockListener(etStockBPlus, switchBPlus, tvWarningBPlus, "B+");
        setupStockListener(etStockBMinus, switchBMinus, tvWarningBMinus, "B-");
        setupStockListener(etStockABPlus, switchABPlus, tvWarningABPlus, "AB+");
        setupStockListener(etStockABMinus, switchABMinus, tvWarningABMinus, "AB-");
        setupStockListener(etStockOPlus, switchOPlus, tvWarningOPlus, "O+");
        setupStockListener(etStockOMinus, switchOMinus, tvWarningOMinus, "O-");
    }

    private void setupStockListener(EditText etStock, Switch toggle, TextView tvWarning, String bloodType) {
        etStock.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                String stockStr = s.toString();
                if (stockStr.isEmpty()) return;

                int currentStock = Integer.parseInt(stockStr);

                if (currentStock >= maxStock) {
                    toggle.setChecked(false);
                    toggle.setEnabled(false);
                    tvWarning.setVisibility(View.VISIBLE);
                    tvWarning.setText("Stok melebihi batas maksimal. Tidak bisa menerima donor.");
                } else if (currentStock < avgUsage) {
                    toggle.setChecked(true); // OTOMATIS ON JIKA DI BAWAH RATA-RATA
                    toggle.setEnabled(true);
                    tvWarning.setVisibility(View.VISIBLE);
                    tvWarning.setText("Stok di bawah rata-rata harian. Segera minta donor!");
                } else {
                    toggle.setEnabled(true);
                    tvWarning.setVisibility(View.GONE);
                }
                saveToggleState(bloodType, toggle.isChecked());
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        toggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
            saveToggleState(bloodType, isChecked);
        });
    }

    private void saveToggleState(String bloodType, boolean isChecked) {
        if (mAuth.getCurrentUser() == null) return;
        String userId = mAuth.getCurrentUser().getUid();
        dbRef.child("Users").child(userId).child("stock_status").child(bloodType).setValue(isChecked);
    }

    private void saveStock(String userId) {
        Map<String, Object> stockMap = new HashMap<>();
        stockMap.put("A+", etStockAPlus.getText().toString());
        stockMap.put("A-", etStockAMinus.getText().toString());
        stockMap.put("B+", etStockBPlus.getText().toString());
        stockMap.put("B-", etStockBMinus.getText().toString());
        stockMap.put("AB+", etStockABPlus.getText().toString());
        stockMap.put("AB-", etStockABMinus.getText().toString());
        stockMap.put("O+", etStockOPlus.getText().toString());
        stockMap.put("O-", etStockOMinus.getText().toString());

        dbRef.child("Users").child(userId).child("stock").setValue(stockMap)
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(this, "Stok darah berhasil diperbarui", Toast.LENGTH_SHORT).show();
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

        Map<String, Object> broadcastData = new HashMap<>();
        broadcastData.put("hospitalId", hospitalId);
        broadcastData.put("timestamp", System.currentTimeMillis());
        broadcastData.put("status", "ACTIVE");
        broadcastData.put("needs", statusMap);

        dbRef.child("normal_broadcasts").child(hospitalId).setValue(broadcastData);
    }

    private void loadActiveRequests() {
        if (mAuth.getCurrentUser() == null) return;
        dbRef.child("emergency_requests").orderByChild("hospitalId").equalTo(mAuth.getCurrentUser().getUid())
                .addValueEventListener(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        activeRequestsContainer.removeAllViews();
                        int activeCount = 0;

                        for (DataSnapshot child : snapshot.getChildren()) {
                            String status = child.child("status").getValue(String.class);
                            if ("ACTIVE".equals(status)) {
                                activeCount++;
                                String reqId = child.getKey();
                                String bloodType = child.child("bloodType").getValue(String.class);
                                Long bags = child.child("bagsNeeded").getValue(Long.class);

                                View view = LayoutInflater.from(HospitalHomeActivity.this).inflate(R.layout.item_hospital_request, activeRequestsContainer, false);

                                TextView tvId = view.findViewById(R.id.tv_req_id);
                                TextView tvBlood = view.findViewById(R.id.tv_req_blood);
                                Button btnDetail = view.findViewById(R.id.btn_req_action);

                                tvId.setText("ID: " + reqId);
                                tvBlood.setText("Butuh Darah " + bloodType + " (" + (bags != null ? bags : 1) + " Kantong)");

                                btnDetail.setOnClickListener(v -> {
                                    if (reqId == null || reqId.trim().isEmpty()) {
                                        Toast.makeText(HospitalHomeActivity.this,
                                                "ID broadcast tidak valid.", Toast.LENGTH_SHORT).show();
                                        return;
                                    }
                                    Intent intent = new Intent(HospitalHomeActivity.this, DonorApplicantsActivity.class);
                                    intent.putExtra("BROADCAST_ID", reqId);
                                    startActivity(intent);
                                });

                                activeRequestsContainer.addView(view);
                            }
                        }

                        if (activeCount == 0) {
                            TextView empty = new TextView(HospitalHomeActivity.this);
                            empty.setText("Tidak ada permintaan darurat aktif.");
                            empty.setPadding(0, 16, 0, 16);
                            activeRequestsContainer.addView(empty);
                        }
                    }
                    @Override public void onCancelled(@NonNull DatabaseError error) {}
                });
    }
}