package com.example.emergency_blood_donation_app;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

public class ProfileActivity extends AppCompatActivity {

    private TextView tvName, tvEmail, tvBlood, tvPhone, tvBloodLabel, tvProfileHours, tvDonorCity;
    private LinearLayout layoutOperationalHours, layoutDonorCity;
    private ImageView ivProfilePicture;
    private Button btnVerificationStatus;
    private Button btnAdminDonorStatus;
    private View btnCustomerService;
    private FirebaseAuth mAuth;
    private DatabaseReference dbRef;
    private String currentUserRole = "DONOR";

    private static final int REQUEST_IMAGE_CAPTURE_PROFILE = 400;
    private static final int REQUEST_IMAGE_PICK_PROFILE = 401;
    private static final int PERMISSION_REQUEST_CAMERA = 500;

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
        ivProfilePicture = findViewById(R.id.iv_profile_picture);

        tvBloodLabel = findViewById(R.id.tv_blood_label);
        layoutOperationalHours = findViewById(R.id.layout_operational_hours);
        tvProfileHours = findViewById(R.id.tv_profile_hours);
        layoutDonorCity = findViewById(R.id.layout_donor_city);
        tvDonorCity = findViewById(R.id.tv_donor_city);

        btnVerificationStatus = findViewById(R.id.btn_verification_status);
        btnAdminDonorStatus = findViewById(R.id.btn_admin_donor_status);
        btnCustomerService = findViewById(R.id.btn_customer_service);
        Button btnEdit    = findViewById(R.id.btn_edit_profile);
        Button btnLogout  = findViewById(R.id.btn_logout_profile);
        Button btnHistory = findViewById(R.id.btn_history_profile);
        ImageView btnEditPhoto = findViewById(R.id.btn_edit_photo);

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

        loadUserData();
        setupDarkModeSwitch();

        BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation_profile);
        bottomNav.setSelectedItemId(R.id.nav_profile);
        bottomNav.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_home) {
                Class<?> homeCls = "ADMIN".equalsIgnoreCase(currentUserRole)
                        ? AdminHomeActivity.class
                        : ("HOSPITAL".equalsIgnoreCase(currentUserRole) ? HospitalHomeActivity.class : MainActivity.class);
                startActivity(new Intent(this, homeCls));
                overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
                finish();
                return true;
            } else if (itemId == R.id.nav_map) {
                Class<?> mapCls = "ADMIN".equalsIgnoreCase(currentUserRole)
                        ? AdminMapActivity.class
                        : ("HOSPITAL".equalsIgnoreCase(currentUserRole) ? HospitalActivity.class : DonorMapActivity.class);
                startActivity(new Intent(this, mapCls));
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

        btnVerificationStatus.setOnClickListener(v -> {
            if ("ADMIN".equalsIgnoreCase(currentUserRole)) {
                startActivity(new Intent(this, AdminKycActivity.class));
            } else {
                startActivity(new Intent(this, VerificationStatusActivity.class));
            }
            overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
        });

        btnAdminDonorStatus.setOnClickListener(v -> {
            if (!"ADMIN".equalsIgnoreCase(currentUserRole)) return;
            startActivity(new Intent(this, AdminDonorStatusActivity.class));
            overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
        });

        btnLogout.setOnClickListener(v -> {
            DemoSessionManager.disableDemo();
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
                ivProfilePicture.setPadding(0, 0, 0, 0);
                Toast.makeText(this, "Foto profil berhasil diubah", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void setupDarkModeSwitch() {
        SharedPreferences prefs = getSharedPreferences(App.PREFS_NAME, MODE_PRIVATE);
        boolean isDark = prefs.getBoolean(App.KEY_DARK_MODE, false);

        SwitchCompat sw = findViewById(R.id.switch_dark_mode);
        if (sw == null) return;
        sw.setChecked(isDark);

        sw.setOnCheckedChangeListener((buttonView, isChecked) -> {
            prefs.edit().putBoolean(App.KEY_DARK_MODE, isChecked).apply();
            AppCompatDelegate.setDefaultNightMode(
                    isChecked ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO
            );
        });
    }

    private void loadUserData() {
        if (DemoSessionManager.isDemoMode()) {
            btnVerificationStatus.setText("Status Verifikasi (Terverifikasi)");
            btnAdminDonorStatus.setVisibility(View.GONE);
            CustomerServiceHelper.hide(btnCustomerService);
            return;
        }

        if (mAuth.getCurrentUser() == null) {
            if (GuestModeManager.isGuestMode(this)) {
                GuestModeManager.requireAuthOrWarn(this, "melihat profil akun");
            } else {
                startActivity(new Intent(this, LoginActivity.class));
            }
            finish();
            return;
        }

        String userId = mAuth.getCurrentUser().getUid();
        dbRef.child("Users").child(userId).addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (isFinishing() || isDestroyed()) return;
                if (snapshot.exists()) {
                    String role = snapshot.child("role").getValue(String.class);
                    currentUserRole = (role != null && !role.isEmpty()) ? role : "DONOR";

                    String name = snapshot.child("name").getValue(String.class);
                    String email = snapshot.child("email").getValue(String.class);
                    String phone = snapshot.child("phone").getValue(String.class);
                    String isVerified = snapshot.child("isVerified").getValue(String.class);

                    tvName.setText(name != null ? name : "Nama Pengguna");
                    tvEmail.setText(email != null ? email : "Email");
                    tvPhone.setText(phone != null && !phone.isEmpty() ? phone : "-");

                    boolean isAdmin = "ADMIN".equalsIgnoreCase(currentUserRole);
                    btnAdminDonorStatus.setVisibility(isAdmin ? View.VISIBLE : View.GONE);
                    CustomerServiceHelper.bind(btnCustomerService, ProfileActivity.this,
                            currentUserRole, userId,
                            (name != null && !name.trim().isEmpty()) ? name : "Pengguna");

                    if ("ADMIN".equalsIgnoreCase(currentUserRole)) {
                        if (layoutDonorCity != null) layoutDonorCity.setVisibility(View.GONE);
                        layoutOperationalHours.setVisibility(View.GONE);
                        tvPhone.setText("-");
                        tvBloodLabel.setText(getString(R.string.profile_blood_label));
                        tvBlood.setText("-");
                        tvBlood.setTextColor(android.graphics.Color.parseColor("#1C1B1F"));
                        btnVerificationStatus.setText("Verifikasi KYC");
                        return;
                    }

                    if ("true".equalsIgnoreCase(isVerified)) {
                        btnVerificationStatus.setText("Status Verifikasi (Lulus ✓)");
                    } else if ("rejected".equalsIgnoreCase(isVerified)) {
                        btnVerificationStatus.setText("Status Verifikasi (Perlu Perbaikan)");
                    } else {
                        btnVerificationStatus.setText("Status Verifikasi (Belum Lulus)");
                    }

                    if ("HOSPITAL".equals(currentUserRole)) {
                        if (layoutDonorCity != null) layoutDonorCity.setVisibility(View.GONE);

                        tvBloodLabel.setText("Alamat / Kota");
                        String city = snapshot.child("addressCity").getValue(String.class);
                        tvBlood.setText(city != null ? city : "Belum diatur");
                        tvBlood.setTextColor(android.graphics.Color.parseColor("#1976D2"));

                        layoutOperationalHours.setVisibility(View.VISIBLE);
                        String open = snapshot.child("openTime").getValue(String.class);
                        String close = snapshot.child("closeTime").getValue(String.class);
                        if (open != null && close != null) {
                            tvProfileHours.setText(open + " - " + close);
                        } else {
                            tvProfileHours.setText("Belum diatur");
                        }
                    } else {
                        String city = snapshot.child("addressCity").getValue(String.class);
                        if (city == null || city.isEmpty()) city = snapshot.child("city").getValue(String.class);
                        if (city == null || city.isEmpty()) city = snapshot.child("address").getValue(String.class);
                        if (city == null || city.isEmpty()) city = snapshot.child("domicile").getValue(String.class);

                        if (layoutDonorCity != null && tvDonorCity != null) {
                            layoutDonorCity.setVisibility(View.VISIBLE);
                            tvDonorCity.setText((city != null && !city.isEmpty()) ? city : "Belum diatur");
                        }

                        tvBloodLabel.setText(getString(R.string.profile_blood_label));
                        String blood = snapshot.child("bloodType").getValue(String.class);
                        tvBlood.setText(blood != null ? blood : "-");
                        tvBlood.setTextColor(getColor(R.color.urgent));

                        layoutOperationalHours.setVisibility(View.GONE);
                    }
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