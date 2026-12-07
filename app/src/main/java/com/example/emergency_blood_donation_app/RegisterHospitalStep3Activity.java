package com.example.emergency_blood_donation_app;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.provider.MediaStore;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.util.HashMap;
import java.util.Map;

public class RegisterHospitalStep3Activity extends AppCompatActivity {

    private ImageView ivLicensePreview;
    private EditText etLicenseNumber;
    private static final int REQUEST_IMAGE_CAPTURE_LICENSE = 600;
    private static final int REQUEST_IMAGE_PICK_LICENSE = 601;
    private static final int PERMISSION_REQUEST_CAMERA = 700;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register_hospital_step3);

        ivLicensePreview = findViewById(R.id.iv_license_preview);
        etLicenseNumber = findViewById(R.id.et_hospital_license_number);
        Button btnTakePhoto = findViewById(R.id.btn_take_license_photo);
        Button btnFinish = findViewById(R.id.btn_finish_hospital_registration);

        EditText etAvgAPlus = findViewById(R.id.et_avg_a_plus);
        EditText etAvgAMinus = findViewById(R.id.et_avg_a_minus);
        EditText etAvgBPlus = findViewById(R.id.et_avg_b_plus);
        EditText etAvgBMinus = findViewById(R.id.et_avg_b_minus);
        EditText etAvgABPlus = findViewById(R.id.et_avg_ab_plus);
        EditText etAvgABMinus = findViewById(R.id.et_avg_ab_minus);
        EditText etAvgOPlus = findViewById(R.id.et_avg_o_plus);
        EditText etAvgOMinus = findViewById(R.id.et_avg_o_minus);

        btnTakePhoto.setOnClickListener(v -> {
            String[] options = {"Buka Kamera", "Pilih dari Galeri"};
            new AlertDialog.Builder(this)
                    .setTitle("Pilih Sumber Foto Surat Izin")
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

        btnFinish.setOnClickListener(v -> {
            String licenseNumber = etLicenseNumber.getText().toString().trim();
            if (licenseNumber.isEmpty()) {
                etLicenseNumber.setError("Wajib diisi");
                return;
            }
            if (ivLicensePreview.getDrawable() == null) {
                Toast.makeText(this, "Foto Surat Izin wajib diunggah", Toast.LENGTH_SHORT).show();
                return;
            }

            EditText[] avgFields = {
                    etAvgAPlus, etAvgAMinus, etAvgBPlus, etAvgBMinus,
                    etAvgABPlus, etAvgABMinus, etAvgOPlus, etAvgOMinus
            };
            String[] bloodKeys = {"A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"};

            Map<String, Object> avgMap = new HashMap<>();
            for (int i = 0; i < avgFields.length; i++) {
                String valStr = avgFields[i].getText().toString().trim();
                if (valStr.isEmpty()) {
                    avgFields[i].setError("Wajib diisi");
                    Toast.makeText(this, "Isi rata-rata penggunaan harian untuk " + bloodKeys[i], Toast.LENGTH_SHORT).show();
                    return;
                }
                int val;
                try {
                    val = Integer.parseInt(valStr);
                } catch (NumberFormatException e) {
                    avgFields[i].setError("Angka tidak valid");
                    return;
                }
                if (val < 1) {
                    avgFields[i].setError("Minimal 1 kantong");
                    return;
                }
                avgMap.put(bloodKeys[i], String.valueOf(val));
            }

            String userId = FirebaseAuth.getInstance().getCurrentUser().getUid();
            DatabaseReference dbRef = FirebaseDatabase.getInstance("https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app").getReference();

            Map<String, Object> legalMap = new HashMap<>();
            legalMap.put("licenseNumber", licenseNumber);
            legalMap.put("avgDailyUsage", avgMap);

            dbRef.child("Users").child(userId).updateChildren(legalMap)
                    .addOnSuccessListener(aVoid -> {
                        Toast.makeText(this, "Registrasi RS Selesai!", Toast.LENGTH_LONG).show();
                        startActivity(new Intent(RegisterHospitalStep3Activity.this, HospitalHomeActivity.class));
                        finishAffinity();
                    })
                    .addOnFailureListener(e -> {
                        btnFinish.setEnabled(true);
                        Toast.makeText(this, "Gagal menyimpan: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    });
        });
    }

    private void openCamera() {
        try {
            Intent takePicture = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            if (takePicture.resolveActivity(getPackageManager()) != null) {
                startActivityForResult(takePicture, REQUEST_IMAGE_CAPTURE_LICENSE);
            }
        } catch (Exception e) {
            Toast.makeText(this, "Kamera tidak tersedia", Toast.LENGTH_SHORT).show();
        }
    }

    private void openGallery() {
        Intent pickPhoto = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
        startActivityForResult(pickPhoto, REQUEST_IMAGE_PICK_LICENSE);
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
            if (requestCode == REQUEST_IMAGE_CAPTURE_LICENSE && data.getExtras() != null) {
                photo = (Bitmap) data.getExtras().get("data");
            } else if (requestCode == REQUEST_IMAGE_PICK_LICENSE) {
                try {
                    android.net.Uri selectedImage = data.getData();
                    photo = MediaStore.Images.Media.getBitmap(this.getContentResolver(), selectedImage);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
            if (photo != null) {
                ivLicensePreview.setImageBitmap(photo);
                Toast.makeText(this, "Foto berhasil dimuat", Toast.LENGTH_SHORT).show();
            }
        }
    }
}