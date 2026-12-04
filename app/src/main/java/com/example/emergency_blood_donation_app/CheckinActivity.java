package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;

public class CheckinActivity extends AppCompatActivity {

    private TextView tvStatus, tvDetailName, tvDetailBlood, tvDetailDate, tvDetailPlace;
    private Button btnScan, btnFinish, btnFindAnother;

    private String broadcastId;
    private DatabaseReference dbRef;

    private final ActivityResultLauncher<ScanOptions> barcodeLauncher = registerForActivityResult(new ScanContract(),
            result -> {
                if (result.getContents() == null) {
                    Toast.makeText(this, "Pemindaian dibatalkan", Toast.LENGTH_SHORT).show();
                } else {
                    tvStatus.setText("Terverifikasi (QR Valid)");
                    tvStatus.setTextColor(android.graphics.Color.parseColor("#388E3C"));
                    btnScan.setVisibility(View.GONE);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_checkin);

        // Inisialisasi Database dengan Aman
        try {
            dbRef = FirebaseDatabase.getInstance("https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app").getReference();
        } catch (Exception e) {
            Toast.makeText(this, "Gagal koneksi database", Toast.LENGTH_SHORT).show();
        }

        // Ambil data dari Intent (dengan Null Check)
        broadcastId = getIntent().getStringExtra("BROADCAST_ID");
        String donorName = getIntent().getStringExtra("DONOR_NAME");
        String bloodType = getIntent().getStringExtra("BLOOD_TYPE");

        // Inisialisasi UI
        tvStatus = findViewById(R.id.tv_checkin_status);
        tvDetailName = findViewById(R.id.tv_detail_donor_name);
        tvDetailBlood = findViewById(R.id.tv_detail_blood);
        tvDetailDate = findViewById(R.id.tv_detail_date);
        tvDetailPlace = findViewById(R.id.tv_detail_place);

        btnScan = findViewById(R.id.btn_scan_qr);
        btnFinish = findViewById(R.id.btn_finish_case);
        btnFindAnother = findViewById(R.id.btn_find_another);

        // Tampilkan Data Pendonor (Cek null sebelum setText)
        if (tvDetailName != null && donorName != null) tvDetailName.setText(donorName);
        if (tvDetailBlood != null && bloodType != null) tvDetailBlood.setText(bloodType);

        if (tvDetailDate != null) tvDetailDate.setText("Hari ini");
        if (tvDetailPlace != null) tvDetailPlace.setText("RS Siloam Cikarang");

        // Aksi Tombol Scan
        btnScan.setOnClickListener(v -> {
            ScanOptions options = new ScanOptions();
            options.setDesiredBarcodeFormats(ScanOptions.QR_CODE);
            options.setPrompt("Arahkan kamera ke QR Code Pendonor");
            options.setBeepEnabled(true);
            options.setOrientationLocked(true);
            barcodeLauncher.launch(options);
        });

        // Aksi Tombol Donor Selesai
        btnFinish.setOnClickListener(v -> {
            if (broadcastId != null && dbRef != null) {
                dbRef.child("emergency_requests").child(broadcastId).child("status").setValue("COMPLETED");
            }

            Toast.makeText(this, "Kasus Donor Selesai", Toast.LENGTH_LONG).show();
            Intent intent = new Intent(CheckinActivity.this, HospitalHomeActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            finish();
        });

        // Aksi Tombol Cari Pendonor Lain
        btnFindAnother.setOnClickListener(v -> {
            Intent returnIntent = new Intent();
            returnIntent.putExtra("REJECT_DONOR", true);
            setResult(RESULT_OK, returnIntent);
            Toast.makeText(this, "Pendonor ditolak, kembali ke daftar", Toast.LENGTH_SHORT).show();
            finish();
        });
    }
}