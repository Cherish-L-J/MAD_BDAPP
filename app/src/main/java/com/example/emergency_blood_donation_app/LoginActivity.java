package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.net.Uri;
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
import java.util.List;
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

        // 1. Intercept incoming broadcast deep links when unauthenticated or deep linked
        Intent incomingIntent = getIntent();
        if (incomingIntent != null) {
            String broadcastId = extractBroadcastIdFromUri(incomingIntent.getData());
            if (broadcastId == null || broadcastId.isEmpty()) {
                broadcastId = incomingIntent.getStringExtra("EXTRA_BROADCAST_ID");
            }
            if (broadcastId == null || broadcastId.isEmpty()) {
                broadcastId = incomingIntent.getStringExtra(RequestDetailActivity.EXTRA_REQUEST_ID);
            }
            if (broadcastId != null && !broadcastId.isEmpty()) {
                if (mAuth.getCurrentUser() == null) {
                    GuestModeManager.setGuestMode(this, true);
                }
                Intent mainIntent = new Intent(this, MainActivity.class);
                mainIntent.putExtra(RequestDetailActivity.EXTRA_REQUEST_ID, broadcastId);
                startActivity(mainIntent);
                finish();
                return;
            }
        }

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance("https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app").getReference();

        if (mAuth.getCurrentUser() != null) {
            GuestModeManager.clearGuestMode(this);
            checkUserRoleAndRedirect(mAuth.getCurrentUser().getUid());
        }

        EditText etEmail = findViewById(R.id.et_login_email);
        EditText etPassword = findViewById(R.id.et_login_password);
        Button btnLogin = findViewById(R.id.btn_do_login);
        TextView tvGoToRegister = findViewById(R.id.tv_go_to_register);
        TextView tvGoToGuest = findViewById(R.id.tv_go_to_guest);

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

        if (tvGoToGuest != null) {
            tvGoToGuest.setOnClickListener(v -> {
                GuestModeManager.setGuestMode(LoginActivity.this, true);
                startActivity(new Intent(LoginActivity.this, MainActivity.class));
                finish();
            });
        }
    }

    private String extractBroadcastIdFromUri(Uri uri) {
        if (uri == null) return null;
        List<String> segments = uri.getPathSegments();
        if (segments != null && segments.size() > 0) {
            for (int i = 0; i < segments.size(); i++) {
                if ("broadcast".equalsIgnoreCase(segments.get(i)) && i + 1 < segments.size()) {
                    return segments.get(i + 1);
                }
            }
        }
        String fragment = uri.getFragment();
        if (fragment != null) {
            int idx = fragment.indexOf("/broadcast/");
            if (idx != -1) {
                String sub = fragment.substring(idx + "/broadcast/".length());
                int endIdx = sub.indexOf('/');
                if (endIdx != -1) sub = sub.substring(0, endIdx);
                if (!sub.isEmpty()) return sub;
            }
        }
        String uriStr = uri.toString();
        int idx = uriStr.indexOf("/broadcast/");
        if (idx != -1) {
            String sub = uriStr.substring(idx + "/broadcast/".length());
            int endIdx = sub.indexOf('/');
            if (endIdx != -1) sub = sub.substring(0, endIdx);
            if (!sub.isEmpty()) return sub;
        }
        return null;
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
        GuestModeManager.clearGuestMode(this);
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
