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

import java.util.HashMap;
import java.util.Map;

public class LoginActivity extends AppCompatActivity {

    public static final String ADMIN_EMAIL    = "admin@blooddonor.id";
    public static final String ADMIN_PASSWORD = "Admin123!";

    private FirebaseAuth mAuth;
    private DatabaseReference dbRef;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance("https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app").getReference();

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

            if (ADMIN_EMAIL.equalsIgnoreCase(email) && ADMIN_PASSWORD.equals(password)) {
                loginOrProvisionAdminAccount();
                return;
            }

            mAuth.signInWithEmailAndPassword(email, password)
                    .addOnCompleteListener(this, task -> {
                        if (task.isSuccessful() && mAuth.getCurrentUser() != null) {
                            checkUserRoleAndRedirect(mAuth.getCurrentUser().getUid());
                        } else {
                            String err = task.getException() != null ? task.getException().getMessage() : "Error";
                            Toast.makeText(this, "Login Gagal: " + err, Toast.LENGTH_LONG).show();
                        }
                    });
        });

        tvGoToRegister.setOnClickListener(v -> {
            startActivity(new Intent(LoginActivity.this, RegisterChoiceActivity.class));
        });
    }

    private void loginOrProvisionAdminAccount() {
        mAuth.signInWithEmailAndPassword(ADMIN_EMAIL, ADMIN_PASSWORD)
                .addOnCompleteListener(this, task -> {
                    if (task.isSuccessful() && mAuth.getCurrentUser() != null) {
                        ensureAdminProfileAndOpen(mAuth.getCurrentUser().getUid());
                    } else {
                        mAuth.createUserWithEmailAndPassword(ADMIN_EMAIL, ADMIN_PASSWORD)
                                .addOnCompleteListener(this, createTask -> {
                                    if (createTask.isSuccessful() && mAuth.getCurrentUser() != null) {
                                        ensureAdminProfileAndOpen(mAuth.getCurrentUser().getUid());
                                    } else {
                                        String err = createTask.getException() != null ? createTask.getException().getMessage() : "";
                                        Toast.makeText(this, "Gagal menyiapkan akun Admin: " + err, Toast.LENGTH_LONG).show();
                                    }
                                });
                    }
                });
    }

    private void ensureAdminProfileAndOpen(String adminUid) {
        Map<String, Object> adminData = new HashMap<>();
        adminData.put("name", "Admin Pusat");
        adminData.put("email", ADMIN_EMAIL);
        adminData.put("role", "ADMIN");
        adminData.put("phone", "-");
        adminData.put("isVerified", "true");

        dbRef.child("Users").child(adminUid).updateChildren(adminData)
                .addOnCompleteListener(t -> {
                    startActivity(new Intent(LoginActivity.this, AdminHomeActivity.class));
                    finish();
                });
    }

    private void checkUserRoleAndRedirect(String userId) {
        dbRef.child("Users").child(userId).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (snapshot.exists()) {
                    String role = snapshot.child("role").getValue(String.class);

                    if ("ADMIN".equalsIgnoreCase(role)) {
                        startActivity(new Intent(LoginActivity.this, AdminHomeActivity.class));
                    } else if ("HOSPITAL".equalsIgnoreCase(role)) {
                        startActivity(new Intent(LoginActivity.this, HospitalHomeActivity.class));
                    } else {
                        startActivity(new Intent(LoginActivity.this, MainActivity.class));
                    }
                    finish();
                } else if (mAuth.getCurrentUser() != null
                        && ADMIN_EMAIL.equalsIgnoreCase(mAuth.getCurrentUser().getEmail())) {
                    ensureAdminProfileAndOpen(userId);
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