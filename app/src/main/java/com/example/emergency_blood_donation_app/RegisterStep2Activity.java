package com.example.emergency_blood_donation_app;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.provider.MediaStore;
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

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.util.HashMap;
import java.util.Map;

public class RegisterStep2Activity extends AppCompatActivity {

    private ImageView ivKtpPreview;
    private static final int REQUEST_IMAGE_CAPTURE_KTP = 200;
    private static final int REQUEST_IMAGE_PICK_KTP    = 201;
    private static final int PERMISSION_REQUEST_CAMERA = 300;

    private AutoCompleteTextView autoProvince, autoCity, autoDistrict, autoVillage;
    private EditText etStreet, etRt, etRw, etPostal;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register_step2);

        ivKtpPreview = findViewById(R.id.iv_ktp_preview);
        Button btnTakeKtp = findViewById(R.id.btn_take_ktp);
        Button btnNext    = findViewById(R.id.btn_next_to_step3);

        autoProvince = findViewById(R.id.et_ktp_address_province);
        autoCity     = findViewById(R.id.et_ktp_address_city);
        autoDistrict = findViewById(R.id.et_ktp_address_district);
        autoVillage  = findViewById(R.id.et_ktp_address_village);
        etStreet     = findViewById(R.id.et_ktp_address_street);
        etRt         = findViewById(R.id.et_ktp_address_rt);
        etRw         = findViewById(R.id.et_ktp_address_rw);
        etPostal     = findViewById(R.id.et_ktp_address_postal);

        // Tombol foto KTP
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

        // Setup cascading dropdown — terpusat di AddressHelper (tidak duplikat lagi)
        AddressHelper.setup(this, autoProvince, autoCity, autoDistrict, autoVillage);

        // Tombol Selanjutnya
        btnNext.setOnClickListener(v -> {
            autoProvince.setError(null); autoCity.setError(null);
            autoDistrict.setError(null); autoVillage.setError(null);
            etStreet.setError(null); etRt.setError(null);
            etRw.setError(null); etPostal.setError(null);

            boolean isValid = true;
            if (autoProvince.getText().toString().trim().isEmpty()) { autoProvince.setError("Wajib diisi"); isValid = false; }
            if (autoCity.getText().toString().trim().isEmpty())     { autoCity.setError("Wajib diisi");     isValid = false; }
            if (autoDistrict.getText().toString().trim().isEmpty()) { autoDistrict.setError("Wajib diisi"); isValid = false; }
            if (autoVillage.getText().toString().trim().isEmpty())  { autoVillage.setError("Wajib diisi");  isValid = false; }
            if (etStreet.getText().toString().trim().isEmpty())     { etStreet.setError("Wajib diisi");     isValid = false; }
            if (etRt.getText().toString().trim().isEmpty())         { etRt.setError("Wajib diisi");         isValid = false; }
            if (etRw.getText().toString().trim().isEmpty())         { etRw.setError("Wajib diisi");         isValid = false; }
            if (etPostal.getText().toString().trim().isEmpty())     { etPostal.setError("Wajib diisi");     isValid = false; }

            if (!isValid) {
                Toast.makeText(this, "Mohon isi alamat dengan lengkap", Toast.LENGTH_SHORT).show();
                return;
            }

            FirebaseAuth mAuth = FirebaseAuth.getInstance();
            if (mAuth.getCurrentUser() == null) {
                // null-check: jika session expired, skip simpan tapi tetap lanjut
                startActivity(new Intent(this, RegisterStep3Activity.class));
                return;
            }

            Map<String, Object> addressMap = new HashMap<>();
            addressMap.put("addressProvince", autoProvince.getText().toString());
            addressMap.put("addressCity",     autoCity.getText().toString());
            addressMap.put("addressDistrict", autoDistrict.getText().toString());
            addressMap.put("addressVillage",  autoVillage.getText().toString());
            addressMap.put("addressStreet",   etStreet.getText().toString());
            addressMap.put("addressRt",       etRt.getText().toString());
            addressMap.put("addressRw",       etRw.getText().toString());
            addressMap.put("addressPostal",   etPostal.getText().toString());

            DatabaseReference dbRef = FirebaseDatabase.getInstance(
                    "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app")
                    .getReference("Users")
                    .child(mAuth.getCurrentUser().getUid());

            dbRef.updateChildren(addressMap)
                    .addOnSuccessListener(aVoid ->
                            startActivity(new Intent(this, RegisterStep3Activity.class)))
                    .addOnFailureListener(e ->
                            Toast.makeText(this, "Gagal menyimpan: " + e.getMessage(), Toast.LENGTH_LONG).show());
        });
    }

    private void openCamera() {
        try {
            Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            if (intent.resolveActivity(getPackageManager()) != null) {
                startActivityForResult(intent, REQUEST_IMAGE_CAPTURE_KTP);
            } else {
                Toast.makeText(this, "Kamera tidak tersedia. Silakan pilih dari Galeri.", Toast.LENGTH_LONG).show();
            }
        } catch (Exception e) {
            Toast.makeText(this, "Gagal membuka kamera: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void openGallery() {
        Intent intent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
        startActivityForResult(intent, REQUEST_IMAGE_PICK_KTP);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_CAMERA
                && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            openCamera();
        } else {
            Toast.makeText(this, "Izin kamera ditolak.", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode == RESULT_OK && data != null) {
            Bitmap photo = null;
            if (requestCode == REQUEST_IMAGE_CAPTURE_KTP) {
                photo = (Bitmap) data.getExtras().get("data");
            } else if (requestCode == REQUEST_IMAGE_PICK_KTP) {
                try {
                    android.net.Uri uri = data.getData();
                    photo = MediaStore.Images.Media.getBitmap(getContentResolver(), uri);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
            if (photo != null) {
                ivKtpPreview.setImageBitmap(photo);
                Toast.makeText(this, "Foto KTP berhasil dimuat", Toast.LENGTH_SHORT).show();
            }
        }
    }
}
