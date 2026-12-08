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
import android.widget.AutoCompleteTextView;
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

public class RegisterStep2Activity extends AppCompatActivity {

    private ImageView ivKtpPreview;
    private Button btnNext;
    private Bitmap ktpBitmap = null;
    private Uri cameraImageUri = null;
    private static final String STATE_CAMERA_URI = "state_ktp_camera_uri";

    private static final int REQUEST_IMAGE_CAPTURE_KTP = 200;
    private static final int REQUEST_IMAGE_PICK_KTP    = 201;
    private static final int PERMISSION_REQUEST_CAMERA = 300;

    private AutoCompleteTextView autoProvince, autoCity, autoDistrict, autoVillage;
    private EditText etStreet, etRt, etRw, etPostal;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register_step2);

        if (savedInstanceState != null) {
            cameraImageUri = savedInstanceState.getParcelable(STATE_CAMERA_URI);
        }

        ivKtpPreview = findViewById(R.id.iv_ktp_preview);
        Button btnTakeKtp = findViewById(R.id.btn_take_ktp);
        btnNext           = findViewById(R.id.btn_next_to_step3);

        autoProvince = findViewById(R.id.et_ktp_address_province);
        autoCity     = findViewById(R.id.et_ktp_address_city);
        autoDistrict = findViewById(R.id.et_ktp_address_district);
        autoVillage  = findViewById(R.id.et_ktp_address_village);
        etStreet     = findViewById(R.id.et_ktp_address_street);
        etRt         = findViewById(R.id.et_ktp_address_rt);
        etRw         = findViewById(R.id.et_ktp_address_rw);
        etPostal     = findViewById(R.id.et_ktp_address_postal);

        btnTakeKtp.setOnClickListener(v -> {
            String[] options = {"Buka Kamera", "Pilih dari Galeri"};
            new AlertDialog.Builder(this)
                    .setTitle("Pilih Sumber Foto KTP")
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
                    }).show();
        });

        AddressHelper.setup(this, autoProvince, autoCity, autoDistrict, autoVillage);

        btnNext.setOnClickListener(v -> {
            autoProvince.setError(null); autoCity.setError(null);
            autoDistrict.setError(null); autoVillage.setError(null);
            etStreet.setError(null); etRt.setError(null);
            etRw.setError(null); etPostal.setError(null);

            if (ktpBitmap == null && ivKtpPreview.getDrawable() == null) {
                Toast.makeText(this, "Foto KTP wajib diunggah terlebih dahulu", Toast.LENGTH_SHORT).show();
                return;
            }

            boolean isValid = true;
            if (autoProvince.getText().toString().trim().isEmpty()) { autoProvince.setError("Wajib diisi"); isValid = false; }
            if (autoCity.getText().toString().trim().isEmpty())     { autoCity.setError("Wajib diisi");     isValid = false; }
            if (autoDistrict.getText().toString().trim().isEmpty()) { autoDistrict.setError("Wajib diisi"); isValid = false; }
            if (autoVillage.getText().toString().trim().isEmpty())  { autoVillage.setError("Wajib diisi");  isValid = false; }
            if (etStreet.getText().toString().trim().isEmpty())     { etStreet.setError("Wajib diisi");     isValid = false; }
            if (etRt.getText().toString().trim().isEmpty())         { etRt.setError("Wajib diisi");         isValid = false; }
            if (etRw.getText().toString().trim().isEmpty())         { etRw.setError("Wajib diisi");         isValid = false; }
            if (etPostal.getText().toString().trim().isEmpty())     { etPostal.setError("Wajib diisi");     isValid = false; }
            else if (etPostal.getText().toString().trim().length() != 5) {
                etPostal.setError("Kode pos harus 5 digit");
                isValid = false;
            }

            if (!isValid) {
                Toast.makeText(this, "Mohon isi alamat dengan lengkap", Toast.LENGTH_SHORT).show();
                return;
            }

            FirebaseAuth mAuth = FirebaseAuth.getInstance();
            if (mAuth.getCurrentUser() == null) return;

            btnNext.setEnabled(false);
            btnNext.setText("Menyimpan...");

            String userId = mAuth.getCurrentUser().getUid();
            DatabaseReference dbRef = FirebaseDatabase.getInstance("https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app")
                    .getReference("Users").child(userId);

            Map<String, Object> addressMap = new HashMap<>();
            addressMap.put("addressProvince", autoProvince.getText().toString().trim());
            addressMap.put("addressCity", autoCity.getText().toString().trim());
            addressMap.put("addressDistrict", autoDistrict.getText().toString().trim());
            addressMap.put("addressVillage", autoVillage.getText().toString().trim());
            addressMap.put("addressStreet", etStreet.getText().toString().trim());
            addressMap.put("addressRt", etRt.getText().toString().trim());
            addressMap.put("addressRw", etRw.getText().toString().trim());
            addressMap.put("addressPostal", etPostal.getText().toString().trim());
            if (ktpBitmap != null) {
                addressMap.put("ktpPhotoBase64", encodeBitmapToBase64(ktpBitmap));
            }

            dbRef.updateChildren(addressMap)
                    .addOnSuccessListener(aVoid -> {
                        startActivity(new Intent(RegisterStep2Activity.this, RegisterStep3Activity.class));
                    })
                    .addOnFailureListener(e -> {
                        Toast.makeText(this, "Gagal menyimpan alamat: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        resetButton();
                    });
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        resetButton();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (cameraImageUri != null) {
            outState.putParcelable(STATE_CAMERA_URI, cameraImageUri);
        }
    }

    private void resetButton() {
        if (btnNext != null) {
            btnNext.setEnabled(true);
            btnNext.setText("Selanjutnya");
        }
    }

    private void openCamera() {
        Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        try {
            File photoFile = new File(getCacheDir(), "ktp_" + System.currentTimeMillis() + ".jpg");
            cameraImageUri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", photoFile);
            intent.putExtra(MediaStore.EXTRA_OUTPUT, cameraImageUri);
            intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {
            cameraImageUri = null;
        }

        try {
            startActivityForResult(intent, REQUEST_IMAGE_CAPTURE_KTP);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Aplikasi kamera tidak ditemukan. Silakan pilih dari Galeri.", Toast.LENGTH_LONG).show();
        }
    }

    private void openGallery() {
        Intent intent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
        startActivityForResult(intent, REQUEST_IMAGE_PICK_KTP);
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
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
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
        if (requestCode == REQUEST_IMAGE_CAPTURE_KTP) {
            if (cameraImageUri != null) {
                photo = decodeUriToBitmap(cameraImageUri);
            }
            if (photo == null && data != null && data.getExtras() != null) {
                photo = (Bitmap) data.getExtras().get("data");
            }
        } else if (requestCode == REQUEST_IMAGE_PICK_KTP && data != null && data.getData() != null) {
            photo = decodeUriToBitmap(data.getData());
        }

        if (photo != null) {
            ktpBitmap = photo;
            ivKtpPreview.setImageBitmap(photo);
            Toast.makeText(this, "Foto KTP berhasil dimuat", Toast.LENGTH_SHORT).show();
        }
    }
}