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
            btnCancel.setOnClickListener(v ->
                    new androidx.appcompat.app.AlertDialog.Builder(this)
                            .setTitle("Batalkan Kehadiran?")
                            .setMessage("Apakah Anda yakin ingin membatalkan kehadiran?\n\n" +
                                        "RS akan diberi tahu bahwa Anda tidak bisa hadir.")
                            .setPositiveButton("Ya, Batalkan", (dialog, which) ->
                                    cancelAndGoBack(uid))
                            .setNegativeButton("Tidak", null)
                            .show()
            );
        }

        // ── Pasang listener realtime — tunggu RS konfirmasi ──
        listenForCheckinConfirmation(uid);
    }

    /**
     * Listen ke Firebase node checkins/{uid}.
     * Ketika RS memindai QR pendonor di ScanDonorActivity,
     * status berubah menjadi "ARRIVED" (tahap checkup) → auto-redirect ke CheckupActivity.
     */
    private void listenForCheckinConfirmation(String uid) {
        if (DemoSessionManager.isDemoMode()) return;

        DatabaseReference db = FirebaseDatabase.getInstance(DonationFlowHelper.DB_URL).getReference();
        checkinRef = db.child("checkins").child(uid);

        if (requestId != null && !requestId.isEmpty()) {
            db.child("applicants").child(requestId).child(uid).child("status")
                    .addListenerForSingleValueEvent(new ValueEventListener() {
                        @Override
                        public void onDataChange(@NonNull DataSnapshot statusSnap) {
                            String appStatus = statusSnap.getValue(String.class);
                            if (DonationFlowHelper.STATUS_ARRIVED.equals(appStatus)
                                    || "CONFIRMED".equals(appStatus)
                                    || DonationFlowHelper.STATUS_DONATING.equals(appStatus)) {
                                openCheckupScreen(null, donorBloodType, null);
                                return;
                            }
                            cleanOldCheckinAndAttachListener(uid);
                        }

                        @Override
                        public void onCancelled(@NonNull DatabaseError error) {
                            cleanOldCheckinAndAttachListener(uid);
                        }
                    });
        } else {
            cleanOldCheckinAndAttachListener(uid);
        }
    }

    private void cleanOldCheckinAndAttachListener(String uid) {
        checkinRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot existing) {
                boolean shouldClear = false;
                if (existing.exists()) {
                    String st = existing.child("status").getValue(String.class);
                    String req = existing.child("requestId").getValue(String.class);
                    if (DonationFlowHelper.STATUS_COMPLETED.equals(st)
                            || DonationFlowHelper.STATUS_NOT_ELIGIBLE.equals(st)
                            || (requestId != null && req != null && !requestId.equals(req))) {
                        shouldClear = true;
                    }
                }
                if (shouldClear) {
                    checkinRef.removeValue().addOnCompleteListener(t -> attachCheckinListener());
                } else {
                    attachCheckinListener();
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                attachCheckinListener();
            }
        });
    }

    private void attachCheckinListener() {
        checkinListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists()) return;

                String status = snapshot.child("status").getValue(String.class);
                if (!DonationFlowHelper.STATUS_ARRIVED.equals(status)
                        && !"CONFIRMED".equals(status)
                        && !DonationFlowHelper.STATUS_DONATING.equals(status)) {
                    return;
                }

                String arriveTime = snapshot.child("arriveTime").getValue(String.class);
                String blood      = snapshot.child("bloodType").getValue(String.class);
                String hospId     = snapshot.child("hospitalId").getValue(String.class);
                if (blood == null) blood = donorBloodType;

                openCheckupScreen(arriveTime, blood, hospId);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        checkinRef.addValueEventListener(checkinListener);
    }

    private void openCheckupScreen(String arriveTime, String blood, String hospId) {
        Intent intent = new Intent(TicketActivity.this, CheckupActivity.class);
        intent.putExtra(CheckupActivity.EXTRA_HOSPITAL_NAME, hospitalName);
        intent.putExtra(CheckupActivity.EXTRA_BLOOD_TYPE,    blood != null ? blood : donorBloodType);
        intent.putExtra(CheckupActivity.EXTRA_ARRIVE_TIME,   arriveTime);
        intent.putExtra(CheckupActivity.EXTRA_REQUEST_ID,    requestId);
        if (hospId != null) intent.putExtra(CheckupActivity.EXTRA_HOSPITAL_ID, hospId);
        startActivity(intent);
        finish();
    }

    private void cancelAndGoBack(String uid) {
        if (DemoSessionManager.isDemoMode() || uid.equals("UNKNOWN-UID")) {
            Toast.makeText(this, "Kehadiran dibatalkan.", Toast.LENGTH_SHORT).show();
            startActivity(new Intent(this, MainActivity.class));
            finish();
            return;
        }

        DatabaseReference dbRef = FirebaseDatabase.getInstance(
                "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app")
                .getReference();

        // 1. Hapus node checkin
        dbRef.child("checkins").child(uid).removeValue();

        // 2. Hapus applicant dan kurangi donorOnWayCount jika requestId tersedia
        if (requestId != null && !requestId.isEmpty()) {
            dbRef.child("applicants").child(requestId).child(uid).removeValue();

            dbRef.child("emergency_requests").child(requestId)
                    .child("donorOnWayCount")
                    .addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
                        @Override
                        public void onDataChange(
                                @androidx.annotation.NonNull com.google.firebase.database.DataSnapshot s) {
                            Long cur = s.getValue(Long.class);
                            long updated = (cur != null && cur > 0) ? cur - 1 : 0;
                            dbRef.child("emergency_requests").child(requestId)
                                    .child("donorOnWayCount").setValue(updated);
                        }
                        @Override
                        public void onCancelled(
                                @androidx.annotation.NonNull com.google.firebase.database.DatabaseError e) {}
                    });
        }

        Toast.makeText(this, "Kehadiran dibatalkan. RS telah diberi tahu.",
                Toast.LENGTH_SHORT).show();

        // Kembali ke beranda
        startActivity(new Intent(this, MainActivity.class));
        finish();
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
