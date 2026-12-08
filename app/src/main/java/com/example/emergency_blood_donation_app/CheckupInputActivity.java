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
    private CheckBox cbPhysicallyFit;
    private MaterialCardView cardEvalBanner;
    private TextView tvEvalTitle, tvEvalDetail;
    private Button btnSingleAction;

    private String donorUid, donorName, bloodType, lastDonationDate, requestId, hospitalUid, hospitalName;
    private long totalDonation = 0L;

    // Status evaluasi form saat ini
    private boolean isFormComplete = false;
    private boolean isDonorEligible = false;
    private String evaluationSummaryReason = "";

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
        etSystolic      = findViewById(R.id.et_systolic);
        etDiastolic     = findViewById(R.id.et_diastolic);
        etHemoglobin    = findViewById(R.id.et_hemoglobin);
        etPulse         = findViewById(R.id.et_pulse);
        etTemperature   = findViewById(R.id.et_temperature);
        etWeightToday   = findViewById(R.id.et_weight_today);
        etNotes         = findViewById(R.id.et_checkup_notes);
        cbPhysicallyFit = findViewById(R.id.cb_physically_fit);
        cardEvalBanner  = findViewById(R.id.card_evaluation_banner);
        tvEvalTitle     = findViewById(R.id.tv_eval_title);
        tvEvalDetail    = findViewById(R.id.tv_eval_detail);
        btnSingleAction = findViewById(R.id.btn_checkup_single_action);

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

        btnSingleAction.setOnClickListener(v -> {
            if (!isFormComplete) return;

            if (isDonorEligible) {
                new AlertDialog.Builder(this)
                        .setTitle("Selesaikan Donor & Tutup Kasus?")
                        .setMessage("Pendonor memenuhi seluruh syarat medis. Riwayat donor akan dicatat dan kasus permintaan darah ini akan ditutup.")
                        .setPositiveButton("Ya, Donor Selesai", (d, w) -> processCompletedDonation())
                        .setNegativeButton("Batal", null)
                        .show();
            } else {
                new AlertDialog.Builder(this)
                        .setTitle("Pendonor Tidak Layak — Cari Pendonor Lain?")
                        .setMessage("Alasan medis:\n" + evaluationSummaryReason
                                + "\n\nPendonor akan diberitahu belum layak donor dan Anda akan kembali ke daftar antrean.")
                        .setPositiveButton("Ya, Cari Pendonor Lain", (d, w) -> processIneligibleDonor())
                        .setNegativeButton("Batal", null)
                        .show();
            }
        });

        evaluateMedicalCheckup();
    }

    private void evaluateMedicalCheckup() {
        String sysStr  = etSystolic.getText().toString().trim();
        String diaStr  = etDiastolic.getText().toString().trim();
        String hbStr   = etHemoglobin.getText().toString().trim();
        String pulseStr = etPulse.getText().toString().trim();
        String tempStr = etTemperature.getText().toString().trim();
        String wtStr   = etWeightToday.getText().toString().trim();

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
        try {
            int sys   = Integer.parseInt(sysStr);
            int dia   = Integer.parseInt(diaStr);
            double hb = Double.parseDouble(hbStr);
            int pulse = Integer.parseInt(pulseStr);
            double temp = Double.parseDouble(tempStr);
            double wt = Double.parseDouble(wtStr);

            if (sys < 110 || sys > 160 || dia < 70 || dia > 100) {
                failedReasons.add("• Tekanan darah " + sys + "/" + dia + " mmHg di luar batas normal (110–160 / 70–100 mmHg).");
            }
            if (hb < 12.5 || hb > 17.0) {
                failedReasons.add("• Kadar Hemoglobin " + hb + " g/dL di luar syarat donor (12.5 – 17.0 g/dL).");
            }
            if (pulse < 50 || pulse > 100) {
                failedReasons.add("• Denyut nadi " + pulse + " bpm di luar rentang normal (50 – 100 bpm).");
            }
            if (temp < 36.0 || temp > 37.5) {
                failedReasons.add("• Suhu tubuh " + temp + " °C di luar batas aman (36.0 – 37.5 °C).");
            }
            if (wt < 45.0) {
                failedReasons.add("• Berat badan " + wt + " kg kurang dari batas minimal 45 kg.");
            }
            if (!cbPhysicallyFit.isChecked()) {
                failedReasons.add("• Kondisi fisik pendonor sedang tidak fit atau baru mengonsumsi obat.");
            }
        } catch (NumberFormatException e) {
            isFormComplete = false;
            btnSingleAction.setEnabled(false);
            btnSingleAction.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#9E9E9E")));
            btnSingleAction.setText("Isi Data Checkup Lengkap");
            return;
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
            btnSingleAction.setText("✓ Donor Selesai · Tutup Kasus");
        } else {
            isDonorEligible = false;
            evaluationSummaryReason = android.text.TextUtils.join("\n", failedReasons);

            cardEvalBanner.setCardBackgroundColor(getResources().getColor(R.color.urgent_soft, getTheme()));
            tvEvalTitle.setTextColor(getResources().getColor(R.color.urgent, getTheme()));
            tvEvalTitle.setText("✕ INDIKASI TIDAK LAYAK DONOR");
            tvEvalDetail.setText(evaluationSummaryReason);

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
        record.put("checkedAt",    now);
        record.put("checkedAtStr", timeStr);

        dbRef.child("checkupResults").child(donorUid).child(String.valueOf(now)).setValue(record);
    }

    private void processIneligibleDonor() {
        btnSingleAction.setEnabled(false);
        btnSingleAction.setText("Memproses…");

        long now = System.currentTimeMillis();
        String dateStr = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(new Date(now));
        String timeStr = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(now));

        saveCheckupRecord(now, timeStr + " · " + dateStr, false);

        String chatMsg = "Mohon maaf, berdasarkan hasil checkup medis di " + hospitalName
                + ", Anda belum memenuhi syarat donor kali ini:\n" + evaluationSummaryReason;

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
        dbRef.child("donorHistory").child(donorUid).push().setValue(hist);

        if (requestId != null && !requestId.isEmpty()) {
            dbRef.child("emergency_requests").child(requestId).child("selectedDonorUid").removeValue();
        }
        dbRef.child("checkins").child(donorUid).removeValue();

        Toast.makeText(this, "Pendonor dinyatakan tidak layak. Kembali ke antrean untuk mencari pendonor lain.", Toast.LENGTH_LONG).show();
        finish();
    }

    private void processCompletedDonation() {
        btnSingleAction.setEnabled(false);
        btnSingleAction.setText("Menyelesaikan Kasus…");

        long now = System.currentTimeMillis();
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

        // 3. Perbarui stage & tutup kasus permintaan darurat
        DonationFlowHelper.updateDonorStage(
                dbRef, requestId, donorUid,
                hospitalUid, hospitalName, donorName,
                "COMPLETED",
                "Terima kasih " + donorName + "! Proses donor darah di " + hospitalName + " telah selesai dan kasus telah ditutup.");

        if (requestId != null && !requestId.isEmpty()) {
            dbRef.child("applicants").child(requestId).child(donorUid).child("status").setValue("COMPLETED");
            dbRef.child("emergency_requests").child(requestId).child("status").setValue("COMPLETED");
            dbRef.child("emergency_requests").child(requestId).child("completedAt").setValue(now);
        }
        dbRef.child("checkins").child(donorUid).removeValue();

        Toast.makeText(this, "✓ Donor selesai & kasus berhasil ditutup!", Toast.LENGTH_LONG).show();
        finish();
    }
}