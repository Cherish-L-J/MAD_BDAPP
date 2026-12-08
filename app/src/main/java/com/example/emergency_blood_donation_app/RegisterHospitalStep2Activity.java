package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.os.Bundle;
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

        // Gunakan AddressHelper terpusat dengan threshold 1 karakter
        AddressHelper.setup(this, autoProvince, autoCity, autoDistrict, autoVillage);

        btnNext.setOnClickListener(v -> {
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
            else if (etPostal.getText().toString().trim().length() != 5) {
                etPostal.setError("Kode pos harus 5 digit");
                isValid = false;
            }

            if (!isValid) {
                Toast.makeText(this, "Mohon isi alamat dengan lengkap", Toast.LENGTH_SHORT).show();
                return;
            }

            if (mAuth.getCurrentUser() == null) return;
            btnNext.setEnabled(false);
            btnNext.setText("Menyimpan...");

            String userId = mAuth.getCurrentUser().getUid();
            Map<String, Object> addressMap = new HashMap<>();
            addressMap.put("addressProvince", autoProvince.getText().toString().trim());
            addressMap.put("addressCity", autoCity.getText().toString().trim());
            addressMap.put("addressDistrict", autoDistrict.getText().toString().trim());
            addressMap.put("addressVillage", autoVillage.getText().toString().trim());
            addressMap.put("addressStreet", etStreet.getText().toString().trim());
            addressMap.put("addressRt", etRt.getText().toString().trim());
            addressMap.put("addressRw", etRw.getText().toString().trim());
            addressMap.put("addressPostal", etPostal.getText().toString().trim());

            dbRef.child("Users").child(userId).updateChildren(addressMap)
                    .addOnSuccessListener(aVoid -> {
                        Toast.makeText(this, "Alamat Tersimpan", Toast.LENGTH_SHORT).show();
                        startActivity(new Intent(RegisterHospitalStep2Activity.this, RegisterHospitalStep3Activity.class));
                    })
                    .addOnFailureListener(e -> {
                        Toast.makeText(this, "Gagal menyimpan: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                        btnNext.setEnabled(true);
                        btnNext.setText("Selanjutnya");
                    });
        });
    }
}