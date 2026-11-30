package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.appcompat.widget.SwitchCompat;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

public class ProfileActivity extends AppCompatActivity {

    private TextView tvName, tvEmail, tvBlood, tvPhone, tvDarkStatus;
    private FirebaseAuth mAuth;
    private DatabaseReference dbRef;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance(
                "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app")
                .getReference();

        tvName       = findViewById(R.id.tv_profile_name);
        tvEmail      = findViewById(R.id.tv_profile_email);
        tvBlood      = findViewById(R.id.tv_profile_blood);
        tvPhone      = findViewById(R.id.tv_profile_phone);
        tvDarkStatus = findViewById(R.id.tv_dark_mode_status);

        Button btnEdit    = findViewById(R.id.btn_edit_profile);
        Button btnLogout  = findViewById(R.id.btn_logout_profile);
        Button btnHistory = findViewById(R.id.btn_history_profile);

        // Bug 6 fix: guard demo mode sebelum memanggil getCurrentUser()
        loadUserData();

        setupDarkModeSwitch();

        // Bottom Navigation
        BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation_profile);
        bottomNav.setSelectedItemId(R.id.nav_profile);
        bottomNav.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_home) {
                startActivity(new Intent(this, MainActivity.class));
                overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
                finish();
                return true;
            } else if (itemId == R.id.nav_map) {
                startActivity(new Intent(this, DonorMapActivity.class));
                overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
                finish();
                return true;
            } else if (itemId == R.id.nav_chat) {
                startActivity(new Intent(this, ChatListActivity.class));
                overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
                finish();
                return true;
            } else if (itemId == R.id.nav_profile) {
                return true;
            }
            return false;
        });

        btnLogout.setOnClickListener(v -> {
            DemoSessionManager.disableDemo(); // reset demo mode saat logout
            mAuth.signOut();
            startActivity(new Intent(ProfileActivity.this, LoginActivity.class));
            finish();
        });

        btnEdit.setOnClickListener(v -> {
            startActivity(new Intent(this, ProfileDetailsActivity.class));
            overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
        });

        btnHistory.setOnClickListener(v -> {
            startActivity(new Intent(this, HistoryActivity.class));
            overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
        });
    }

    private void setupDarkModeSwitch() {
        SharedPreferences prefs = getSharedPreferences(App.PREFS_NAME, MODE_PRIVATE);
        boolean isDark = prefs.getBoolean(App.KEY_DARK_MODE, false);

        SwitchCompat sw = findViewById(R.id.switch_dark_mode);
        if (sw == null) return; // layout lama tidak punya switch
        sw.setChecked(isDark);
        updateDarkLabel(isDark);

        sw.setOnCheckedChangeListener((buttonView, isChecked) -> {
            prefs.edit().putBoolean(App.KEY_DARK_MODE, isChecked).apply();
            updateDarkLabel(isChecked);
            AppCompatDelegate.setDefaultNightMode(
                    isChecked ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO
            );
        });
    }

    private void updateDarkLabel(boolean isDark) {
        if (tvDarkStatus != null) {
            tvDarkStatus.setText(isDark
                    ? getString(R.string.profile_dark_on)
                    : getString(R.string.profile_dark_off));
        }
    }

    private void loadUserData() {
        // Bug 6 fix: cek demo mode dulu — getCurrentUser() bisa null saat demo
        if (DemoSessionManager.isDemoMode()) {
            if (DemoSessionManager.isDonorDemo()) {
                tvName.setText(DemoSessionManager.DEMO_DONOR_NAME);
                tvEmail.setText(DemoSessionManager.DEMO_DONOR_EMAIL);
                tvBlood.setText(DemoSessionManager.DEMO_DONOR_BLOOD);
                tvPhone.setText(DemoSessionManager.DEMO_DONOR_PHONE);
            } else {
                tvName.setText(DemoSessionManager.DEMO_HOSPITAL_NAME);
                tvEmail.setText(DemoSessionManager.DEMO_HOSPITAL_EMAIL);
                tvBlood.setText(getString(R.string.profile_not_filled));
                tvPhone.setText(DemoSessionManager.DEMO_HOSPITAL_PHONE);
            }
            return;
        }

        // Bug 6 fix: null-check tambahan agar tidak crash jika sesi expired
        if (mAuth.getCurrentUser() == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        String userId = mAuth.getCurrentUser().getUid();
        dbRef.child("Users").child(userId).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (snapshot.exists()) {
                    tvName.setText(snapshot.child("name").getValue(String.class));
                    tvEmail.setText(snapshot.child("email").getValue(String.class));

                    String blood = snapshot.child("bloodType").getValue(String.class);
                    String phone = snapshot.child("phone").getValue(String.class);

                    tvBlood.setText(blood != null ? blood : getString(R.string.profile_not_filled));
                    tvPhone.setText(phone != null ? phone : getString(R.string.profile_not_filled));
                }
            }
            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        super.onBackPressed();
        overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
    }
}
