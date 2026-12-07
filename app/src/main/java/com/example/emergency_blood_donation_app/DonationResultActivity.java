package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.card.MaterialCardView;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class DonationResultActivity extends AppCompatActivity {

    public static final String EXTRA_IS_SUCCESS       = "EXTRA_IS_SUCCESS";
    public static final String EXTRA_HOSPITAL_NAME    = "EXTRA_HOSPITAL_NAME";
    public static final String EXTRA_BLOOD_TYPE       = "EXTRA_BLOOD_TYPE";
    public static final String EXTRA_REQUEST_ID       = "EXTRA_REQUEST_ID";
    public static final String EXTRA_REJECTION_REASON = "EXTRA_REJECTION_REASON";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_donation_result);

        boolean isSuccess      = getIntent().getBooleanExtra(EXTRA_IS_SUCCESS, true);
        String hospitalName    = getIntent().getStringExtra(EXTRA_HOSPITAL_NAME);
        String bloodType       = getIntent().getStringExtra(EXTRA_BLOOD_TYPE);
        String requestId       = getIntent().getStringExtra(EXTRA_REQUEST_ID);
        String rejectionReason = getIntent().getStringExtra(EXTRA_REJECTION_REASON);

        if (hospitalName == null || hospitalName.isEmpty()) hospitalName = "Rumah Sakit Tujuan";
        if (bloodType == null || bloodType.isEmpty()) bloodType = "-";

        TextView tvBadge          = findViewById(R.id.tv_result_badge);
        TextView tvTitle          = findViewById(R.id.tv_result_title);
        TextView tvSubtitle       = findViewById(R.id.tv_result_subtitle);
        TextView tvHospital       = findViewById(R.id.tv_result_hospital);
        TextView tvBloodInfo      = findViewById(R.id.tv_result_blood_info);
        TextView tvCaseDesc       = findViewById(R.id.tv_result_case_desc);
        TextView tvDateTime       = findViewById(R.id.tv_result_datetime);

        MaterialCardView cardRejection = findViewById(R.id.card_rejection_reason);
        TextView tvRejectionDetail     = findViewById(R.id.tv_rejection_reason_detail);

        MaterialCardView cardGuidance  = findViewById(R.id.card_medical_guidance);
        TextView tvGuidanceHeader      = findViewById(R.id.tv_guidance_header);
        TextView tvGuidanceBody        = findViewById(R.id.tv_guidance_body);

        Button btnPrimary = findViewById(R.id.btn_result_primary);

        String nowStr = new SimpleDateFormat("dd MMM yyyy · HH:mm", Locale.getDefault()).format(new Date());
        tvHospital.setText("Rumah Sakit: " + hospitalName);
        tvBloodInfo.setText("Golongan Darah: " + bloodType);
        tvDateTime.setText("Waktu Konfirmasi: " + nowStr);

        if (isSuccess) {
            tvBadge.setText("● DONOR SELESAI & TERCATAT");
            tvBadge.setBackgroundColor(Color.parseColor("#E8F5E9"));
            tvBadge.setTextColor(Color.parseColor("#2E7D32"));

            tvTitle.setText("Terima Kasih, Donor Darah Anda Berhasil!");
            tvSubtitle.setText("Apresiasi setinggi-tingginya atas kepedulian Anda. Kontribusi darah Anda telah disalurkan kepada pihak rumah sakit dan tercatat di riwayat profil.");

            cardRejection.setVisibility(View.GONE);

            cardGuidance.setCardBackgroundColor(Color.parseColor("#F1F8E9"));
            cardGuidance.setStrokeColor(Color.parseColor("#C5E1A5"));
            tvGuidanceHeader.setText("HAL YANG PERLU DIPERHATIKAN SETELAH DONOR DARAH");
            tvGuidanceHeader.setTextColor(Color.parseColor("#2E7D32"));
            tvGuidanceBody.setText(
                    "1. Istirahat 10–15 menit di ruang tunggu sebelum berkendara atau beraktivitas.\n" +
                            "2. Perbanyak minum air putih (minimal 500 ml dalam 4 jam pertama) untuk memulihkan volume cairan tubuh.\n" +
                            "3. Pertahankan plester luka suntikan selama 4–6 jam dan jaga area tersebut tetap kering.\n" +
                            "4. Hindari mengangkat beban berat dengan lengan bekas donor atau berolahraga berat selama 24 jam.\n" +
                            "5. Konsumsi makanan bergizi kaya zat besi (daging merah, bayam, kacang-kacangan, hati) & vitamin C.\n" +
                            "6. Jika merasa pusing atau berkunang-kunang, segera duduk/berbaring dengan posisi kaki lebih tinggi.\n" +
                            "7. Jeda minimal donor darah berikutnya adalah 60–90 hari (8–12 minggu)."
            );

            btnPrimary.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#2E7D32")));
        } else {
            tvBadge.setText("● BELUM LOLOS SKRINING MEDIS");
            tvBadge.setBackgroundColor(Color.parseColor("#FFEBEE"));
            tvBadge.setTextColor(Color.parseColor("#C62828"));

            tvTitle.setText("Terima Kasih Atas Niat Baik Anda");
            tvSubtitle.setText("Berdasarkan pemeriksaan kesehatan offline oleh tim medis rumah sakit, Anda belum dapat melanjutkan proses donor pada sesi ini demi keselamatan Anda dan penerima darah.");

            cardRejection.setVisibility(View.VISIBLE);
            String reasonText = (rejectionReason != null && !rejectionReason.trim().isEmpty())
                    ? rejectionReason
                    : "Hasil pemeriksaan fisik/skrining kesehatan offline belum memenuhi standar kelayakan donor darah saat ini.";
            tvRejectionDetail.setText(reasonText);

            cardGuidance.setCardBackgroundColor(Color.parseColor("#FFFDE7"));
            cardGuidance.setStrokeColor(Color.parseColor("#FFF59D"));
            tvGuidanceHeader.setText("SARAN PEMULIHAN & PERSIAPAN DONOR BERIKUTNYA");
            tvGuidanceHeader.setTextColor(Color.parseColor("#F57F17"));
            tvGuidanceBody.setText(
                    "• Pastikan tidur cukup minimal 6–8 jam pada malam sebelum mendonorkan darah.\n" +
                            "• Konsumsi makanan bergizi dan kaya zat besi serta minum air putih yang cukup sebelum pemeriksaan.\n" +
                            "• Hindari konsumsi obat-obatan tertentu (seperti aspirin/antibiotik) menjelang hari donor sesuai anjuran dokter.\n" +
                            "• Anda dapat kembali mendaftar pada permintaan darah berikutnya setelah kondisi fisik kembali prima."
            );

            btnPrimary.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#C62828")));
        }

        // Ambil detail kasus dari Firebase jika requestId tersedia
        if (requestId != null && !requestId.isEmpty()) {
            DatabaseReference reqRef = FirebaseDatabase.getInstance(
                            "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app")
                    .getReference().child("emergency_requests").child(requestId);
            reqRef.addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snap) {
                    if (!snap.exists()) return;
                    String hName = snap.child("hospitalName").getValue(String.class);
                    String bt = snap.child("bloodType").getValue(String.class);
                    Long bags = snap.child("bagsNeeded").getValue(Long.class);
                    String msg = snap.child("message").getValue(String.class);
                    String urgLabel = snap.child("urgencyLabel").getValue(String.class);

                    if (hName != null && !hName.isEmpty()) {
                        tvHospital.setText("Rumah Sakit: " + hName);
                    }
                    String bagStr = (bags != null) ? " · Kebutuhan " + bags + " kantong" : "";
                    String urgStr = (urgLabel != null && !urgLabel.isEmpty()) ? " (" + urgLabel + ")" : "";
                    tvBloodInfo.setText("Golongan Darah: " + (bt != null ? bt : "-") + bagStr + urgStr);

                    if (msg != null && !msg.isEmpty()) {
                        tvCaseDesc.setText("Detail Permintaan: " + msg);
                    } else {
                        tvCaseDesc.setText("ID Kasus: " + requestId);
                    }
                }

                @Override
                public void onCancelled(@NonNull DatabaseError error) {}
            });
        } else {
            tvCaseDesc.setText("Status Sesi: Selesai diproses rumah sakit");
        }

        btnPrimary.setOnClickListener(v -> goHome());
    }

    private void goHome() {
        Intent home = new Intent(DonationResultActivity.this, MainActivity.class);
        home.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(home);
        finish();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        goHome();
    }
}