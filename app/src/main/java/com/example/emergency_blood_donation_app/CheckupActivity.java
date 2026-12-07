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

import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * CheckupActivity — Layar status tahap Checkup & Proses Donor Darah untuk pendonor.
 *
 * Alur:
 *  1. ARRIVED      : Pendonor baru tiba (QR pendonor di-scan RS) -> menunggu hasil checkup RS.
 *  2. DONATING     : RS memverifikasi hasil checkup bagus/layak -> status "Sedang Mendonorkan Darah".
 *                    Pendonor dapat memindai QR Rumah Sakit setelah selesai mendonorkan darah.
 *  3. COMPLETED    : Pendonor selesai scan QR RS -> permintaan diselesaikan & tercatat ke riwayat.
 *  4. NOT_ELIGIBLE : Hasil checkup tidak layak -> pendonor diberi tahu.
 *
 * Percakapan (chat) dengan RS tetap aktif di setiap tahap.
 */
public class CheckupActivity extends AppCompatActivity {

    public static final String EXTRA_HOSPITAL_NAME = "HOSPITAL_NAME";
    public static final String EXTRA_HOSPITAL_ID   = "HOSPITAL_ID";
    public static final String EXTRA_BLOOD_TYPE    = "BLOOD_TYPE";
    public static final String EXTRA_ARRIVE_TIME   = "ARRIVE_TIME";
    public static final String EXTRA_REQUEST_ID    = "REQUEST_ID";
    public static final String EXTRA_AUTO_SCAN     = "AUTO_SCAN";

    private DatabaseReference dbRef;
    private FirebaseAuth mAuth;

    private String hospitalName;
    private String hospitalId;
    private String bloodType;
    private String arriveTime;
    private String requestId;
    private String donorUid;

    private DatabaseReference statusRef;
    private ValueEventListener statusListener;

    private MaterialCardView cardBanner;
    private TextView tvStatusBadge, tvIcon, tvTitle, tvArriveTime, tvDesc;
    private Button btnScanHospital, btnChat, btnHome;

    private boolean isCompleting = false;

    private final ActivityResultLauncher<ScanOptions> hospitalQrScanner =
            registerForActivityResult(new ScanContract(), result -> {
                if (result.getContents() != null) {
                    handleScannedHospitalQr(result.getContents());
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_checkup);

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance(DonationFlowHelper.DB_URL).getReference();

        hospitalName = getIntent().getStringExtra(EXTRA_HOSPITAL_NAME);
        hospitalId   = getIntent().getStringExtra(EXTRA_HOSPITAL_ID);
        bloodType    = getIntent().getStringExtra(EXTRA_BLOOD_TYPE);
        arriveTime   = getIntent().getStringExtra(EXTRA_ARRIVE_TIME);
        requestId    = getIntent().getStringExtra(EXTRA_REQUEST_ID);
        boolean autoScan = getIntent().getBooleanExtra(EXTRA_AUTO_SCAN, false);

        if (arriveTime == null || arriveTime.isEmpty()) {
            arriveTime = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
        }
        donorUid = (mAuth.getCurrentUser() != null) ? mAuth.getCurrentUser().getUid() : "";

        TextView tvHospital     = findViewById(R.id.tv_checkup_hospital);
        TextView tvHospitalName = findViewById(R.id.tv_checkup_hospital_name);
        TextView tvBlood        = findViewById(R.id.tv_checkup_blood);
        TextView tvTime         = findViewById(R.id.tv_checkup_time);

        cardBanner      = findViewById(R.id.card_checkup_banner);
        tvStatusBadge   = findViewById(R.id.tv_checkup_status_badge);
        tvIcon          = findViewById(R.id.tv_checkup_icon);
        tvTitle         = findViewById(R.id.tv_checkup_title);
        tvArriveTime    = findViewById(R.id.tv_checkup_arrive_time);
        tvDesc          = findViewById(R.id.tv_checkup_desc);
        btnScanHospital = findViewById(R.id.btn_checkup_scan_hospital);
        btnChat         = findViewById(R.id.btn_checkup_chat);
        btnHome         = findViewById(R.id.btn_checkup_home);

        tvHospital.setText(hospitalName != null ? hospitalName : "Rumah Sakit");
        tvHospitalName.setText(hospitalName != null ? hospitalName : "Rumah Sakit");
        tvBlood.setText(bloodType != null ? bloodType : "—");
        tvTime.setText(arriveTime);
        tvArriveTime.setText("Dikonfirmasi tiba pukul " + arriveTime);

        renderStage(DonationFlowHelper.STATUS_ARRIVED);

        btnScanHospital.setOnClickListener(v -> launchHospitalQrScanner());
        btnChat.setOnClickListener(v -> openChatWithHospital());
        btnHome.setOnClickListener(v -> {
            startActivity(new Intent(this, MainActivity.class));
            finishAffinity();
        });

        resolveHospitalIdIfMissing();
        listenStageUpdates();

        if (autoScan) {
            launchHospitalQrScanner();
        }
    }

    private void resolveHospitalIdIfMissing() {
        if (hospitalId != null && !hospitalId.isEmpty()) return;

        // Coba ambil dari emergency_requests jika requestId tersedia
        if (requestId != null && !requestId.isEmpty()) {
            dbRef.child("emergency_requests").child(requestId).child("hospitalId")
                    .addListenerForSingleValueEvent(new ValueEventListener() {
                        @Override
                        public void onDataChange(@NonNull DataSnapshot snapshot) {
                            String id = snapshot.getValue(String.class);
                            if (id != null && !id.isEmpty()) {
                                hospitalId = id;
                            } else {
                                // Fallback: coba ambil dari checkins pendonor
                                resolveHospitalIdFromCheckins();
                            }
                        }
                        @Override public void onCancelled(@NonNull DatabaseError error) {
                            resolveHospitalIdFromCheckins();
                        }
                    });
        } else {
            resolveHospitalIdFromCheckins();
        }
    }

    private void resolveHospitalIdFromCheckins() {
        if (donorUid.isEmpty()) return;
        dbRef.child("checkins").child(donorUid).child("hospitalId")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        String id = snapshot.getValue(String.class);
                        if (id != null && !id.isEmpty()) hospitalId = id;
                    }
                    @Override public void onCancelled(@NonNull DatabaseError error) {}
                });
    }

    private void listenStageUpdates() {
        if (donorUid.isEmpty()) return;

        if (requestId != null && !requestId.isEmpty()) {
            statusRef = dbRef.child("applicants").child(requestId).child(donorUid).child("status");
        } else {
            statusRef = dbRef.child("checkins").child(donorUid).child("status");
        }

        statusListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                String st = snapshot.getValue(String.class);
                if (st == null) return;
                renderStage(st);
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        statusRef.addValueEventListener(statusListener);
    }

    private void renderStage(String status) {
        int colorAmber        = getResources().getColor(R.color.amber, getTheme());
        int colorAmberSoft    = getResources().getColor(R.color.amber_soft, getTheme());
        int colorVerified     = getResources().getColor(R.color.verified, getTheme());
        int colorVerifiedSoft = getResources().getColor(R.color.verified_soft, getTheme());
        int colorUrgent       = getResources().getColor(R.color.urgent, getTheme());
        int colorUrgentSoft   = getResources().getColor(R.color.urgent_soft, getTheme());

        if (DonationFlowHelper.STATUS_DONATING.equals(status)) {
            tvStatusBadge.setText("Sedang Mendonorkan Darah");
            tvStatusBadge.setTextColor(colorVerified);
            tvStatusBadge.setBackgroundResource(R.drawable.bg_badge_ok);

            cardBanner.setCardBackgroundColor(colorVerifiedSoft);
            tvIcon.setText("🩸");
            tvTitle.setText("Sedang Mendonorkan Darah");
            tvDesc.setText("Hasil checkup dinyatakan layak oleh RS! Setelah selesai mendonorkan darah, scan QR dari rumah sakit.");
            btnScanHospital.setVisibility(View.VISIBLE);
        } else if (DonationFlowHelper.STATUS_COMPLETED.equals(status)) {
            tvStatusBadge.setText("Donor Selesai");
            tvStatusBadge.setTextColor(colorVerified);
            tvStatusBadge.setBackgroundResource(R.drawable.bg_badge_ok);

            cardBanner.setCardBackgroundColor(colorVerifiedSoft);
            tvIcon.setText("✓");
            tvTitle.setText("Donor Darah Selesai!");
            tvDesc.setText("Terima kasih! Permintaan telah diselesaikan dan donor Anda sudah tercatat di riwayat.");
            btnScanHospital.setVisibility(View.GONE);
        } else if (DonationFlowHelper.STATUS_NOT_ELIGIBLE.equals(status)) {
            tvStatusBadge.setText("Checkup Tidak Layak");
            tvStatusBadge.setTextColor(colorUrgent);
            tvStatusBadge.setBackgroundResource(R.drawable.bg_badge_urgent);

            cardBanner.setCardBackgroundColor(colorUrgentSoft);
            tvIcon.setText("!");
            tvTitle.setText("Belum Layak Donor Kali Ini");
            tvDesc.setText("Berdasarkan hasil checkup pihak rumah sakit, kondisi saat ini belum memenuhi syarat untuk donor.");
            btnScanHospital.setVisibility(View.GONE);
        } else {
            // ARRIVED / CONFIRMED -> tahap checkup
            tvStatusBadge.setText("Tahap Checkup");
            tvStatusBadge.setTextColor(colorAmber);
            tvStatusBadge.setBackgroundResource(R.drawable.bg_badge_amber);

            cardBanner.setCardBackgroundColor(colorAmberSoft);
            tvIcon.setText("🩺");
            tvTitle.setText("Kamu Sudah Tiba!");
            tvDesc.setText("Kedatangan terverifikasi. Ikuti pemeriksaan (checkup) dari petugas RS terlebih dahulu.");
            btnScanHospital.setVisibility(View.GONE);
        }
    }

    private void launchHospitalQrScanner() {
        ScanOptions options = new ScanOptions();
        options.setPrompt("Scan QR Code Rumah Sakit setelah selesai donor");
        options.setOrientationLocked(true);
        options.setBeepEnabled(true);
        options.setBarcodeImageEnabled(false);
        hospitalQrScanner.launch(options);
    }

    private void handleScannedHospitalQr(String contents) {
        if (isCompleting) return;

        String scannedHospitalUid = DonationFlowHelper.parseHospitalUidFromQr(contents);
        if (scannedHospitalUid == null) {
            Toast.makeText(this,
                    "QR Code tidak valid. Pastikan Anda memindai QR Selesai Donor dari Rumah Sakit.",
                    Toast.LENGTH_LONG).show();
            return;
        }

        // Jika hospitalId belum diketahui (async resolveHospitalIdIfMissing belum selesai),
        // tolak scan untuk mencegah pendonor scan QR RS yang salah.
        if (hospitalId == null || hospitalId.isEmpty()) {
            Toast.makeText(this,
                    "Data rumah sakit belum dimuat. Coba lagi dalam beberapa detik.",
                    Toast.LENGTH_LONG).show();
            return;
        }

        if (!hospitalId.equals(scannedHospitalUid)) {
            Toast.makeText(this,
                    "QR Code ini bukan milik " + (hospitalName != null ? hospitalName : "RS tujuan") + ".",
                    Toast.LENGTH_LONG).show();
            return;
        }

        isCompleting = true;
        btnScanHospital.setEnabled(false);
        btnScanHospital.setText("Menyelesaikan…");

        DonationFlowHelper.completeDonationAfterHospitalQrScan(
                dbRef,
                requestId,
                donorUid,
                hospitalName,
                bloodType,
                arriveTime,
                () -> {
                    isCompleting = false;
                    renderStage(DonationFlowHelper.STATUS_COMPLETED);
                    Toast.makeText(CheckupActivity.this,
                            "✓ Donor darah selesai dan tercatat di riwayat!",
                            Toast.LENGTH_LONG).show();
                });
    }

    private void openChatWithHospital() {
        if (donorUid.isEmpty()) {
            startActivity(new Intent(this, ChatListActivity.class));
            return;
        }

        if (hospitalId != null && !hospitalId.isEmpty()) {
            String chatId = hospitalId.compareTo(donorUid) < 0
                    ? hospitalId + "_" + donorUid
                    : donorUid + "_" + hospitalId;
            Intent intent = new Intent(this, ChatRoomActivity.class);
            intent.putExtra("ROOM_ID",           chatId);
            intent.putExtra("HOSPITAL_NAME",     hospitalName != null ? hospitalName : "Rumah Sakit");
            intent.putExtra("CURRENT_USER_ID",   donorUid);
            startActivity(intent);
            return;
        }

        dbRef.child("chats").addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                for (DataSnapshot chat : snapshot.getChildren()) {
                    String chatDonorId  = chat.child("donorId").getValue(String.class);
                    String chatReqId    = chat.child("requestId").getValue(String.class);
                    String chatHospName = chat.child("hospitalName").getValue(String.class);

                    if (donorUid.equals(chatDonorId) && requestId != null && requestId.equals(chatReqId)) {
                        Intent intent = new Intent(CheckupActivity.this, ChatRoomActivity.class);
                        intent.putExtra("ROOM_ID",         chat.getKey());
                        intent.putExtra("HOSPITAL_NAME",   chatHospName != null ? chatHospName : hospitalName);
                        intent.putExtra("CURRENT_USER_ID", donorUid);
                        startActivity(intent);
                        return;
                    }
                }
                startActivity(new Intent(CheckupActivity.this, ChatListActivity.class));
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (statusRef != null && statusListener != null) {
            statusRef.removeEventListener(statusListener);
        }
    }
}
