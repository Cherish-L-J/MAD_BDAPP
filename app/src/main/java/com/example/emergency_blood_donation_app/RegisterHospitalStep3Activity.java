package com.example.emergency_blood_donation_app;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Base64;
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
import androidx.core.content.FileProvider;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

public class RegisterHospitalStep3Activity extends AppCompatActivity {

    private ImageView ivLicensePreview;
    private EditText etLicenseNumber;
    private Bitmap licenseBitmap = null;
    private Uri cameraImageUri = null;
    private static final String STATE_CAMERA_URI = "state_license_camera_uri";

    private static final int REQUEST_IMAGE_CAPTURE_LICENSE = 600;
    private static final int REQUEST_IMAGE_PICK_LICENSE = 601;
    private static final int PERMISSION_REQUEST_CAMERA = 700;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register_hospital_step3);

        if (savedInstanceState != null) {
            cameraImageUri = savedInstanceState.getParcelable(STATE_CAMERA_URI);
        }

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
            if (licenseBitmap == null && ivLicensePreview.getDrawable() == null) {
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

            if (FirebaseAuth.getInstance().getCurrentUser() == null) return;
            btnFinish.setEnabled(false);
            btnFinish.setText("Menyelesaikan...");

            String userId = FirebaseAuth.getInstance().getCurrentUser().getUid();
            DatabaseReference dbRef = FirebaseDatabase.getInstance("https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app").getReference();

            Map<String, Object> legalMap = new HashMap<>();
            legalMap.put("licenseNumber", licenseNumber);
            legalMap.put("avgDailyUsage", avgMap);
            if (licenseBitmap != null) {
                legalMap.put("licensePhotoBase64", encodeBitmapToBase64(licenseBitmap));
            }

            dbRef.child("Users").child(userId).updateChildren(legalMap)
                    .addOnSuccessListener(aVoid -> {
                        Toast.makeText(this, "Registrasi RS Selesai! Menunggu verifikasi KYC.", Toast.LENGTH_LONG).show();
                        startActivity(new Intent(RegisterHospitalStep3Activity.this, HospitalHomeActivity.class));
                        finishAffinity();
                    })
                    .addOnFailureListener(e -> {
                        Toast.makeText(this, "Gagal menyimpan: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        btnFinish.setEnabled(true);
                        btnFinish.setText("Selesaikan Pendaftaran");
                    });
        });
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (cameraImageUri != null) {
            outState.putParcelable(STATE_CAMERA_URI, cameraImageUri);
        }
    }

    private void openCamera() {
        Intent takePicture = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        try {
            File photoFile = new File(getCacheDir(), "license_" + System.currentTimeMillis() + ".jpg");
            cameraImageUri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", photoFile);
            takePicture.putExtra(MediaStore.EXTRA_OUTPUT, cameraImageUri);
            takePicture.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {
            cameraImageUri = null;
        }

        try {
            startActivityForResult(takePicture, REQUEST_IMAGE_CAPTURE_LICENSE);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Aplikasi kamera tidak ditemukan. Silakan pilih dari Galeri.", Toast.LENGTH_LONG).show();
        }
    }

    private void openGallery() {
        Intent pickPhoto = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
        startActivityForResult(pickPhoto, REQUEST_IMAGE_PICK_LICENSE);
    }

    private Bitmap decodeUriToBitmap(Uri uri) {
        try (InputStream is = getContentResolver().openInputStream(uri)) {
            return BitmapFactory.decodeStream(is);
        } catch (Exception e) {
            return null;
        }
    }

    private String encodeBitmapToBase64(Bitmap bmp) {
        Bitmap scaled = Bitmap.createScaledBitmap(bmp, 480, Math.max(1, (int) (bmp.getHeight() * (480.0 / bmp.getWidth()))), true);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        scaled.compress(Bitmap.CompressFormat.JPEG, 70, baos);
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_CAMERA) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                openCamera();
            } else {
                Toast.makeText(this, "Izin kamera ditolak.", Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK) return;

        Bitmap photo = null;
        if (requestCode == REQUEST_IMAGE_CAPTURE_LICENSE) {
            if (cameraImageUri != null) {
                photo = decodeUriToBitmap(cameraImageUri);
            }
            if (photo == null && data != null && data.getExtras() != null) {
                photo = (Bitmap) data.getExtras().get("data");
            }
        } else if (requestCode == REQUEST_IMAGE_PICK_LICENSE && data != null && data.getData() != null) {
            photo = decodeUriToBitmap(data.getData());
        }

        if (photo != null) {
            licenseBitmap = photo;
            ivLicensePreview.setImageBitmap(photo);
            Toast.makeText(this, "Foto berhasil dimuat", Toast.LENGTH_SHORT).show();
        }
    }
}