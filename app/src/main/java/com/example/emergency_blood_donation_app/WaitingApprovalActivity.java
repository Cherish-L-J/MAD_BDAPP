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

public class WaitingApprovalActivity extends AppCompatActivity {

    private DatabaseReference appStatusRef;
    private ValueEventListener appStatusListener;
    private String hospitalName;
    private String bloodType;
    private String requestId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_waiting_approval);

        hospitalName = getIntent().getStringExtra("HOSPITAL_NAME");
        bloodType = getIntent().getStringExtra("BLOOD_TYPE");
        requestId = getIntent().getStringExtra("REQUEST_ID");

        TextView tvAppBar = findViewById(R.id.tv_wait_hospital);
        TextView tvHospital = findViewById(R.id.tv_wait_hospital_name);
        TextView tvBlood = findViewById(R.id.tv_wait_blood);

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
            finishAffinity();
        });

        android.view.View btnBack = findViewById(R.id.btn_wait_back);
        if (btnBack != null) btnBack.setOnClickListener(v -> {
            startActivity(new Intent(this, MainActivity.class));
            finishAffinity();
        });

        listenApprovalFromHospital();
    }

    private void listenApprovalFromHospital() {
        if (DemoSessionManager.isDemoMode() || requestId == null || requestId.isEmpty()) return;
        if (FirebaseAuth.getInstance().getCurrentUser() == null) return;

        String donorUid = FirebaseAuth.getInstance().getCurrentUser().getUid();
        appStatusRef = FirebaseDatabase.getInstance(
                        "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app")
                .getReference()
                .child("applicants").child(requestId).child(donorUid).child("status");

        appStatusListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                String status = snapshot.getValue(String.class);
                if (status == null) return;

                if ("APPROVED".equals(status)) {
                    Toast.makeText(WaitingApprovalActivity.this,
                            "Pengajuan disetujui RS! Menampilkan Kode QR Anda...",
                            Toast.LENGTH_SHORT).show();
                    Intent qrIntent = new Intent(WaitingApprovalActivity.this, TicketActivity.class);
                    qrIntent.putExtra("HOSPITAL_NAME", hospitalName);
                    qrIntent.putExtra("BLOOD_TYPE", bloodType);
                    qrIntent.putExtra("REQUEST_ID", requestId);
                    startActivity(qrIntent);
                    finish();
                } else if ("REJECTED".equals(status) || "NOT_ELIGIBLE".equals(status)) {
                    Toast.makeText(WaitingApprovalActivity.this,
                            "Rumah sakit telah memilih pendonor lain.",
                            Toast.LENGTH_LONG).show();
                    startActivity(new Intent(WaitingApprovalActivity.this, MainActivity.class));
                    finishAffinity();
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        appStatusRef.addValueEventListener(appStatusListener);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (appStatusRef != null && appStatusListener != null) {
            appStatusRef.removeEventListener(appStatusListener);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        startActivity(new Intent(this, MainActivity.class));
        finishAffinity();
    }
}