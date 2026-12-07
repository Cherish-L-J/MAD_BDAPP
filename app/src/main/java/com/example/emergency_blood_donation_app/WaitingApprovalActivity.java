package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

/**
 * WaitingApprovalActivity — ditampilkan setelah pendonor menekan "Saya Bersedia Donor".
 * Mendengarkan status pengajuan di Firebase secara real-time:
 * begitu RS menyetujui (status = APPROVED), otomatis mengarahkan ke TicketActivity.
 */
public class WaitingApprovalActivity extends AppCompatActivity {

    private DatabaseReference statusRef;
    private ValueEventListener statusListener;
    private boolean redirected = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_waiting_approval);

        String hospitalName = getIntent().getStringExtra("HOSPITAL_NAME");
        String bloodType    = getIntent().getStringExtra("BLOOD_TYPE");
        String requestId    = getIntent().getStringExtra("REQUEST_ID");

        TextView tvAppBar   = findViewById(R.id.tv_wait_hospital);
        TextView tvHospital = findViewById(R.id.tv_wait_hospital_name);
        TextView tvBlood    = findViewById(R.id.tv_wait_blood);

        if (hospitalName != null) {
            tvAppBar.setText(hospitalName);
            tvHospital.setText(hospitalName);
        }
        if (bloodType != null) {
            tvBlood.setText(bloodType);
        }

        Button btnHome = findViewById(R.id.btn_wait_home);
        btnHome.setOnClickListener(v -> {
            startActivity(new Intent(this, MainActivity.class));
            finishAffinity(); // bersihkan back-stack detail permintaan
        });

        listenForApproval(hospitalName, bloodType, requestId);
    }

    private void listenForApproval(String hospitalName, String bloodType, String requestId) {
        FirebaseAuth auth = FirebaseAuth.getInstance();
        if (auth.getCurrentUser() == null || requestId == null || requestId.isEmpty()) {
            return;
        }
        String donorUid = auth.getCurrentUser().getUid();
        statusRef = FirebaseDatabase.getInstance(DonationFlowHelper.DB_URL)
                .getReference("applicants")
                .child(requestId)
                .child(donorUid)
                .child("status");

        statusListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (redirected || isFinishing() || isDestroyed()) return;
                String status = snapshot.getValue(String.class);

                if (DonationFlowHelper.STATUS_APPROVED.equals(status)
                        || DonationFlowHelper.STATUS_ARRIVED.equals(status)
                        || DonationFlowHelper.STATUS_DONATING.equals(status)) {
                    redirected = true;
                    Toast.makeText(WaitingApprovalActivity.this,
                            "Pengajuan disetujui RS! Membuka Tiket QR…",
                            Toast.LENGTH_SHORT).show();
                    Intent intent = new Intent(WaitingApprovalActivity.this, TicketActivity.class);
                    intent.putExtra("HOSPITAL_NAME", hospitalName);
                    intent.putExtra("BLOOD_TYPE", bloodType);
                    intent.putExtra("REQUEST_ID", requestId);
                    startActivity(intent);
                    finish();
                } else if (DonationFlowHelper.STATUS_NOT_ELIGIBLE.equals(status)) {
                    redirected = true;
                    Toast.makeText(WaitingApprovalActivity.this,
                            "Pengajuan tidak dapat dilanjutkan.",
                            Toast.LENGTH_SHORT).show();
                    startActivity(new Intent(WaitingApprovalActivity.this, MainActivity.class));
                    finishAffinity();
                } else if (DonationFlowHelper.STATUS_COMPLETED.equals(status)
                        || status == null) {
                    // Status COMPLETED berarti donor ini sudah selesai mendonor sebelumnya
                    // pada request yang sama, atau node sudah dihapus (null setelah cleanup).
                    // Kembalikan ke beranda agar donor bisa mendaftar ke permintaan lain.
                    redirected = true;
                    startActivity(new Intent(WaitingApprovalActivity.this, MainActivity.class));
                    finishAffinity();
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        statusRef.addValueEventListener(statusListener);
    }

    // Tombol back juga kembali ke beranda, bukan ke halaman detail
    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        startActivity(new Intent(this, MainActivity.class));
        finishAffinity();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (statusRef != null && statusListener != null) {
            statusRef.removeEventListener(statusListener);
        }
    }
}
