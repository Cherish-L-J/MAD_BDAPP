package com.example.emergency_blood_donation_app;

import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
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
    private String selectedBloodType = "";

    private Button[] bloodButtons;
    private String[] bloodTypes = {"A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"};
    private int[] buttonIds = {
            R.id.btn_a_plus, R.id.btn_a_minus, R.id.btn_b_plus, R.id.btn_b_minus,
            R.id.btn_ab_plus, R.id.btn_ab_minus, R.id.btn_o_plus, R.id.btn_o_minus
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_create_request);

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance("https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app").getReference();

        EditText etBags = findViewById(R.id.et_bags_needed);
        EditText etMessage = findViewById(R.id.et_message);
        Button btnBroadcast = findViewById(R.id.btn_broadcast);
        ImageButton btnMinus = findViewById(R.id.btn_minus_bag);
        ImageButton btnPlus = findViewById(R.id.btn_plus_bag);

        bloodButtons = new Button[buttonIds.length];
        for (int i = 0; i < buttonIds.length; i++) {
            bloodButtons[i] = findViewById(buttonIds[i]);
            final int index = i;
            bloodButtons[i].setOnClickListener(v -> {
                selectedBloodType = bloodTypes[index];
                updateBloodButtonsUI();
            });
        }

        btnMinus.setOnClickListener(v -> {
            String currentText = etBags.getText().toString();
            int currentVal = currentText.isEmpty() ? 1 : Integer.parseInt(currentText);
            if (currentVal > 1) {
                etBags.setText(String.valueOf(currentVal - 1));
            }
        });

        btnPlus.setOnClickListener(v -> {
            String currentText = etBags.getText().toString();
            int currentVal = currentText.isEmpty() ? 0 : Integer.parseInt(currentText);
            etBags.setText(String.valueOf(currentVal + 1));
        });

        btnBroadcast.setOnClickListener(v -> {
            String bagsStr = etBags.getText().toString().trim();
            String message = etMessage.getText().toString().trim();

            if (selectedBloodType.isEmpty()) {
                Toast.makeText(this, "Pilih golongan darah terlebih dahulu", Toast.LENGTH_SHORT).show();
                return;
            }
            if (bagsStr.isEmpty() || Integer.parseInt(bagsStr) <= 0) {
                etBags.setError("Jumlah tidak valid");
                return;
            }

            int bags = Integer.parseInt(bagsStr);
            String hospitalId = mAuth.getCurrentUser().getUid();

            dbRef.child("Users").child(hospitalId).addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    String hospitalName = snapshot.child("name").getValue(String.class);
                    if (hospitalName == null) hospitalName = "Rumah Sakit";

                    Map<String, Object> requestMap = new HashMap<>();
                    requestMap.put("hospitalId", hospitalId);
                    requestMap.put("hospitalName", hospitalName);
                    requestMap.put("bloodType", selectedBloodType);
                    requestMap.put("bagsNeeded", bags);
                    requestMap.put("message", message);
                    requestMap.put("timestamp", System.currentTimeMillis());
                    requestMap.put("status", "ACTIVE");
                    requestMap.put("isEmergency", true);

                    dbRef.child("emergency_requests").push().setValue(requestMap)
                            .addOnSuccessListener(aVoid -> {
                                Toast.makeText(CreateRequestActivity.this, "Permintaan Darurat Berhasil Disiarkan!", Toast.LENGTH_LONG).show();
                                finish();
                            })
                            .addOnFailureListener(e -> {
                                Toast.makeText(CreateRequestActivity.this, "Gagal: " + e.getMessage(), Toast.LENGTH_LONG).show();
                            });
                }
                @Override
                public void onCancelled(@NonNull DatabaseError error) {}
            });
        });
    }

    private void updateBloodButtonsUI() {
        for (int i = 0; i < bloodButtons.length; i++) {
            if (bloodTypes[i].equals(selectedBloodType)) {
                bloodButtons[i].setBackgroundTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#D32F2F")));
                bloodButtons[i].setTextColor(android.graphics.Color.WHITE);
            } else {
                bloodButtons[i].setBackgroundTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#E0E0E0")));
                bloodButtons[i].setTextColor(android.graphics.Color.BLACK);
            }
        }
    }
}