package com.example.emergency_blood_donation_app;

import android.Manifest;
import android.app.DatePickerDialog;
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
import java.util.Calendar;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class RegisterStep3Activity extends AppCompatActivity {

    private ImageView ivSelfiePreview;
    private EditText etLastDonation;
    private Bitmap selfieBitmap = null;
    private Uri cameraImageUri = null;
    private static final String STATE_CAMERA_URI = "state_selfie_camera_uri";

    private static final int REQUEST_IMAGE_CAPTURE_SELFIE = 400;
    private static final int REQUEST_IMAGE_PICK_SELFIE = 401;
    private static final int PERMISSION_REQUEST_CAMERA = 500;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register_step3);

        if (savedInstanceState != null) {
            cameraImageUri = savedInstanceState.getParcelable(STATE_CAMERA_URI);
        }

        Button btnTakeSelfie = findViewById(R.id.btn_take_selfie);
        ivSelfiePreview = findViewById(R.id.iv_selfie_preview);
        etLastDonation = findViewById(R.id.et_last_donation);
        Button btnFinish = findViewById(R.id.btn_finish_registration);

        btnTakeSelfie.setOnClickListener(v -> {
            String[] options = {"Buka Kamera", "Pilih dari Galeri"};
            new AlertDialog.Builder(this)
                    .setTitle("Pilih Sumber Foto Selfie")
                    .setItems(options, (dialog, which) -> {
                        if (which == 0) {
                            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                                    != PackageManager.PERMISSION_GRANTED) {
                                ActivityCompat.requestPermissions(this,
                                        new String[]{Manifest.permission.CAMERA},
                                        PERMISSION_REQUEST_CAMERA);
                            } else {
                                openCamera();
                            }
                        } else {
                            openGallery();
                        }
                    })
                    .show();
        });

        etLastDonation.setOnClickListener(v -> {
            Calendar cal = Calendar.getInstance();
            DatePickerDialog picker = new DatePickerDialog(this,
                    (view, year, month, dayOfMonth) -> {
                        String dateStr = String.format(Locale.getDefault(), "%02d/%02d/%d", dayOfMonth, month + 1, year);
                        etLastDonation.setText(dateStr);
                        etLastDonation.setError(null);
                    }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH));
            picker.getDatePicker().setMaxDate(System.currentTimeMillis());
            picker.show();
        });

        btnFinish.setOnClickListener(v -> {
            if (selfieBitmap == null && ivSelfiePreview.getDrawable() == null) {
                Toast.makeText(this, "Foto selfie wajib diambil terlebih dahulu", Toast.LENGTH_SHORT).show();
                return;
            }

            FirebaseAuth mAuth = FirebaseAuth.getInstance();
            if (mAuth.getCurrentUser() == null) {
                startActivity(new Intent(this, MainActivity.class));
                finishAffinity();
                return;
            }

            btnFinish.setEnabled(false);
            btnFinish.setText("Menyelesaikan...");

            String userId = mAuth.getCurrentUser().getUid();
            DatabaseReference dbRef = FirebaseDatabase.getInstance("https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app")
                    .getReference("Users").child(userId);

            String lastDonationInput = etLastDonation.getText().toString().trim();
            Map<String, Object> updates = new HashMap<>();
            updates.put("lastDonationDate", lastDonationInput.isEmpty() ? "-" : lastDonationInput);
            if (selfieBitmap != null) {
                updates.put("selfiePhotoBase64", encodeBitmapToBase64(selfieBitmap));
            }

            dbRef.updateChildren(updates)
                    .addOnSuccessListener(aVoid -> {
                        Toast.makeText(this, "Pendaftaran Pendonor Selesai! Menunggu verifikasi KYC.", Toast.LENGTH_LONG).show();
                        startActivity(new Intent(RegisterStep3Activity.this, MainActivity.class));
                        finishAffinity();
                    })
                    .addOnFailureListener(e -> {
                        Toast.makeText(this, "Gagal menyimpan data: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        btnFinish.setEnabled(true);
                        btnFinish.setText(R.string.reg_btn_finish);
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
        Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        intent.putExtra("android.intent.extras.CAMERA_FACING", 1);
        try {
            File photoFile = new File(getCacheDir(), "selfie_" + System.currentTimeMillis() + ".jpg");
            cameraImageUri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", photoFile);
            intent.putExtra(MediaStore.EXTRA_OUTPUT, cameraImageUri);
            intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {
            cameraImageUri = null;
        }

        try {
            startActivityForResult(intent, REQUEST_IMAGE_CAPTURE_SELFIE);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Aplikasi kamera tidak ditemukan. Silakan pilih dari Galeri.", Toast.LENGTH_LONG).show();
        }
    }

    private void openGallery() {
        Intent intent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
        startActivityForResult(intent, REQUEST_IMAGE_PICK_SELFIE);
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
        if (requestCode == REQUEST_IMAGE_CAPTURE_SELFIE) {
            if (cameraImageUri != null) {
                photo = decodeUriToBitmap(cameraImageUri);
            }
            if (photo == null && data != null && data.getExtras() != null) {
                photo = (Bitmap) data.getExtras().get("data");
            }
        } else if (requestCode == REQUEST_IMAGE_PICK_SELFIE && data != null && data.getData() != null) {
            photo = decodeUriToBitmap(data.getData());
        }

        if (photo != null) {
            selfieBitmap = photo;
            ivSelfiePreview.setImageBitmap(photo);
            Toast.makeText(this, "Foto selfie berhasil dimuat", Toast.LENGTH_SHORT).show();
        }
    }
}