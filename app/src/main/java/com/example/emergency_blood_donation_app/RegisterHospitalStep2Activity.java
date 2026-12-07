package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.util.HashMap;
import java.util.Map;

public class RegisterHospitalStep2Activity extends AppCompatActivity {

    private AutoCompleteTextView autoProvince, autoCity, autoDistrict, autoVillage;
    private EditText etStreet, etRt, etRw, etPostal;
    private FirebaseAuth mAuth;
    private DatabaseReference dbRef;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register_hospital_step2);

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance("https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app").getReference();

        autoProvince = findViewById(R.id.et_hosp_address_province);
        autoCity = findViewById(R.id.et_hosp_address_city);
        autoDistrict = findViewById(R.id.et_hosp_address_district);
        autoVillage = findViewById(R.id.et_hosp_address_village);
        etStreet = findViewById(R.id.et_hosp_address_street);
        etRt = findViewById(R.id.et_hosp_address_rt);
        etRw = findViewById(R.id.et_hosp_address_rw);
        etPostal = findViewById(R.id.et_hosp_address_postal);
        Button btnNext = findViewById(R.id.btn_next_to_legal);

        // Cascading Dropdown
        String[] provinces = {"DKI Jakarta", "Jawa Barat", "Jawa Tengah", "Jawa Timur", "Banten"};
        ArrayAdapter<String> provinceAdapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, provinces);
        autoProvince.setAdapter(provinceAdapter);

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
            autoCity.setText(""); autoDistrict.setText(""); autoVillage.setText("");
        });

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
            autoDistrict.setText(""); autoVillage.setText("");
        });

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
            // Reset error
            autoProvince.setError(null); autoCity.setError(null); autoDistrict.setError(null); autoVillage.setError(null);
            etStreet.setError(null); etRt.setError(null); etRw.setError(null); etPostal.setError(null);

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

            // Simpan Alamat ke Firebase
            if (mAuth.getCurrentUser() == null) {
                Toast.makeText(this, "Sesi pengguna tidak ditemukan.", Toast.LENGTH_SHORT).show();
                return;
            }
            String userId = mAuth.getCurrentUser().getUid();
            Map<String, Object> addressMap = new HashMap<>();
            addressMap.put("addressProvince", autoProvince.getText().toString());
            addressMap.put("addressCity", autoCity.getText().toString());
            addressMap.put("addressDistrict", autoDistrict.getText().toString());
            addressMap.put("addressVillage", autoVillage.getText().toString());
            addressMap.put("addressStreet", etStreet.getText().toString());
            addressMap.put("addressRt", etRt.getText().toString());
            addressMap.put("addressRw", etRw.getText().toString());
            addressMap.put("addressPostal", etPostal.getText().toString());

            dbRef.child("Users").child(userId).updateChildren(addressMap)
                    .addOnSuccessListener(aVoid -> {
                        Toast.makeText(this, "Alamat Tersimpan", Toast.LENGTH_SHORT).show();
                        startActivity(new Intent(RegisterHospitalStep2Activity.this, RegisterHospitalStep3Activity.class));
                    })
                    .addOnFailureListener(e -> Toast.makeText(this, "Gagal menyimpan: " + e.getMessage(), Toast.LENGTH_SHORT).show());
        });
    }
}