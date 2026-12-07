package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class CheckinActivity extends AppCompatActivity {

    private static final String DB_URL = "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app";

    private TextView tvStatus, tvDetailName, tvDetailBlood, tvDetailDate, tvDetailPlace;
    private Button btnScan, btnFinish, btnFindAnother;

    private String broadcastId = "";
    private String donorUid = "";
    private String donorName = "Pendonor";
    private String bloodType = "-";
    private String hospitalName = "Rumah Sakit";
    private DatabaseReference dbRef;

    private DatabaseReference applicantWatchRef;
    private ValueEventListener applicantWatchListener;

    private final ActivityResultLauncher<ScanOptions> barcodeLauncher = registerForActivityResult(
            new ScanContract(),
            result -> {
                if (result.getContents() == null) {
                    Toast.makeText(this, "Pemindaian dibatalkan", Toast.LENGTH_SHORT).show();
                } else {
                    String scannedUid = result.getContents().trim();
                    verifyScannedDonorQr(scannedUid);
                }

                String scannedUid = result.getContents().trim();

                // Validasi: cek apakah UID yang di-scan ada di applicants request ini
                validateScannedDonorUid(scannedUid);
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_checkin);

        dbRef = FirebaseDatabase.getInstance(DB_URL).getReference();

        broadcastId = getIntent().getStringExtra("BROADCAST_ID");
        if (broadcastId == null) broadcastId = "";
        donorUid = getIntent().getStringExtra("DONOR_UID");
        if (donorUid == null) donorUid = "";
        String dName = getIntent().getStringExtra("DONOR_NAME");
        if (dName != null) donorName = dName;
        String bType = getIntent().getStringExtra("BLOOD_TYPE");
        if (bType != null) bloodType = bType;
        String hName = getIntent().getStringExtra("HOSPITAL_NAME");
        if (hName != null) hospitalName = hName;

        tvStatus = findViewById(R.id.tv_checkin_status);
        tvDetailName = findViewById(R.id.tv_detail_donor_name);
        tvDetailBlood = findViewById(R.id.tv_detail_blood);
        tvDetailDate  = findViewById(R.id.tv_detail_date);
        tvDetailPlace = findViewById(R.id.tv_detail_place);
        btnScan       = findViewById(R.id.btn_scan_qr);
        btnFinish     = findViewById(R.id.btn_finish_case);
        btnFindAnother = findViewById(R.id.btn_find_another);

        if (tvDetailName != null) tvDetailName.setText("— (Menunggu Scan QR)");
        if (tvDetailBlood != null) tvDetailBlood.setText("—");
        if (tvDetailDate != null) tvDetailDate.setText("—");
        if (tvDetailPlace != null) tvDetailPlace.setText(hospitalName);

        btnScan.setOnClickListener(v -> {
            ScanOptions options = new ScanOptions();
            options.setDesiredBarcodeFormats(ScanOptions.QR_CODE);
            options.setPrompt("Arahkan kamera ke QR Code Pendonor");
            options.setBeepEnabled(true);
            options.setOrientationLocked(true);
            barcodeLauncher.launch(options);
        });

        btnFinish.setOnClickListener(v -> completeDonationAndCloseCase());
        btnFindAnother.setOnClickListener(v -> showRejectionReasonDialog());

        watchDonorCancellation();
    }

    private void watchDonorCancellation() {
        if (broadcastId.isEmpty() || donorUid.isEmpty()) return;
        applicantWatchRef = dbRef.child("applicants").child(broadcastId).child(donorUid);
        applicantWatchListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (isFinishing() || isDestroyed()) return;
                String status = snapshot.child("status").getValue(String.class);
                if (!snapshot.exists() || "CANCELLED".equals(status)) {
                    new AlertDialog.Builder(CheckinActivity.this)
                            .setTitle("Pendonor Membatalkan Kehadiran")
                            .setMessage("Pendonor " + donorName + " telah membatalkan kehadiran.\n\nAnda akan diarahkan kembali ke daftar antrean untuk memilih pendonor lain.")
                            .setCancelable(false)
                            .setPositiveButton("Kembali ke Antrean", (d, w) -> {
                                Intent returnIntent = new Intent();
                                returnIntent.putExtra("REJECT_DONOR", true);
                                setResult(RESULT_OK, returnIntent);
                                finish();
                            })
                            .show();
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        applicantWatchRef.addValueEventListener(applicantWatchListener);
    }

    private void verifyScannedDonorQr(String scannedUid) {
        if (!donorUid.isEmpty() && !donorUid.equals(scannedUid)) {
            Toast.makeText(this, "QR Code tidak cocok dengan pendonor terpilih!", Toast.LENGTH_LONG).show();
            return;
        }
        donorUid = scannedUid;

        dbRef.child("Users").child(scannedUid).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snap) {
                if (!snap.exists()) {
                    Toast.makeText(CheckinActivity.this, "Data pendonor tidak ditemukan", Toast.LENGTH_SHORT).show();
                    return;
                }
                String name = snap.child("name").getValue(String.class);
                String blood = snap.child("bloodType").getValue(String.class);
                Long total = snap.child("totalDonation").getValue(Long.class);
                String height = snap.child("height").getValue(String.class);
                String weight = snap.child("weight").getValue(String.class);

                if (name != null) donorName = name;
                if (blood != null) bloodType = blood;

                String todayStr = new SimpleDateFormat("dd MMM yyyy · HH:mm", Locale.getDefault()).format(new Date());

                if (tvDetailName != null) {
                    tvDetailName.setText(donorName + " (" + (total != null ? total : 0) + "× donor • "
                            + (height != null ? height : "-") + " cm / " + (weight != null ? weight : "-") + " kg)");
                }
                if (tvDetailBlood != null) tvDetailBlood.setText(bloodType);
                if (tvDetailDate != null) tvDetailDate.setText(todayStr);

                tvStatus.setText("Terverifikasi (QR Valid — Siap Pemeriksaan Offline)");
                tvStatus.setTextColor(Color.parseColor("#388E3C"));
                btnScan.setVisibility(View.GONE);

                if (!broadcastId.isEmpty() && !donorUid.isEmpty()) {
                    dbRef.child("applicants").child(broadcastId).child(donorUid)
                            .child("status").setValue("ARRIVED");
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    private void showRejectionReasonDialog() {
        final String[] reasons = {
                "Kadar Hemoglobin (Hb) di bawah batas normal (< 12,5 g/dL)",
                "Tekanan darah di luar batas aman skrining donor",
                "Kondisi fisik kurang fit / kurang istirahat",
                "Riwayat konsumsi obat atau vaksinasi dalam waktu dekat",
                "Tulis alasan medis lainnya..."
        };

        final int[] selectedIndex = {0};

        new AlertDialog.Builder(this)
                .setTitle("Pilih Alasan Tidak Lolos Pemeriksaan")
                .setSingleChoiceItems(reasons, 0, (dialog, which) -> selectedIndex[0] = which)
                .setPositiveButton("Konfirmasi & Cari Lain", (dialog, which) -> {
                    if (selectedIndex[0] == reasons.length - 1) {
                        promptCustomReason();
                    } else {
                        rejectDonorAndFindAnother(reasons[selectedIndex[0]]);
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void promptCustomReason() {
        final EditText input = new EditText(this);
        input.setHint("Contoh: Denyut nadi tidak teratur / berat badan kurang");
        int pad = Math.round(16 * getResources().getDisplayMetrics().density);
        input.setPadding(pad, pad, pad, pad);

        new AlertDialog.Builder(this)
                .setTitle("Alasan Ketidaklayakan")
                .setView(input)
                .setPositiveButton("Kirim", (dialog, which) -> {
                    String custom = input.getText().toString().trim();
                    if (custom.isEmpty()) {
                        custom = "Hasil skrining kesehatan offline belum memenuhi kriteria donor darah.";
                    }
                    rejectDonorAndFindAnother(custom);
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void rejectDonorAndFindAnother(String reason) {
        long now = System.currentTimeMillis();
        long deferralUntil24Hours = now + (24L * 60L * 60L * 1000L);
        String dateStr = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(new Date(now));
        String timeStr = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(now));

        if (!broadcastId.isEmpty() && !donorUid.isEmpty()) {
            Map<String, Object> updates = new HashMap<>();
            updates.put("status", "NOT_ELIGIBLE");
            updates.put("rejectionReason", reason);
            dbRef.child("applicants").child(broadcastId).child(donorUid).updateChildren(updates);
        }
        if (!donorUid.isEmpty()) {
            Map<String, Object> checkinUpdates = new HashMap<>();
            checkinUpdates.put("status", "NOT_ELIGIBLE");
            checkinUpdates.put("rejectionReason", reason);
            dbRef.child("checkins").child(donorUid).updateChildren(checkinUpdates);

            Map<String, Object> userDeferral = new HashMap<>();
            userDeferral.put("offlineDeferralUntil", deferralUntil24Hours);
            userDeferral.put("offlineDeferralReason", reason);
            dbRef.child("Users").child(donorUid).updateChildren(userDeferral);

            Map<String, Object> failedHistory = new HashMap<>();
            failedHistory.put("hospitalName", hospitalName);
            failedHistory.put("bloodType", bloodType);
            failedHistory.put("date", dateStr);
            failedHistory.put("arriveTime", timeStr);
            failedHistory.put("timestamp", now);
            failedHistory.put("requestId", broadcastId);
            failedHistory.put("status", "GAGAL");
            failedHistory.put("rejectionReason", reason);
            dbRef.child("donorHistory").child(donorUid).push().setValue(failedHistory);
        }

        Intent returnIntent = new Intent();
        returnIntent.putExtra("REJECT_DONOR", true);
        setResult(RESULT_OK, returnIntent);
        Toast.makeText(this, "Pendonor ditandai belum memenuhi syarat selama 24 jam. Kembali ke daftar antrean...", Toast.LENGTH_SHORT).show();
        finish();
    }

    private void completeDonationAndCloseCase() {
        String dateStr = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(new Date());
        String timeStr = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
        long now = System.currentTimeMillis();

        if (!broadcastId.isEmpty()) {
            dbRef.child("emergency_requests").child(broadcastId).child("status").setValue("COMPLETED");
            dbRef.child("emergency_requests").child(broadcastId).child("completedAt").setValue(now);
            if (!donorUid.isEmpty()) {
                dbRef.child("emergency_requests").child(broadcastId).child("selectedDonorUid").setValue(donorUid);
                dbRef.child("applicants").child(broadcastId).child(donorUid)
                        .child("status").setValue("COMPLETED");
            }
        }

        if (!donorUid.isEmpty()) {
            dbRef.child("checkins").child(donorUid).child("status").setValue("COMPLETED");

            Map<String, Object> historyData = new HashMap<>();
            historyData.put("hospitalName", hospitalName);
            historyData.put("bloodType", bloodType);
            historyData.put("date", dateStr);
            historyData.put("arriveTime", timeStr);
            historyData.put("timestamp", now);
            historyData.put("requestId", broadcastId);
            historyData.put("status", "BERHASIL");
            dbRef.child("donorHistory").child(donorUid).push().setValue(historyData);

            DatabaseReference userRef = dbRef.child("Users").child(donorUid);
            userRef.addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snap) {
                    Long curTotal = snap.child("totalDonation").getValue(Long.class);
                    long nextTotal = (curTotal != null ? curTotal : 0L) + 1L;
                    userRef.child("totalDonation").setValue(nextTotal);
                    userRef.child("lastDonationDate").setValue(dateStr);
                }
                @Override public void onCancelled(@NonNull DatabaseError error) {}
            });
        }

        Toast.makeText(this, "Donor Selesai! Kasus ditutup & masuk ke riwayat.", Toast.LENGTH_LONG).show();
        Intent intent = new Intent(CheckinActivity.this, HospitalHomeActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (applicantWatchRef != null && applicantWatchListener != null) {
            applicantWatchRef.removeEventListener(applicantWatchListener);
        }
    }
}