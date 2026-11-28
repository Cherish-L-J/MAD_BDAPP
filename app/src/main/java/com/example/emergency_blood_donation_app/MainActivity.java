package com.example.emergency_blood_donation_app;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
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
import androidx.core.app.ActivityCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private FirebaseAuth mAuth;
    private DatabaseReference dbRef;

    private TextView tvWelcome, tvSubInfo, tvTotalDonation, tvLastDonation, tvEligibilityStatus;
    private LinearLayout emergencyContainer, nonEmergencyContainer;

    private FusedLocationProviderClient fusedLocationClient;
    private static final int LOCATION_PERMISSION_REQUEST = 100;

    // Simulasi Golongan Darah Pendonor
    private String donorBloodType = "O+";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance("https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app").getReference();
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        tvWelcome = findViewById(R.id.tv_welcome);
        tvSubInfo = findViewById(R.id.tv_sub_info);
        tvTotalDonation = findViewById(R.id.tv_total_donation);
        tvLastDonation = findViewById(R.id.tv_last_donation);
        tvEligibilityStatus = findViewById(R.id.tv_eligibility_status);

        emergencyContainer = findViewById(R.id.emergency_request_container);
        nonEmergencyContainer = findViewById(R.id.non_emergency_request_container);

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, LOCATION_PERMISSION_REQUEST);
        }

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
                        String statusVerif = (isVerified != null && isVerified.equals("true")) ? "Terverifikasi" : "Menunggu Verifikasi";
                        tvSubInfo.setText(bloodType + " • Mencari lokasi... • " + statusVerif);

                        donorBloodType = (bloodType != null) ? bloodType : "O+";

                        getCurrentLocationAndUpdateUI(bloodType, statusVerif);

                        tvTotalDonation.setText((totalDonor != null ? totalDonor : 0) + "x");
                        tvLastDonation.setText(lastDonation != null && !lastDonation.isEmpty() ? lastDonation : "-");
                        tvEligibilityStatus.setText("Layak donor");

                        loadEmergencyRequests();
                        loadNormalBroadcasts(); // Panggil fungsi broadcast biasa
                    } else {
                        startActivity(new Intent(MainActivity.this, HospitalHomeActivity.class));
                        finish();
                    }
                }
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        });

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

    private void getCurrentLocationAndUpdateUI(String bloodType, String statusVerif) {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            tvSubInfo.setText(bloodType + " • Izin lokasi ditolak • " + statusVerif);
            return;
        }

        fusedLocationClient.getLastLocation().addOnSuccessListener(this, location -> {
            if (location != null) {
                Geocoder geocoder = new Geocoder(this, Locale.getDefault());
                try {
                    List<Address> addresses = geocoder.getFromLocation(location.getLatitude(), location.getLongitude(), 1);
                    if (addresses != null && !addresses.isEmpty()) {
                        String cityName = addresses.get(0).getLocality();
                        if (cityName == null) cityName = addresses.get(0).getSubAdminArea();
                        if (cityName == null) cityName = "Lokasi Anda";

                        tvSubInfo.setText(bloodType + " • " + cityName + " • " + statusVerif);
                    }
                } catch (IOException e) {
                    tvSubInfo.setText(bloodType + " • Gagal memuat kota • " + statusVerif);
                }
            } else {
                tvSubInfo.setText(bloodType + " • Lokasi tidak diketahui • " + statusVerif);
            }
        });
    }

    private void loadEmergencyRequests() {
        dbRef.child("emergency_requests").addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<RequestData> emergencyList = new ArrayList<>();

                for (DataSnapshot child : snapshot.getChildren()) {
                    RequestData req = new RequestData();
                    req.id = child.getKey();
                    req.bloodType = child.child("bloodType").getValue(String.class);
                    Long bags = child.child("bagsNeeded").getValue(Long.class);
                    req.bagsNeeded = (bags != null) ? bags : 1;
                    req.message = child.child("message").getValue(String.class);
                    req.status = child.child("status").getValue(String.class);
                    req.hospitalName = child.child("hospitalName").getValue(String.class);
                    if (req.hospitalName == null) req.hospitalName = "Rumah Sakit";

                    Boolean isEmergency = child.child("isEmergency").getValue(Boolean.class);
                    req.isEmergency = (isEmergency != null) ? isEmergency : true;

                    if ("ACTIVE".equals(req.status) && req.isEmergency) {
                        emergencyList.add(req);
                    }
                }

                emergencyContainer.removeAllViews();
                if (emergencyList.isEmpty()) {
                    TextView empty = new TextView(MainActivity.this);
                    empty.setText("Tidak ada permintaan darurat.");
                    emergencyContainer.addView(empty);
                } else {
                    for (RequestData req : emergencyList) {
                        addEmergencyRequestToView(req);
                    }
                }
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    private void loadNormalBroadcasts() {
        dbRef.child("normal_broadcasts").addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                nonEmergencyContainer.removeAllViews();
                int count = 0;

                for (DataSnapshot child : snapshot.getChildren()) {
                    String hospitalId = child.getKey();
                    String status = child.child("status").getValue(String.class);

                    if ("ACTIVE".equals(status)) {
                        DataSnapshot needs = child.child("needs");
                        boolean isMatch = false;

                        // Logika Kecocokan Darah (Pendonor O+ bisa ke O+, A+, B+, AB+)
                        if (donorBloodType.equals("O+")) {
                            if (Boolean.TRUE.equals(needs.child("O+").getValue(Boolean.class)) ||
                                    Boolean.TRUE.equals(needs.child("A+").getValue(Boolean.class)) ||
                                    Boolean.TRUE.equals(needs.child("B+").getValue(Boolean.class)) ||
                                    Boolean.TRUE.equals(needs.child("AB+").getValue(Boolean.class))) {
                                isMatch = true;
                            }
                        } else if (donorBloodType.equals("O-")) {
                            isMatch = true; // O- bisa ke semua
                        }
                        // (Tambahkan logika untuk golongan darah lain jika perlu)

                        if (isMatch) {
                            count++;
                            addNormalBroadcastToView(hospitalId, child);
                        }
                    }
                }

                if (count == 0) {
                    TextView empty = new TextView(MainActivity.this);
                    empty.setText("Tidak ada permintaan donor biasa untuk Anda.");
                    nonEmergencyContainer.addView(empty);
                }
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    private void addEmergencyRequestToView(RequestData req) {
        View view = LayoutInflater.from(this).inflate(R.layout.item_emergency_request, emergencyContainer, false);

        TextView tvPriority = view.findViewById(R.id.tv_item_priority);
        TextView tvBlood = view.findViewById(R.id.tv_item_blood);
        TextView tvHospital = view.findViewById(R.id.tv_item_hospital);
        Button btnAccept = view.findViewById(R.id.btn_item_accept);

        tvPriority.setText("SANGAT MENDESAK");
        tvPriority.setBackgroundColor(android.graphics.Color.parseColor("#D32F2F"));
        btnAccept.setBackgroundColor(android.graphics.Color.parseColor("#D32F2F"));
        tvPriority.setTextColor(android.graphics.Color.WHITE);
        btnAccept.setTextColor(android.graphics.Color.WHITE);

        tvBlood.setText(req.bloodType + " • " + req.bagsNeeded + " kantong dibutuhkan");
        tvHospital.setText(req.hospitalName);

        btnAccept.setOnClickListener(v -> {
            Intent intent = new Intent(MainActivity.this, TicketActivity.class);
            intent.putExtra("HOSPITAL_NAME", req.hospitalName);
            startActivity(intent);
        });

        emergencyContainer.addView(view);
    }

    private void addNormalBroadcastToView(String hospitalId, DataSnapshot data) {
        View view = LayoutInflater.from(this).inflate(R.layout.item_normal_broadcast, nonEmergencyContainer, false);

        TextView tvName = view.findViewById(R.id.tv_normal_hospital_name);
        TextView tvNeeds = view.findViewById(R.id.tv_normal_needs);
        LinearLayout layoutDetail = view.findViewById(R.id.layout_normal_detail);
        TextView tvStockDetail = view.findViewById(R.id.tv_normal_stock_detail);
        Button btnChat = view.findViewById(R.id.btn_chat_hospital);

        // Ambil nama RS dari Database
        dbRef.child("Users").child(hospitalId).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                String name = snapshot.child("name").getValue(String.class);
                tvName.setText(name != null ? name : "Rumah Sakit");

                // Tampilkan Stok
                if (snapshot.hasChild("stock")) {
                    DataSnapshot stock = snapshot.child("stock");
                    String stockText = "Stok: A+ " + stock.child("A+").getValue(String.class) +
                            ", O+ " + stock.child("O+").getValue(String.class) + "...";
                    tvStockDetail.setText(stockText);
                }
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        });

        // Set Kebutuhan
        DataSnapshot needs = data.child("needs");
        StringBuilder sb = new StringBuilder("Butuh: ");
        if (Boolean.TRUE.equals(needs.child("A+").getValue(Boolean.class))) sb.append("A+ ");
        if (Boolean.TRUE.equals(needs.child("O+").getValue(Boolean.class))) sb.append("O+ ");
        tvNeeds.setText(sb.toString());

        // Dropdown Aksi
        view.setOnClickListener(v -> {
            if (layoutDetail.getVisibility() == View.GONE) {
                layoutDetail.setVisibility(View.VISIBLE);
            } else {
                layoutDetail.setVisibility(View.GONE);
            }
        });

        // Tombol Chat
        btnChat.setOnClickListener(v -> {
            Toast.makeText(this, "Membuka Chat dengan " + tvName.getText(), Toast.LENGTH_SHORT).show();
            // Nanti arahkan ke ChatRoomActivity
        });

        nonEmergencyContainer.addView(view);
    }

    private static class RequestData {
        String id, bloodType, message, status, hospitalName;
        long bagsNeeded;
        boolean isEmergency;
    }
}