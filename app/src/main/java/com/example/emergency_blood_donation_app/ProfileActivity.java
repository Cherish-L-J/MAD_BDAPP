package com.example.emergency_blood_donation_app;

import android.Manifest;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.provider.MediaStore;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

public class ProfileActivity extends AppCompatActivity {

    private TextView tvName, tvEmail, tvPhone, tvBlood;
    private ImageView ivProfilePicture;
    private FirebaseAuth mAuth;
    private DatabaseReference dbRef;
    private Switch switchDarkMode;

    private static final int REQUEST_IMAGE_CAPTURE_PROFILE = 400;
    private static final int REQUEST_IMAGE_PICK_PROFILE = 401;
    private static final int PERMISSION_REQUEST_CAMERA = 500;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance("https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app").getReference();

        // Inisialisasi UI
        tvName = findViewById(R.id.tv_profile_name);
        tvEmail = findViewById(R.id.tv_profile_email);
        tvPhone = findViewById(R.id.tv_profile_phone);
        tvBlood = findViewById(R.id.tv_profile_blood);
        ivProfilePicture = findViewById(R.id.iv_profile_picture);
        switchDarkMode = findViewById(R.id.switch_dark_mode);

        LinearLayout btnEdit = findViewById(R.id.btn_menu_edit_profile);
        LinearLayout btnHistory = findViewById(R.id.btn_menu_history);
        LinearLayout btnLogout = findViewById(R.id.btn_menu_logout);
        ImageView btnEditPhoto = findViewById(R.id.btn_edit_photo);

        // Aksi Tombol Pensil (Edit Foto)
        btnEditPhoto.setOnClickListener(v -> {
            String[] options = {"Buka Kamera", "Pilih dari Galeri"};
            new AlertDialog.Builder(this)
                    .setTitle("Ganti Foto Profil")
                    .setItems(options, (dialog, which) -> {
                        if (which == 0) {
                            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                                ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, PERMISSION_REQUEST_CAMERA);
                            } else {
                                openCamera();
                            }
                        } else {
                            openGallery();
                        }
                    })
                    .show();
        });

        // Setup Dark Mode Toggle — baca dari SharedPreferences agar konsisten dengan App.java
        android.content.SharedPreferences prefs =
                getSharedPreferences(App.PREFS_NAME, MODE_PRIVATE);
        boolean isDarkSaved = prefs.getBoolean(App.KEY_DARK_MODE, false);
        switchDarkMode.setChecked(isDarkSaved);

        switchDarkMode.setOnCheckedChangeListener((buttonView, isChecked) -> {
            // Simpan ke SharedPreferences supaya App.java bisa baca saat restart
            prefs.edit().putBoolean(App.KEY_DARK_MODE, isChecked).apply();
            AppCompatDelegate.setDefaultNightMode(
                    isChecked ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO
            );
            // AppCompatDelegate.setDefaultNightMode otomatis recreate() semua Activity
        });

        loadUserData();

        // Setup Bottom Navigation
        com.google.android.material.bottomnavigation.BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation_profile);
        bottomNav.setSelectedItemId(R.id.nav_profile); // Set indikator ke Profil
        bottomNav.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_home) {
                startActivity(new Intent(ProfileActivity.this, MainActivity.class));
                finish();
                overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
                return true;
            } else if (itemId == R.id.nav_map) {
                startActivity(new Intent(ProfileActivity.this, DonorMapActivity.class));
                finish();
                overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
                return true;
            } else if (itemId == R.id.nav_chat) {
                startActivity(new Intent(ProfileActivity.this, ChatListActivity.class));
                finish();
                overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
                return true;
            } else if (itemId == R.id.nav_profile) {
                return true; // Sudah di halaman ini
            }
            return false;
        });

        // --- LOGOUT DENGAN POP UP KONFIRMASI ---
        btnLogout.setOnClickListener(v -> {
            new AlertDialog.Builder(this)
                    .setTitle("Konfirmasi Logout")
                    .setMessage("Apakah Anda yakin ingin keluar dari aplikasi?")
                    .setPositiveButton("Logout", (dialog, which) -> {
                        mAuth.signOut();
                        startActivity(new Intent(ProfileActivity.this, LoginActivity.class));
                        finishAffinity();
                    })
                    .setNegativeButton("Batal", null)
                    .show();
        });

        // --- BUKA HALAMAN PROFILE DETAILS ---
        btnEdit.setOnClickListener(v -> {
            startActivity(new Intent(ProfileActivity.this, ProfileDetailsActivity.class));
        });

        // --- BUKA HALAMAN HISTORY ---
        btnHistory.setOnClickListener(v -> {
            startActivity(new Intent(ProfileActivity.this, HistoryActivity.class));
        });
    }

    private void loadUserData() {
        // Demo mode guard
        if (DemoSessionManager.isDemoMode()) {
            tvName.setText(DemoSessionManager.DEMO_DONOR_NAME);
            tvEmail.setText(DemoSessionManager.DEMO_DONOR_EMAIL);
            tvPhone.setText(DemoSessionManager.DEMO_DONOR_PHONE);
            tvBlood.setText(DemoSessionManager.DEMO_DONOR_BLOOD);
            return;
        }
        if (mAuth.getCurrentUser() == null) return;
        String userId = mAuth.getCurrentUser().getUid();
        dbRef.child("Users").child(userId).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (snapshot.exists()) {
                    tvName.setText(snapshot.child("name").getValue(String.class));
                    tvEmail.setText(snapshot.child("email").getValue(String.class));
                    tvPhone.setText(snapshot.child("phone").getValue(String.class));
                    tvBlood.setText(snapshot.child("bloodType").getValue(String.class));
                }
            }
            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    private void openCamera() {
        try {
            Intent takePicture = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            if (takePicture.resolveActivity(getPackageManager()) != null) {
                startActivityForResult(takePicture, REQUEST_IMAGE_CAPTURE_PROFILE);
            } else {
                Toast.makeText(this, "Kamera tidak tersedia. Pilih dari Galeri.", Toast.LENGTH_LONG).show();
            }
        } catch (Exception e) {
            Toast.makeText(this, "Gagal membuka kamera", Toast.LENGTH_LONG).show();
        }
    }

    private void openGallery() {
        Intent pickPhoto = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
        startActivityForResult(pickPhoto, REQUEST_IMAGE_PICK_PROFILE);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_CAMERA && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            openCamera();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode == RESULT_OK && data != null) {
            Bitmap photo = null;
            if (requestCode == REQUEST_IMAGE_CAPTURE_PROFILE) {
                photo = (Bitmap) data.getExtras().get("data");
            } else if (requestCode == REQUEST_IMAGE_PICK_PROFILE) {
                try {
                    android.net.Uri selectedImage = data.getData();
                    photo = MediaStore.Images.Media.getBitmap(this.getContentResolver(), selectedImage);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }

            if (photo != null) {
                ivProfilePicture.setImageBitmap(photo);
                ivProfilePicture.setPadding(0, 0, 0, 0); // Hilangkan padding agar foto penuh
                Toast.makeText(this, "Foto profil berhasil diubah", Toast.LENGTH_SHORT).show();
            }
        }
    }
}