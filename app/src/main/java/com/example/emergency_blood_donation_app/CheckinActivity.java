package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;

public class CheckinActivity extends AppCompatActivity {

    private TextView tvStatus, tvDetailName, tvDetailBlood, tvDetailDate, tvDetailPlace;
    private Button btnScan, btnFinish, btnFindAnother;

    private String broadcastId;
    private String donorName;
    private String bloodType;
    private String hospitalName = "Rumah Sakit";

    // UID pendonor yang berhasil divalidasi lewat scan QR
    private String verifiedDonorUid = null;

    private DatabaseReference dbRef;
    private FirebaseAuth mAuth;

    // ─────────────────────────────────────────────
    // Scan QR — validasi konten sebelum diterima
    // ─────────────────────────────────────────────
    private final ActivityResultLauncher<ScanOptions> barcodeLauncher =
            registerForActivityResult(new ScanContract(), result -> {
                if (result.getContents() == null) {
                    Toast.makeText(this, "Pemindaian dibatalkan", Toast.LENGTH_SHORT).show();
                    return;
                }

                String scannedUid = result.getContents().trim();

                // Validasi: cek apakah UID yang di-scan ada di applicants request ini
                validateScannedDonorUid(scannedUid);
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_checkin);

        mAuth  = FirebaseAuth.getInstance();
        dbRef  = FirebaseDatabase.getInstance(DonationFlowHelper.DB_URL).getReference();

        // Ambil data dari Intent
        broadcastId = getIntent().getStringExtra("BROADCAST_ID");
        donorName   = getIntent().getStringExtra("DONOR_NAME");
        bloodType   = getIntent().getStringExtra("BLOOD_TYPE");

        // Ambil nama RS dari profil user yang login
        if (mAuth.getCurrentUser() != null) {
            dbRef.child("Users").child(mAuth.getCurrentUser().getUid()).child("name")
                    .addListenerForSingleValueEvent(new ValueEventListener() {
                        @Override
                        public void onDataChange(@NonNull DataSnapshot s) {
                            String n = s.getValue(String.class);
                            if (n != null && !n.isEmpty()) {
                                hospitalName = n;
                                if (tvDetailPlace != null) tvDetailPlace.setText(hospitalName);
                            }
                        }
                        @Override public void onCancelled(@NonNull DatabaseError e) {}
                    });
        }

        // Inisialisasi UI
        tvStatus      = findViewById(R.id.tv_checkin_status);
        tvDetailName  = findViewById(R.id.tv_detail_donor_name);
        tvDetailBlood = findViewById(R.id.tv_detail_blood);
        tvDetailDate  = findViewById(R.id.tv_detail_date);
        tvDetailPlace = findViewById(R.id.tv_detail_place);
        btnScan       = findViewById(R.id.btn_scan_qr);
        btnFinish     = findViewById(R.id.btn_finish_case);
        btnFindAnother = findViewById(R.id.btn_find_another);

        // Isi data pendonor
        if (tvDetailName  != null && donorName  != null) tvDetailName.setText(donorName);
        if (tvDetailBlood != null && bloodType  != null) tvDetailBlood.setText(bloodType);
        if (tvDetailDate  != null) {
            tvDetailDate.setText(new java.text.SimpleDateFormat(
                    "dd MMM yyyy", java.util.Locale.getDefault())
                    .format(new java.util.Date()));
        }
        if (tvDetailPlace != null) tvDetailPlace.setText(hospitalName);

        // Tombol "Donor Selesai" dikunci sampai QR berhasil divalidasi
        btnFinish.setEnabled(false);
        btnFinish.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                getResources().getColor(R.color.line, getTheme())));

        // ── Tombol Scan QR ──
        btnScan.setOnClickListener(v -> {
            ScanOptions options = new ScanOptions();
            options.setDesiredBarcodeFormats(ScanOptions.QR_CODE);
            options.setPrompt("Arahkan kamera ke QR Code Pendonor");
            options.setBeepEnabled(true);
            options.setOrientationLocked(true);
            barcodeLauncher.launch(options);
        });

        // ── Tombol Donor Selesai ──
        // Fix: gunakan DonationFlowHelper agar state machine berjalan dengan benar:
        //   - update applicants & checkins -> COMPLETED
        //   - decrement bagsNeeded secara atomik
        //   - jika bagsNeeded = 0 → status request FULFILLED
        //   - catat donorHistory & naikkan totalDonation
        btnFinish.setOnClickListener(v -> {
            if (verifiedDonorUid == null) {
                Toast.makeText(this, "Scan QR pendonor terlebih dahulu.", Toast.LENGTH_SHORT).show();
                return;
            }

            btnFinish.setEnabled(false);
            btnFinish.setText("Menyimpan…");

            String arriveTime = new java.text.SimpleDateFormat(
                    "HH:mm", java.util.Locale.getDefault())
                    .format(new java.util.Date());

            DonationFlowHelper.completeDonationAfterHospitalQrScan(
                    dbRef,
                    broadcastId,
                    verifiedDonorUid,
                    hospitalName,
                    bloodType,
                    arriveTime,
                    () -> {
                        Toast.makeText(this,
                                "✓ Donor selesai! Riwayat dan sertifikat tersimpan.",
                                Toast.LENGTH_LONG).show();
                        Intent intent = new Intent(CheckinActivity.this, HospitalHomeActivity.class);
                        intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(intent);
                        finish();
                    });
        });

        // ── Tombol Cari Pendonor Lain ──
        btnFindAnother.setOnClickListener(v -> {
            Intent returnIntent = new Intent();
            returnIntent.putExtra("REJECT_DONOR", true);
            setResult(RESULT_OK, returnIntent);
            Toast.makeText(this, "Pendonor ditolak, kembali ke daftar", Toast.LENGTH_SHORT).show();
            finish();
        });
    }

    // ─────────────────────────────────────────────
    // Validasi UID hasil scan terhadap Firebase
    // ─────────────────────────────────────────────
    private void validateScannedDonorUid(String scannedUid) {
        if (scannedUid == null || scannedUid.isEmpty()) {
            showInvalidQr("QR Code kosong.");
            return;
        }

        tvStatus.setText("Memvalidasi QR…");
        tvStatus.setTextColor(getResources().getColor(R.color.amber, getTheme()));

        // Cek apakah scannedUid ada di Users dengan role DONOR
        dbRef.child("Users").child(scannedUid)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot userSnap) {
                        if (!userSnap.exists()) {
                            showInvalidQr("UID tidak ditemukan. Pastikan QR Code berasal dari pendonor yang terdaftar.");
                            return;
                        }

                        String role = userSnap.child("role").getValue(String.class);
                        if (!"DONOR".equals(role)) {
                            showInvalidQr("QR Code ini bukan milik pendonor.");
                            return;
                        }

                        // Jika ada broadcastId, validasi tambahan: pendonor harus ada di applicants
                        if (broadcastId != null && !broadcastId.isEmpty()) {
                            dbRef.child("applicants").child(broadcastId).child(scannedUid)
                                    .addListenerForSingleValueEvent(new ValueEventListener() {
                                        @Override
                                        public void onDataChange(@NonNull DataSnapshot appSnap) {
                                            if (!appSnap.exists()) {
                                                showInvalidQr("Pendonor ini tidak terdaftar dalam permintaan ini.");
                                                return;
                                            }

                                            String status = appSnap.child("status").getValue(String.class);
                                            if (DonationFlowHelper.STATUS_COMPLETED.equals(status)) {
                                                showInvalidQr("Pendonor ini sudah menyelesaikan proses donor.");
                                                return;
                                            }
                                            if (DonationFlowHelper.STATUS_NOT_ELIGIBLE.equals(status)) {
                                                showInvalidQr("Pendonor ini dinyatakan tidak layak pada checkup.");
                                                return;
                                            }
                                            if (DonationFlowHelper.STATUS_PENDING.equals(status)) {
                                                showInvalidQr("Pengajuan pendonor ini belum disetujui RS.");
                                                return;
                                            }

                                            // Semua validasi lolos
                                            onQrValidated(scannedUid, userSnap);
                                        }

                                        @Override
                                        public void onCancelled(@NonNull DatabaseError e) {
                                            showInvalidQr("Gagal validasi: " + e.getMessage());
                                        }
                                    });
                        } else {
                            // Tidak ada broadcastId, cukup validasi role DONOR
                            onQrValidated(scannedUid, userSnap);
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError e) {
                        showInvalidQr("Gagal mengakses database: " + e.getMessage());
                    }
                });
    }

    /** Dipanggil setelah semua validasi QR lolos */
    private void onQrValidated(String donorUid, DataSnapshot userSnap) {
        verifiedDonorUid = donorUid;

        // Update UI: status verified
        tvStatus.setText("✓ Terverifikasi");
        tvStatus.setTextColor(getResources().getColor(R.color.verified, getTheme()));
        btnScan.setVisibility(View.GONE);

        // Isi nama pendonor dari Firebase (lebih akurat dari intent)
        String nameFromDb = userSnap.child("name").getValue(String.class);
        if (nameFromDb != null && tvDetailName != null) {
            tvDetailName.setText(nameFromDb);
        }

        // Aktifkan tombol Donor Selesai
        btnFinish.setEnabled(true);
        btnFinish.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                getResources().getColor(R.color.verified, getTheme())));
        btnFinish.setText("Donor Selesai - Tutup Kasus");

        Toast.makeText(this, "✓ QR valid! Pendonor terverifikasi.", Toast.LENGTH_SHORT).show();
    }

    private void showInvalidQr(String reason) {
        tvStatus.setText("QR Tidak Valid");
        tvStatus.setTextColor(getResources().getColor(R.color.urgent, getTheme()));
        Toast.makeText(this, reason, Toast.LENGTH_LONG).show();
    }
}
