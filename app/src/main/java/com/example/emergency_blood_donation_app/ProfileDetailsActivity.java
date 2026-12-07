package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.HashMap;
import java.util.Map;

public class ProfileDetailsActivity extends AppCompatActivity {

    private EditText etName, etEmail, etPhone, etBirth, etBlood, etHeight, etWeight;
    private EditText etProvince, etCity, etDistrict, etVillage, etStreet, etRt, etRw, etPostal;

    private FirebaseAuth mAuth;
    private DatabaseReference dbRef;
    private String userId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile_details);

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance("https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app").getReference();
        if (mAuth.getCurrentUser() == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        userId = mAuth.getCurrentUser().getUid();

        // Inisialisasi Data Diri & Medis
        etName = findViewById(R.id.et_edit_name);
        etEmail = findViewById(R.id.et_edit_email);
        etPhone = findViewById(R.id.et_edit_phone);
        etBirth = findViewById(R.id.et_edit_birth);
        etBlood = findViewById(R.id.et_edit_blood);
        etHeight = findViewById(R.id.et_edit_height);
        etWeight = findViewById(R.id.et_edit_weight);

        // Inisialisasi Alamat
        etProvince = findViewById(R.id.et_edit_province);
        etCity = findViewById(R.id.et_edit_city);
        etDistrict = findViewById(R.id.et_edit_district);
        etVillage = findViewById(R.id.et_edit_village);
        etStreet = findViewById(R.id.et_edit_street);
        etRt = findViewById(R.id.et_edit_rt);
        etRw = findViewById(R.id.et_edit_rw);
        etPostal = findViewById(R.id.et_edit_postal);

        Button btnSave = findViewById(R.id.btn_save_profile);

        // Tombol kembali
        android.widget.ImageView btnBack = findViewById(R.id.btn_details_back);
        if (btnBack != null) btnBack.setOnClickListener(v -> finish());

        // Load Data dari Firebase
        dbRef.child("Users").child(userId).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (snapshot.exists()) {
                    etName.setText(snapshot.child("name").getValue(String.class));
                    etEmail.setText(snapshot.child("email").getValue(String.class));
                    etPhone.setText(snapshot.child("phone").getValue(String.class));
                    etBlood.setText(snapshot.child("bloodType").getValue(String.class));
                    etHeight.setText(snapshot.child("height").getValue(String.class));
                    etWeight.setText(snapshot.child("weight").getValue(String.class));

                    // Gabungkan Tempat & Tanggal Lahir untuk ditampilkan
                    String birthPlace = snapshot.child("birthPlace").getValue(String.class);
                    String birthDate = snapshot.child("birthDate").getValue(String.class);
                    etBirth.setText((birthPlace != null ? birthPlace : "-") + ", " + (birthDate != null ? birthDate : "-"));

                    // Load Alamat (jika ada)
                    etProvince.setText(snapshot.child("addressProvince").getValue(String.class));
                    etCity.setText(snapshot.child("addressCity").getValue(String.class));
                    etDistrict.setText(snapshot.child("addressDistrict").getValue(String.class));
                    etVillage.setText(snapshot.child("addressVillage").getValue(String.class));
                    etStreet.setText(snapshot.child("addressStreet").getValue(String.class));
                    etRt.setText(snapshot.child("addressRt").getValue(String.class));
                    etRw.setText(snapshot.child("addressRw").getValue(String.class));
                    etPostal.setText(snapshot.child("addressPostal").getValue(String.class));
                }
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        });

        // Simpan Perubahan ke Firebase
        btnSave.setOnClickListener(v -> {
            Map<String, Object> updateMap = new HashMap<>();
            updateMap.put("name", etName.getText().toString().trim());
            updateMap.put("phone", etPhone.getText().toString().trim());
            updateMap.put("bloodType", etBlood.getText().toString().trim());
            updateMap.put("height", etHeight.getText().toString().trim());
            updateMap.put("weight", etWeight.getText().toString().trim());

            // Simpan Alamat
            updateMap.put("addressProvince", etProvince.getText().toString().trim());
            updateMap.put("addressCity", etCity.getText().toString().trim());
            updateMap.put("addressDistrict", etDistrict.getText().toString().trim());
            updateMap.put("addressVillage", etVillage.getText().toString().trim());
            updateMap.put("addressStreet", etStreet.getText().toString().trim());
            updateMap.put("addressRt", etRt.getText().toString().trim());
            updateMap.put("addressRw", etRw.getText().toString().trim());
            updateMap.put("addressPostal", etPostal.getText().toString().trim());

            dbRef.child("Users").child(userId).updateChildren(updateMap)
                    .addOnSuccessListener(aVoid -> {
                        Toast.makeText(this, "Profil berhasil diperbarui", Toast.LENGTH_SHORT).show();
                        finish();
                    })
                    .addOnFailureListener(e -> Toast.makeText(this, "Gagal: " + e.getMessage(), Toast.LENGTH_SHORT).show());
        });
    }
}