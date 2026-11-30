package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import com.google.zxing.BarcodeFormat;
import com.journeyapps.barcodescanner.BarcodeEncoder;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class TicketActivity extends AppCompatActivity {

    private final Handler timerHandler = new Handler(Looper.getMainLooper());
    private Runnable timerRunnable;

    // Firebase listener — wajib di-remove saat activity hancur
    private DatabaseReference checkinRef;
    private ValueEventListener checkinListener;

    private String hospitalName;
    private String donorBloodType;
    private String requestId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ticket);

        // ── View references ──
        TextView  tvHospital  = findViewById(R.id.tv_ticket_hospital);
        TextView  tvSessionId = findViewById(R.id.tv_ticket_session_id);
        TextView  tvConfirmed = findViewById(R.id.tv_ticket_confirmed_badge);
        TextView  tvStep1Time = findViewById(R.id.tv_tl_step1_time);
        ImageView ivQr        = findViewById(R.id.iv_qr_code);
        Button    btnCancel   = findViewById(R.id.btn_cancel_ticket);

        // ── Data dari intent ──
        hospitalName  = getIntent().getStringExtra("HOSPITAL_NAME");
        donorBloodType = getIntent().getStringExtra("BLOOD_TYPE");
        requestId      = getIntent().getStringExtra("REQUEST_ID");

        if (hospitalName != null) {
            tvHospital.setText("Menuju " + hospitalName);
        }

        // ── UID sebagai konten QR ──
        String uid;
        if (DemoSessionManager.isDemoMode()) {
            uid = DemoSessionManager.getCurrentUid();
        } else if (FirebaseAuth.getInstance().getCurrentUser() != null) {
            uid = FirebaseAuth.getInstance().getCurrentUser().getUid();
        } else {
            uid = "UNKNOWN-UID";
        }

        // ── Session ID singkat dari UID ──
        String shortId = "DNR-" + uid.substring(0, Math.min(uid.length(), 7)).toUpperCase();
        tvSessionId.setText("ID sesi: " + shortId);

        // ── Waktu konfirmasi ──
        String confirmedTime = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
        tvConfirmed.setText("Dikonfirmasi · " + confirmedTime);

        // ── Waktu di timeline step 1 ──
        tvStep1Time.setText(new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date()));

        // ── Generate QR Code ──
        try {
            BarcodeEncoder encoder = new BarcodeEncoder();
            Bitmap bitmap = encoder.encodeBitmap(uid, BarcodeFormat.QR_CODE, 480, 480);
            ivQr.setImageBitmap(bitmap);
        } catch (Exception e) {
            e.printStackTrace();
        }

        // ── Tombol Batalkan ──
        if (btnCancel != null) {
            btnCancel.setOnClickListener(v -> {
                // Hapus node checkin jika ada (agar tidak salah trigger)
                if (!DemoSessionManager.isDemoMode()
                        && FirebaseAuth.getInstance().getCurrentUser() != null) {
                    FirebaseDatabase.getInstance(
                            "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app")
                            .getReference("checkins")
                            .child(FirebaseAuth.getInstance().getCurrentUser().getUid())
                            .removeValue();
                }
                Toast.makeText(this, "Kehadiran dibatalkan.", Toast.LENGTH_SHORT).show();
                finish();
            });
        }

        // ── Pasang listener realtime — tunggu RS konfirmasi ──
        listenForCheckinConfirmation(uid);
    }

    /**
     * Listen ke Firebase node checkins/{uid}.
     * Ketika RS menekan "Konfirmasi Kedatangan" di ScanDonorActivity,
     * node ini akan berisi status = "CONFIRMED" → auto-redirect ke CheckupActivity.
     */
    private void listenForCheckinConfirmation(String uid) {
        if (DemoSessionManager.isDemoMode()) return;

        DatabaseReference db = FirebaseDatabase.getInstance(
                "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app")
                .getReference();

        checkinRef = db.child("checkins").child(uid);

        // Hapus node lama dulu — mencegah trigger dari sesi sebelumnya
        // Listener baru dipasang hanya SETELAH node bersih
        checkinRef.removeValue().addOnCompleteListener(task -> {

            checkinListener = new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    if (!snapshot.exists()) return; // node kosong — belum scan

                    String status = snapshot.child("status").getValue(String.class);
                    if (!"CONFIRMED".equals(status)) return; // bukan konfirmasi RS

                    // RS sudah konfirmasi kedatangan lewat scan
                    String arriveTime = snapshot.child("arriveTime").getValue(String.class);
                    String blood      = snapshot.child("bloodType").getValue(String.class);
                    if (blood == null) blood = donorBloodType;

                    Intent intent = new Intent(TicketActivity.this, CheckupActivity.class);
                    intent.putExtra(CheckupActivity.EXTRA_HOSPITAL_NAME, hospitalName);
                    intent.putExtra(CheckupActivity.EXTRA_BLOOD_TYPE,    blood);
                    intent.putExtra(CheckupActivity.EXTRA_ARRIVE_TIME,   arriveTime);
                    intent.putExtra(CheckupActivity.EXTRA_REQUEST_ID,    requestId);
                    startActivity(intent);
                    finish();
                }

                @Override
                public void onCancelled(@NonNull DatabaseError error) {}
            };

            checkinRef.addValueEventListener(checkinListener);
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // Harus di-remove agar tidak memory leak
        if (checkinRef != null && checkinListener != null) {
            checkinRef.removeEventListener(checkinListener);
        }
        if (timerRunnable != null) {
            timerHandler.removeCallbacks(timerRunnable);
        }
    }
}
