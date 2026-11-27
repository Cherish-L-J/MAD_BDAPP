package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_hospital_home);

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance("https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app").getReference();

        // Inisialisasi UI
        tvHospitalName = findViewById(R.id.tv_hospital_name);
        tvHospitalStatus = findViewById(R.id.tv_hospital_status);
        activeRequestsContainer = findViewById(R.id.active_requests_container);

        Button btnCreateEmergency = findViewById(R.id.btn_create_emergency);
        Button btnUpdateStock = findViewById(R.id.btn_update_stock);

        // Inisialisasi EditText Stok Darah
        etStockAPlus = findViewById(R.id.et_stock_a_plus);
        etStockAMinus = findViewById(R.id.et_stock_a_minus);
        etStockBPlus = findViewById(R.id.et_stock_b_plus);
        etStockBMinus = findViewById(R.id.et_stock_b_minus);
        etStockABPlus = findViewById(R.id.et_stock_ab_plus);
        etStockABMinus = findViewById(R.id.et_stock_ab_minus);
        etStockOPlus = findViewById(R.id.et_stock_o_plus);
        etStockOMinus = findViewById(R.id.et_stock_o_minus);

        // Ambil Data RS dari Firebase — null-check untuk sesi yang expired
        if (mAuth.getCurrentUser() == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        String userId = mAuth.getCurrentUser().getUid();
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

                    // Load Stok Darah
                    loadStock(snapshot);

                    // Load Permintaan Aktif
                    loadActiveRequests();
                }
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        });

        // Aksi Tombol Buat Permintaan
        btnCreateEmergency.setOnClickListener(v -> {
            startActivity(new Intent(HospitalHomeActivity.this, CreateRequestActivity.class));
        });

        // Aksi Tombol Update Stok
        btnUpdateStock.setOnClickListener(v -> {
            saveStock(userId);
        });

        // Setup Bottom Navigation
        BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation_hospital);
        bottomNav.setSelectedItemId(R.id.nav_home);
        bottomNav.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_home) {
                return true;
            } else if (itemId == R.id.nav_map) {
                startActivity(new Intent(HospitalHomeActivity.this, HospitalActivity.class)); // Peta cari pendonor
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

    private void loadStock(DataSnapshot snapshot) {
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
                .addOnSuccessListener(aVoid -> Toast.makeText(this, "Stok darah berhasil diperbarui", Toast.LENGTH_SHORT).show())
                .addOnFailureListener(e -> Toast.makeText(this, "Gagal: " + e.getMessage(), Toast.LENGTH_SHORT).show());
    }

    private void loadActiveRequests() {
        // null-check: getCurrentUser() bisa null jika sesi expired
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
                                String bloodType = child.child("bloodType").getValue(String.class);
                                Long bags = child.child("bagsNeeded").getValue(Long.class);
                                String reqId = child.getKey();

                                View view = LayoutInflater.from(HospitalHomeActivity.this).inflate(android.R.layout.simple_list_item_2, activeRequestsContainer, false);
                                TextView text1 = view.findViewById(android.R.id.text1);
                                TextView text2 = view.findViewById(android.R.id.text2);

                                text1.setText("Butuh Darah " + bloodType + " (" + bags + " kantong)");
                                text1.setTextColor(android.graphics.Color.parseColor("#D32F2F"));
                                text1.setTextSize(16f);
                                text2.setText("ID: " + reqId + " • Status: AKTIF");

                                activeRequestsContainer.addView(view);
                            }
                        }

                        if (activeCount == 0) {
                            TextView empty = new TextView(HospitalHomeActivity.this);
                            empty.setText("Tidak ada permintaan darurat aktif.");
                            activeRequestsContainer.addView(empty);
                        }
                    }
                    @Override public void onCancelled(@NonNull DatabaseError error) {}
                });
    }
}