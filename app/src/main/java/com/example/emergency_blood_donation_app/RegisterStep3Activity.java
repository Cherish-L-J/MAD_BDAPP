package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;

import androidx.appcompat.app.AppCompatActivity;

/**
 * RegisterStep3Activity — Layar konfirmasi akhir pendaftaran pendonor.
 * Tombol "Selesai" langsung menuju MainActivity dan membersihkan back-stack registrasi.
 */
public class RegisterStep3Activity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register_step3);

        Button btnFinish = findViewById(R.id.btn_finish_registration);
        btnFinish.setOnClickListener(v -> {
            startActivity(new Intent(this, MainActivity.class));
            finishAffinity(); // bersihkan seluruh back-stack registrasi
        });
    }
}
