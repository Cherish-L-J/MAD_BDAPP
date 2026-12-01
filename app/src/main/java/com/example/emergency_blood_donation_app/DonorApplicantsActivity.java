package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class DonorApplicantsActivity extends AppCompatActivity {

    private LinearLayout applicantsContainer;
    private LinearLayout layoutSelectedInfo;
    private TextView tvSelectedStatus;
    private TextView tvReqSummary;
    private Button btnFinishProcess;

    private ImageView ivStep1, ivStep2, ivStep3;
    private TextView tvStep1, tvStep2, tvStep3;

    private String currentStep = "STEP_1"; // STEP_1, STEP_2, STEP_3
    private String selectedDonorName = "";
    private String broadcastId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_donor_applicant);

        applicantsContainer = findViewById(R.id.applicants_container);
        layoutSelectedInfo = findViewById(R.id.layout_selected_info);
        tvSelectedStatus = findViewById(R.id.tv_selected_status);
        tvReqSummary = findViewById(R.id.tv_req_summary);
        btnFinishProcess = findViewById(R.id.btn_finish_process);

        ivStep1 = findViewById(R.id.iv_step1);
        ivStep2 = findViewById(R.id.iv_step2);
        ivStep3 = findViewById(R.id.iv_step3);
        tvStep1 = findViewById(R.id.tv_step1);
        tvStep2 = findViewById(R.id.tv_step2);
        tvStep3 = findViewById(R.id.tv_step3);

        if (applicantsContainer == null || btnFinishProcess == null) {
            Toast.makeText(this, "Layout daftar pendonor tidak lengkap.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        broadcastId = getIntent().getStringExtra("BROADCAST_ID");
        if (broadcastId == null || broadcastId.trim().isEmpty()) {
            Toast.makeText(this, "ID broadcast tidak ditemukan.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        if (tvReqSummary != null) {
            tvReqSummary.setText("Broadcast ID: " + broadcastId);
        }

        // --- SIMULASI DATA DUMMY (Diurutkan berdasarkan jarak) ---
        List<DonorApplicant> applicants = new ArrayList<>();
        applicants.add(createDummy("Pendonor #217", "O-", true, 2, 2.4f));
        applicants.add(createDummy("Pendonor #905", "O-", true, 11, 3.1f));
        applicants.add(createDummy("Pendonor #482", "O-", true, 6, 1.2f)); // Terdekat

        Collections.sort(applicants, (a1, a2) -> Float.compare(a1.distanceKm, a2.distanceKm));

        for (DonorApplicant applicant : applicants) {
            addApplicantToView(applicant);
        }

        btnFinishProcess.setOnClickListener(v -> {
            Toast.makeText(this, "Proses Verifikasi Selesai!", Toast.LENGTH_SHORT).show();
            startActivity(new Intent(DonorApplicantsActivity.this, HospitalHomeActivity.class));
            finish();
        });
    }

    private void addApplicantToView(DonorApplicant applicant) {
        if (applicant == null || applicantsContainer == null) return;

        View view = LayoutInflater.from(this).inflate(R.layout.item_applicants, applicantsContainer, false);

        TextView tvName = view.findViewById(R.id.tv_app_name);
        TextView tvDetails = view.findViewById(R.id.tv_app_details);
        TextView tvDistance = view.findViewById(R.id.tv_app_distance);
        LinearLayout layoutExpand = view.findViewById(R.id.layout_expand);
        Button btnSelect = view.findViewById(R.id.btn_select_applicant);
        MaterialCardView card = view.findViewById(R.id.card_applicant);

        if (tvName == null || tvDetails == null || tvDistance == null
                || layoutExpand == null || btnSelect == null || card == null) {
            return;
        }

        String name = applicant.name != null ? applicant.name : "Pendonor";
        String bloodType = applicant.bloodType != null ? applicant.bloodType : "-";
        String verifiedLabel = applicant.isVerified ? "Terverifikasi" : "Belum verifikasi";

        tvName.setText(name);
        tvDetails.setText(bloodType + " • " + verifiedLabel + " • " + applicant.totalDonations + "x donor");
        tvDistance.setText(String.format(Locale.getDefault(), "%.1f km", applicant.distanceKm));

        card.setOnClickListener(v -> {
            if (layoutExpand.getVisibility() == View.GONE) {
                layoutExpand.setVisibility(View.VISIBLE);
            } else {
                layoutExpand.setVisibility(View.GONE);
            }
        });

        btnSelect.setOnClickListener(v -> {
            layoutExpand.setVisibility(View.GONE);
            tvDistance.setText("Terpilih");
            tvDistance.setTextColor(Color.parseColor("#388E3C"));
            selectedDonorName = name;
            updateSelectedDonorUI(applicant);
        });

        applicantsContainer.addView(view);
    }

    private void updateSelectedDonorUI(DonorApplicant applicant) {
        if (applicant == null) return;

        if (tvSelectedStatus != null) {
            tvSelectedStatus.setVisibility(View.GONE);
        }
        if (layoutSelectedInfo != null) {
            layoutSelectedInfo.setVisibility(View.VISIBLE);
        }

        TextView tvName = findViewById(R.id.tv_sel_name);
        TextView tvEta = findViewById(R.id.tv_sel_eta);

        String name = applicant.name != null ? applicant.name : "Pendonor";
        if (tvName != null) {
            tvName.setText(name);
        }
        if (tvEta != null) {
            tvEta.setText("Estimasi Tiba: " + Math.round(applicant.distanceKm * 5) + " menit");
        }

        currentStep = "STEP_2";
        if (ivStep1 != null) {
            ivStep1.setImageResource(android.R.drawable.checkbox_on_background);
        }
        if (tvStep1 != null) {
            tvStep1.setText("Pendonor Terpilih");
            tvStep1.setTextColor(Color.parseColor("#388E3C"));
        }

        if (ivStep2 != null) {
            ivStep2.setImageResource(android.R.drawable.checkbox_on_background);
        }
        if (tvStep2 != null) {
            tvStep2.setText("Menunggu Kehadiran");
            tvStep2.setTextColor(Color.parseColor("#1976D2"));
        }

        if (btnFinishProcess != null) {
            btnFinishProcess.setEnabled(true);
            btnFinishProcess.setBackgroundTintList(
                    ColorStateList.valueOf(Color.parseColor("#388E3C")));
        }
    }

    private DonorApplicant createDummy(String name, String blood, boolean verified, int total, float distance) {
        DonorApplicant d = new DonorApplicant();
        d.name = name;
        d.bloodType = blood;
        d.isVerified = verified;
        d.totalDonations = total;
        d.distanceKm = distance;
        return d;
    }
}
