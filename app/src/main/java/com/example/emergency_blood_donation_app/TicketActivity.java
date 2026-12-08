package com.example.emergency_blood_donation_app;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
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
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class TicketActivity extends AppCompatActivity {

    private final Handler timerHandler = new Handler(Looper.getMainLooper());
    private Runnable timerRunnable;

    private DatabaseReference checkinRef;
    private ValueEventListener checkinListener;

    private String hospitalName;
    private String donorBloodType;
    private String requestId;
    private boolean resultOpened = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ticket);

        TextView  tvHospital  = findViewById(R.id.tv_ticket_hospital);
        TextView  tvSessionId = findViewById(R.id.tv_ticket_session_id);
        TextView  tvDonorUid  = findViewById(R.id.tv_ticket_donor_uid);
        TextView  tvConfirmed = findViewById(R.id.tv_ticket_confirmed_badge);
        TextView  tvStep1Time = findViewById(R.id.tv_tl_step1_time);
        ImageView ivQr        = findViewById(R.id.iv_qr_code);
        Button    btnCancel   = findViewById(R.id.btn_cancel_ticket);

        hospitalName   = getIntent().getStringExtra("HOSPITAL_NAME");
        donorBloodType = getIntent().getStringExtra("BLOOD_TYPE");
        requestId      = getIntent().getStringExtra("REQUEST_ID");

        if (hospitalName != null) {
            tvHospital.setText("Menuju " + hospitalName);
        }

        String uid;
        if (DemoSessionManager.isDemoMode()) {
            uid = DemoSessionManager.getCurrentUid();
        } else if (FirebaseAuth.getInstance().getCurrentUser() != null) {
            uid = FirebaseAuth.getInstance().getCurrentUser().getUid();
        } else {
            uid = "UNKNOWN-UID";
        }

        String shortId = "DNR-" + uid.substring(0, Math.min(uid.length(), 7)).toUpperCase();
        tvSessionId.setText("ID sesi: " + shortId);

        if (tvDonorUid != null) {
            tvDonorUid.setText("UID: " + uid + "  (ketuk salin)");
            tvDonorUid.setOnClickListener(v -> {
                ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (clipboard != null) {
                    clipboard.setPrimaryClip(ClipData.newPlainText("Donor UID", uid));
                    Toast.makeText(this, "UID pendonor disalin!", Toast.LENGTH_SHORT).show();
                }
            });
        }

        String confirmedTime = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
        tvConfirmed.setText("Dikonfirmasi · " + confirmedTime);

        tvStep1Time.setText(new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date()));

        try {
            BarcodeEncoder encoder = new BarcodeEncoder();
            Bitmap bitmap = encoder.encodeBitmap(uid, BarcodeFormat.QR_CODE, 480, 480);
            ivQr.setImageBitmap(bitmap);
        } catch (Exception e) {
            e.printStackTrace();
        }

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

        listenForCheckinConfirmation(uid);

        Button btnTicketRoute = findViewById(R.id.btn_ticket_route);
        Button btnTicketChat  = findViewById(R.id.btn_ticket_chat);

        if (btnTicketRoute != null || btnTicketChat != null) {
            String myUid = (FirebaseAuth.getInstance().getCurrentUser() != null)
                    ? FirebaseAuth.getInstance().getCurrentUser().getUid() : "";
            DatabaseReference db = FirebaseDatabase.getInstance(
                    "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app").getReference();

            if (requestId != null && !requestId.isEmpty()) {
                db.child("emergency_requests").child(requestId).addListenerForSingleValueEvent(
                        new ValueEventListener() {
                            @Override
                            public void onDataChange(@NonNull DataSnapshot reqSnap) {
                                String hospId = reqSnap.child("hospitalId").getValue(String.class);
                                String hName  = reqSnap.child("hospitalName").getValue(String.class);
                                final String finalHospId   = (hospId != null) ? hospId : "";
                                final String finalHospName = (hName != null && !hName.isEmpty())
                                        ? hName : (hospitalName != null ? hospitalName : "Rumah Sakit");

                                if (btnTicketRoute != null) {
                                    btnTicketRoute.setOnClickListener(v -> {
                                        Intent mapIntent = new Intent(TicketActivity.this, DonorMapActivity.class);
                                        if (!finalHospId.isEmpty()) {
                                            mapIntent.putExtra("FOCUS_HOSPITAL_UID", finalHospId);
                                        }
                                        startActivity(mapIntent);
                                    });
                                }

                                if (btnTicketChat != null) {
                                    btnTicketChat.setOnClickListener(v -> {
                                        if (!finalHospId.isEmpty() && !myUid.isEmpty()) {
                                            String roomId = (myUid.compareTo(finalHospId) < 0)
                                                    ? (myUid + "_" + finalHospId)
                                                    : (finalHospId + "_" + myUid);
                                            Intent chatIntent = new Intent(TicketActivity.this, ChatRoomActivity.class);
                                            chatIntent.putExtra("ROOM_ID", roomId);
                                            chatIntent.putExtra("HOSPITAL_NAME", finalHospName);
                                            chatIntent.putExtra("PARTNER_UID", finalHospId);
                                            chatIntent.putExtra("CURRENT_USER_ID", myUid);
                                            startActivity(chatIntent);
                                        } else {
                                            startActivity(new Intent(TicketActivity.this, ChatListActivity.class));
                                        }
                                    });
                                }
                            }

                            @Override
                            public void onCancelled(@NonNull DatabaseError error) {}
                        });
            }
        }
    }

    private void listenForCheckinConfirmation(String uid) {
        if (DemoSessionManager.isDemoMode()) return;

        DatabaseReference db = FirebaseDatabase.getInstance(DonationFlowHelper.DB_URL).getReference();
        checkinRef = (requestId != null && !requestId.isEmpty())
                ? db.child("applicants").child(requestId).child(uid)
                : db.child("checkins").child(uid);

        checkinListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists() || resultOpened) return;
                String status = snapshot.child("status").getValue(String.class);
                if (status == null) return;

                if ("NOT_ELIGIBLE".equals(status) || "REJECTED".equals(status)) {
                    String reason = snapshot.child("rejectionReason").getValue(String.class);
                    openFinalResultPage(false, reason);
                } else if ("CANCELLED".equals(status)) {
                    openFinalResultPage(false, "Permintaan darah darurat ini telah dibatalkan oleh pihak rumah sakit.");
                } else if ("COMPLETED".equals(status)) {
                    openFinalResultPage(true, null);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        checkinRef.addValueEventListener(checkinListener);
    }

    private void openFinalResultPage(boolean isSuccess, String rejectionReason) {
        if (isFinishing() || isDestroyed() || resultOpened) return;
        resultOpened = true;

        Intent resultIntent = new Intent(TicketActivity.this, DonationResultActivity.class);
        resultIntent.putExtra(DonationResultActivity.EXTRA_IS_SUCCESS, isSuccess);
        resultIntent.putExtra(DonationResultActivity.EXTRA_HOSPITAL_NAME, hospitalName);
        resultIntent.putExtra(DonationResultActivity.EXTRA_BLOOD_TYPE, donorBloodType);
        resultIntent.putExtra(DonationResultActivity.EXTRA_REQUEST_ID, requestId);
        if (rejectionReason != null) {
            resultIntent.putExtra(DonationResultActivity.EXTRA_REJECTION_REASON, rejectionReason);
        }
        startActivity(resultIntent);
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

        String dateStr = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(new Date());
        String timeStr = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
        Map<String, Object> cancelHistory = new HashMap<>();
        cancelHistory.put("hospitalName", hospitalName != null ? hospitalName : "Rumah Sakit");
        cancelHistory.put("bloodType", donorBloodType != null ? donorBloodType : "-");
        cancelHistory.put("date", dateStr);
        cancelHistory.put("arriveTime", timeStr);
        cancelHistory.put("timestamp", System.currentTimeMillis());
        cancelHistory.put("requestId", requestId != null ? requestId : "");
        cancelHistory.put("status", "DIBATALKAN");
        cancelHistory.put("rejectionReason", "Kehadiran dibatalkan oleh pendonor sebelum proses donor berlangsung.");
        dbRef.child("donorHistory").child(uid).push().setValue(cancelHistory);

        dbRef.child("checkins").child(uid).removeValue();

        if (requestId != null && !requestId.isEmpty()) {
            dbRef.child("applicants").child(requestId).child(uid).removeValue();

            dbRef.child("emergency_requests").child(requestId)
                    .child("donorOnWayCount")
                    .addListenerForSingleValueEvent(new ValueEventListener() {
                        @Override
                        public void onDataChange(@NonNull DataSnapshot s) {
                            Long cur = s.getValue(Long.class);
                            long updated = (cur != null && cur > 0) ? cur - 1 : 0;
                            dbRef.child("emergency_requests").child(requestId)
                                    .child("donorOnWayCount").setValue(updated);
                        }
                        @Override
                        public void onCancelled(@NonNull DatabaseError e) {}
                    });
        }

        Toast.makeText(this, "Kehadiran dibatalkan & dicatat di riwayat. RS telah diberi tahu.",
                Toast.LENGTH_SHORT).show();

        startActivity(new Intent(this, MainActivity.class));
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (checkinRef != null && checkinListener != null) {
            checkinRef.removeEventListener(checkinListener);
        }
        if (timerRunnable != null) {
            timerHandler.removeCallbacks(timerRunnable);
        }
    }
}