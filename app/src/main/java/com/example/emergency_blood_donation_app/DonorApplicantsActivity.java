package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class DonorApplicantsActivity extends AppCompatActivity {

    private LinearLayout applicantsContainer;
    private LinearLayout layoutSelectedInfo;
    private TextView tvSelectedStatus;
    private Button btnFinishProcess;

    private ImageView ivStep1, ivStep2, ivStep3;
    private TextView tvStep1, tvStep2, tvStep3;

    private LinearLayout currentlyExpandedLayout = null;
    private DonorApplicant selectedDonor = null;

    // Simulasi Jarak
    private float currentDistance = 0f;
    private Handler handler = new Handler(Looper.getMainLooper());
    private Runnable trackingRunnable;

    // List untuk menyimpan data pendonor
    private List<DonorApplicant> applicantsList = new ArrayList<>();

    // Launcher untuk menangani balikan dari CheckinActivity (Tolak Pendonor)
    private ActivityResultLauncher<Intent> checkinLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_donor_applicant);

        // Setup Launcher terlebih dahulu
        checkinLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        boolean isRejected = result.getData().getBooleanExtra("REJECT_DONOR", false);
                        if (isRejected && selectedDonor != null) {
                            // Hapus pendonor dari list jika ditolak
                            applicantsList.remove(selectedDonor);
                            selectedDonor = null;
                            refreshApplicantsList();

                            // Reset UI bawah ke kondisi awal
                            tvSelectedStatus.setVisibility(View.VISIBLE);
                            layoutSelectedInfo.setVisibility(View.GONE);
                            btnFinishProcess.setEnabled(false);
                            btnFinishProcess.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#BDBDBD")));
                            btnFinishProcess.setText("Menunggu Pendonor Tiba...");

                            ivStep1.setImageResource(android.R.drawable.checkbox_off_background);
                            tvStep1.setText("Pilih Pendonor");
                            tvStep1.setTextColor(Color.parseColor("#888888"));
                        }
                    }
                }
        );

        // Inisialisasi UI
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

        // --- DATA DUMMY ---
        applicantsList.add(createDummy("Pendonor #217", "O-", true, 2, 2.4f));
        applicantsList.add(createDummy("Pendonor #905", "O-", true, 11, 3.1f));
        applicantsList.add(createDummy("Pendonor #482", "O-", true, 6, 1.2f));

        refreshApplicantsList();

        // Tombol Siap Donor Awalnya Terkunci
        btnFinishProcess.setEnabled(false);
        btnFinishProcess.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#BDBDBD")));
        btnFinishProcess.setText("Menunggu Pendonor Tiba...");

        btnFinishProcess.setOnClickListener(v -> {
            if (selectedDonor != null) {
                Intent intent = new Intent(DonorApplicantsActivity.this, CheckinActivity.class);

                // Kirim data pendonor
                intent.putExtra("DONOR_NAME", selectedDonor.name);
                intent.putExtra("BLOOD_TYPE", selectedDonor.bloodType);

                // Kirim BROADCAST_ID (ambil dari Intent yang diterima halaman ini)
                String bId = getIntent().getStringExtra("BROADCAST_ID");
                intent.putExtra("BROADCAST_ID", bId != null ? bId : "");

                // Gunakan launcher yang sudah didaftarkan
                checkinLauncher.launch(intent);
            } else {
                Toast.makeText(this, "Pilih pendonor terlebih dahulu", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void refreshApplicantsList() {
        applicantsContainer.removeAllViews();
        Collections.sort(applicantsList, (a1, a2) -> Float.compare(a1.distanceKm, a2.distanceKm));
        for (DonorApplicant applicant : applicantsList) {
            addApplicantToView(applicant);
        }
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

        // Logika Accordion
        card.setOnClickListener(v -> {
            if (layoutExpand.getVisibility() == View.VISIBLE) {
                layoutExpand.setVisibility(View.GONE);
                currentlyExpandedLayout = null;
            } else {
                if (currentlyExpandedLayout != null) currentlyExpandedLayout.setVisibility(View.GONE);
                layoutExpand.setVisibility(View.VISIBLE);
                currentlyExpandedLayout = layoutExpand;
            }
        });

        btnSelect.setOnClickListener(v -> {
            layoutExpand.setVisibility(View.GONE);
            tvDistance.setText("Terpilih");
            tvDistance.setTextColor(Color.parseColor("#388E3C"));
            selectedDonor = applicant;
            startTrackingSimulation(applicant);
        });

        applicantsContainer.addView(view);
    }

    private void startTrackingSimulation(DonorApplicant applicant) {
        tvSelectedStatus.setVisibility(View.GONE);
        layoutSelectedInfo.setVisibility(View.VISIBLE);

        TextView tvName = findViewById(R.id.tv_sel_name);
        TextView tvEta = findViewById(R.id.tv_sel_eta);

        tvName.setText(applicant.name);

        currentDistance = applicant.distanceKm;

        ivStep1.setImageResource(android.R.drawable.checkbox_on_background);
        tvStep1.setText("Pendonor Terpilih");
        tvStep1.setTextColor(android.graphics.Color.parseColor("#388E3C"));

        ivStep2.setImageResource(android.R.drawable.checkbox_on_background);
        tvStep2.setText("Menunggu Kehadiran");
        tvStep2.setTextColor(android.graphics.Color.parseColor("#1976D2"));

        // Simulasi pergerakan pendonor (mendekat 0.1 km setiap detik)
        trackingRunnable = new Runnable() {
            @Override
            public void run() {
                if (currentDistance > 0.1f) {
                    currentDistance -= 0.1f;

                    int etaMinutes = Math.round(currentDistance * 5);
                    tvEta.setText("Estimasi Tiba: " + etaMinutes + " menit (" + String.format("%.1f", currentDistance) + " km)");

                    if (currentDistance <= 0.5f) {
                        btnFinishProcess.setEnabled(true);
                        btnFinishProcess.setBackgroundTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#388E3C")));
                        btnFinishProcess.setText("Siap Donor (Scan QR)");
                        tvEta.setText("Pendonor Tiba di Lokasi!");

                        ivStep3.setImageResource(android.R.drawable.checkbox_on_background);
                        tvStep3.setText("Verifikasi");
                        tvStep3.setTextColor(android.graphics.Color.parseColor("#1976D2"));
                    } else {
                        handler.postDelayed(this, 1000);
                    }
                }
            }
        };
        handler.post(trackingRunnable);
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

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (handler != null && trackingRunnable != null) {
            handler.removeCallbacks(trackingRunnable);
        }
    }
}