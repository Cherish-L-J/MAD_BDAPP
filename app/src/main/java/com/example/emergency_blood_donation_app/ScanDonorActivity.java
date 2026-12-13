package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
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

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ScanDonorActivity extends AppCompatActivity {

    private DatabaseReference dbRef;
    private FirebaseAuth mAuth;

    private EditText etScanInput;
    private MaterialCardView cardNotFound;
    private android.widget.Button btnCheckManual;

    private String hospitalUid = "";
    private String hospitalName = "Rumah Sakit";
    private String expectedDonorUid = "";

    private final ActivityResultLauncher<ScanOptions> cameraScanner =
            registerForActivityResult(new ScanContract(), result -> {
                if (result.getContents() != null) {
                    String uid = result.getContents().trim();
                    etScanInput.setText(uid);
                    lookupDonorAndGoCheckup(uid);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_scan_donor);

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance(DonationFlowHelper.DB_URL).getReference();

        expectedDonorUid = getIntent().getStringExtra("EXPECTED_DONOR_UID");
        if (expectedDonorUid == null) expectedDonorUid = "";

        etScanInput    = findViewById(R.id.et_scan_input);
        cardNotFound   = findViewById(R.id.card_not_found);
        btnCheckManual = findViewById(R.id.btn_check_manual);

        if (btnCheckManual != null) {
            btnCheckManual.setEnabled(false);
            btnCheckManual.setAlpha(0.45f);
        }

        loadHospitalProfile();

        findViewById(R.id.btn_scan_back).setOnClickListener(v -> finish());

        View viewfinder = findViewById(R.id.card_qr_viewfinder);
        if (viewfinder != null) {
            viewfinder.setOnClickListener(v -> findViewById(R.id.btn_open_camera_scan).performClick());
        }

        etScanInput.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                validateManualInput(s.toString());
            }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });

        etScanInput.setOnEditorActionListener((v, actionId, event) -> {
            boolean isDone  = (actionId == EditorInfo.IME_ACTION_DONE);
            boolean isEnter = (event != null
                    && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN);
            if (isDone || isEnter) {
                String code = etScanInput.getText().toString().trim();
                if (btnCheckManual != null && btnCheckManual.isEnabled() && !code.isEmpty()) {
                    lookupDonorAndGoCheckup(code);
                }
                return true;
            }
            return false;
        });

        if (btnCheckManual != null) {
            btnCheckManual.setOnClickListener(v -> {
                String code = etScanInput.getText().toString().trim();
                if (code.isEmpty()) {
                    Toast.makeText(this, "Kolom kosong. Masukkan UID pendonor yang sesuai.", Toast.LENGTH_SHORT).show();
                } else {
                    lookupDonorAndGoCheckup(code);
                }
            });
        }

        findViewById(R.id.btn_open_camera_scan).setOnClickListener(v -> {
            ScanOptions options = new ScanOptions();
            options.setPrompt("Arahkan kamera ke QR Code pendonor");
            options.setOrientationLocked(true);
            options.setBeepEnabled(true);
            options.setBarcodeImageEnabled(false);
            cameraScanner.launch(options);
        });

        validateManualInput(etScanInput.getText().toString());
    }

    private void validateManualInput(String typedText) {
        if (btnCheckManual == null) return;
        String cleanTyped = typedText.trim();
        boolean isMatch = false;

        if (!cleanTyped.isEmpty() && expectedDonorUid != null && !expectedDonorUid.isEmpty()) {
            if (cleanTyped.equals(expectedDonorUid)) {
                isMatch = true;
            } else if (cleanTyped.equalsIgnoreCase("DNR-" + expectedDonorUid)) {
                isMatch = true;
            } else if (expectedDonorUid.length() >= 7 && cleanTyped.toLowerCase(Locale.ROOT).endsWith(expectedDonorUid.substring(0, 7).toLowerCase(Locale.ROOT))) {
                isMatch = true;
            } else if (cleanTyped.toUpperCase(Locale.ROOT).startsWith("DNR-") && expectedDonorUid.toLowerCase(Locale.ROOT).startsWith(cleanTyped.substring(4).trim().toLowerCase(Locale.ROOT))) {
                isMatch = true;
            }
        }

        if (isMatch) {
            btnCheckManual.setEnabled(true);
            btnCheckManual.setAlpha(1.0f);
        } else {
            btnCheckManual.setEnabled(false);
            btnCheckManual.setAlpha(0.45f);
        }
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

        if (expectedDonorUid.isEmpty()) {
            dbRef.child("emergency_requests").orderByChild("hospitalId").equalTo(hospitalUid)
                    .addListenerForSingleValueEvent(new ValueEventListener() {
                        @Override
                        public void onDataChange(@NonNull DataSnapshot reqsSnap) {
                            for (DataSnapshot req : reqsSnap.getChildren()) {
                                if ("ACTIVE".equals(req.child("status").getValue(String.class))) {
                                    String selUid = req.child("selectedDonorUid").getValue(String.class);
                                    if (selUid != null && !selUid.isEmpty()) {
                                        expectedDonorUid = selUid;
                                        validateManualInput(etScanInput.getText().toString());
                                        break;
                                    }
                                }
                            }
                        }
                        @Override public void onCancelled(@NonNull DatabaseError error) {}
                    });
        }
    }

    private void lookupDonorAndGoCheckup(String rawInput) {
        cardNotFound.setVisibility(View.GONE);
        String cleaned = rawInput.trim();

        // Jika input berupa ID Sesi pendek seperti "DNR-CGTOR9C"
        if (cleaned.toUpperCase(Locale.ROOT).startsWith("DNR-")) {
            String prefix = cleaned.substring(4).trim().toLowerCase(Locale.ROOT);
            if (prefix.isEmpty()) {
                showNotFound("Format ID sesi tidak valid: " + cleaned);
                return;
            }
            lookupBySessionPrefix(prefix, cleaned);
            return;
        }

        // Jika input berupa Firebase UID lengkap
        dbRef.child("Users").child(cleaned)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (snapshot.exists()) {
                            handleMatchedUserSnapshot(cleaned, snapshot);
                        } else if (cleaned.length() <= 10) {
                            // Fallback jika user mengetik 7 karakter prefix tanpa "DNR-"
                            lookupBySessionPrefix(cleaned.toLowerCase(Locale.ROOT), cleaned);
                        } else {
                            showNotFound("UID tidak ditemukan: " + cleaned + "\nPastikan QR Code atau ID Sesi valid.");
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        Toast.makeText(ScanDonorActivity.this,
                                "Gagal mengakses database: " + error.getMessage(),
                                Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void lookupBySessionPrefix(String prefixLower, String displayInput) {
        dbRef.child("Users").addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot usersSnap) {
                for (DataSnapshot user : usersSnap.getChildren()) {
                    String uid = user.getKey();
                    String role = user.child("role").getValue(String.class);
                    if (uid != null && "DONOR".equals(role)
                            && uid.toLowerCase(Locale.ROOT).startsWith(prefixLower)) {
                        handleMatchedUserSnapshot(uid, user);
                        return;
                    }
                }
                showNotFound("ID Sesi / UID tidak ditemukan: " + displayInput
                        + "\nPastikan kode sesuai dengan tiket pendonor.");
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(ScanDonorActivity.this,
                        "Gagal mengakses database: " + error.getMessage(),
                        Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void handleMatchedUserSnapshot(String uid, DataSnapshot snapshot) {
        String role = snapshot.child("role").getValue(String.class);
        if (!"DONOR".equals(role)) {
            showNotFound("QR Code / ID ini bukan milik akun pendonor.");
            return;
        }

        String name  = snapshot.child("name").getValue(String.class);
        String blood = snapshot.child("bloodType").getValue(String.class);
        Long   total = snapshot.child("totalDonation").getValue(Long.class);
        String last  = snapshot.child("lastDonationDate").getValue(String.class);

        String donorName = (name != null && !name.isEmpty()) ? name : "Pendonor";
        String bloodType = (blood != null && !blood.isEmpty()) ? blood : "—";
        long totalCount  = (total != null) ? total : 0L;
        String lastDate  = (last != null && !last.isEmpty() && !"-".equals(last))
                ? last : "Belum pernah donor";

        findRequestAndOpenCheckup(uid, donorName, bloodType, totalCount, lastDate);
    }

    private void showNotFound(String message) {
        cardNotFound.setVisibility(View.VISIBLE);
        TextView tvMsg = findViewById(R.id.tv_not_found_msg);
        if (tvMsg != null) tvMsg.setText(message);
    }

    private void findRequestAndOpenCheckup(String donorUid, String donorName, String bloodType,
                                           long totalDonation, String lastDonationDate) {
        if (hospitalUid.isEmpty()) {
            openCheckupPage(donorUid, donorName, bloodType, totalDonation, lastDonationDate, null);
            return;
        }

        dbRef.child("emergency_requests").orderByChild("hospitalId").equalTo(hospitalUid)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot reqsSnap) {
                        List<String> activeReqIds = new ArrayList<>();
                        for (DataSnapshot req : reqsSnap.getChildren()) {
                            if ("ACTIVE".equals(req.child("status").getValue(String.class))
                                    && req.getKey() != null) {
                                activeReqIds.add(req.getKey());
                            }
                        }

                        if (activeReqIds.isEmpty()) {
                            openCheckupPage(donorUid, donorName, bloodType, totalDonation, lastDonationDate, null);
                            return;
                        }

                        dbRef.child("applicants").addListenerForSingleValueEvent(new ValueEventListener() {
                            @Override
                            public void onDataChange(@NonNull DataSnapshot appRoot) {
                                String matchedReqId = null;
                                String matchedStatus = null;

                                for (String reqId : activeReqIds) {
                                    DataSnapshot appSnap = appRoot.child(reqId).child(donorUid);
                                    if (!appSnap.exists()) continue;
                                    String st = appSnap.child("status").getValue(String.class);
                                    if (DonationFlowHelper.STATUS_APPROVED.equals(st)
                                            || DonationFlowHelper.STATUS_ARRIVED.equals(st)
                                            || DonationFlowHelper.STATUS_DONATING.equals(st)) {
                                        matchedReqId = reqId;
                                        matchedStatus = st;
                                        break;
                                    }
                                }

                                if (matchedReqId != null && DonationFlowHelper.STATUS_APPROVED.equals(matchedStatus)) {
                                    String arriveTime = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
                                    dbRef.child("applicants").child(matchedReqId).child(donorUid)
                                            .child("status").setValue(DonationFlowHelper.STATUS_ARRIVED);
                                    dbRef.child("applicants").child(matchedReqId).child(donorUid)
                                            .child("arriveTime").setValue(arriveTime);

                                    Map<String, Object> checkin = new HashMap<>();
                                    checkin.put("donorUid",     donorUid);
                                    checkin.put("donorName",    donorName);
                                    checkin.put("bloodType",    bloodType);
                                    checkin.put("hospitalId",   hospitalUid);
                                    checkin.put("hospitalName", hospitalName);
                                    checkin.put("requestId",    matchedReqId);
                                    checkin.put("arriveTime",   arriveTime);
                                    checkin.put("arrivedAt",    System.currentTimeMillis());
                                    checkin.put("status",       DonationFlowHelper.STATUS_ARRIVED);
                                    dbRef.child("checkins").child(donorUid).setValue(checkin);
                                }

                                openCheckupPage(donorUid, donorName, bloodType, totalDonation, lastDonationDate, matchedReqId);
                            }

                            @Override
                            public void onCancelled(@NonNull DatabaseError error) {
                                openCheckupPage(donorUid, donorName, bloodType, totalDonation, lastDonationDate, null);
                            }
                        });
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        openCheckupPage(donorUid, donorName, bloodType, totalDonation, lastDonationDate, null);
                    }
                });
    }

    private void openCheckupPage(String donorUid, String donorName, String bloodType,
                                 long totalDonation, String lastDonationDate, String requestId) {
        Intent intent = new Intent(ScanDonorActivity.this, CheckupInputActivity.class);
        intent.putExtra(CheckupInputActivity.EXTRA_DONOR_UID,      donorUid);
        intent.putExtra(CheckupInputActivity.EXTRA_DONOR_NAME,     donorName);
        intent.putExtra(CheckupInputActivity.EXTRA_BLOOD_TYPE,     bloodType);
        intent.putExtra(CheckupInputActivity.EXTRA_TOTAL_DONATION, totalDonation);
        intent.putExtra(CheckupInputActivity.EXTRA_LAST_DONATION,  lastDonationDate);
        intent.putExtra(CheckupInputActivity.EXTRA_REQUEST_ID,     requestId);
        startActivity(intent);
        finish();
    }
}