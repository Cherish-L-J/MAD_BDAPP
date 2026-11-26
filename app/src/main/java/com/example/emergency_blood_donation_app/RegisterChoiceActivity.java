package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import androidx.appcompat.app.AppCompatActivity;

public class RegisterChoiceActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register_choice);

        Button btnDonor = findViewById(R.id.btn_register_donor);
        Button btnHospital = findViewById(R.id.btn_register_hospital);

        btnDonor.setOnClickListener(v -> {
            Intent intent = new Intent(RegisterChoiceActivity.this, RegisterActivity.class);
            intent.putExtra("ROLE", "DONOR");
            startActivity(intent);
            finish(); // <-- TAMBAHKAN INI
        });

        btnHospital.setOnClickListener(v -> {
            Intent intent = new Intent(RegisterChoiceActivity.this, RegisterActivity.class);
            intent.putExtra("ROLE", "HOSPITAL");
            startActivity(intent);
            finish(); // <-- TAMBAHKAN INI
        });
    }
}