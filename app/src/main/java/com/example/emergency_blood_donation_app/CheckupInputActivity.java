package com.example.emergency_blood_donation_app;

import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * CheckupInputActivity — RS memasukkan hasil pemeriksaan pendonor.
 *
 * Jika [Layak Donor]:
 *   - Simpan hasil checkup ke Firebase: checkupResults/{donorUid}/{timestamp}
 *   - Ubah status applicant & checkin -> DONATING
 *   - Pendonor di CheckupActivity otomatis melihat tombol Scan QR Rumah Sakit
 *
 * Jika [Tidak Layak]:
 *   - Simpan hasil checkup dengan flag eligible=false
 *   - Ubah status -> NOT_ELIGIBLE
 *   - Pendonor di CheckupActivity melihat pesan tidak layak
 */
public class CheckupInputActivity extends AppCompatActivity {

    public static final String EXTRA_DONOR_UID   = "DONOR_UID";
    public static final String EXTRA_DONOR_NAME  = "DONOR_NAME";
    public static final String EXTRA_BLOOD_TYPE  = "BLOOD_TYPE";
    public static final String EXTRA_REQUEST_ID  = "REQUEST_ID";

    private DatabaseReference dbRef;
    private FirebaseAuth mAuth;

    private EditText etSystolic, etDiastolic, etHemoglobin, etWeightToday, etNotes;
    private Button btnEligible, btnNotEligible;

    private String donorUid, donorName, bloodType, requestId, hospitalUid, hospitalName;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_checkup_input);

        mAuth  = FirebaseAuth.getInstance();
        dbRef  = FirebaseDatabase.getInstance(DonationFlowHelper.DB_URL).getReference();

        donorUid   = getIntent().getStringExtra(EXTRA_DONOR_UID);
        donorName  = getIntent().getStringExtra(EXTRA_DONOR_NAME);
        bloodType  = getIntent().getStringExtra(EXTRA_BLOOD_TYPE);
        requestId  = getIntent().getStringExtra(EXTRA_REQUEST_ID);

        if (donorUid == null || donorUid.trim().isEmpty()) {
            Toast.makeText(this, "Data pendonor tidak valid.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        hospitalUid  = mAuth.getCurrentUser() != null
                ? mAuth.getCurrentUser().getUid() : "";

        // Ambil nama RS
        hospitalName = "Rumah Sakit";
        if (!hospitalUid.isEmpty()) {
            dbRef.child("Users").child(hospitalUid).child("name")
                    .addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
                        @Override
                        public void onDataChange(
                                @androidx.annotation.NonNull com.google.firebase.database.DataSnapshot s) {
                            String n = s.getValue(String.class);
                            if (n != null) hospitalName = n;
                        }
                        @Override public void onCancelled(
                                @androidx.annotation.NonNull com.google.firebase.database.DatabaseError e) {}
                    });
        }

        // Isi header
        TextView tvAppSub  = findViewById(R.id.tv_input_donor_name);
        TextView tvName    = findViewById(R.id.tv_input_name_detail);
        TextView tvBlood   = findViewById(R.id.tv_input_blood_detail);

        tvAppSub.setText(donorName != null ? donorName : "Pendonor");
        tvName.setText(donorName   != null ? donorName : "—");
        tvBlood.setText(bloodType  != null ? bloodType : "—");

        // Input fields
        etSystolic    = findViewById(R.id.et_systolic);
        etDiastolic   = findViewById(R.id.et_diastolic);
        etHemoglobin  = findViewById(R.id.et_hemoglobin);
        etWeightToday = findViewById(R.id.et_weight_today);
        etNotes       = findViewById(R.id.et_checkup_notes);
        btnEligible   = findViewById(R.id.btn_checkup_eligible);
        btnNotEligible = findViewById(R.id.btn_checkup_not_eligible);

        findViewById(R.id.btn_checkup_input_back).setOnClickListener(v -> finish());

        btnEligible.setOnClickListener(v -> submitCheckup(true));
        btnNotEligible.setOnClickListener(v -> {
            new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("Konfirmasi Tidak Layak")
                    .setMessage("Apakah Anda yakin pendonor ini tidak memenuhi syarat donor?")
                    .setPositiveButton("Ya, Tidak Layak", (d, w) -> submitCheckup(false))
                    .setNegativeButton("Batal", null)
                    .show();
        });
    }

    private void submitCheckup(boolean eligible) {
        String systolic  = etSystolic.getText().toString().trim();
        String diastolic = etDiastolic.getText().toString().trim();
        String hb        = etHemoglobin.getText().toString().trim();
        String weight    = etWeightToday.getText().toString().trim();
        String notes     = etNotes.getText().toString().trim();

        // Validasi field wajib hanya jika layak (agar bisa simpan data)
        if (eligible && (systolic.isEmpty() || diastolic.isEmpty() || hb.isEmpty())) {
            Toast.makeText(this,
                    "Isi tekanan darah dan hemoglobin terlebih dahulu.",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        btnEligible.setEnabled(false);
        btnNotEligible.setEnabled(false);
        btnEligible.setText("Menyimpan…");

        long now = System.currentTimeMillis();
        String timeStr = new SimpleDateFormat("HH:mm · dd MMM yyyy",
                Locale.getDefault()).format(new Date(now));

        // Simpan hasil checkup ke Firebase
        Map<String, Object> result = new HashMap<>();
        result.put("donorUid",    donorUid);
        result.put("donorName",   donorName);
        result.put("bloodType",   bloodType);
        result.put("requestId",   requestId);
        result.put("hospitalId",  hospitalUid);
        result.put("hospitalName", hospitalName);
        result.put("systolic",    systolic);
        result.put("diastolic",   diastolic);
        result.put("hemoglobin",  hb);
        result.put("weight",      weight);
        result.put("notes",       notes);
        result.put("eligible",    eligible);
        result.put("checkedAt",   now);
        result.put("checkedAtStr", timeStr);

        // Path: checkupResults/{donorUid}/{timestamp}
        dbRef.child("checkupResults").child(donorUid).child(String.valueOf(now))
                .setValue(result)
                .addOnSuccessListener(a -> {
                    // Perbarui status alur donor
                    String newStatus = eligible
                            ? DonationFlowHelper.STATUS_DONATING
                            : DonationFlowHelper.STATUS_NOT_ELIGIBLE;

                    String chatMsg = eligible
                            ? "Hasil checkup Anda bagus/layak! Silakan lanjut mendonorkan darah. "
                              + "Setelah selesai, scan QR Rumah Sakit ya 🙏"
                            : "Mohon maaf, berdasarkan hasil checkup Anda belum dapat mendonorkan "
                              + "darah kali ini. Terima kasih 🙏";

                    DonationFlowHelper.updateDonorStage(
                            dbRef, requestId, donorUid,
                            hospitalUid, hospitalName, donorName,
                            newStatus, chatMsg);

                    String toastMsg = eligible
                            ? "✓ Disimpan! Status diubah menjadi Sedang Mendonorkan Darah."
                            : "Hasil checkup disimpan. Pendonor dinyatakan tidak layak.";

                    Toast.makeText(this, toastMsg, Toast.LENGTH_LONG).show();
                    finish();
                })
                .addOnFailureListener(e -> {
                    btnEligible.setEnabled(true);
                    btnNotEligible.setEnabled(true);
                    btnEligible.setText("✓ Layak Donor — Simpan & Lanjutkan");
                    Toast.makeText(this, "Gagal menyimpan: " + e.getMessage(),
                            Toast.LENGTH_SHORT).show();
                });
    }
}
