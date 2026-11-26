package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;

import androidx.appcompat.app.AppCompatActivity;

public class RegisterStep3Activity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register_step3);

        Button btnFinish = findViewById(R.id.btn_finish_registration);

        // Logika tombol selesai
        btnFinish.setOnClickListener(v -> {
            // Nanti di sini kita akan menyimpan data ke Firebase
            // Untuk sekarang, kita langsung arahkan ke MainActivity
            startActivity(new Intent(RegisterStep3Activity.this, MainActivity.class));
            finishAffinity(); // Membersihkan history registrasi
        });
    }
}