package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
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

public class LoginActivity extends AppCompatActivity {

    private FirebaseAuth mAuth;
    private DatabaseReference dbRef; // Ini yang tadi hilang

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance("https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app").getReference();

        // Cek jika user sudah login sebelumnya
        if (mAuth.getCurrentUser() != null) {
            checkUserRoleAndRedirect(mAuth.getCurrentUser().getUid());
        }

        EditText etEmail = findViewById(R.id.et_login_email);
        EditText etPassword = findViewById(R.id.et_login_password);
        Button btnLogin = findViewById(R.id.btn_do_login);
        TextView tvGoToRegister = findViewById(R.id.tv_go_to_register);

        btnLogin.setOnClickListener(v -> {
            String email = etEmail.getText().toString().trim();
            String password = etPassword.getText().toString().trim();

            if (email.isEmpty() || password.isEmpty()) {
                Toast.makeText(this, "Email dan Password harus diisi", Toast.LENGTH_SHORT).show();
                return;
            }

            mAuth.signInWithEmailAndPassword(email, password)
                    .addOnCompleteListener(this, task -> {
                        if (task.isSuccessful()) {
                            DemoSessionManager.disableDemo(); // reset sebelum login normal
                            String userId = mAuth.getCurrentUser().getUid();
                            checkUserRoleAndRedirect(userId);
                        } else {
                            Toast.makeText(this, "Login Gagal: " + task.getException().getMessage(), Toast.LENGTH_LONG).show();
                        }
                    });
        });

        tvGoToRegister.setOnClickListener(v -> {
            startActivity(new Intent(LoginActivity.this, RegisterChoiceActivity.class));
        });

        // ===== DEMO MODE =====
        Button btnDemoDonor    = findViewById(R.id.btn_demo_donor);
        Button btnDemoHospital = findViewById(R.id.btn_demo_hospital);

        btnDemoDonor.setOnClickListener(v -> {
            DemoSessionManager.enableDemoAsDonor();
            startActivity(new Intent(LoginActivity.this, MainActivity.class));
            finish();
        });

        btnDemoHospital.setOnClickListener(v -> {
            DemoSessionManager.enableDemoAsHospital();
            startActivity(new Intent(LoginActivity.this, MainActivity.class));
            finish();
        });
        // ===== AKHIR DEMO MODE =====
    }

    // Fungsi untuk mengecek Role (Pendonor / RS) dan memindahkan halaman
    private void checkUserRoleAndRedirect(String userId) {
        DemoSessionManager.disableDemo(); // pastikan demo mode tidak aktif saat login Firebase
        dbRef.child("Users").child(userId).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (snapshot.exists()) {
                    String role = snapshot.child("role").getValue(String.class);

                    if ("HOSPITAL".equals(role)) {
                        // Jika yang login Rumah Sakit
                        startActivity(new Intent(LoginActivity.this, HospitalHomeActivity.class));
                    } else {
                        // Jika yang login Pendonor
                        startActivity(new Intent(LoginActivity.this, MainActivity.class));
                    }
                    finish(); // Tutup halaman login
                } else {
                    Toast.makeText(LoginActivity.this, "Data user tidak ditemukan", Toast.LENGTH_SHORT).show();
                    mAuth.signOut();
                }
            }
            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(LoginActivity.this, "Error: " + error.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }
}