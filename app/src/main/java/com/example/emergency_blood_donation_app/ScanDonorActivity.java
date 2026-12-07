package com.example.emergency_blood_donation_app;

import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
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

/**
 * ScanDonorActivity — Layar scan tiket pendonor untuk RS.
 *
 * Alur status:
 *  - APPROVED -> RS scan QR pendonor untuk verifikasi kedatangan (status jadi ARRIVED / tahap checkup).
 *    Percakapan/permintaan TIDAK dibereskan saat scan ini.
 *  - ARRIVED  -> RS dapat memverifikasi hasil checkup (layak -> DONATING, tidak layak -> NOT_ELIGIBLE).
 *  - DONATING -> RS dapat menampilkan QR Rumah Sakit untuk di-scan pendonor saat selesai donor.
 */
public class ScanDonorActivity extends AppCompatActivity {

    private DatabaseReference dbRef;
    private FirebaseAuth mAuth;

    private EditText etScanInput;
    private MaterialCardView cardResult, cardNotFound;
    private TextView tvResultName, tvResultBlood, tvResultTotal, tvResultLast, tvResultStage;
    private Button btnConfirm, btnRejectCheckup;

    private String hospitalUid = "";
    private String hospitalName = "Rumah Sakit";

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

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance(DonationFlowHelper.DB_URL).getReference();

        etScanInput      = findViewById(R.id.et_scan_input);
        cardResult       = findViewById(R.id.card_donor_result);
        cardNotFound     = findViewById(R.id.card_not_found);
        tvResultName     = findViewById(R.id.tv_result_name);
        tvResultBlood    = findViewById(R.id.tv_result_blood);
        tvResultTotal    = findViewById(R.id.tv_result_total);
        tvResultLast     = findViewById(R.id.tv_result_last);
        tvResultStage    = findViewById(R.id.tv_result_stage);
        btnConfirm       = findViewById(R.id.btn_confirm_arrival);
        btnRejectCheckup = findViewById(R.id.btn_reject_checkup);

        loadHospitalProfile();

        findViewById(R.id.btn_scan_back).setOnClickListener(v -> finish());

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

        findViewById(R.id.btn_check_manual).setOnClickListener(v -> {
            String uid = etScanInput.getText().toString().trim();
            if (uid.isEmpty()) {
                Toast.makeText(this, "Kolom kosong. Scan atau ketik UID.", Toast.LENGTH_SHORT).show();
            } else {
                lookupDonor(uid);
            }
        });

        findViewById(R.id.btn_open_camera_scan).setOnClickListener(v -> {
            ScanOptions options = new ScanOptions();
            options.setPrompt("Arahkan ke QR Code pendonor");
            options.setOrientationLocked(true);
            options.setBeepEnabled(true);
            options.setBarcodeImageEnabled(false);
            cameraScanner.launch(options);
        });
    }

    private void loadHospitalProfile() {
        if (DemoSessionManager.isDemoMode()) {
            hospitalUid  = DemoSessionManager.DEMO_HOSPITAL_UID;
            hospitalName = DemoSessionManager.DEMO_HOSPITAL_NAME;
            return;
        }
        if (mAuth.getCurrentUser() == null) return;
        hospitalUid = mAuth.getCurrentUser().getUid();
        dbRef.child("Users").child(hospitalUid).child("name")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        String n = snapshot.getValue(String.class);
                        if (n != null && !n.isEmpty()) hospitalName = n;
                    }
                    @Override public void onCancelled(@NonNull DatabaseError error) {}
                });
    }

    private void lookupDonor(String uid) {
        cardResult.setVisibility(View.GONE);
        cardNotFound.setVisibility(View.GONE);
        btnRejectCheckup.setVisibility(View.GONE);

        dbRef.child("Users").child(uid)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (!snapshot.exists()) {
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

                        findActiveRequestForDonor(uid, name != null ? name : "Pendonor",
                                blood != null ? blood : "—");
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
     * Cari permintaan aktif milik RS ini yang diikuti pendonor agar status
     * applicants/{requestId}/{donorUid} ikut diperbarui.
     */
    private void findActiveRequestForDonor(String donorUid, String donorName, String bloodType) {
        if (hospitalUid.isEmpty()) {
            bindDonorAction(donorUid, donorName, bloodType, null, DonationFlowHelper.STATUS_APPROVED);
            return;
        }

        dbRef.child("emergency_requests").orderByChild("hospitalId").equalTo(hospitalUid)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot reqsSnap) {
                        java.util.List<String> activeReqIds = new java.util.ArrayList<>();
                        for (DataSnapshot req : reqsSnap.getChildren()) {
                            if ("ACTIVE".equals(req.child("status").getValue(String.class))
                                    && req.getKey() != null) {
                                activeReqIds.add(req.getKey());
                            }
                        }

                        if (activeReqIds.isEmpty()) {
                            bindDonorAction(donorUid, donorName, bloodType, null,
                                    DonationFlowHelper.STATUS_APPROVED);
                            return;
                        }

                        dbRef.child("applicants").addListenerForSingleValueEvent(new ValueEventListener() {
                            @Override
                            public void onDataChange(@NonNull DataSnapshot appRoot) {
                                String matchedReqId = null;
                                String matchedStatus = DonationFlowHelper.STATUS_APPROVED;

                                for (String reqId : activeReqIds) {
                                    DataSnapshot appSnap = appRoot.child(reqId).child(donorUid);
                                    if (!appSnap.exists()) continue;
                                    String st = appSnap.child("status").getValue(String.class);
                                    if (DonationFlowHelper.STATUS_ARRIVED.equals(st)
                                            || DonationFlowHelper.STATUS_DONATING.equals(st)
                                            || DonationFlowHelper.STATUS_APPROVED.equals(st)) {
                                        matchedReqId = reqId;
                                        matchedStatus = st;
                                        break;
                                    }
                                }

                                bindDonorAction(donorUid, donorName, bloodType, matchedReqId, matchedStatus);
                            }

                            @Override
                            public void onCancelled(@NonNull DatabaseError error) {
                                bindDonorAction(donorUid, donorName, bloodType, null,
                                        DonationFlowHelper.STATUS_APPROVED);
                            }
                        });
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        bindDonorAction(donorUid, donorName, bloodType, null,
                                DonationFlowHelper.STATUS_APPROVED);
                    }
                });
    }

    private void bindDonorAction(String donorUid, String donorName, String bloodType,
                                 String requestId, String status) {
        cardResult.setVisibility(View.VISIBLE);
        btnRejectCheckup.setVisibility(View.GONE);

        int colorOk    = getResources().getColor(R.color.verified, getTheme());
        int colorAmber = getResources().getColor(R.color.amber, getTheme());

        if (DonationFlowHelper.STATUS_ARRIVED.equals(status)) {
            tvResultStage.setText("Tahap Checkup");
            tvResultStage.setTextColor(colorAmber);
            tvResultStage.setBackgroundResource(R.drawable.bg_badge_amber);

            btnConfirm.setText("📋 Input Hasil Checkup");
            btnConfirm.setOnClickListener(v -> {
                // Buka halaman input hasil checkup RS
                android.content.Intent intent = new android.content.Intent(
                        ScanDonorActivity.this, CheckupInputActivity.class);
                intent.putExtra(CheckupInputActivity.EXTRA_DONOR_UID,  donorUid);
                intent.putExtra(CheckupInputActivity.EXTRA_DONOR_NAME, donorName);
                intent.putExtra(CheckupInputActivity.EXTRA_BLOOD_TYPE, bloodType);
                intent.putExtra(CheckupInputActivity.EXTRA_REQUEST_ID, requestId);
                startActivity(intent);
            });

            btnRejectCheckup.setVisibility(View.GONE); // tombol reject ada di CheckupInputActivity
        } else if (DonationFlowHelper.STATUS_DONATING.equals(status)) {
            tvResultStage.setText("Sedang Donor Darah");
            tvResultStage.setTextColor(colorOk);
            tvResultStage.setBackgroundResource(R.drawable.bg_badge_ok);

            btnConfirm.setText("📱 Tampilkan QR Selesai untuk Pendonor");
            btnConfirm.setOnClickListener(v ->
                    DonationFlowHelper.showHospitalQrDialog(this, hospitalUid, hospitalName));
        } else {
            tvResultStage.setText("Menuju RS");
            tvResultStage.setTextColor(colorOk);
            tvResultStage.setBackgroundResource(R.drawable.bg_badge_ok);

            btnConfirm.setText("✓ Konfirmasi Kedatangan (Lanjut Checkup)");
            btnConfirm.setOnClickListener(v ->
                    confirmArrival(donorUid, donorName, bloodType, requestId));
        }
    }

    /**
     * Verifikasi kedatangan pendonor (status -> ARRIVED) untuk masuk tahap checkup.
     * Tidak langsung menyelesaikan permintaan atau percakapan.
     */
    private void confirmArrival(String donorUid, String donorName, String bloodType, String requestId) {
        String arriveTime = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
                .format(new java.util.Date());

        java.util.Map<String, Object> checkin = new java.util.HashMap<>();
        checkin.put("donorUid",     donorUid);
        checkin.put("donorName",    donorName);
        checkin.put("bloodType",    bloodType);
        checkin.put("hospitalId",   hospitalUid);
        checkin.put("hospitalName", hospitalName);
        if (requestId != null) checkin.put("requestId", requestId);
        checkin.put("arriveTime",   arriveTime);
        checkin.put("arrivedAt",    System.currentTimeMillis());
        checkin.put("status",       DonationFlowHelper.STATUS_ARRIVED);

        if (requestId != null && !requestId.isEmpty()) {
            dbRef.child("applicants").child(requestId).child(donorUid)
                    .child("status").setValue(DonationFlowHelper.STATUS_ARRIVED);
            dbRef.child("applicants").child(requestId).child(donorUid)
                    .child("arriveTime").setValue(arriveTime);
        }

        dbRef.child("checkins").child(donorUid).setValue(checkin)
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(this,
                            "✓ Kedatangan " + donorName + " diverifikasi! Lanjut tahap checkup.",
                            Toast.LENGTH_LONG).show();
                    finish();
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this,
                                "Gagal menyimpan: " + e.getMessage(),
                                Toast.LENGTH_SHORT).show());
    }
}
