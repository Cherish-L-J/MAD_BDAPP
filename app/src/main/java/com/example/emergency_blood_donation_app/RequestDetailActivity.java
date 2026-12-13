package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.location.Location;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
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

    private DatabaseReference dbRef;
    private FirebaseAuth mAuth;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_request_detail);

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance(
                        "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app")
                .getReference();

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
        TextView tvDistance     = findViewById(R.id.tv_detail_distance);
        Button   btnWilling     = findViewById(R.id.btn_willing);
        Button   btnShare       = findViewById(R.id.btn_share_request);
        Button   btnNotNow      = findViewById(R.id.btn_not_now);

        tvSub.setText("Siaran Darurat · Menghitung jarak...");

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

        // Awalnya sembunyikan tombol "Saya Siap Donor" sampai profil golongan darah pendonor diverifikasi cocok
        btnWilling.setVisibility(View.GONE);

        if ((hospitalName == null || hospitalName.isEmpty() || bloodType == null || bloodType.isEmpty()) && requestId != null && !requestId.isEmpty()) {
            dbRef.child("emergency_requests").child(requestId).addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snap) {
                    if (!snap.exists()) return;
                    String hName = snap.child("hospitalName").getValue(String.class);
                    String bType = snap.child("bloodType").getValue(String.class);
                    Long bg = snap.child("bagsNeeded").getValue(Long.class);
                    if (bg == null) bg = snap.child("targetBags").getValue(Long.class);
                    String msg = snap.child("message").getValue(String.class);
                    Long ts = snap.child("timestamp").getValue(Long.class);

                    tvBloodBig.setText(bType != null ? bType : "?");
                    tvBagsLabel.setText((bg != null ? bg : 1) + " kantong dibutuhkan");
                    tvMsg.setText(msg != null && !msg.isEmpty() ? msg : "Tidak ada catatan tambahan.");
                    tvHospitalName.setText(hName != null ? hName : "Rumah Sakit");
                    if (ts != null) timestamp = ts;

                    if (GuestModeManager.isGuestMode()) {
                        btnWilling.setVisibility(View.VISIBLE);
                        btnWilling.setEnabled(true);
                        btnWilling.setText("Login untuk Mengajukan Diri");
                        btnWilling.setOnClickListener(v -> GuestModeManager.requireAuthOrWarn(RequestDetailActivity.this, "mengajukan diri sebagai pendonor"));
                        tvSub.setText("Mode Tamu (Lihat Saja)");
                    } else {
                        checkDonorEligibilityAndDistance(requestId, bType, tvSub, tvDistance, btnWilling);
                    }
                }
                @Override public void onCancelled(@NonNull DatabaseError error) {}
            });
        } else {
            if (GuestModeManager.isGuestMode()) {
                btnWilling.setVisibility(View.VISIBLE);
                btnWilling.setEnabled(true);
                btnWilling.setText("Login untuk Mengajukan Diri");
                btnWilling.setOnClickListener(v -> GuestModeManager.requireAuthOrWarn(this, "mengajukan diri sebagai pendonor"));
                tvSub.setText("Mode Tamu (Lihat Saja)");
            } else {
                checkDonorEligibilityAndDistance(requestId, bloodType, tvSub, tvDistance, btnWilling);
            }
        }

        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        btnNotNow.setOnClickListener(v -> finish());

        btnShare.setOnClickListener(v -> {
            String reqId = (requestId != null && !requestId.isEmpty()) ? requestId : "";
            String deepLinkUrl = "https://doomdoomteam-flame.vercel.app/#/broadcast/" + reqId;
            String shareText = "🚨 *BUTUH DONOR DARAH DARURAT* 🚨\n\n"
                    + "🏥 Rumah Sakit: " + (hospitalName != null ? hospitalName : "Rumah Sakit") + "\n"
                    + "🩸 Golongan Darah: " + (bloodType != null ? bloodType : "-") + " (" + bags + " kantong)\n"
                    + (message != null && !message.isEmpty() ? "📝 Keterangan: " + message + "\n" : "")
                    + "\n🔗 Tautan Aplikasi:\n" + deepLinkUrl
                    + "\n\nMohon bantu sebarkan atau buka aplikasi Urgent Blood & Medicine Rescue jika memenuhi syarat donor!";
            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType("text/plain");
            shareIntent.putExtra(Intent.EXTRA_TEXT, shareText);
            startActivity(Intent.createChooser(shareIntent, "Bagikan Permintaan Donor Darah"));
        });

        btnWilling.setOnClickListener(v -> {
            if (GuestModeManager.isGuestMode(RequestDetailActivity.this)) {
                GuestModeManager.requireAuthOrWarn(RequestDetailActivity.this, "mengajukan diri sebagai pendonor");
                return;
            }
            btnWilling.setEnabled(false);
            btnWilling.setText("Mengirim Pengajuan...");

            registerApplicant(requestId, hospitalName, bloodType, () -> {
                Intent intent = new Intent(this, WaitingApprovalActivity.class);
                intent.putExtra("HOSPITAL_NAME", hospitalName);
                intent.putExtra("BLOOD_TYPE",    bloodType);
                intent.putExtra("REQUEST_ID",    requestId);
                startActivity(intent);
                finish();
            });
        });

        startTimer();
    }

    private void checkDonorEligibilityAndDistance(String requestId, String recipientBlood,
                                                  TextView tvSub, TextView tvDistance, Button btnWilling) {
        if (DemoSessionManager.isDemoMode()) {
            btnWilling.setVisibility(View.VISIBLE);
            tvSub.setText("Dekat kamu · Mode Demo");
            return;
        }
        if (mAuth.getCurrentUser() == null) return;
        String donorUid = mAuth.getCurrentUser().getUid();

        dbRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot rootSnap) {
                if (isFinishing() || isDestroyed()) return;

                // 1. Evaluasi 7 kriteria kelayakan medis & waktu donor
                DonorEligibilityHelper.EligibilityResult eligibility =
                        DonorEligibilityHelper.evaluate(rootSnap, donorUid);

                String myBlood = rootSnap.child("Users").child(donorUid).child("bloodType").getValue(String.class);
                boolean isCompatible = (myBlood != null && recipientBlood != null)
                        && BloodCompatibilityHelper.canDonateTo(myBlood, recipientBlood);

                if (!eligibility.isEligible) {
                    // Tetap tampilkan tombol dalam keadaan nonaktif (abu-abu) agar jelas alasannya,
                    // sementara tombol Bagikan tetap bisa diklik
                    btnWilling.setVisibility(View.VISIBLE);
                    btnWilling.setEnabled(false);
                    btnWilling.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                            android.graphics.Color.parseColor("#BDBDBD")));
                    btnWilling.setText("Tidak Layak Donor");
                    Toast.makeText(RequestDetailActivity.this,
                            eligibility.detailReason + " Anda tetap dapat membagikan permintaan darurat ini.",
                            Toast.LENGTH_LONG).show();
                } else if (!isCompatible) {
                    btnWilling.setVisibility(View.GONE);
                    Toast.makeText(RequestDetailActivity.this,
                            "Golongan darah Anda (" + (myBlood != null ? myBlood : "-") + ") tidak cocok untuk pasien " + recipientBlood + ". Anda dapat membantu membagikan siaran ini.",
                            Toast.LENGTH_LONG).show();
                } else {
                    btnWilling.setVisibility(View.VISIBLE);
                    btnWilling.setEnabled(true);
                }

                // 2. Hitung jarak real-time pendonor ke RS
                Double dLat = rootSnap.child("available_donors").child(donorUid).child("lat").getValue(Double.class);
                Double dLng = rootSnap.child("available_donors").child(donorUid).child("lng").getValue(Double.class);

                String hospId = (requestId != null)
                        ? rootSnap.child("emergency_requests").child(requestId).child("hospitalId").getValue(String.class)
                        : null;
                if (hospId != null) {
                    Double hLat = rootSnap.child("Users").child(hospId).child("lat").getValue(Double.class);
                    Double hLng = rootSnap.child("Users").child(hospId).child("lng").getValue(Double.class);
                    if (dLat != null && dLng != null && hLat != null && hLng != null && hLat != 0.0) {
                        float[] res = new float[1];
                        Location.distanceBetween(dLat, dLng, hLat, hLng, res);
                        double km = res[0] / 1000.0;
                        String distText = (km < 1.0)
                                ? Math.max(10, Math.round(km * 1000)) + " m"
                                : String.format(Locale.getDefault(), "%.1f km", km);
                        tvSub.setText("Dekat kamu · " + distText);
                        if (tvDistance != null) tvDistance.setText(distText);
                        return;
                    }
                }
                tvSub.setText("Siaran Darurat Aktif");
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    private void registerApplicant(String requestId, String hospitalName,
                                   String bloodType, Runnable onDone) {
        if (DemoSessionManager.isDemoMode() || requestId == null || requestId.isEmpty()) {
            onDone.run();
            return;
        }
        if (mAuth.getCurrentUser() == null) {
            onDone.run();
            return;
        }

        String donorUid = mAuth.getCurrentUser().getUid();

        dbRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot rootSnap) {
                DataSnapshot snapshot = rootSnap.child("Users").child(donorUid);
                String donorName  = snapshot.child("name").getValue(String.class);
                String donorBlood = snapshot.child("bloodType").getValue(String.class);
                Long   total      = snapshot.child("totalDonation").getValue(Long.class);
                String lastDon    = snapshot.child("lastDonationDate").getValue(String.class);
                String height     = snapshot.child("height").getValue(String.class);
                String weight     = snapshot.child("weight").getValue(String.class);

                Double dLat = rootSnap.child("available_donors").child(donorUid).child("lat").getValue(Double.class);
                Double dLng = rootSnap.child("available_donors").child(donorUid).child("lng").getValue(Double.class);

                String hospId = rootSnap.child("emergency_requests").child(requestId).child("hospitalId").getValue(String.class);
                double distKm = 0.0;
                if (hospId != null && dLat != null && dLng != null) {
                    Double hLat = rootSnap.child("Users").child(hospId).child("lat").getValue(Double.class);
                    Double hLng = rootSnap.child("Users").child(hospId).child("lng").getValue(Double.class);
                    if (hLat != null && hLng != null && hLat != 0.0) {
                        float[] res = new float[1];
                        Location.distanceBetween(dLat, dLng, hLat, hLng, res);
                        distKm = res[0] / 1000.0;
                    }
                }

                Map<String, Object> applicantData = new HashMap<>();
                applicantData.put("donorUid",         donorUid);
                applicantData.put("donorName",        donorName  != null ? donorName  : "Pendonor");
                applicantData.put("bloodType",        donorBlood != null ? donorBlood : bloodType);
                applicantData.put("totalDonation",    total      != null ? total      : 0);
                applicantData.put("lastDonationDate", (lastDon != null && !lastDon.isEmpty()) ? lastDon : "Belum pernah donor");
                applicantData.put("height",           height     != null ? height     : "-");
                applicantData.put("weight",           weight     != null ? weight     : "-");
                applicantData.put("distanceKm",       distKm);
                applicantData.put("hospitalName",     hospitalName);
                applicantData.put("requestId",        requestId);
                applicantData.put("applyTime",        System.currentTimeMillis());
                applicantData.put("status",           "PENDING");

                dbRef.child("applicants").child(requestId).child(donorUid)
                        .setValue(applicantData)
                        .addOnSuccessListener(a -> onDone.run())
                        .addOnFailureListener(e -> onDone.run());
            }

            @Override
            public void onCancelled(@NonNull DatabaseError e) {
                onDone.run();
            }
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