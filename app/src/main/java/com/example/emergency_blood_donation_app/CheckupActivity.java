package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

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

public class CheckupActivity extends AppCompatActivity {

    public static final String EXTRA_HOSPITAL_NAME = "HOSPITAL_NAME";
    public static final String EXTRA_BLOOD_TYPE    = "BLOOD_TYPE";
    public static final String EXTRA_ARRIVE_TIME   = "ARRIVE_TIME";
    public static final String EXTRA_REQUEST_ID    = "REQUEST_ID";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_checkup);

        String hospitalName = getIntent().getStringExtra(EXTRA_HOSPITAL_NAME);
        String bloodType    = getIntent().getStringExtra(EXTRA_BLOOD_TYPE);
        String arriveTime   = getIntent().getStringExtra(EXTRA_ARRIVE_TIME);
        String requestId    = getIntent().getStringExtra(EXTRA_REQUEST_ID);

        if (arriveTime == null) {
            arriveTime = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
        }

        // Isi UI
        TextView tvHospital     = findViewById(R.id.tv_checkup_hospital);
        TextView tvHospitalName = findViewById(R.id.tv_checkup_hospital_name);
        TextView tvBlood        = findViewById(R.id.tv_checkup_blood);
        TextView tvTime         = findViewById(R.id.tv_checkup_time);
        TextView tvArriveTime   = findViewById(R.id.tv_checkup_arrive_time);

        tvHospital.setText(hospitalName != null ? hospitalName : "Rumah Sakit");
        tvHospitalName.setText(hospitalName != null ? hospitalName : "Rumah Sakit");
        tvBlood.setText(bloodType != null ? bloodType : "—");
        tvTime.setText(arriveTime);
        tvArriveTime.setText("Dikonfirmasi pukul " + arriveTime);

        // ── Tandai request sebagai DONE di Firebase ──
        // Data tidak dihapus — hanya status diubah, sehingga tersimpan sebagai history
        markRequestAsDone(requestId, hospitalName, bloodType, arriveTime);

        Button btnHome = findViewById(R.id.btn_checkup_home);
        btnHome.setOnClickListener(v -> {
            startActivity(new Intent(this, MainActivity.class));
            finishAffinity();
        });
    }

    /**
     * Kurangi bagsNeeded sebanyak 1 (1 pendonor = 1 kantong).
     * - Kalau sisa > 0 → request tetap "ACTIVE", terus disiarkan ke pendonor lain
     * - Kalau sisa = 0 → status jadi "FULFILLED", hilang dari beranda semua pendonor
     * Data tidak dihapus — tersimpan sebagai history di Firebase.
     * Sekaligus catat ke donorHistory dan update totalDonation pendonor.
     */
    private void markRequestAsDone(String requestId, String hospitalName,
                                   String bloodType, String arriveTime) {
        if (DemoSessionManager.isDemoMode()) return;

        FirebaseAuth auth = FirebaseAuth.getInstance();
        if (auth.getCurrentUser() == null) return;

        DatabaseReference dbRef = FirebaseDatabase.getInstance(
                "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app")
                .getReference();

        String uid   = auth.getCurrentUser().getUid();
        String today = new SimpleDateFormat("dd MMM yyyy", new Locale("id", "ID"))
                .format(new Date());

        // 1. Kurangi bagsNeeded dengan Firebase Transaction (atomic, anti race-condition)
        if (requestId != null && !requestId.isEmpty()) {
            DatabaseReference reqRef = dbRef.child("emergency_requests").child(requestId);

            reqRef.child("bagsNeeded").runTransaction(new com.google.firebase.database.Transaction.Handler() {
                @Override
                public com.google.firebase.database.Transaction.Result doTransaction(
                        com.google.firebase.database.MutableData mutableData) {

                    Long current = mutableData.getValue(Long.class);
                    if (current == null) current = 1L;

                    long remaining = current - 1;
                    // Tidak boleh kurang dari 0
                    mutableData.setValue(Math.max(remaining, 0));
                    return com.google.firebase.database.Transaction.success(mutableData);
                }

                @Override
                public void onComplete(DatabaseError error, boolean committed,
                                       DataSnapshot currentData) {
                    if (!committed || error != null) return;

                    Long remaining = currentData.getValue(Long.class);
                    if (remaining != null && remaining <= 0) {
                        // Kuota habis — tutup siaran
                        reqRef.child("status").setValue("FULFILLED");
                    }
                    // Kalau masih > 0, status tetap "ACTIVE" — tidak perlu diubah
                }
            });
        }

        // 2. Tulis ke riwayat donor → donorHistory/{uid}/{push}
        Map<String, Object> historyItem = new HashMap<>();
        historyItem.put("hospitalName", hospitalName != null ? hospitalName : "Rumah Sakit");
        historyItem.put("bloodType",    bloodType   != null ? bloodType    : "—");
        historyItem.put("date",         today);
        historyItem.put("arriveTime",   arriveTime);
        historyItem.put("requestId",    requestId   != null ? requestId    : "");
        historyItem.put("timestamp",    System.currentTimeMillis());

        dbRef.child("donorHistory").child(uid).push().setValue(historyItem);

        // 3. Update totalDonation dan lastDonationDate di profil pendonor
        dbRef.child("Users").child(uid).child("totalDonation")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        long current = snapshot.getValue(Long.class) != null
                                ? snapshot.getValue(Long.class) : 0;
                        dbRef.child("Users").child(uid).child("totalDonation")
                                .setValue(current + 1);
                        dbRef.child("Users").child(uid).child("lastDonationDate")
                                .setValue(today);
                    }
                    @Override public void onCancelled(@NonNull DatabaseError e) {}
                });
    }

    @Override
    @SuppressWarnings({"deprecation", "MissingSuperCall"})
    public void onBackPressed() {
        // Blokir back — pendonor sudah di dalam RS, tidak boleh kembali ke tiket
    }
}
