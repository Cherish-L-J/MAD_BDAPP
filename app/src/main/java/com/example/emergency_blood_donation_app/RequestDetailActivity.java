package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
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

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class RequestDetailActivity extends AppCompatActivity {

    public static final String EXTRA_HOSPITAL_NAME = "HOSPITAL_NAME";
    public static final String EXTRA_BLOOD_TYPE    = "BLOOD_TYPE";
    public static final String EXTRA_BAGS_NEEDED   = "BAGS_NEEDED";
    public static final String EXTRA_MESSAGE       = "MESSAGE";
    public static final String EXTRA_TIMESTAMP     = "TIMESTAMP";
    public static final String EXTRA_BAGS_URGENT   = "IS_URGENT";
    public static final String EXTRA_URGENCY_LEVEL = "URGENCY_LEVEL";
    public static final String EXTRA_URGENCY_LABEL = "URGENCY_LABEL";
    public static final String EXTRA_REQUEST_ID    = "REQUEST_ID";

    private long timestamp;
    private final Handler timerHandler = new Handler(Looper.getMainLooper());
    private Runnable timerRunnable;
    private TextView tvTimer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_request_detail);

        String hospitalName = getIntent().getStringExtra(EXTRA_HOSPITAL_NAME);
        String bloodType    = getIntent().getStringExtra(EXTRA_BLOOD_TYPE);
        long   bags         = getIntent().getLongExtra(EXTRA_BAGS_NEEDED, 1);
        String message      = getIntent().getStringExtra(EXTRA_MESSAGE);
        timestamp           = getIntent().getLongExtra(EXTRA_TIMESTAMP, 0);
        boolean isUrgent    = getIntent().getBooleanExtra(EXTRA_BAGS_URGENT, false);
        int urgencyLevel    = getIntent().getIntExtra(EXTRA_URGENCY_LEVEL, isUrgent ? 1 : 3);
        String urgencyLabel = getIntent().getStringExtra(EXTRA_URGENCY_LABEL);
        String requestId    = getIntent().getStringExtra(EXTRA_REQUEST_ID);

        com.google.android.material.card.MaterialCardView cardUrgency =
                findViewById(R.id.card_detail_urgency);
        TextView tvSub          = findViewById(R.id.tv_detail_sub);
        TextView tvBadge        = findViewById(R.id.tv_detail_badge);
        tvTimer                 = findViewById(R.id.tv_detail_timer);
        TextView tvBloodBig     = findViewById(R.id.tv_detail_blood_big);
        TextView tvBagsLabel    = findViewById(R.id.tv_detail_bags_label);
        TextView tvMsg          = findViewById(R.id.tv_detail_message);
        TextView tvHospitalName = findViewById(R.id.tv_detail_hospital_name);
        Button   btnWilling     = findViewById(R.id.btn_willing);
        Button   btnNotNow      = findViewById(R.id.btn_not_now);

        tvSub.setText("Dekat kamu · —");

        int colorUrgent       = getResources().getColor(R.color.urgent,        getTheme());
        int colorUrgentSoft   = getResources().getColor(R.color.urgent_soft,   getTheme());
        int colorAmber        = getResources().getColor(R.color.amber,         getTheme());
        int colorAmberSoft    = getResources().getColor(R.color.amber_soft,    getTheme());
        int colorVerified     = getResources().getColor(R.color.verified,      getTheme());
        int colorVerifiedSoft = getResources().getColor(R.color.verified_soft, getTheme());

        final String badgeText;
        final int accentColor;
        final int softColor;
        if (urgencyLevel == 1) {
            badgeText   = (urgencyLabel != null && !urgencyLabel.isEmpty())
                    ? "● " + urgencyLabel : "● SANGAT URGENT";
            accentColor = colorUrgent;
            softColor   = colorUrgentSoft;
        } else if (urgencyLevel == 2) {
            badgeText   = (urgencyLabel != null && !urgencyLabel.isEmpty())
                    ? "● " + urgencyLabel : "● URGENT BIASA";
            accentColor = colorAmber;
            softColor   = colorAmberSoft;
        } else {
            badgeText   = (urgencyLabel != null && !urgencyLabel.isEmpty())
                    ? "● " + urgencyLabel : "● KEBUTUHAN DARAH BIASA";
            accentColor = colorVerified;
            softColor   = colorVerifiedSoft;
        }

        if (cardUrgency != null) cardUrgency.setCardBackgroundColor(softColor);
        tvBadge.setText(badgeText);
        tvBadge.setTextColor(accentColor);
        tvBadge.setBackgroundColor(softColor);
        tvTimer.setTextColor(accentColor);

        tvBloodBig.setText(bloodType != null ? bloodType : "?");
        tvBloodBig.setTextColor(accentColor);
        tvBagsLabel.setText(bags + " kantong dibutuhkan");
        tvMsg.setText((message != null && !message.isEmpty())
                ? message : "Tidak ada catatan tambahan.");
        tvHospitalName.setText(hospitalName != null ? hospitalName : "Rumah Sakit");

        findViewById(R.id.btn_back).setOnClickListener(v -> finish());

        btnWilling.setOnClickListener(v -> {
            btnWilling.setEnabled(false);
            btnWilling.setText("Menyimpan…");

            // Simpan kesediaan pendonor ke Firebase sebelum lanjut
            registerApplicant(requestId, hospitalName, bloodType, () -> {
                // Jangan buka TicketActivity dulu — tunggu RS menyetujui
                Intent intent = new Intent(this, WaitingApprovalActivity.class);
                intent.putExtra("HOSPITAL_NAME", hospitalName);
                intent.putExtra("BLOOD_TYPE",    bloodType);
                intent.putExtra("REQUEST_ID",    requestId);
                startActivity(intent);
                finish();
            });
        });

        btnNotNow.setOnClickListener(v -> {
            Toast.makeText(this, "Permintaan dilewati.", Toast.LENGTH_SHORT).show();
            finish();
        });

        startTimer();
    }

    /**
     * Simpan pendonor ke: applicants/{requestId}/{donorUid}/
     * Ini yang dibaca DonorApplicantsActivity di sisi RS.
     */
    private void registerApplicant(String requestId, String hospitalName,
                                   String bloodType, Runnable onDone) {
        if (requestId == null || requestId.isEmpty()) {
            onDone.run();
            return;
        }

        FirebaseAuth auth = FirebaseAuth.getInstance();
        if (auth.getCurrentUser() == null) {
            onDone.run();
            return;
        }

        String donorUid = auth.getCurrentUser().getUid();
        DatabaseReference dbRef = FirebaseDatabase.getInstance(
                "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app")
                .getReference();

        // Ambil data profil pendonor dulu
        dbRef.child("Users").child(donorUid)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        String donorName  = snapshot.child("name").getValue(String.class);
                        String donorBlood = snapshot.child("bloodType").getValue(String.class);
                        Long   total      = snapshot.child("totalDonation").getValue(Long.class);
                        String height     = snapshot.child("height").getValue(String.class);
                        String weight     = snapshot.child("weight").getValue(String.class);

        // Cek dulu apakah pendonor sudah pernah mendaftar ke request ini.
        // Jika sudah ada dengan status APPROVED/ARRIVED/DONATING, skip — jangan overwrite progres.
        // Jika COMPLETED atau NOT_ELIGIBLE, boleh mendaftar ulang (tulis ulang sebagai PENDING).
        dbRef.child("applicants").child(requestId).child(donorUid)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot existing) {
                        if (existing.exists()) {
                            String existingStatus = existing.child("status").getValue(String.class);
                            // Sedang dalam proses aktif — jangan timpa
                            if (DonationFlowHelper.STATUS_APPROVED.equals(existingStatus)
                                    || DonationFlowHelper.STATUS_ARRIVED.equals(existingStatus)
                                    || DonationFlowHelper.STATUS_DONATING.equals(existingStatus)) {
                                onDone.run();
                                return;
                            }
                            // COMPLETED atau NOT_ELIGIBLE → lanjut ke bawah untuk daftar ulang
                        }

                        // Belum ada atau masih PENDING — simpan / update
                        Map<String, Object> applicantData = new HashMap<>();
                        applicantData.put("donorUid",      donorUid);
                        applicantData.put("donorName",     donorName  != null ? donorName  : "Pendonor");
                        applicantData.put("bloodType",     donorBlood != null ? donorBlood : bloodType);
                        applicantData.put("totalDonation", total      != null ? total      : 0);
                        applicantData.put("height",        height     != null ? height     : "-");
                        applicantData.put("weight",        weight     != null ? weight     : "-");
                        applicantData.put("hospitalName",  hospitalName);
                        applicantData.put("requestId",     requestId);
                        applicantData.put("applyTime",     System.currentTimeMillis());
                        applicantData.put("status",        DonationFlowHelper.STATUS_PENDING);

                        dbRef.child("applicants").child(requestId).child(donorUid)
                                .setValue(applicantData)
                                .addOnSuccessListener(a -> onDone.run())
                                .addOnFailureListener(e -> onDone.run());
                    }
                    @Override public void onCancelled(@NonNull DatabaseError e) { onDone.run(); }
                });
                    }
                    @Override public void onCancelled(@NonNull DatabaseError e) { onDone.run(); }
                });
    }

    private void startTimer() {
        timerRunnable = new Runnable() {
            @Override
            public void run() {
                if (timestamp > 0) {
                    long elapsed = (System.currentTimeMillis() - timestamp) / 1000;
                    long h = elapsed / 3600;
                    long m = (elapsed % 3600) / 60;
                    long s = elapsed % 60;
                    tvTimer.setText(String.format(Locale.getDefault(),
                            "%02d:%02d:%02d", h, m, s));
                }
                timerHandler.postDelayed(this, 1000);
            }
        };
        timerHandler.post(timerRunnable);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (timerRunnable != null) timerHandler.removeCallbacks(timerRunnable);
    }
}
