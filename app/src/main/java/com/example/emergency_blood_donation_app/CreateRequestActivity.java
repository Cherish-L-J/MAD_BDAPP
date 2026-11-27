package com.example.emergency_blood_donation_app;

import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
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

public class CreateRequestActivity extends AppCompatActivity {

    private DatabaseReference dbRef;
    private FirebaseAuth mAuth;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_create_request);

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance("https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app").getReference();

        Spinner spinnerBlood = findViewById(R.id.spinner_request_blood);
        EditText etBags = findViewById(R.id.et_bags_needed);
        EditText etMessage = findViewById(R.id.et_message);
        Button btnBroadcast = findViewById(R.id.btn_broadcast);

        // Setup Spinner
        String[] bloodTypes = {"A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, bloodTypes);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerBlood.setAdapter(adapter);

        // Bug 5 fix: hubungkan tombol stepper +/- ke et_bags_needed
        android.widget.TextView btnMinus = findViewById(R.id.btn_qty_minus);
        android.widget.TextView btnPlus  = findViewById(R.id.btn_qty_plus);

        btnMinus.setOnClickListener(v -> {
            String current = etBags.getText().toString().trim();
            int val = current.isEmpty() ? 1 : Integer.parseInt(current);
            if (val > 1) etBags.setText(String.valueOf(val - 1));
        });

        btnPlus.setOnClickListener(v -> {
            String current = etBags.getText().toString().trim();
            int val = current.isEmpty() ? 0 : Integer.parseInt(current);
            if (val < 10) etBags.setText(String.valueOf(val + 1));
        });

        btnBroadcast.setOnClickListener(v -> {
            String bloodType = spinnerBlood.getSelectedItem().toString();
            String bagsStr = etBags.getText().toString().trim();
            String message = etMessage.getText().toString().trim();

            if (bagsStr.isEmpty()) {
                Toast.makeText(this, "Jumlah kantong harus diisi", Toast.LENGTH_SHORT).show();
                return;
            }

            int bags = Integer.parseInt(bagsStr);

            // ===== DEMO MODE =====
            if (DemoSessionManager.isDemoMode()) {
                Toast.makeText(this, "[Demo] Permintaan Darurat Berhasil Disiarkan! (tidak disimpan ke server)", Toast.LENGTH_LONG).show();
                finish();
                return;
            }
            // ===== AKHIR DEMO MODE =====

            String hospitalId = mAuth.getCurrentUser().getUid();

            // --- AMBIL NAMA RS DARI DATABASE ---
            dbRef.child("Users").child(hospitalId).addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    String hospitalName = snapshot.child("name").getValue(String.class);
                    if (hospitalName == null) hospitalName = "Rumah Sakit";

                    Map<String, Object> requestMap = new HashMap<>();
                    requestMap.put("hospitalId", hospitalId);
                    requestMap.put("hospitalName", hospitalName); // Simpan nama RS di sini
                    requestMap.put("bloodType", bloodType);
                    requestMap.put("bagsNeeded", bags);
                    requestMap.put("message", message);
                    requestMap.put("timestamp", System.currentTimeMillis());
                    requestMap.put("status", "ACTIVE");

                    dbRef.child("emergency_requests").push().setValue(requestMap)
                            .addOnSuccessListener(aVoid -> {
                                Toast.makeText(CreateRequestActivity.this, "Permintaan Berhasil Disiarkan!", Toast.LENGTH_LONG).show();
                                finish();
                            })
                            .addOnFailureListener(e -> {
                                Toast.makeText(CreateRequestActivity.this, "Gagal menyiarkan: " + e.getMessage(), Toast.LENGTH_LONG).show();
                            });
                }
                @Override
                public void onCancelled(@NonNull DatabaseError error) {}
            });
        });
    }
}