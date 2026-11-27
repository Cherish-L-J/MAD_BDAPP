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
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private FirebaseAuth mAuth;
    private DatabaseReference dbRef;

    private TextView tvWelcome, tvSubInfo, tvTotalDonation, tvLastDonation, tvEligibilityStatus;
    private LinearLayout requestListContainer;

    // Untuk GPS
    private FusedLocationProviderClient fusedLocationClient;
    private static final int LOCATION_PERMISSION_REQUEST = 100;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance("https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app").getReference();
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        // Inisialisasi UI
        tvWelcome = findViewById(R.id.tv_welcome);
        tvSubInfo = findViewById(R.id.tv_sub_info);
        tvTotalDonation = findViewById(R.id.tv_total_donation);
        tvLastDonation = findViewById(R.id.tv_last_donation);
        tvEligibilityStatus = findViewById(R.id.tv_eligibility_status);
        requestListContainer = findViewById(R.id.request_list_container);

        // Minta Izin Lokasi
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

                        // Status verifikasi
                        String statusVerif = (isVerified != null && isVerified.equals("true")) ? "Terverifikasi" : "Menunggu Verifikasi";

                        // Set Sub Info awal (Gol Darah • Mencari Lokasi... • Status)
                        tvSubInfo.setText(bloodType + " • Mencari lokasi... • " + statusVerif);

                        // Panggil GPS untuk update lokasi
                        getCurrentLocationAndUpdateUI(bloodType, statusVerif);

                        tvTotalDonation.setText((totalDonor != null ? totalDonor : 0) + "x");
                        tvLastDonation.setText(lastDonation != null && !lastDonation.isEmpty() ? lastDonation : "-");
                        tvEligibilityStatus.setText("Layak donor");

                        loadEmergencyRequests();
                    } else {
                        startActivity(new Intent(MainActivity.this, HospitalActivity.class));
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

    // Fungsi untuk mengambil GPS dan mengubahnya jadi Nama Kota
    private void getCurrentLocationAndUpdateUI(String bloodType, String statusVerif) {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            tvSubInfo.setText(bloodType + " • Izin lokasi ditolak • " + statusVerif);
            return;
        }

        fusedLocationClient.getLastLocation().addOnSuccessListener(this, location -> {
            if (location != null) {
                // Ubah koordinat jadi nama kota
                Geocoder geocoder = new Geocoder(this, Locale.getDefault());
                try {
                    List<Address> addresses = geocoder.getFromLocation(location.getLatitude(), location.getLongitude(), 1);
                    if (addresses != null && !addresses.isEmpty()) {
                        // Ambil nama kota/kabupaten (locality atau subAdminArea)
                        String cityName = addresses.get(0).getLocality();
                        if (cityName == null) cityName = addresses.get(0).getSubAdminArea();
                        if (cityName == null) cityName = "Lokasi Anda";

                        tvSubInfo.setText(bloodType + " • " + cityName + " • " + statusVerif);
                    }
                } catch (IOException e) {
                    tvSubInfo.setText(bloodType + " • Gagal memuat kota • " + statusVerif);
                }
            } else {
                // Jika GPS null (misal di Emulator), gunakan teks default
                tvSubInfo.setText(bloodType + " • Lokasi tidak diketahui • " + statusVerif);
            }
        });
    }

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

                    req.hospitalName = child.child("hospitalName").getValue(String.class);
                    if (req.hospitalName == null) req.hospitalName = "Rumah Sakit";

                    req.isEmergency = true;
                    req.urgencyLevel = 1;

                    if ("ACTIVE".equals(req.status)) {
                        requestList.add(req);
                    }
                }

                Collections.sort(requestList, new Comparator<RequestData>() {
                    @Override
                    public int compare(RequestData r1, RequestData r2) {
                        if (r1.isEmergency != r2.isEmergency) {
                            return r1.isEmergency ? -1 : 1;
                        }
                        return Integer.compare(r1.urgencyLevel, r2.urgencyLevel);
                    }
                });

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

        if (req.isEmergency) {
            tvPriority.setText("SANGAT MENDESAK");
            tvPriority.setBackgroundColor(android.graphics.Color.parseColor("#D32F2F"));
            btnAccept.setBackgroundColor(android.graphics.Color.parseColor("#D32F2F"));
        } else {
            tvPriority.setText("PERMINTAAN BIASA");
            tvPriority.setBackgroundColor(android.graphics.Color.parseColor("#1976D2"));
            btnAccept.setBackgroundColor(android.graphics.Color.parseColor("#1976D2"));
        }

        tvPriority.setTextColor(android.graphics.Color.WHITE);
        btnAccept.setTextColor(android.graphics.Color.WHITE);

        tvBlood.setText(req.bloodType + " • " + req.bagsNeeded + " kantong dibutuhkan");
        tvHospital.setText(req.hospitalName);

        btnAccept.setOnClickListener(v -> {
            Intent intent = new Intent(MainActivity.this, TicketActivity.class);
            intent.putExtra("HOSPITAL_NAME", req.hospitalName);
            startActivity(intent);
        });

        requestListContainer.addView(view);
    }

    private static class RequestData {
        String id, bloodType, message, status, hospitalName;
        long bagsNeeded;
        boolean isEmergency;
        int urgencyLevel;
        float distanceMeters;
    }
}