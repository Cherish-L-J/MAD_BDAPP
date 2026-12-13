package com.example.emergency_blood_donation_app;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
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

public class CheckupInputActivity extends AppCompatActivity {

    public static final String EXTRA_DONOR_UID      = "DONOR_UID";
    public static final String EXTRA_DONOR_NAME     = "DONOR_NAME";
    public static final String EXTRA_BLOOD_TYPE     = "BLOOD_TYPE";
    public static final String EXTRA_TOTAL_DONATION = "TOTAL_DONATION";
    public static final String EXTRA_LAST_DONATION  = "LAST_DONATION";
    public static final String EXTRA_REQUEST_ID     = "REQUEST_ID";

    private DatabaseReference dbRef;
    private FirebaseAuth mAuth;

    private EditText etSystolic, etDiastolic, etHemoglobin, etPulse, etTemperature, etWeightToday, etNotes;
    private CheckBox cbPhysicallyFit, cbTakingMedication;
    private MaterialCardView cardEvalBanner;
    private TextView tvEvalTitle, tvEvalDetail;
    private Button btnSingleAction;

    private String donorUid, donorName, bloodType, lastDonationDate, requestId, hospitalUid, hospitalName;
    private long totalDonation = 0L;
    private long targetBags = 1L;
    private long collectedBags = 0L;

    // Status evaluasi form saat ini
    private boolean isFormComplete = false;
    private boolean isDonorEligible = false;
    private String evaluationSummaryReason = "";
    private long calculatedMaxDeferralMs = 24L * 3600L * 1000L;
    private String calculatedDurationText = "24 jam (1 hari)";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_checkup_input);

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance(DonationFlowHelper.DB_URL).getReference();

        donorUid         = getIntent().getStringExtra(EXTRA_DONOR_UID);
        donorName        = getIntent().getStringExtra(EXTRA_DONOR_NAME);
        bloodType        = getIntent().getStringExtra(EXTRA_BLOOD_TYPE);
        totalDonation    = getIntent().getLongExtra(EXTRA_TOTAL_DONATION, 0L);
        lastDonationDate = getIntent().getStringExtra(EXTRA_LAST_DONATION);
        requestId        = getIntent().getStringExtra(EXTRA_REQUEST_ID);

        hospitalUid = (mAuth.getCurrentUser() != null) ? mAuth.getCurrentUser().getUid() : "";
        hospitalName = "Rumah Sakit";
        if (!hospitalUid.isEmpty()) {
            dbRef.child("Users").child(hospitalUid).child("name")
                    .addListenerForSingleValueEvent(new ValueEventListener() {
                        @Override
                        public void onDataChange(@NonNull DataSnapshot s) {
                            String n = s.getValue(String.class);
                            if (n != null && !n.isEmpty()) hospitalName = n;
                        }
                        @Override public void onCancelled(@NonNull DatabaseError e) {}
                    });
        }

        if (requestId != null && !requestId.isEmpty()) {
            dbRef.child("emergency_requests").child(requestId)
                    .addListenerForSingleValueEvent(new ValueEventListener() {
                        @Override
                        public void onDataChange(@NonNull DataSnapshot snapshot) {
                            Long tb = snapshot.child("targetBags").getValue(Long.class);
                            if (tb == null) tb = snapshot.child("bagsNeeded").getValue(Long.class);
                            if (tb != null && tb > 0) targetBags = tb;

                            Long cb = snapshot.child("collectedBags").getValue(Long.class);
                            if (cb != null && cb >= 0) collectedBags = cb;

                            evaluateMedicalCheckup();
                        }
                        @Override public void onCancelled(@NonNull DatabaseError error) {}
                    });
        }

        // Bind Info Dasar Pendonor
        TextView tvSub   = findViewById(R.id.tv_input_donor_name);
        TextView tvName  = findViewById(R.id.tv_input_name_detail);
        TextView tvBlood = findViewById(R.id.tv_input_blood_detail);
        TextView tvTotal = findViewById(R.id.tv_input_total_detail);
        TextView tvLast  = findViewById(R.id.tv_input_last_detail);

        tvSub.setText("Pemeriksaan untuk " + (donorName != null ? donorName : "Pendonor"));
        tvName.setText(donorName != null ? donorName : "—");
        tvBlood.setText(bloodType != null ? bloodType : "—");
        tvTotal.setText(totalDonation + "×");
        tvLast.setText(lastDonationDate != null && !lastDonationDate.isEmpty() ? lastDonationDate : "Belum pernah donor");

        // Bind Form & Evaluasi
        etSystolic         = findViewById(R.id.et_systolic);
        etDiastolic        = findViewById(R.id.et_diastolic);
        etHemoglobin       = findViewById(R.id.et_hemoglobin);
        etPulse            = findViewById(R.id.et_pulse);
        etTemperature      = findViewById(R.id.et_temperature);
        etWeightToday      = findViewById(R.id.et_weight_today);
        etNotes            = findViewById(R.id.et_checkup_notes);
        cbPhysicallyFit    = findViewById(R.id.cb_physically_fit);
        cbTakingMedication = findViewById(R.id.cb_taking_medication);
        cardEvalBanner     = findViewById(R.id.card_evaluation_banner);
        tvEvalTitle        = findViewById(R.id.tv_eval_title);
        tvEvalDetail       = findViewById(R.id.tv_eval_detail);
        btnSingleAction    = findViewById(R.id.btn_checkup_single_action);

        findViewById(R.id.btn_checkup_input_back).setOnClickListener(v -> finish());

        TextWatcher watcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { evaluateMedicalCheckup(); }
            @Override public void afterTextChanged(Editable s) {}
        };

        etSystolic.addTextChangedListener(watcher);
        etDiastolic.addTextChangedListener(watcher);
        etHemoglobin.addTextChangedListener(watcher);
        etPulse.addTextChangedListener(watcher);
        etTemperature.addTextChangedListener(watcher);
        etWeightToday.addTextChangedListener(watcher);
        cbPhysicallyFit.setOnCheckedChangeListener((btn, checked) -> evaluateMedicalCheckup());
        if (cbTakingMedication != null) {
            cbTakingMedication.setOnCheckedChangeListener((btn, checked) -> evaluateMedicalCheckup());
        }

        btnSingleAction.setOnClickListener(v -> {
            if (!isFormComplete) return;

            long nextCollected = collectedBags + 1;
            if (isDonorEligible) {
                if (nextCollected < targetBags) {
                    new AlertDialog.Builder(this)
                            .setTitle("Donor Selesai — Cari Pendonor Lain?")
                            .setMessage("Pendonor ini memenuhi syarat (" + nextCollected + "/" + targetBags + " kantong terkumpul). Status pendonor ini akan diselesaikan, dan kasus broadcast tetap aktif untuk memilih pendonor berikutnya.")
                            .setPositiveButton("Ya, Donor Selesai & Cari Lain", (d, w) -> processCompletedDonation())
                            .setNegativeButton("Batal", null)
                            .show();
                } else {
                    new AlertDialog.Builder(this)
                            .setTitle("Donor Selesai — Tutup Kasus?")
                            .setMessage("Kantong ke-" + nextCollected + " dari " + targetBags + " terpenuhi! Seluruh target kantong darah telah tercapai dan kasus broadcast ini akan ditutup.")
                            .setPositiveButton("Ya, Donor Selesai & Tutup Kasus", (d, w) -> processCompletedDonation())
                            .setNegativeButton("Batal", null)
                            .show();
                }
            } else {
                new AlertDialog.Builder(this)
                        .setTitle("Pendonor Tidak Layak — Cari Pendonor Lain?")
                        .setMessage("Alasan medis:\n" + evaluationSummaryReason
                                + "\nDurasi penangguhan: " + calculatedDurationText
                                + "\n\nPendonor akan diberitahu tidak layak donor dan Anda akan kembali ke daftar antrean.")
                        .setPositiveButton("Ya, Cari Pendonor Lain", (d, w) -> processIneligibleDonor())
                        .setNegativeButton("Batal", null)
                        .show();
            }
        });

        evaluateMedicalCheckup();
    }

    private void evaluateMedicalCheckup() {
        String sysStr   = etSystolic.getText().toString().trim();
        String diaStr   = etDiastolic.getText().toString().trim();
        String hbStr    = etHemoglobin.getText().toString().trim();
        String pulseStr = etPulse.getText().toString().trim();
        String tempStr  = etTemperature.getText().toString().trim();
        String wtStr    = etWeightToday.getText().toString().trim();

        if (sysStr.isEmpty() || diaStr.isEmpty() || hbStr.isEmpty()
                || pulseStr.isEmpty() || tempStr.isEmpty() || wtStr.isEmpty()) {
            isFormComplete = false;
            isDonorEligible = false;
            evaluationSummaryReason = "";

            cardEvalBanner.setCardBackgroundColor(getResources().getColor(R.color.amber_soft, getTheme()));
            tvEvalTitle.setTextColor(getResources().getColor(R.color.amber, getTheme()));
            tvEvalTitle.setText("MENUNGGU INPUT DATA CHECKUP");
            tvEvalDetail.setText("Lengkapi seluruh kolom pemeriksaan di atas untuk mengaktifkan tombol aksi.");

            btnSingleAction.setEnabled(false);
            btnSingleAction.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#9E9E9E")));
            btnSingleAction.setText("Isi Data Checkup Lengkap");
            return;
        }

        List<String> failedReasons = new ArrayList<>();
        calculatedMaxDeferralMs = 0;

        try {
            int sys     = Integer.parseInt(sysStr);
            int dia     = Integer.parseInt(diaStr);
            double hb   = Double.parseDouble(hbStr);
            int pulse   = Integer.parseInt(pulseStr);
            double temp = Double.parseDouble(tempStr);
            double wt   = Double.parseDouble(wtStr);

            // 1. Tekanan Darah (Sistolik 110-160, Diastolik 70-100) -> 24 jam (1 hari)
            if (sys < 110 || sys > 160 || dia < 70 || dia > 100) {
                failedReasons.add("• Tekanan darah " + sys + "/" + dia + " mmHg di luar batas normal (110–160 / 70–100 mmHg).");
                calculatedMaxDeferralMs = Math.max(calculatedMaxDeferralMs, 24L * 3600L * 1000L);
            }

            // 2. Denyut Nadi (50-100 bpm) -> 24 jam (1 hari)
            if (pulse < 50 || pulse > 100) {
                failedReasons.add("• Denyut nadi " + pulse + " bpm di luar rentang normal (50 – 100 bpm).");
                calculatedMaxDeferralMs = Math.max(calculatedMaxDeferralMs, 24L * 3600L * 1000L);
            }

            // 3. Kondisi fisik kurang fit / lelah / kurang tidur -> 24 jam (1 hari)
            if (!cbPhysicallyFit.isChecked()) {
                failedReasons.add("• Kondisi fisik pendonor sedang kurang fit / kurang tidur.");
                calculatedMaxDeferralMs = Math.max(calculatedMaxDeferralMs, 24L * 3600L * 1000L);
            }

            // 4. Mengonsumsi obat-obatan / antibiotik -> 3 hari (72 jam)
            if (cbTakingMedication != null && cbTakingMedication.isChecked()) {
                failedReasons.add("• Pendonor sedang mengonsumsi obat-obatan / antibiotik.");
                calculatedMaxDeferralMs = Math.max(calculatedMaxDeferralMs, 72L * 3600L * 1000L);
            }

            // 5. Suhu tubuh tinggi / demam (> 37.5 °C) -> 7 hari
            if (temp > 37.5) {
                failedReasons.add("• Suhu tubuh tinggi / demam (" + String.format(Locale.getDefault(), "%.1f", temp) + " °C > 37.5 °C).");
                calculatedMaxDeferralMs = Math.max(calculatedMaxDeferralMs, 7L * 24L * 3600L * 1000L);
            } else if (temp < 36.0) {
                failedReasons.add("• Suhu tubuh " + String.format(Locale.getDefault(), "%.1f", temp) + " °C di bawah batas normal (36.0 °C).");
                calculatedMaxDeferralMs = Math.max(calculatedMaxDeferralMs, 24L * 3600L * 1000L);
            }

            // 6. Hemoglobin rendah (< 12.5 g/dL) -> 14 hari
            if (hb < 12.5) {
                failedReasons.add("• Kadar Hemoglobin rendah (" + String.format(Locale.getDefault(), "%.1f", hb) + " g/dL < 12.5 g/dL).");
                calculatedMaxDeferralMs = Math.max(calculatedMaxDeferralMs, 14L * 24L * 3600L * 1000L);
            } else if (hb > 17.0) {
                failedReasons.add("• Kadar Hemoglobin " + String.format(Locale.getDefault(), "%.1f", hb) + " g/dL di atas batas normal (> 17.0 g/dL).");
                calculatedMaxDeferralMs = Math.max(calculatedMaxDeferralMs, 14L * 24L * 3600L * 1000L);
            }

            // 7. Berat Badan (< 45 kg) -> 14 hari
            if (wt < 45.0) {
                failedReasons.add("• Berat badan " + String.format(Locale.getDefault(), "%.1f", wt) + " kg kurang dari batas minimal 45 kg.");
                calculatedMaxDeferralMs = Math.max(calculatedMaxDeferralMs, 14L * 24L * 3600L * 1000L);
            }

        } catch (NumberFormatException e) {
            isFormComplete = false;
            btnSingleAction.setEnabled(false);
            btnSingleAction.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#9E9E9E")));
            btnSingleAction.setText("Isi Data Checkup Lengkap");
            return;
        }

        if (calculatedMaxDeferralMs >= 14L * 24 * 3600 * 1000L) {
            calculatedDurationText = "14 hari";
        } else if (calculatedMaxDeferralMs >= 7L * 24 * 3600 * 1000L) {
            calculatedDurationText = "7 hari";
        } else if (calculatedMaxDeferralMs >= 72L * 3600 * 1000L) {
            calculatedDurationText = "3 hari (72 jam)";
        } else {
            calculatedDurationText = "24 jam (1 hari)";
        }

        isFormComplete = true;
        btnSingleAction.setEnabled(true);

        if (failedReasons.isEmpty()) {
            isDonorEligible = true;
            evaluationSummaryReason = "";

            cardEvalBanner.setCardBackgroundColor(getResources().getColor(R.color.verified_soft, getTheme()));
            tvEvalTitle.setTextColor(getResources().getColor(R.color.verified, getTheme()));
            tvEvalTitle.setText("✓ PENDONOR MEMENUHI SYARAT MEDIS");
            tvEvalDetail.setText("Seluruh indikator tanda vital & hemoglobin normal. Silakan lanjutkan pengambilan darah dan tekan tombol di bawah saat selesai.");

            btnSingleAction.setBackgroundTintList(ColorStateList.valueOf(getResources().getColor(R.color.verified, getTheme())));
            long nextCollected = collectedBags + 1;
            if (nextCollected < targetBags) {
                btnSingleAction.setText("✓ Donor Selesai · Cari Pendonor Lain (" + nextCollected + "/" + targetBags + " Kantong)");
            } else {
                btnSingleAction.setText("✓ Donor Selesai · Tutup Kasus (" + nextCollected + "/" + targetBags + " Kantong)");
            }
        } else {
            isDonorEligible = false;
            evaluationSummaryReason = android.text.TextUtils.join("\n", failedReasons);

            cardEvalBanner.setCardBackgroundColor(getResources().getColor(R.color.urgent_soft, getTheme()));
            tvEvalTitle.setTextColor(getResources().getColor(R.color.urgent, getTheme()));
            tvEvalTitle.setText("✕ INDIKASI TIDAK LAYAK DONOR (" + calculatedDurationText + ")");
            tvEvalDetail.setText(evaluationSummaryReason + "\n\nDurasi Penangguhan: " + calculatedDurationText);

            btnSingleAction.setBackgroundTintList(ColorStateList.valueOf(getResources().getColor(R.color.urgent, getTheme())));
            btnSingleAction.setText("Cari Pendonor Lain");
        }
    }

    private void saveCheckupRecord(long now, String timeStr, boolean eligible) {
        Map<String, Object> record = new HashMap<>();
        record.put("donorUid",     donorUid);
        record.put("donorName",    donorName);
        record.put("bloodType",    bloodType);
        record.put("requestId",    requestId);
        record.put("hospitalId",   hospitalUid);
        record.put("hospitalName", hospitalName);
        record.put("systolic",     etSystolic.getText().toString().trim());
        record.put("diastolic",    etDiastolic.getText().toString().trim());
        record.put("hemoglobin",   etHemoglobin.getText().toString().trim());
        record.put("pulse",        etPulse.getText().toString().trim());
        record.put("temperature",  etTemperature.getText().toString().trim());
        record.put("weight",       etWeightToday.getText().toString().trim());
        record.put("notes",        etNotes.getText().toString().trim());
        record.put("eligible",     eligible);
        record.put("reason",       evaluationSummaryReason);
        record.put("deferralDurationText", calculatedDurationText);
        record.put("checkedAt",    now);
        record.put("checkedAtStr", timeStr);

        dbRef.child("checkupResults").child(donorUid).child(String.valueOf(now)).setValue(record);
    }

    private void processIneligibleDonor() {
        btnSingleAction.setEnabled(false);
        btnSingleAction.setText("Memproses…");

        long now = System.currentTimeMillis();
        long ineligibleUntil = now + calculatedMaxDeferralMs;
        String dateStr = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(new Date(now));
        String timeStr = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(now));

        saveCheckupRecord(now, timeStr + " · " + dateStr, false);

        // Simpan penangguhan ke User pendonor di Firebase
        Map<String, Object> deferralUpdates = new HashMap<>();
        deferralUpdates.put("ineligibleUntil", ineligibleUntil);
        deferralUpdates.put("ineligibleReason", evaluationSummaryReason);
        deferralUpdates.put("ineligibleDurationText", calculatedDurationText);
        deferralUpdates.put("offlineDeferralUntil", ineligibleUntil);
        deferralUpdates.put("offlineDeferralReason", evaluationSummaryReason);
        dbRef.child("Users").child(donorUid).updateChildren(deferralUpdates);

        String chatMsg = "Mohon maaf, berdasarkan hasil checkup medis di " + hospitalName
                + ", Anda belum memenuhi syarat donor kali ini:\n" + evaluationSummaryReason
                + "\nDurasi penangguhan: " + calculatedDurationText + ".";

        DonationFlowHelper.updateDonorStage(
                dbRef, requestId, donorUid,
                hospitalUid, hospitalName, donorName,
                DonationFlowHelper.STATUS_NOT_ELIGIBLE, chatMsg);

        // Catat ke riwayat donor agar tersimpan alasan penolakannya
        Map<String, Object> hist = new HashMap<>();
        hist.put("hospitalName", hospitalName);
        hist.put("bloodType", bloodType != null ? bloodType : "-");
        hist.put("date", dateStr);
        hist.put("arriveTime", timeStr);
        hist.put("timestamp", now);
        hist.put("requestId", requestId != null ? requestId : "");
        hist.put("status", "DITOLAK_CHECKUP");
        hist.put("rejectionReason", evaluationSummaryReason);
        hist.put("deferralDurationText", calculatedDurationText);
        dbRef.child("donorHistory").child(donorUid).push().setValue(hist);

        if (requestId != null && !requestId.isEmpty()) {
            dbRef.child("emergency_requests").child(requestId).child("selectedDonorUid").removeValue();
        }
        dbRef.child("checkins").child(donorUid).removeValue();

        Toast.makeText(this, "Pendonor dinyatakan tidak layak (" + calculatedDurationText + "). Kembali ke antrean untuk mencari pendonor lain.", Toast.LENGTH_LONG).show();
        finish();
    }

    private void processCompletedDonation() {
        btnSingleAction.setEnabled(false);
        btnSingleAction.setText("Menyelesaikan...");

        long now = System.currentTimeMillis();
        long nextCollected = collectedBags + 1;
        String dateStr = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(new Date(now));
        String timeStr = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(now));

        saveCheckupRecord(now, timeStr + " · " + dateStr, true);

        // 1. Update totalDonation & lastDonationDate pendonor
        dbRef.child("Users").child(donorUid).child("totalDonation")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snap) {
                        Long cur = snap.getValue(Long.class);
                        long nextTotal = (cur != null ? cur : 0L) + 1L;
                        Map<String, Object> userUpdates = new HashMap<>();
                        userUpdates.put("totalDonation", nextTotal);
                        userUpdates.put("lastDonationDate", dateStr);
                        dbRef.child("Users").child(donorUid).updateChildren(userUpdates);
                    }
                    @Override public void onCancelled(@NonNull DatabaseError error) {}
                });

        // 2. Simpan riwayat selesai ke donorHistory
        Map<String, Object> doneHist = new HashMap<>();
        doneHist.put("hospitalName", hospitalName);
        doneHist.put("bloodType", bloodType != null ? bloodType : "-");
        doneHist.put("date", dateStr);
        doneHist.put("arriveTime", timeStr);
        doneHist.put("timestamp", now);
        doneHist.put("requestId", requestId != null ? requestId : "");
        doneHist.put("status", "SELESAI");
        dbRef.child("donorHistory").child(donorUid).push().setValue(doneHist);

        // 3. Perbarui stage & update kantong di emergency_requests
        DonationFlowHelper.updateDonorStage(
                dbRef, requestId, donorUid,
                hospitalUid, hospitalName, donorName,
                "COMPLETED",
                "Terima kasih " + donorName + "! Proses donor darah di " + hospitalName + " telah selesai dan tercatat di riwayat.");

        if (requestId != null && !requestId.isEmpty()) {
            dbRef.child("applicants").child(requestId).child(donorUid).child("status").setValue("COMPLETED");
            dbRef.child("emergency_requests").child(requestId).child("collectedBags").setValue(nextCollected);
            dbRef.child("emergency_requests").child(requestId).child("selectedDonorUid").removeValue();

            if (nextCollected >= targetBags) {
                // Kantong terakhir: Tutup kasus & batalkan sisa applicant PENDING yang belum terpakai
                dbRef.child("emergency_requests").child(requestId).child("status").setValue("COMPLETED");
                dbRef.child("emergency_requests").child(requestId).child("completedAt").setValue(now);

                dbRef.child("applicants").child(requestId).addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        for (DataSnapshot appSnap : snapshot.getChildren()) {
                            String st = appSnap.child("status").getValue(String.class);
                            String dUid = appSnap.getKey();
                            if ("PENDING".equals(st) && dUid != null) {
                                appSnap.getRef().child("status").setValue("CANCELLED");
                                Map<String, Object> cancelHist = new HashMap<>();
                                cancelHist.put("hospitalName", hospitalName);
                                cancelHist.put("bloodType", bloodType != null ? bloodType : "-");
                                cancelHist.put("date", dateStr);
                                cancelHist.put("arriveTime", timeStr);
                                cancelHist.put("timestamp", now);
                                cancelHist.put("requestId", requestId);
                                cancelHist.put("status", "DIBATALKAN");
                                cancelHist.put("rejectionReason", "Kebutuhan darah darurat di " + hospitalName + " telah terpenuhi oleh pendonor lain.");
                                dbRef.child("donorHistory").child(dUid).push().setValue(cancelHist);
                            }
                        }
                    }
                    @Override public void onCancelled(@NonNull DatabaseError error) {}
                });

                Toast.makeText(this, "✓ Donor ke-" + nextCollected + " selesai. Seluruh " + targetBags + " kantong terpenuhi & kasus berhasil ditutup!", Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(this, "✓ Donor selesai! Terkumpul " + nextCollected + " / " + targetBags + " kantong. Silakan pilih pendonor berikutnya dari antrean.", Toast.LENGTH_LONG).show();
            }
        } else {
            Toast.makeText(this, "✓ Donor selesai!", Toast.LENGTH_LONG).show();
        }

        dbRef.child("checkins").child(donorUid).removeValue();
        finish();
    }
}