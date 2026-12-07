package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.content.res.ColorStateList;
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

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class DonorApplicantsActivity extends AppCompatActivity {

    private LinearLayout applicantsContainer;
    private LinearLayout layoutSelectedInfo;
    private TextView tvSelectedStatus, tvReqSummary;
    private Button btnFinishProcess;

    private ImageView ivStep1, ivStep2, ivStep3;
    private TextView tvStep1, tvStep2, tvStep3;

    private LinearLayout currentlyExpandedLayout = null;
    private DonorApplicant selectedDonor = null;

    private float currentDistance = 0f;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable trackingRunnable;

    private final List<DonorApplicant> applicantsList = new ArrayList<>();

    private FirebaseAuth mAuth;
    private DatabaseReference dbRef;

    private String broadcastId   = "";
    private String hospitalUid   = "";
    private String hospitalName  = "Rumah Sakit";

    private DatabaseReference applicantsRef;
    private ValueEventListener applicantsListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_donor_applicant);

        mAuth  = FirebaseAuth.getInstance();
        dbRef  = FirebaseDatabase.getInstance(DonationFlowHelper.DB_URL).getReference();

        // Inisialisasi UI
        applicantsContainer = findViewById(R.id.applicants_container);
        layoutSelectedInfo  = findViewById(R.id.layout_selected_info);
        tvSelectedStatus    = findViewById(R.id.tv_selected_status);
        tvReqSummary        = findViewById(R.id.tv_req_summary);
        btnFinishProcess    = findViewById(R.id.btn_finish_process);

        ivStep1 = findViewById(R.id.iv_step1);
        ivStep2 = findViewById(R.id.iv_step2);
        ivStep3 = findViewById(R.id.iv_step3);
        tvStep1 = findViewById(R.id.tv_step1);
        tvStep2 = findViewById(R.id.tv_step2);
        tvStep3 = findViewById(R.id.tv_step3);

        broadcastId = getIntent().getStringExtra("BROADCAST_ID");
        if (broadcastId == null) broadcastId = "";

        // Tombol Siap Donor awalnya terkunci
        resetFinishButton();

        btnFinishProcess.setOnClickListener(v -> {
            if (selectedDonor != null) {
                handleSelectedDonorAction(selectedDonor);
            } else {
                Toast.makeText(this, "Pilih pendonor terlebih dahulu",
                        Toast.LENGTH_SHORT).show();
            }
        });

        // Muat nama RS
        if (mAuth.getCurrentUser() != null) {
            hospitalUid = mAuth.getCurrentUser().getUid();
            dbRef.child("Users").child(hospitalUid).child("name")
                    .addListenerForSingleValueEvent(new ValueEventListener() {
                        @Override
                        public void onDataChange(@NonNull DataSnapshot s) {
                            String n = s.getValue(String.class);
                            if (n != null) hospitalName = n;
                        }
                        @Override public void onCancelled(@NonNull DatabaseError e) {}
                    });
        }

        // Muat info request (golongan darah + jumlah kantong) untuk header
        if (!broadcastId.isEmpty()) {
            dbRef.child("emergency_requests").child(broadcastId)
                    .addListenerForSingleValueEvent(new ValueEventListener() {
                        @Override
                        public void onDataChange(@NonNull DataSnapshot s) {
                            String blood = s.child("bloodType").getValue(String.class);
                            Long   bags  = s.child("bagsNeeded").getValue(Long.class);
                            if (blood != null && tvReqSummary != null) {
                                tvReqSummary.setText(
                                        blood + " · " + (bags != null ? bags : 1) + " Kantong");
                            }
                        }
                        @Override public void onCancelled(@NonNull DatabaseError e) {}
                    });
        }

        // Muat daftar pendonor dari Firebase (realtime)
        loadApplicantsFromFirebase();
    }

    // ─────────────────────────────────────────────────────────────
    // Baca applicants/{broadcastId} dari Firebase
    // ─────────────────────────────────────────────────────────────
    private void loadApplicantsFromFirebase() {
        if (broadcastId.isEmpty()) {
            showEmpty("ID permintaan tidak ditemukan.");
            return;
        }

        applicantsRef = dbRef.child("applicants").child(broadcastId);
        applicantsListener = new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        applicantsList.clear();

                        if (!snapshot.exists() || snapshot.getChildrenCount() == 0) {
                            selectedDonor = null;
                            resetSelectedPanel();
                            showEmpty("Belum ada pendonor yang mengajukan diri.");
                            return;
                        }

                        for (DataSnapshot child : snapshot.getChildren()) {
                            String status = child.child("status").getValue(String.class);

                            // Hanya tampilkan yang masih PENDING, APPROVED, ARRIVED, atau DONATING
                            // (COMPLETED / NOT_ELIGIBLE tidak perlu dipilih lagi)
                            if (DonationFlowHelper.STATUS_COMPLETED.equals(status)
                                    || DonationFlowHelper.STATUS_NOT_ELIGIBLE.equals(status)) {
                                continue;
                            }

                            String donorUid  = child.child("donorUid").getValue(String.class);
                            String donorName = child.child("donorName").getValue(String.class);
                            String blood     = child.child("bloodType").getValue(String.class);
                            Long   total     = child.child("totalDonation").getValue(Long.class);
                            String height    = child.child("height").getValue(String.class);
                            String weight    = child.child("weight").getValue(String.class);
                            Long   applyTime = child.child("applyTime").getValue(Long.class);

                            DonorApplicant d = new DonorApplicant();
                            d.donorId        = donorUid   != null ? donorUid   : "";
                            d.name           = donorName  != null ? donorName  : "Pendonor";
                            d.bloodType      = blood      != null ? blood      : "?";
                            d.totalDonations = (int)(total != null ? total : 0);
                            d.height         = height     != null ? height     : "-";
                            d.weight         = weight     != null ? weight     : "-";
                            d.applyTime      = applyTime  != null ? applyTime  : 0;
                            d.status         = status     != null ? status     : DonationFlowHelper.STATUS_PENDING;

                            // distanceKm: belum ada GPS pendonor di versi ini → 0
                            d.distanceKm = 0f;

                            applicantsList.add(d);
                        }

                        syncSelectedDonorAfterRefresh();

                        if (applicantsList.isEmpty()) {
                            showEmpty("Semua pendonor telah menyelesaikan proses.");
                        } else {
                            refreshApplicantsList();
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        showEmpty("Gagal memuat daftar: " + error.getMessage());
                    }
                };
        applicantsRef.addValueEventListener(applicantsListener);
    }

    private void showEmpty(String msg) {
        applicantsContainer.removeAllViews();
        TextView tv = new TextView(this);
        tv.setText(msg);
        tv.setTextColor(getResources().getColor(R.color.ink_soft, getTheme()));
        tv.setPadding(16, 24, 16, 24);
        applicantsContainer.addView(tv);
    }

    // ─────────────────────────────────────────────────────────────
    // Render ulang list pendonor
    // ─────────────────────────────────────────────────────────────
    private void refreshApplicantsList() {
        applicantsContainer.removeAllViews();
        for (DonorApplicant applicant : applicantsList) {
            addApplicantToView(applicant);
        }
    }

    private void addApplicantToView(DonorApplicant applicant) {
        View view = LayoutInflater.from(this)
                .inflate(R.layout.item_applicants, applicantsContainer, false);

        TextView tvName     = view.findViewById(R.id.tv_app_name);
        TextView tvDetails  = view.findViewById(R.id.tv_app_details);
        TextView tvDistance = view.findViewById(R.id.tv_app_distance);
        LinearLayout layoutExpand = view.findViewById(R.id.layout_expand);
        Button btnSelect    = view.findViewById(R.id.btn_select_applicant);
        Button btnChat      = view.findViewById(R.id.btn_chat_applicant);
        MaterialCardView card = view.findViewById(R.id.card_applicant);

        tvName.setText(applicant.name);
        tvDetails.setText(applicant.bloodType
                + " · Terverifikasi · " + applicant.totalDonations + "× donor");

        // Waktu mendaftar
        if (applicant.applyTime > 0) {
            tvDistance.setText(new SimpleDateFormat("HH:mm · dd MMM", Locale.getDefault())
                    .format(new Date(applicant.applyTime)));
        } else {
            tvDistance.setText("Baru saja");
        }

        // Kartu hijau jika sudah APPROVED / ARRIVED / DONATING
        boolean isApproved = DonationFlowHelper.STATUS_APPROVED.equals(applicant.status)
                || DonationFlowHelper.STATUS_ARRIVED.equals(applicant.status)
                || DonationFlowHelper.STATUS_DONATING.equals(applicant.status);

        if (isApproved) {
            card.setStrokeColor(getResources().getColor(R.color.verified, getTheme()));
            card.setCardBackgroundColor(
                    getResources().getColor(R.color.verified_soft, getTheme()));
            tvDistance.setTextColor(
                    getResources().getColor(R.color.verified, getTheme()));
        }

        if (DonationFlowHelper.STATUS_DONATING.equals(applicant.status)) {
            tvDistance.setText("Sedang Donor");
            btnSelect.setText("📱 Tampilkan QR RS");
        } else if (DonationFlowHelper.STATUS_ARRIVED.equals(applicant.status)) {
            tvDistance.setText("Tiba · Checkup");
            btnSelect.setText("📋 Input Checkup");
        } else if (DonationFlowHelper.STATUS_APPROVED.equals(applicant.status)) {
            tvDistance.setText("Disetujui");
            btnSelect.setText("📷 Scan Tiket");
        } else {
            btnSelect.setText("✓ Setujui");
        }

        // Detail expand: tinggi/berat/waktu daftar
        TextView tvExpTime = view.findViewById(R.id.tv_exp_time);
        TextView tvExpBody = view.findViewById(R.id.tv_exp_body);
        TextView tvExpLast = view.findViewById(R.id.tv_exp_last_donation);

        if (applicant.applyTime > 0) {
            tvExpTime.setText("Mendaftar: "
                    + new SimpleDateFormat("HH:mm · dd MMM yyyy", Locale.getDefault())
                            .format(new Date(applicant.applyTime)));
        }
        tvExpBody.setText("Tinggi: " + applicant.height + " cm · Berat: "
                + applicant.weight + " kg");
        tvExpLast.setText("Total donor sebelumnya: " + applicant.totalDonations + "×");

        // Accordion
        card.setOnClickListener(v -> {
            if (layoutExpand.getVisibility() == View.VISIBLE) {
                layoutExpand.setVisibility(View.GONE);
                currentlyExpandedLayout = null;
            } else {
                if (currentlyExpandedLayout != null) {
                    currentlyExpandedLayout.setVisibility(View.GONE);
                }
                layoutExpand.setVisibility(View.VISIBLE);
                currentlyExpandedLayout = layoutExpand;
            }
        });

        // Tombol Setujui / Lanjutkan Tahap
        btnSelect.setOnClickListener(v -> {
            layoutExpand.setVisibility(View.GONE);
            selectedDonor = applicant;

            if (DonationFlowHelper.STATUS_PENDING.equals(applicant.status)) {
                tvDistance.setText("Disetujui");
                tvDistance.setTextColor(
                        getResources().getColor(R.color.verified, getTheme()));
                applicant.status = DonationFlowHelper.STATUS_APPROVED;
                if (!broadcastId.isEmpty() && !applicant.donorId.isEmpty()) {
                    approveApplicantInFirebase(applicant);
                }
                startTrackingSimulation(applicant);
            } else {
                updateSelectedPanelForStatus(applicant);
                handleSelectedDonorAction(applicant);
            }
        });

        // Tombol Chat
        btnChat.setOnClickListener(v -> openChatWithDonor(applicant));

        applicantsContainer.addView(view);
    }

    // ─────────────────────────────────────────────────────────────
    // Approve pendonor di Firebase + buat chat + kirim pesan
    // ─────────────────────────────────────────────────────────────
    private void approveApplicantInFirebase(DonorApplicant applicant) {
        String donorId = applicant.donorId;

        // Guard: broadcastId atau donorId kosong → jangan tulis ke path yang tidak valid
        if (broadcastId.isEmpty() || donorId.isEmpty()) {
            Toast.makeText(this, "Gagal menyetujui: ID permintaan tidak valid.",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        // Update status -> APPROVED
        dbRef.child("applicants").child(broadcastId).child(donorId)
                .child("status").setValue(DonationFlowHelper.STATUS_APPROVED);

        // Naikkan donorOnWayCount secara atomik
        dbRef.child("emergency_requests").child(broadcastId)
                .child("donorOnWayCount")
                .runTransaction(new com.google.firebase.database.Transaction.Handler() {
                    @NonNull
                    @Override
                    public com.google.firebase.database.Transaction.Result doTransaction(
                            @NonNull com.google.firebase.database.MutableData mutableData) {
                        Long cur = mutableData.getValue(Long.class);
                        mutableData.setValue(cur != null ? cur + 1 : 1L);
                        return com.google.firebase.database.Transaction.success(mutableData);
                    }

                    @Override
                    public void onComplete(DatabaseError error, boolean committed, DataSnapshot currentData) {}
                });

        // Buat / perbarui chat dengan pesan otomatis menggunakan format terpadu
        if (!hospitalUid.isEmpty()) {
            DonationFlowHelper.appendHospitalMessageToChat(
                    dbRef,
                    hospitalUid,
                    hospitalName,
                    donorId,
                    applicant.name,
                    broadcastId,
                    "Halo " + applicant.name
                            + "! Pengajuan Anda disetujui. Silakan segera menuju RS. Terima kasih 🙏");
        }
    }

    private void openChatWithDonor(DonorApplicant applicant) {
        String donorId = applicant.donorId.isEmpty()
                ? "dummy_" + applicant.name.replace(" ", "_").replace("#", "")
                : applicant.donorId;

        String chatId = hospitalUid.compareTo(donorId) < 0
                ? hospitalUid + "_" + donorId
                : donorId + "_" + hospitalUid;

        Intent intent = new Intent(this, ChatRoomActivity.class);
        intent.putExtra("ROOM_ID",           chatId);       // key yang dibaca ChatRoomActivity
        intent.putExtra("HOSPITAL_NAME",     applicant.name);
        intent.putExtra("CURRENT_USER_ID",   hospitalUid);
        intent.putExtra("CURRENT_USER_NAME", hospitalName);
        startActivity(intent);
    }

    private void handleSelectedDonorAction(DonorApplicant applicant) {
        if (applicant == null) return;
        if (DonationFlowHelper.STATUS_DONATING.equals(applicant.status)) {
            DonationFlowHelper.showHospitalQrDialog(this, hospitalUid, hospitalName);
        } else if (DonationFlowHelper.STATUS_ARRIVED.equals(applicant.status)) {
            Intent intent = new Intent(this, CheckupInputActivity.class);
            intent.putExtra(CheckupInputActivity.EXTRA_DONOR_UID,  applicant.donorId);
            intent.putExtra(CheckupInputActivity.EXTRA_DONOR_NAME, applicant.name);
            intent.putExtra(CheckupInputActivity.EXTRA_BLOOD_TYPE, applicant.bloodType);
            intent.putExtra(CheckupInputActivity.EXTRA_REQUEST_ID, broadcastId);
            startActivity(intent);
        } else {
            Intent intent = new Intent(this, ScanDonorActivity.class);
            intent.putExtra(ScanDonorActivity.EXTRA_BROADCAST_ID, broadcastId);
            startActivity(intent);
        }
    }

    private void syncSelectedDonorAfterRefresh() {
        if (selectedDonor == null) {
            // Pilih otomatis pendonor yang sudah disetujui / tiba / sedang donor jika belum ada pilihan
            for (DonorApplicant item : applicantsList) {
                if (!DonationFlowHelper.STATUS_PENDING.equals(item.status)) {
                    selectedDonor = item;
                    break;
                }
            }
        } else {
            DonorApplicant updated = null;
            for (DonorApplicant item : applicantsList) {
                if (item.donorId.equals(selectedDonor.donorId)) {
                    updated = item;
                    break;
                }
            }
            selectedDonor = updated;
        }

        if (selectedDonor == null) {
            resetSelectedPanel();
        } else {
            updateSelectedPanelForStatus(selectedDonor);
        }
    }

    private void updateSelectedPanelForStatus(DonorApplicant applicant) {
        tvSelectedStatus.setVisibility(View.GONE);
        layoutSelectedInfo.setVisibility(View.VISIBLE);

        TextView tvName = findViewById(R.id.tv_sel_name);
        TextView tvEta  = findViewById(R.id.tv_sel_eta);
        TextView tvDest = findViewById(R.id.tv_sel_dest);
        tvName.setText(applicant.name);
        if (tvDest != null) tvDest.setText("Tujuan: " + hospitalName);

        ivStep1.setImageResource(android.R.drawable.checkbox_on_background);
        tvStep1.setText("Pendonor Terpilih");
        tvStep1.setTextColor(getResources().getColor(R.color.verified, getTheme()));

        ivStep2.setImageResource(android.R.drawable.checkbox_on_background);
        tvStep2.setTextColor(getResources().getColor(R.color.chain, getTheme()));

        btnFinishProcess.setEnabled(true);
        btnFinishProcess.setBackgroundTintList(ColorStateList.valueOf(
                getResources().getColor(R.color.verified, getTheme())));

        if (DonationFlowHelper.STATUS_DONATING.equals(applicant.status)) {
            if (trackingRunnable != null) handler.removeCallbacks(trackingRunnable);
            tvEta.setText("Checkup Layak · Sedang Donor Darah");
            tvStep2.setText("Checkup Layak");
            ivStep3.setImageResource(android.R.drawable.checkbox_on_background);
            tvStep3.setText("Sedang Donor");
            tvStep3.setTextColor(getResources().getColor(R.color.verified, getTheme()));
            btnFinishProcess.setText("📱 Tampilkan QR Selesai RS");
        } else if (DonationFlowHelper.STATUS_ARRIVED.equals(applicant.status)) {
            if (trackingRunnable != null) handler.removeCallbacks(trackingRunnable);
            tvEta.setText("Pendonor Tiba · Menunggu Input Checkup");
            tvStep2.setText("Tiba di RS");
            ivStep3.setImageResource(android.R.drawable.checkbox_on_background);
            tvStep3.setText("Tahap Checkup");
            tvStep3.setTextColor(getResources().getColor(R.color.amber, getTheme()));
            btnFinishProcess.setText("📋 Input Hasil Checkup");
        } else {
            tvEta.setText("Menuju RS · Siap Scan Tiket saat tiba");
            tvStep2.setText("Menunggu Kehadiran");
            ivStep3.setImageResource(android.R.drawable.checkbox_off_background);
            tvStep3.setText("Verifikasi Kedatangan");
            tvStep3.setTextColor(getResources().getColor(R.color.ink_soft, getTheme()));
            btnFinishProcess.setText("📷 Scan Tiket Pendonor");
        }
    }

    private void resetSelectedPanel() {
        if (trackingRunnable != null) handler.removeCallbacks(trackingRunnable);
        tvSelectedStatus.setVisibility(View.VISIBLE);
        layoutSelectedInfo.setVisibility(View.GONE);
        resetFinishButton();
        ivStep1.setImageResource(android.R.drawable.checkbox_off_background);
        tvStep1.setText("Pilih Pendonor");
        tvStep1.setTextColor(getResources().getColor(R.color.ink_soft, getTheme()));
        ivStep2.setImageResource(android.R.drawable.checkbox_off_background);
        tvStep2.setText("Menunggu Kehadiran");
        tvStep2.setTextColor(getResources().getColor(R.color.ink_soft, getTheme()));
        ivStep3.setImageResource(android.R.drawable.checkbox_off_background);
        tvStep3.setText("Verifikasi");
        tvStep3.setTextColor(getResources().getColor(R.color.ink_soft, getTheme()));
    }

    // ─────────────────────────────────────────────────────────────
    // Simulasi tracking pendonor mendekat (fitur lama dipertahankan)
    // ─────────────────────────────────────────────────────────────
    private void startTrackingSimulation(DonorApplicant applicant) {
        updateSelectedPanelForStatus(applicant);
        TextView tvEta = findViewById(R.id.tv_sel_eta);

        // Jika jarak belum diketahui (0), mulai dari 2.0 km simulasi
        currentDistance = applicant.distanceKm > 0 ? applicant.distanceKm : 2.0f;

        if (trackingRunnable != null) handler.removeCallbacks(trackingRunnable);

        trackingRunnable = new Runnable() {
            @Override
            public void run() {
                if (selectedDonor == null || !DonationFlowHelper.STATUS_APPROVED.equals(selectedDonor.status)) {
                    return;
                }
                if (currentDistance > 0.1f) {
                    currentDistance -= 0.1f;
                    int eta = Math.round(currentDistance * 5);
                    tvEta.setText("Estimasi Tiba: " + eta + " menit ("
                            + String.format(Locale.getDefault(), "%.1f", currentDistance) + " km)");

                    if (currentDistance <= 0.5f) {
                        tvEta.setText("Pendonor Tiba di Lokasi! Silakan Scan Tiket.");
                        ivStep3.setImageResource(android.R.drawable.checkbox_on_background);
                        tvStep3.setText("Verifikasi Kedatangan");
                        tvStep3.setTextColor(getResources().getColor(R.color.chain, getTheme()));
                    } else {
                        handler.postDelayed(this, 1000);
                    }
                }
            }
        };
        handler.post(trackingRunnable);
    }

    private void resetFinishButton() {
        btnFinishProcess.setEnabled(false);
        btnFinishProcess.setBackgroundTintList(ColorStateList.valueOf(
                getResources().getColor(R.color.line, getTheme())));
        btnFinishProcess.setText("Menunggu Pendonor Tiba...");
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (trackingRunnable != null) handler.removeCallbacks(trackingRunnable);
        if (applicantsRef != null && applicantsListener != null) {
            applicantsRef.removeEventListener(applicantsListener);
        }
    }
}
