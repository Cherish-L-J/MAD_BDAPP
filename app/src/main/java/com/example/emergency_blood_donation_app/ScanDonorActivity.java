package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.card.MaterialCardView;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

/**
 * ScanDonorActivity — Layar scan tiket pendonor untuk RS.
 *
 * Mendukung DUA cara input:
 *  1. Scanner fisik / Bluetooth — teks langsung masuk ke et_scan_input,
 *     scanner mengirim Enter/Done di akhir → lookup otomatis dipicu.
 *  2. Kamera (ZXing) — tap tombol "Scan dengan Kamera".
 *
 * Setelah UID ditemukan di Firebase Users/{uid}, tampilkan:
 *   nama, golongan darah, total donor, donor terakhir
 * Lalu RS tap "Konfirmasi Kedatangan".
 */
public class ScanDonorActivity extends AppCompatActivity {

    private DatabaseReference dbRef;

    private EditText    etScanInput;
    private MaterialCardView cardResult, cardNotFound;
    private TextView    tvResultName, tvResultBlood, tvResultTotal, tvResultLast;
    private Button      btnConfirm;

    // Launcher untuk scan kamera (ZXing IntentIntegrator modern)
    private final ActivityResultLauncher<ScanOptions> cameraScanner =
            registerForActivityResult(new ScanContract(), result -> {
                if (result.getContents() != null) {
                    String uid = result.getContents().trim();
                    etScanInput.setText(uid);
                    lookupDonor(uid);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_scan_donor);

        dbRef = FirebaseDatabase.getInstance(
                "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app")
                .getReference();

        etScanInput  = findViewById(R.id.et_scan_input);
        cardResult   = findViewById(R.id.card_donor_result);
        cardNotFound = findViewById(R.id.card_not_found);
        tvResultName = findViewById(R.id.tv_result_name);
        tvResultBlood= findViewById(R.id.tv_result_blood);
        tvResultTotal= findViewById(R.id.tv_result_total);
        tvResultLast = findViewById(R.id.tv_result_last);
        btnConfirm   = findViewById(R.id.btn_confirm_arrival);

        // Tombol kembali
        findViewById(R.id.btn_scan_back).setOnClickListener(v -> finish());

        // ── SCANNER FISIK ──
        // Scanner fisik mengirim Enter (IME_ACTION_DONE) setelah selesai scan.
        // Ini menangkap Enter dari keyboard fisik maupun IME Done.
        etScanInput.setOnEditorActionListener((v, actionId, event) -> {
            boolean isDone  = (actionId == EditorInfo.IME_ACTION_DONE);
            boolean isEnter = (event != null
                    && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN);
            if (isDone || isEnter) {
                String uid = etScanInput.getText().toString().trim();
                if (!uid.isEmpty()) lookupDonor(uid);
                return true;
            }
            return false;
        });

        // Tombol manual (jika scanner tidak kirim Enter otomatis)
        findViewById(R.id.btn_check_manual).setOnClickListener(v -> {
            String uid = etScanInput.getText().toString().trim();
            if (uid.isEmpty()) {
                Toast.makeText(this, "Kolom kosong. Scan atau ketik UID.", Toast.LENGTH_SHORT).show();
            } else {
                lookupDonor(uid);
            }
        });

        // ── SCAN KAMERA ──
        findViewById(R.id.btn_open_camera_scan).setOnClickListener(v -> {
            ScanOptions options = new ScanOptions();
            options.setPrompt("Arahkan ke QR Code pendonor");
            options.setOrientationLocked(true);
            options.setBeepEnabled(true);
            options.setBarcodeImageEnabled(false);
            cameraScanner.launch(options);
        });
    }

    /**
     * Cari UID di Firebase Users/{uid} dan tampilkan datanya.
     */
    private void lookupDonor(String uid) {
        // Reset state
        cardResult.setVisibility(View.GONE);
        cardNotFound.setVisibility(View.GONE);

        dbRef.child("Users").child(uid)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (!snapshot.exists()) {
                            // UID tidak ada di database
                            cardNotFound.setVisibility(View.VISIBLE);
                            TextView tvMsg = findViewById(R.id.tv_not_found_msg);
                            tvMsg.setText("UID tidak ditemukan: " + uid
                                    + "\nPastikan QR Code berasal dari aplikasi ini.");
                            return;
                        }

                        String role = snapshot.child("role").getValue(String.class);
                        if (!"DONOR".equals(role)) {
                            cardNotFound.setVisibility(View.VISIBLE);
                            TextView tvMsg = findViewById(R.id.tv_not_found_msg);
                            tvMsg.setText("QR Code ini bukan milik pendonor.");
                            return;
                        }

                        // Isi data
                        String name  = snapshot.child("name").getValue(String.class);
                        String blood = snapshot.child("bloodType").getValue(String.class);
                        Long   total = snapshot.child("totalDonation").getValue(Long.class);
                        String last  = snapshot.child("lastDonationDate").getValue(String.class);

                        tvResultName.setText(name  != null ? name  : "—");
                        tvResultBlood.setText(blood != null ? blood : "—");
                        tvResultTotal.setText((total != null ? total : 0) + "×");
                        tvResultLast.setText(
                                (last != null && !last.isEmpty() && !"-".equals(last))
                                        ? last : "Belum pernah donor");

                        cardResult.setVisibility(View.VISIBLE);

                        // Tombol Konfirmasi Kedatangan
                        btnConfirm.setOnClickListener(v -> confirmArrival(uid, name, blood));
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        Toast.makeText(ScanDonorActivity.this,
                                "Gagal mengakses database: " + error.getMessage(),
                                Toast.LENGTH_SHORT).show();
                    }
                });
    }

    /**
     * Konfirmasi kedatangan — tulis flag ke Firebase lalu kembali ke beranda RS.
     * Pendonor yang sedang di TicketActivity akan listen node ini dan auto-redirect
     * ke CheckupActivity saat statusnya berubah jadi "CONFIRMED".
     */
    private void confirmArrival(String donorUid, String donorName, String bloodType) {
        String arriveTime = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
                .format(new java.util.Date());

        // Node: checkins/{donorUid}  ← pendonor listen ini
        java.util.Map<String, Object> checkin = new java.util.HashMap<>();
        checkin.put("donorUid",    donorUid);
        checkin.put("donorName",   donorName);
        checkin.put("bloodType",   bloodType);
        checkin.put("arriveTime",  arriveTime);
        checkin.put("arrivedAt",   System.currentTimeMillis());
        checkin.put("status",      "CONFIRMED"); // ← flag yang didengar pendonor

        dbRef.child("checkins").child(donorUid).setValue(checkin)
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(this,
                            "✓ Kedatangan " + donorName + " dikonfirmasi!",
                            Toast.LENGTH_LONG).show();
                    finish(); // kembali ke beranda RS
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this,
                                "Gagal menyimpan: " + e.getMessage(),
                                Toast.LENGTH_SHORT).show());
    }
}
