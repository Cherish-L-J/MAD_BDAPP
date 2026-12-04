package com.example.emergency_blood_donation_app;

import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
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

    // Golongan darah
    private String selectedBloodType = "";
    private Button[] bloodButtons;
    private final String[] bloodTypes  = {"A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"};
    private final int[]    buttonIds   = {
            R.id.btn_a_plus, R.id.btn_a_minus, R.id.btn_b_plus, R.id.btn_b_minus,
            R.id.btn_ab_plus, R.id.btn_ab_minus, R.id.btn_o_plus, R.id.btn_o_minus
    };

    // Urgensi: "HIGH" | "MID" | "LOW"
    private String selectedUrgency = "HIGH";

    private LinearLayout btnUrgencyHigh, btnUrgencyMid, btnUrgencyLow;
    private TextView tvHighTitle, tvHighSub, tvMidTitle, tvMidSub, tvLowTitle, tvLowSub;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_create_request);

        mAuth  = FirebaseAuth.getInstance();
        dbRef  = FirebaseDatabase.getInstance(
                "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app")
                .getReference();

        EditText    etBags      = findViewById(R.id.et_bags_needed);
        EditText    etMessage   = findViewById(R.id.et_message);
        Button      btnBroadcast = findViewById(R.id.btn_broadcast);
        ImageButton btnMinus    = findViewById(R.id.btn_minus_bag);
        ImageButton btnPlus     = findViewById(R.id.btn_plus_bag);

        // ── Tombol urgensi ──
        btnUrgencyHigh = findViewById(R.id.btn_urgency_high);
        btnUrgencyMid  = findViewById(R.id.btn_urgency_mid);
        btnUrgencyLow  = findViewById(R.id.btn_urgency_low);

        tvHighTitle = findViewById(R.id.tv_urgency_high_title);
        tvHighSub   = findViewById(R.id.tv_urgency_high_sub);
        tvMidTitle  = findViewById(R.id.tv_urgency_mid_title);
        tvMidSub    = findViewById(R.id.tv_urgency_mid_sub);
        tvLowTitle  = findViewById(R.id.tv_urgency_low_title);
        tvLowSub    = findViewById(R.id.tv_urgency_low_sub);

        // Default: Sangat Urgent aktif
        selectUrgency("HIGH");

        btnUrgencyHigh.setOnClickListener(v -> selectUrgency("HIGH"));
        btnUrgencyMid.setOnClickListener(v  -> selectUrgency("MID"));
        btnUrgencyLow.setOnClickListener(v  -> selectUrgency("LOW"));

        // ── Tombol golongan darah ──
        bloodButtons = new Button[buttonIds.length];
        for (int i = 0; i < buttonIds.length; i++) {
            bloodButtons[i] = findViewById(buttonIds[i]);
            final int idx = i;
            bloodButtons[i].setOnClickListener(v -> {
                selectedBloodType = bloodTypes[idx];
                updateBloodButtonsUI();
            });
        }

        // ── Stepper kantong ──
        btnMinus.setOnClickListener(v -> {
            String cur = etBags.getText().toString();
            int val = cur.isEmpty() ? 1 : Integer.parseInt(cur);
            if (val > 1) etBags.setText(String.valueOf(val - 1));
        });
        btnPlus.setOnClickListener(v -> {
            String cur = etBags.getText().toString();
            int val = cur.isEmpty() ? 0 : Integer.parseInt(cur);
            etBags.setText(String.valueOf(val + 1));
        });

        // ── Siarkan ──
        btnBroadcast.setOnClickListener(v -> {
            String bagsStr = etBags.getText().toString().trim();
            String message = etMessage.getText().toString().trim();

            if (selectedBloodType.isEmpty()) {
                Toast.makeText(this, "Pilih golongan darah terlebih dahulu",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            int parsedBags;
            try {
                parsedBags = bagsStr.isEmpty() ? 0 : Integer.parseInt(bagsStr);
            } catch (NumberFormatException e) {
                parsedBags = 0;
            }
            if (parsedBags <= 0) {
                etBags.setError("Jumlah tidak valid");
                return;
            }
            final int bags = parsedBags;

            // Tentukan label urgensi, isEmergency, dan urgencyLevel berdasarkan pilihan
            final String urgencyLabel;
            final boolean isEmergency;
            final int urgencyLevel;

            switch (selectedUrgency) {
                case "HIGH":
                    urgencyLabel = "SANGAT URGENT";
                    isEmergency  = true;
                    urgencyLevel = 1;
                    break;
                case "MID":
                    urgencyLabel = "URGENT BIASA";
                    isEmergency  = true;
                    urgencyLevel = 2;
                    break;
                default: // LOW
                    urgencyLabel = "KEBUTUHAN DARAH BIASA";
                    isEmergency  = false;
                    urgencyLevel = 3;
                    break;
            }

            // Demo mode — tidak simpan ke Firebase
            if (DemoSessionManager.isDemoMode()) {
                Toast.makeText(this,
                        "[Demo] " + urgencyLabel + " (" + selectedBloodType + ") disiarkan!",
                        Toast.LENGTH_LONG).show();
                finish();
                return;
            }

            if (mAuth.getCurrentUser() == null) return;
            String hospitalId = mAuth.getCurrentUser().getUid();

            dbRef.child("Users").child(hospitalId)
                    .addListenerForSingleValueEvent(new ValueEventListener() {
                        @Override
                        public void onDataChange(@NonNull DataSnapshot snapshot) {
                            String hospitalName = snapshot.child("name").getValue(String.class);
                            if (hospitalName == null) hospitalName = "Rumah Sakit";

                            Map<String, Object> requestMap = new HashMap<>();
                            requestMap.put("hospitalId",    hospitalId);
                            requestMap.put("hospitalName",  hospitalName);
                            requestMap.put("bloodType",     selectedBloodType);
                            requestMap.put("bagsNeeded",    bags);
                            requestMap.put("message",       message);
                            requestMap.put("timestamp",     System.currentTimeMillis());
                            requestMap.put("status",        "ACTIVE");
                            requestMap.put("urgency",       selectedUrgency);   // HIGH/MID/LOW
                            requestMap.put("urgencyLabel",  urgencyLabel);
                            requestMap.put("isEmergency",   isEmergency);
                            requestMap.put("urgencyLevel",  urgencyLevel);

                            dbRef.child("emergency_requests").push()
                                    .setValue(requestMap)
                                    .addOnSuccessListener(a -> {
                                        Toast.makeText(CreateRequestActivity.this,
                                                "Permintaan (" + urgencyLabel + ") berhasil disiarkan!",
                                                Toast.LENGTH_LONG).show();
                                        finish();
                                    })
                                    .addOnFailureListener(e ->
                                            Toast.makeText(CreateRequestActivity.this,
                                                    "Gagal: " + e.getMessage(), Toast.LENGTH_LONG).show());
                        }
                        @Override public void onCancelled(@NonNull DatabaseError e) {}
                    });
        });
    }

    // ─────────────────────────────────────────────
    // Pilih urgensi — ubah tampilan tombol
    // ─────────────────────────────────────────────
    private void selectUrgency(String level) {
        selectedUrgency = level;

        int colorWhite      = getResources().getColor(R.color.white,       getTheme());
        int colorInk        = getResources().getColor(R.color.ink,         getTheme());
        int colorInkSoft    = getResources().getColor(R.color.ink_soft,    getTheme());
        int colorUrgentSoft = getResources().getColor(R.color.urgent_soft, getTheme());
        int colorAmber      = getResources().getColor(R.color.amber,       getTheme());
        int colorVerified   = getResources().getColor(R.color.verified,    getTheme());

        // Reset semua ke off
        btnUrgencyHigh.setBackgroundResource(R.drawable.bg_seg_item_on);
        btnUrgencyMid.setBackgroundResource(R.drawable.bg_seg_item_on);
        btnUrgencyLow.setBackgroundResource(R.drawable.bg_seg_item_on);

        tvHighTitle.setTextColor(colorInk);
        tvHighSub.setTextColor(colorInkSoft);
        tvMidTitle.setTextColor(colorInk);
        tvMidSub.setTextColor(colorInkSoft);
        tvLowTitle.setTextColor(colorInk);
        tvLowSub.setTextColor(colorInkSoft);

        // Aktifkan yang dipilih
        switch (level) {
            case "HIGH":
                btnUrgencyHigh.setBackgroundResource(R.drawable.bg_seg_item_urgent);
                tvHighTitle.setTextColor(colorWhite);
                tvHighSub.setTextColor(colorUrgentSoft);
                break;
            case "MID":
                btnUrgencyMid.setBackgroundResource(R.drawable.bg_seg_item_amber);
                tvMidTitle.setTextColor(colorAmber);
                tvMidSub.setTextColor(colorAmber);
                break;
            case "LOW":
                btnUrgencyLow.setBackgroundResource(R.drawable.bg_seg_item_ok);
                tvLowTitle.setTextColor(colorVerified);
                tvLowSub.setTextColor(colorVerified);
                break;
        }
    }

    // ─────────────────────────────────────────────
    // Update tampilan tombol golongan darah
    // ─────────────────────────────────────────────
    private void updateBloodButtonsUI() {
        int colorSelected   = getResources().getColor(R.color.urgent,  getTheme());
        int colorUnselected = getResources().getColor(R.color.line,    getTheme());
        int colorWhite      = getResources().getColor(R.color.white,   getTheme());
        int colorInk        = getResources().getColor(R.color.ink,     getTheme());

        for (int i = 0; i < bloodButtons.length; i++) {
            if (bloodTypes[i].equals(selectedBloodType)) {
                bloodButtons[i].setBackgroundTintList(
                        android.content.res.ColorStateList.valueOf(colorSelected));
                bloodButtons[i].setTextColor(colorWhite);
            } else {
                bloodButtons[i].setBackgroundTintList(
                        android.content.res.ColorStateList.valueOf(colorUnselected));
                bloodButtons[i].setTextColor(colorInk);
            }
        }
    }
}
