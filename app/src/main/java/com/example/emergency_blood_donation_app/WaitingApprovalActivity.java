package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

/**
 * WaitingApprovalActivity — ditampilkan setelah pendonor menekan "Saya Bersedia Donor".
 * Pendonor menunggu RS menyetujui pengajuan sebelum bisa mengakses Tiket QR.
 * Tiket QR hanya bisa diakses dari kartu "Sedang Berlangsung" di beranda
 * setelah RS menyetujui (status = APPROVED).
 */
public class WaitingApprovalActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_waiting_approval);

        String hospitalName = getIntent().getStringExtra("HOSPITAL_NAME");
        String bloodType    = getIntent().getStringExtra("BLOOD_TYPE");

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
    }

    // Tombol back juga kembali ke beranda, bukan ke halaman detail
    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        startActivity(new Intent(this, MainActivity.class));
        finishAffinity();
    }
}
