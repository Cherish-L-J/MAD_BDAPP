package com.example.emergency_blood_donation_app;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.provider.MediaStore;
import android.widget.ArrayAdapter;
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
    private static final int REQUEST_IMAGE_PICK_KTP = 201;
    private static final int PERMISSION_REQUEST_CAMERA = 300;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register_step2);

        ivKtpPreview = findViewById(R.id.iv_ktp_preview);
        Button btnTakeKtp = findViewById(R.id.btn_take_ktp);
        Button btnNext = findViewById(R.id.btn_next_to_step3);

        // Aksi Tombol Ambil Foto KTP
        btnTakeKtp.setOnClickListener(v -> {
            String[] options = {"Buka Kamera", "Pilih dari Galeri"};
            new AlertDialog.Builder(this)
                    .setTitle("Pilih Sumber Foto KTP")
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

        // Setup Cascading Dropdown Alamat
        AutoCompleteTextView autoProvince = findViewById(R.id.et_ktp_address_province);
        AutoCompleteTextView autoCity = findViewById(R.id.et_ktp_address_city);
        AutoCompleteTextView autoDistrict = findViewById(R.id.et_ktp_address_district);
        AutoCompleteTextView autoVillage = findViewById(R.id.et_ktp_address_village);

        // 1. Data Provinsi
        String[] provinces = {"DKI Jakarta", "Jawa Barat", "Jawa Tengah", "Jawa Timur", "Banten"};
        ArrayAdapter<String> provinceAdapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, provinces);
        autoProvince.setAdapter(provinceAdapter);

        // 2. Saat Provinsi Dipilih
        autoProvince.setOnItemClickListener((parent, view, position, id) -> {
            String selectedProvince = autoProvince.getText().toString();
            String[] cities;

            if (selectedProvince.equals("DKI Jakarta")) {
                cities = new String[]{"Jakarta Pusat", "Jakarta Utara", "Jakarta Barat", "Jakarta Selatan", "Jakarta Timur"};
            } else if (selectedProvince.equals("Jawa Barat")) {
                cities = new String[]{"Bandung", "Bekasi", "Bogor", "Depok"};
            } else {
                cities = new String[]{"Kota Lainnya"};
            }

            ArrayAdapter<String> cityAdapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, cities);
            autoCity.setAdapter(cityAdapter);

            autoCity.setText("");
            autoDistrict.setText("");
            autoVillage.setText("");
        });

        // 3. Saat Kabupaten/Kota Dipilih
        autoCity.setOnItemClickListener((parent, view, position, id) -> {
            String selectedCity = autoCity.getText().toString();
            String[] districts;

            if (selectedCity.equals("Jakarta Utara")) {
                districts = new String[]{"Penjaringan", "Kelapa Gading", "Tanjung Priok", "Koja"};
            } else if (selectedCity.equals("Jakarta Pusat")) {
                districts = new String[]{"Gambir", "Menteng", "Senen", "Tanah Abang"};
            } else {
                districts = new String[]{"Kecamatan Lainnya"};
            }

            ArrayAdapter<String> districtAdapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, districts);
            autoDistrict.setAdapter(districtAdapter);

            autoDistrict.setText("");
            autoVillage.setText("");
        });

        // 4. Saat Kecamatan Dipilih
        autoDistrict.setOnItemClickListener((parent, view, position, id) -> {
            String selectedDistrict = autoDistrict.getText().toString();
            String[] villages;

            if (selectedDistrict.equals("Penjaringan")) {
                villages = new String[]{"Kapuk Muara", "Pejagalan", "Pluit", "Penjaringan"};
            } else if (selectedDistrict.equals("Kelapa Gading")) {
                villages = new String[]{"Kelapa Gading Barat", "Kelapa Gading Timur", "Pegangsaan Dua"};
            } else {
                villages = new String[]{"Kelurahan Lainnya"};
            }

            ArrayAdapter<String> villageAdapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, villages);
            autoVillage.setAdapter(villageAdapter);

            autoVillage.setText("");
        });

        // Aksi Tombol Selanjutnya
        btnNext.setOnClickListener(v -> {
            EditText etStreet = findViewById(R.id.et_ktp_address_street);
            EditText etRt = findViewById(R.id.et_ktp_address_rt);
            EditText etRw = findViewById(R.id.et_ktp_address_rw);
            EditText etPostal = findViewById(R.id.et_ktp_address_postal);

            // Reset error
            autoProvince.setError(null);
            autoCity.setError(null);
            autoDistrict.setError(null);
            autoVillage.setError(null);
            etStreet.setError(null);
            etRt.setError(null);
            etRw.setError(null);
            etPostal.setError(null);

            boolean isValid = true;
            if (autoProvince.getText().toString().trim().isEmpty()) { autoProvince.setError("Wajib diisi"); isValid = false; }
            if (autoCity.getText().toString().trim().isEmpty()) { autoCity.setError("Wajib diisi"); isValid = false; }
            if (autoDistrict.getText().toString().trim().isEmpty()) { autoDistrict.setError("Wajib diisi"); isValid = false; }
            if (autoVillage.getText().toString().trim().isEmpty()) { autoVillage.setError("Wajib diisi"); isValid = false; }
            if (etStreet.getText().toString().trim().isEmpty()) { etStreet.setError("Wajib diisi"); isValid = false; }
            if (etRt.getText().toString().trim().isEmpty()) { etRt.setError("Wajib diisi"); isValid = false; }
            if (etRw.getText().toString().trim().isEmpty()) { etRw.setError("Wajib diisi"); isValid = false; }
            if (etPostal.getText().toString().trim().isEmpty()) { etPostal.setError("Wajib diisi"); isValid = false; }

            if (!isValid) {
                Toast.makeText(this, "Mohon isi alamat dengan lengkap", Toast.LENGTH_SHORT).show();
                return;
            }

            // --- SIMPAN KOTA KE FIREBASE ---
            // --- SIMPAN SEMUA DATA ALAMAT KE FIREBASE ---
            String province = autoProvince.getText().toString();
            String city = autoCity.getText().toString();
            String district = autoDistrict.getText().toString();
            String village = autoVillage.getText().toString();
            String street = etStreet.getText().toString();
            String rt = etRt.getText().toString();
            String rw = etRw.getText().toString();
            String postal = etPostal.getText().toString();

            FirebaseAuth mAuth = FirebaseAuth.getInstance();
            if (mAuth.getCurrentUser() != null) {
                String userId = mAuth.getCurrentUser().getUid();
                DatabaseReference dbRef = FirebaseDatabase.getInstance("https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app")
                        .getReference("Users").child(userId);

                Map<String, Object> addressMap = new HashMap<>();
                addressMap.put("addressProvince", province);
                addressMap.put("addressCity", city);
                addressMap.put("addressDistrict", district);
                addressMap.put("addressVillage", village);
                addressMap.put("addressStreet", street);
                addressMap.put("addressRt", rt);
                addressMap.put("addressRw", rw);
                addressMap.put("addressPostal", postal);

                Toast.makeText(this, "Menyimpan alamat...", Toast.LENGTH_SHORT).show();

                dbRef.updateChildren(addressMap)
                        .addOnSuccessListener(aVoid -> {
                            Intent intent = new Intent(RegisterStep2Activity.this, RegisterStep3Activity.class);
                            startActivity(intent);
                        })
                        .addOnFailureListener(e -> {
                            Toast.makeText(this, "Gagal menyimpan alamat: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        });
            } else {
                Intent intent = new Intent(RegisterStep2Activity.this, RegisterStep3Activity.class);
                startActivity(intent);
            }
        });
    }

    private void openCamera() {
        try {
            Intent takePicture = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            if (takePicture.resolveActivity(getPackageManager()) != null) {
                startActivityForResult(takePicture, REQUEST_IMAGE_CAPTURE_KTP);
            } else {
                Toast.makeText(this, "Kamera tidak tersedia. Silakan pilih dari Galeri.", Toast.LENGTH_LONG).show();
            }
        } catch (Exception e) {
            Toast.makeText(this, "Gagal membuka kamera: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void openGallery() {
        Intent pickPhoto = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
        startActivityForResult(pickPhoto, REQUEST_IMAGE_PICK_KTP);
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

        if (resultCode == RESULT_OK && data != null) {
            Bitmap photo = null;

            if (requestCode == REQUEST_IMAGE_CAPTURE_KTP) {
                photo = (Bitmap) data.getExtras().get("data");
            } else if (requestCode == REQUEST_IMAGE_PICK_KTP) {
                try {
                    android.net.Uri selectedImage = data.getData();
                    photo = MediaStore.Images.Media.getBitmap(this.getContentResolver(), selectedImage);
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