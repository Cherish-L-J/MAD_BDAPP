package com.example.emergency_blood_donation_app;

import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.location.Location;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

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
    private String neededBloodType = "O+";

    // Koordinat RS (Monas)
    private GeoPoint hospitalLocation = new GeoPoint(-6.175392, 106.827153);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Konfigurasi osmdroid (diperlukan agar peta bisa memuat ubin)
        Configuration.getInstance().load(
                getApplicationContext(),
                getSharedPreferences("osmdroid", MODE_PRIVATE));
        Configuration.getInstance().setUserAgentValue(App.OSM_USER_AGENT);

        setContentView(R.layout.activity_hospital);

        // Setup Spinner
        Spinner spinnerNeeded = findViewById(R.id.spinner_needed_blood);
        String[] bloodTypes = {"A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, bloodTypes);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerNeeded.setAdapter(adapter);

        // Setup Peta OSM
        mMap = findViewById(R.id.map);
        mMap.setTileSource(new EsriStreetTileSource());
        mMap.setMultiTouchControls(true); // Bisa di-zoom dengan dua jari
        mMap.getController().setZoom(14.0);
        mMap.getController().setCenter(hospitalLocation);

        donorsRef = FirebaseDatabase.getInstance("https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app").getReference("available_donors");

        // Tombol Cari Ditekan
        findViewById(R.id.btn_search_donor).setOnClickListener(v -> {
            neededBloodType = spinnerNeeded.getSelectedItem().toString();
            Toast.makeText(this, "Mencari pendonor " + neededBloodType, Toast.LENGTH_SHORT).show();
            loadDonorsOnMap();
        });

        // Panggil pertama kali
        loadDonorsOnMap();
    }

    private void loadDonorsOnMap() {
        if (mMap == null) return;
        mMap.getOverlays().clear(); // Hapus pin lama

        // Tambahkan Pin RS
        addMarker(hospitalLocation, "Rumah Sakit", "Anda Berada di Sini", "HOSPITAL");

        // ===== DEMO MODE: gunakan data pendonor palsu =====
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
                    addMarker(donorLocation,
                            donor.name,
                            "Gol: " + donor.bloodType + " | Jarak: " + String.format("%.2f", distanceKm) + " km",
                            "DONOR");
                    found++;
                }
            }
            mMap.invalidate();
            Toast.makeText(this, found + " pendonor ditemukan (Demo)", Toast.LENGTH_SHORT).show();
            return;
        }
        // ===== AKHIR DEMO MODE =====

        donorsRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                int found = 0;
                for (DataSnapshot child : snapshot.getChildren()) {
                    Donor donor = child.getValue(Donor.class);
                    if (donor == null) continue;

                    // 1. Cek Kecocokan Golongan Darah (Logika SSS)
                    if (isBloodTypeCompatible(neededBloodType, donor.bloodType)) {
                        GeoPoint donorLocation = new GeoPoint(donor.lat, donor.lng);

                        // Hitung jarak
                        float[] results = new float[1];
                        Location.distanceBetween(hospitalLocation.getLatitude(), hospitalLocation.getLongitude(), donor.lat, donor.lng, results);
                        float distanceKm = results[0] / 1000;

                        // Tampilkan Pin Pendonor di Peta
                        addMarker(donorLocation,
                                donor.name,
                                "Gol: " + donor.bloodType + " | Jarak: " + String.format("%.2f", distanceKm) + " km",
                                "DONOR");
                        found++;
                    }
                }
                Toast.makeText(HospitalActivity.this, found + " pendonor ditemukan", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
        mMap.invalidate(); // Refresh peta
    }

    private void addMarker(GeoPoint point, String title, String snippet, String type) {
        Marker marker = new Marker(mMap);
        marker.setPosition(point);
        marker.setTitle(title);
        marker.setSnippet(snippet);

        Drawable icon;
        // Gunakan ikon standar Android untuk sementara
        if (type.equals("HOSPITAL")) {
            icon = ContextCompat.getDrawable(this, android.R.drawable.ic_menu_mylocation); // Ikon RS
        } else {
            icon = ContextCompat.getDrawable(this, android.R.drawable.ic_menu_myplaces); // Ikon Pendonor
        }

        if (icon != null) {
            icon = icon.mutate();
            // Ukuran ikon standar android biasanya sudah bagus,
            // tapi kita atur sedikit agar seragam (misal 80x80)
            icon.setBounds(0, 0, 80, 80);
            marker.setIcon(icon);
        }

        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
        mMap.getOverlays().add(marker);
    }

    // Fungsi Logika Kecocokan Darah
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