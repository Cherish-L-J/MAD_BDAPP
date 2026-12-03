package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.os.Bundle;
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
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class DonorApplicantsActivity extends AppCompatActivity {

    private LinearLayout applicantsContainer;
    private LinearLayout layoutSelectedInfo;
    private TextView tvSelectedStatus, tvReqSummary;
    private Button btnFinishProcess;

    private ImageView ivStep1, ivStep2, ivStep3;
    private TextView tvStep1, tvStep2, tvStep3;

    private String hospitalName = "Rumah Sakit";
    private String broadcastId  = "";
    private int approvedCount   = 0;
    private int arrivedCount    = 0;
    private int donatingCount   = 0;
    private int completedCount  = 0;

    private FirebaseAuth mAuth;
    private DatabaseReference dbRef;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_donor_applicant);

        mAuth  = FirebaseAuth.getInstance();
        dbRef  = FirebaseDatabase.getInstance(
                "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app")
                .getReference();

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

        // Ambil nama RS
        if (mAuth.getCurrentUser() != null) {
            dbRef.child("Users").child(mAuth.getCurrentUser().getUid())
                    .addListenerForSingleValueEvent(new ValueEventListener() {
                        @Override
                        public void onDataChange(@NonNull DataSnapshot s) {
                            String n = s.child("name").getValue(String.class);
                            if (n != null) hospitalName = n;
                        }
                        @Override public void onCancelled(@NonNull DatabaseError e) {}
                    });
        }

        // Ambil info request (golongan darah + jumlah kantong)
        if (!broadcastId.isEmpty()) {
            dbRef.child("emergency_requests").child(broadcastId)
                    .addListenerForSingleValueEvent(new ValueEventListener() {
                        @Override
                        public void onDataChange(@NonNull DataSnapshot s) {
                            String blood = s.child("bloodType").getValue(String.class);
                            Long   bags  = s.child("bagsNeeded").getValue(Long.class);
                            if (blood != null && tvReqSummary != null) {
                                tvReqSummary.setText(blood + " · "
                                        + (bags != null ? bags : 1) + " Kantong");
                            }
                        }
                        @Override public void onCancelled(@NonNull DatabaseError e) {}
                    });
        }

        // Muat daftar pendonor yang sudah bersedia dari Firebase
        loadApplicants();

        btnFinishProcess.setOnClickListener(v -> {
            Toast.makeText(this,
                    approvedCount + " pendonor disetujui. Proses selesai!",
                    Toast.LENGTH_SHORT).show();
            startActivity(new Intent(this, HospitalHomeActivity.class));
            finish();
        });
    }

    // ─────────────────────────────────────────────────────────────
    // Baca applicants/{requestId} dari Firebase secara realtime
    // ─────────────────────────────────────────────────────────────
    private void loadApplicants() {
        if (broadcastId.isEmpty()) {
            showEmpty("ID permintaan tidak ditemukan.");
            return;
        }

        dbRef.child("applicants").child(broadcastId)
                .addValueEventListener(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        applicantsContainer.removeAllViews();
                        approvedCount  = 0;
                        arrivedCount   = 0;
                        donatingCount  = 0;
                        completedCount = 0;

                        if (!snapshot.exists() || snapshot.getChildrenCount() == 0) {
                            showEmpty("Belum ada pendonor yang mengajukan diri.");
                            return;
                        }

                        for (DataSnapshot child : snapshot.getChildren()) {
                            String donorUid   = child.child("donorUid").getValue(String.class);
                            String donorName  = child.child("donorName").getValue(String.class);
                            String blood      = child.child("bloodType").getValue(String.class);
                            Long   total      = child.child("totalDonation").getValue(Long.class);
                            String height     = child.child("height").getValue(String.class);
                            String weight     = child.child("weight").getValue(String.class);
                            Long   applyTime  = child.child("applyTime").getValue(Long.class);
                            String status     = child.child("status").getValue(String.class);

                            if (DonationFlowHelper.STATUS_APPROVED.equals(status)) {
                                approvedCount++;
                            } else if (DonationFlowHelper.STATUS_ARRIVED.equals(status)) {
                                arrivedCount++;
                            } else if (DonationFlowHelper.STATUS_DONATING.equals(status)) {
                                donatingCount++;
                            } else if (DonationFlowHelper.STATUS_COMPLETED.equals(status)) {
                                completedCount++;
                            }

                            DonorApplicant d = new DonorApplicant();
                            d.donorId       = donorUid  != null ? donorUid  : "";
                            d.name          = donorName != null ? donorName : "Pendonor";
                            d.bloodType     = blood     != null ? blood     : "?";
                            d.totalDonations= (int)(total != null ? total : 0);
                            d.height        = height    != null ? height    : "-";
                            d.weight        = weight    != null ? weight    : "-";
                            d.applyTime     = applyTime != null ? applyTime : 0;
                            d.status        = status    != null ? status    : "PENDING";

                            addApplicantToView(d);
                        }

                        // Update step indicator
                        updateStepUI();
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError e) {
                        showEmpty("Gagal memuat daftar: " + e.getMessage());
                    }
                });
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
    // Render satu kartu pendonor
    // ─────────────────────────────────────────────────────────────
    private void addApplicantToView(DonorApplicant applicant) {
        View view = LayoutInflater.from(this)
                .inflate(R.layout.item_applicants, applicantsContainer, false);

        TextView tvName     = view.findViewById(R.id.tv_app_name);
        TextView tvDetails  = view.findViewById(R.id.tv_app_details);
        TextView tvDistance = view.findViewById(R.id.tv_app_distance);
        LinearLayout layoutExpand = view.findViewById(R.id.layout_expand);
        Button btnSelect    = view.findViewById(R.id.btn_select_applicant);
        Button btnChat      = view.findViewById(R.id.btn_chat_applicant);
        Button btnReject    = view.findViewById(R.id.btn_reject_applicant);
        MaterialCardView card = view.findViewById(R.id.card_applicant);

        tvName.setText(applicant.name);
        tvDetails.setText(applicant.bloodType
                + " · Terverifikasi · " + applicant.totalDonations + "× donor");

        // Waktu mendaftar
        if (applicant.applyTime > 0) {
            String timeStr = new SimpleDateFormat("HH:mm · dd MMM", Locale.getDefault())
                    .format(new Date(applicant.applyTime));
            tvDistance.setText(timeStr);
        } else {
            tvDistance.setText("Baru saja");
        }

        String hospitalUid = mAuth.getCurrentUser() != null
                ? mAuth.getCurrentUser().getUid() : "demo-hospital";
        String donorId = applicant.donorId.isEmpty()
                ? "dummy_" + applicant.name.replace(" ", "_").replace("#", "")
                : applicant.donorId;

        int colorVerified     = getResources().getColor(R.color.verified, getTheme());
        int colorVerifiedSoft = getResources().getColor(R.color.verified_soft, getTheme());
        int colorAmber        = getResources().getColor(R.color.amber, getTheme());
        int colorAmberSoft    = getResources().getColor(R.color.amber_soft, getTheme());
        int colorUrgent       = getResources().getColor(R.color.urgent, getTheme());
        int colorUrgentSoft   = getResources().getColor(R.color.urgent_soft, getTheme());
        int colorChain        = getResources().getColor(R.color.chain, getTheme());
        int colorChainSoft    = getResources().getColor(R.color.chain_soft, getTheme());

        if (btnReject != null) btnReject.setVisibility(View.GONE);

        String st = applicant.status;
        if (DonationFlowHelper.STATUS_APPROVED.equals(st)) {
            card.setStrokeColor(colorChain);
            card.setCardBackgroundColor(colorChainSoft);
            tvDistance.setText("Disetujui · Menuju RS");
            tvDistance.setTextColor(colorChain);
            btnSelect.setText("✓ Disetujui");
            btnSelect.setEnabled(false);
            btnSelect.setBackgroundTintList(
                    android.content.res.ColorStateList.valueOf(colorChain));
        } else if (DonationFlowHelper.STATUS_ARRIVED.equals(st)) {
            card.setStrokeColor(colorAmber);
            card.setCardBackgroundColor(colorAmberSoft);
            tvDistance.setText("Sudah Tiba · Checkup");
            tvDistance.setTextColor(colorAmber);
            layoutExpand.setVisibility(View.VISIBLE);

            btnSelect.setText("✓ Checkup Layak");
            btnSelect.setEnabled(true);
            btnSelect.setBackgroundTintList(
                    android.content.res.ColorStateList.valueOf(colorVerified));
            btnSelect.setOnClickListener(v -> {
                DonationFlowHelper.updateDonorStage(
                        dbRef, broadcastId, donorId, hospitalUid, hospitalName, applicant.name,
                        DonationFlowHelper.STATUS_DONATING,
                        "Hasil checkup Anda bagus/layak! Silakan lanjut mendonorkan darah. "
                                + "Setelah selesai, scan QR Rumah Sakit ya 🙏");
                Toast.makeText(this,
                        applicant.name + " layak donor — status: Sedang Mendonorkan Darah.",
                        Toast.LENGTH_SHORT).show();
            });

            if (btnReject != null) {
                btnReject.setVisibility(View.VISIBLE);
                btnReject.setTextColor(colorUrgent);
                btnReject.setOnClickListener(v -> {
                    DonationFlowHelper.updateDonorStage(
                            dbRef, broadcastId, donorId, hospitalUid, hospitalName, applicant.name,
                            DonationFlowHelper.STATUS_NOT_ELIGIBLE,
                            "Mohon maaf, hasil checkup menyatakan Anda belum layak mendonor kali ini. Terima kasih 🙏");
                    Toast.makeText(this,
                            applicant.name + " ditandai tidak layak checkup.",
                            Toast.LENGTH_SHORT).show();
                });
            }
        } else if (DonationFlowHelper.STATUS_DONATING.equals(st)) {
            card.setStrokeColor(colorVerified);
            card.setCardBackgroundColor(colorVerifiedSoft);
            tvDistance.setText("Sedang Donor Darah");
            tvDistance.setTextColor(colorVerified);
            layoutExpand.setVisibility(View.VISIBLE);

            btnSelect.setText("📱 Tampilkan QR RS");
            btnSelect.setEnabled(true);
            btnSelect.setBackgroundTintList(
                    android.content.res.ColorStateList.valueOf(colorVerified));
            btnSelect.setOnClickListener(v ->
                    DonationFlowHelper.showHospitalQrDialog(this, hospitalUid, hospitalName));
        } else if (DonationFlowHelper.STATUS_COMPLETED.equals(st)) {
            card.setStrokeColor(colorVerified);
            card.setCardBackgroundColor(colorVerifiedSoft);
            tvDistance.setText("✓ Selesai Donor");
            tvDistance.setTextColor(colorVerified);
            btnSelect.setText("✓ Selesai");
            btnSelect.setEnabled(false);
            btnSelect.setBackgroundTintList(
                    android.content.res.ColorStateList.valueOf(colorVerified));
        } else if (DonationFlowHelper.STATUS_NOT_ELIGIBLE.equals(st)) {
            card.setStrokeColor(colorUrgent);
            card.setCardBackgroundColor(colorUrgentSoft);
            tvDistance.setText("Tidak Layak Checkup");
            tvDistance.setTextColor(colorUrgent);
            btnSelect.setText("✕ Tidak Layak");
            btnSelect.setEnabled(false);
            btnSelect.setBackgroundTintList(
                    android.content.res.ColorStateList.valueOf(colorUrgent));
        } else {
            // PENDING
            btnSelect.setOnClickListener(v -> approveApplicant(applicant, btnSelect, card));
        }

        // Isi detail expand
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

        card.setOnClickListener(v -> layoutExpand.setVisibility(
                layoutExpand.getVisibility() == View.GONE ? View.VISIBLE : View.GONE));

        // Tombol Chat → buka chat tanpa approve (RS bisa tanya dulu)
        btnChat.setOnClickListener(v -> openOrCreateChat(hospitalUid, donorId, applicant.name));

        applicantsContainer.addView(view);
    }

    // ─────────────────────────────────────────────────────────────
    // Setujui pendonor: update status Firebase + buat chat + buka chat
    // ─────────────────────────────────────────────────────────────
    private void approveApplicant(DonorApplicant applicant, Button btnSelect,
                                  MaterialCardView card) {
        btnSelect.setEnabled(false);
        btnSelect.setText("Menyetujui…");

        String hospitalUid = mAuth.getCurrentUser() != null
                ? mAuth.getCurrentUser().getUid() : "demo-hospital";
        String donorId     = applicant.donorId.isEmpty()
                ? "dummy_" + applicant.name.replace(" ", "_").replace("#", "")
                : applicant.donorId;

        // 1. Update status applicant → APPROVED
        dbRef.child("applicants").child(broadcastId).child(donorId)
                .child("status").setValue("APPROVED");

        // 2. Tandai di emergency_request bahwa ada pendonor on-the-way
        dbRef.child("emergency_requests").child(broadcastId)
                .child("donorOnWayCount")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot s) {
                        long cur = s.getValue(Long.class) != null ? s.getValue(Long.class) : 0;
                        dbRef.child("emergency_requests").child(broadcastId)
                                .child("donorOnWayCount").setValue(cur + 1);
                    }
                    @Override public void onCancelled(@NonNull DatabaseError e) {}
                });

        // 3. Buat / buka chat
        openOrCreateChat(hospitalUid, donorId, applicant.name);
    }

    private void openOrCreateChat(String hospitalUid, String donorId, String donorName) {
        String chatId = hospitalUid.compareTo(donorId) < 0
                ? hospitalUid + "_" + donorId
                : donorId + "_" + hospitalUid;

        DatabaseReference chatRef = dbRef.child("chats").child(chatId);

        chatRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                Map<String, Object> meta = new HashMap<>();
                meta.put("hospitalId",   hospitalUid);
                meta.put("hospitalName", hospitalName);
                meta.put("donorId",      donorId);
                meta.put("donorName",    donorName);
                meta.put("requestId",    broadcastId);
                if (!snapshot.exists()) {
                    meta.put("lastMessage",  "RS menyetujui pengajuan Anda");
                    meta.put("lastTime",     System.currentTimeMillis());
                }
                chatRef.updateChildren(meta);

                // Kirim pesan otomatis dari RS
                Map<String, Object> autoMsg = new HashMap<>();
                autoMsg.put("senderId",   hospitalUid);
                autoMsg.put("senderRole", "HOSPITAL");
                autoMsg.put("text",       "Halo " + donorName
                        + "! Pengajuan Anda disetujui. Silakan segera menuju RS kami. Terima kasih 🙏");
                autoMsg.put("timestamp",  System.currentTimeMillis());
                autoMsg.put("timeStr",    new SimpleDateFormat("HH:mm", Locale.getDefault())
                        .format(new Date()));
                chatRef.child("messages").push().setValue(autoMsg);

                // Buka ChatRoomActivity
                Intent intent = new Intent(DonorApplicantsActivity.this, ChatRoomActivity.class);
                intent.putExtra("CHAT_ID",       chatId);
                intent.putExtra("OTHER_NAME",    donorName);
                intent.putExtra("SENDER_ROLE",   "HOSPITAL");
                intent.putExtra("SENDER_ID",     hospitalUid);
                intent.putExtra("HOSPITAL_NAME", hospitalName);
                startActivity(intent);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError e) {
                Toast.makeText(DonorApplicantsActivity.this,
                        "Gagal membuka chat: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void updateStepUI() {
        int activeTotal = approvedCount + arrivedCount + donatingCount + completedCount;
        if (activeTotal > 0) {
            ivStep1.setImageResource(android.R.drawable.checkbox_on_background);
            tvStep1.setText("Pendonor Dipilih (" + activeTotal + ")");
            tvStep1.setTextColor(getResources().getColor(R.color.verified, getTheme()));

            if (arrivedCount > 0 || donatingCount > 0 || completedCount > 0) {
                ivStep2.setImageResource(android.R.drawable.checkbox_on_background);
                tvStep2.setText("Checkup (" + arrivedCount + " antri · " + donatingCount + " donor)");
                tvStep2.setTextColor(getResources().getColor(R.color.verified, getTheme()));
            } else {
                ivStep2.setImageResource(android.R.drawable.checkbox_on_background);
                tvStep2.setText("Menunggu Kehadiran (" + approvedCount + ")");
                tvStep2.setTextColor(getResources().getColor(R.color.chain, getTheme()));
            }

            if (donatingCount > 0 || completedCount > 0) {
                ivStep3.setImageResource(android.R.drawable.checkbox_on_background);
                tvStep3.setText("Donor & Selesai (" + completedCount + " selesai)");
                tvStep3.setTextColor(getResources().getColor(R.color.verified, getTheme()));
            } else {
                tvStep3.setText("Checkup & Verifikasi");
                tvStep3.setTextColor(getResources().getColor(R.color.ink_soft, getTheme()));
            }

            btnFinishProcess.setEnabled(true);
            btnFinishProcess.setText("Kembali ke Beranda (" + completedCount + " selesai)");
            btnFinishProcess.setBackgroundTintList(
                    android.content.res.ColorStateList.valueOf(
                            getResources().getColor(R.color.verified, getTheme())));

            // Update info panel
            if (tvSelectedStatus != null) tvSelectedStatus.setVisibility(View.GONE);
            if (layoutSelectedInfo != null) {
                layoutSelectedInfo.setVisibility(View.VISIBLE);
                TextView tvSel = layoutSelectedInfo.findViewById(R.id.tv_sel_name);
                if (tvSel != null) {
                    tvSel.setText(activeTotal + " pendonor aktif · "
                            + arrivedCount + " checkup · " + donatingCount + " sedang donor");
                }
                TextView tvEta = layoutSelectedInfo.findViewById(R.id.tv_sel_eta);
                if (tvEta != null) tvEta.setText("Chat tetap aktif selama proses berlangsung");
            }
        }
    }
}
