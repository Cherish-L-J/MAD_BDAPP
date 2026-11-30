package com.example.emergency_blood_donation_app;

import android.content.Intent;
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
import java.util.Comparator;
import java.util.List;

public class DonorApplicantsActivity extends AppCompatActivity {

    private LinearLayout applicantsContainer;
    private LinearLayout layoutSelectedInfo;
    private TextView tvSelectedStatus;
    private Button btnFinishProcess;

    private ImageView ivStep1, ivStep2, ivStep3;
    private TextView tvStep1, tvStep2, tvStep3;

    private String currentStep = "STEP_1"; // STEP_1, STEP_2, STEP_3
    private String selectedDonorName = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_donor_applicant);

        applicantsContainer = findViewById(R.id.applicants_container);
        layoutSelectedInfo = findViewById(R.id.layout_selected_info);
        tvSelectedStatus = findViewById(R.id.tv_selected_status);
        btnFinishProcess = findViewById(R.id.btn_finish_process);

        ivStep1 = findViewById(R.id.iv_step1);
        ivStep2 = findViewById(R.id.iv_step2);
        ivStep3 = findViewById(R.id.iv_step3);
        tvStep1 = findViewById(R.id.tv_step1);
        tvStep2 = findViewById(R.id.tv_step2);
        tvStep3 = findViewById(R.id.tv_step3);

        // Ambil data dari Intent (misal: ID Broadcast)
        String broadcastId = getIntent().getStringExtra("BROADCAST_ID");

        // --- SIMULASI DATA DUMMY (Diurutkan berdasarkan jarak) ---
        List<DonorApplicant> applicants = new ArrayList<>();
        applicants.add(createDummy("Pendonor #217", "O-", true, 2, 2.4f));
        applicants.add(createDummy("Pendonor #905", "O-", true, 11, 3.1f));
        applicants.add(createDummy("Pendonor #482", "O-", true, 6, 1.2f)); // Terdekat

        Collections.sort(applicants, (a1, a2) -> Float.compare(a1.distanceKm, a2.distanceKm));
        Collections.sort(applicants, (a1, a2) -> Float.compare(a1.distanceKm, a2.distanceKm));

        for (DonorApplicant applicant : applicants) {
            addApplicantToView(applicant);
        }

        // Aksi Tombol Siap Donor
        btnFinishProcess.setOnClickListener(v -> {
            Toast.makeText(this, "Proses Verifikasi Selesai!", Toast.LENGTH_SHORT).show();
            // Nanti diarahkan ke halaman Sertifikat (Mockup 4)
            startActivity(new Intent(DonorApplicantsActivity.this, HospitalHomeActivity.class));
            finish();
        });
    }

    private void addApplicantToView(DonorApplicant applicant) {
        View view = LayoutInflater.from(this).inflate(R.layout.item_applicants, applicantsContainer, false);

        TextView tvName = view.findViewById(R.id.tv_app_name);
        TextView tvDetails = view.findViewById(R.id.tv_app_details);
        TextView tvDistance = view.findViewById(R.id.tv_app_distance);
        LinearLayout layoutExpand = view.findViewById(R.id.layout_expand);
        Button btnSelect = view.findViewById(R.id.btn_select_applicant);
        MaterialCardView card = view.findViewById(R.id.card_applicant);

        tvName.setText(applicant.name);
        tvDetails.setText(applicant.bloodType + " • Terverifikasi • " + applicant.totalDonations + "x donor");
        tvDistance.setText(applicant.distanceKm + " km");

        // Aksi Expand/Collapse saat Box diklik
        card.setOnClickListener(v -> {
            if (layoutExpand.getVisibility() == View.GONE) {
                layoutExpand.setVisibility(View.VISIBLE);
            } else {
                layoutExpand.setVisibility(View.GONE);
            }
        });

        // Aksi Tombol Pilih
        btnSelect.setOnClickListener(v -> {
            // Collapse box
            layoutExpand.setVisibility(View.GONE);

            // Ubah teks jarak menjadi "Terpilih"
            tvDistance.setText("Terpilih");
            tvDistance.setTextColor(Color.parseColor("#388E3C"));

            // Set Data Terpilih
            selectedDonorName = applicant.name;
            updateSelectedDonorUI(applicant);
        });

        applicantsContainer.addView(view);
    }

    private void updateSelectedDonorUI(DonorApplicant applicant) {
        tvSelectedStatus.setVisibility(View.GONE);
        layoutSelectedInfo.setVisibility(View.VISIBLE);

        TextView tvName = findViewById(R.id.tv_sel_name);
        TextView tvEta = findViewById(R.id.tv_sel_eta);

        tvName.setText(applicant.name);
        tvEta.setText("Estimasi Tiba: " + Math.round(applicant.distanceKm * 5) + " menit"); // Simulasi ETA

        // Update Rundown Step 1
        currentStep = "STEP_2";
        ivStep1.setImageResource(android.R.drawable.checkbox_on_background);
        tvStep1.setText("Pendonor Terpilih");
        tvStep1.setTextColor(android.graphics.Color.parseColor("#388E3C"));

        ivStep2.setImageResource(android.R.drawable.checkbox_on_background);
        tvStep2.setText("Menunggu Kehadiran");
        tvStep2.setTextColor(android.graphics.Color.parseColor("#1976D2"));

        // Simulasi Tombol Aktif di Step 3 (Karena dummy, kita langsung aktifkan)
        btnFinishProcess.setEnabled(true);
        btnFinishProcess.setBackgroundTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#388E3C")));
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