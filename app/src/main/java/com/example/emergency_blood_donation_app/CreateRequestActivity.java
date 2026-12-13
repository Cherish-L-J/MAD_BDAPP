package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;

import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CreateRequestActivity extends AppCompatActivity {

    public static final int STOCK_UPPER_BOUND = 15;
    public static final int STOCK_WARNING_THRESHOLD = 6;

    private DatabaseReference dbRef;
    private FirebaseAuth mAuth;

    private String selectedBloodType = "";
    private Button[] bloodButtons;
    private final String[] bloodTypes = {"A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"};
    private final int[] buttonIds = {
            R.id.btn_a_plus, R.id.btn_a_minus, R.id.btn_b_plus, R.id.btn_b_minus,
            R.id.btn_ab_plus, R.id.btn_ab_minus, R.id.btn_o_plus, R.id.btn_o_minus
    };

    private final Map<String, Integer> hospitalStockMap = new HashMap<>();

    private MaterialCardView cardStockWarning;
    private TextView tvStockWarningMsg;

    private String selectedUrgency = "HIGH";

    private LinearLayout btnUrgencyHigh, btnUrgencyMid, btnUrgencyLow;
    private TextView tvHighTitle, tvHighSub, tvMidTitle, tvMidSub, tvLowTitle, tvLowSub;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_create_request);

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance(
                        "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app")
                .getReference();

        android.view.View btnBack = findViewById(R.id.btn_create_request_back);
        if (btnBack != null) btnBack.setOnClickListener(v -> finish());

        EditText etBags = findViewById(R.id.et_bags_needed);
        EditText etMessage = findViewById(R.id.et_message);
        Button btnBroadcast = findViewById(R.id.btn_broadcast);
        ImageButton btnMinus = findViewById(R.id.btn_minus_bag);
        ImageButton btnPlus = findViewById(R.id.btn_plus_bag);

        cardStockWarning = findViewById(R.id.card_stock_warning);
        tvStockWarningMsg = findViewById(R.id.tv_stock_warning_msg);

        btnUrgencyHigh = findViewById(R.id.btn_urgency_high);
        btnUrgencyMid = findViewById(R.id.btn_urgency_mid);
        btnUrgencyLow = findViewById(R.id.btn_urgency_low);

        tvHighTitle = findViewById(R.id.tv_urgency_high_title);
        tvHighSub = findViewById(R.id.tv_urgency_high_sub);
        tvMidTitle = findViewById(R.id.tv_urgency_mid_title);
        tvMidSub = findViewById(R.id.tv_urgency_mid_sub);
        tvLowTitle = findViewById(R.id.tv_urgency_low_title);
        tvLowSub = findViewById(R.id.tv_urgency_low_sub);

        selectUrgency("HIGH");

        btnUrgencyHigh.setOnClickListener(v -> selectUrgency("HIGH"));
        btnUrgencyMid.setOnClickListener(v -> selectUrgency("MID"));
        btnUrgencyLow.setOnClickListener(v -> selectUrgency("LOW"));

        bloodButtons = new Button[buttonIds.length];
        for (int i = 0; i < buttonIds.length; i++) {
            bloodButtons[i] = findViewById(buttonIds[i]);
            final int idx = i;
            bloodButtons[i].setOnClickListener(v -> {
                String bt = bloodTypes[idx];
                int count = hospitalStockMap.containsKey(bt) ? hospitalStockMap.get(bt) : 0;
                if (count >= STOCK_UPPER_BOUND) {
                    Toast.makeText(this, "Stok " + bt + " di RS sudah penuh (" + count + " kantong). Siaran darurat tidak diperlukan.", Toast.LENGTH_SHORT).show();
                    return;
                }
                selectedBloodType = bt;
                updateBloodButtonsUI();
            });
        }
        updateBloodButtonsUI();
        loadHospitalStock();

        btnMinus.setOnClickListener(v -> {
            String cur = etBags.getText().toString();
            int val = cur.isEmpty() ? 1 : Integer.parseInt(cur);
            if (val > 1) etBags.setText(String.valueOf(val - 1));
        });
        btnPlus.setOnClickListener(v -> {
            String cur = etBags.getText().toString();
            int val = cur.isEmpty() ? 0 : Integer.parseInt(cur);
            if (val < 10) etBags.setText(String.valueOf(val + 1));
        });

        etBags.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                String valStr = s.toString();
                if (!valStr.isEmpty()) {
                    try {
                        int v = Integer.parseInt(valStr);
                        if (v > 10) {
                            etBags.setText("10");
                            etBags.setSelection(2);
                            Toast.makeText(CreateRequestActivity.this, "Maksimal 10 kantong per siaran", Toast.LENGTH_SHORT).show();
                        }
                    } catch (Exception ignored) {}
                }
            }
        });

        btnBroadcast.setOnClickListener(v -> {
            String bagsStr = etBags.getText().toString().trim();
            String message = etMessage.getText().toString().trim();

            if (selectedBloodType.isEmpty()) {
                Toast.makeText(this, "Pilih golongan darah terlebih dahulu", Toast.LENGTH_SHORT).show();
                return;
            }
            int parsedBags;
            try {
                parsedBags = bagsStr.isEmpty() ? 0 : Integer.parseInt(bagsStr);
            } catch (NumberFormatException e) {
                parsedBags = 0;
            }
            if (parsedBags < 1) {
                etBags.setError("Jumlah minimal 1 kantong");
                Toast.makeText(this, "Jumlah kantong minimal 1", Toast.LENGTH_SHORT).show();
                return;
            }
            if (parsedBags > 10) {
                etBags.setError("Jumlah maksimal 10 kantong");
                Toast.makeText(this, "Jumlah kantong maksimal 10", Toast.LENGTH_SHORT).show();
                return;
            }
            final int bags = parsedBags;

            final String urgencyLabel;
            final boolean isEmergency;
            final int urgencyLevel;

            switch (selectedUrgency) {
                case "HIGH":
                    urgencyLabel = "SANGAT URGENT";
                    isEmergency = true;
                    urgencyLevel = 1;
                    break;
                case "MID":
                    urgencyLabel = "URGENT BIASA";
                    isEmergency = true;
                    urgencyLevel = 2;
                    break;
                default:
                    urgencyLabel = "KEBUTUHAN DARAH BIASA";
                    isEmergency = false;
                    urgencyLevel = 3;
                    break;
            }

            if (DemoSessionManager.isDemoMode()) {
                Toast.makeText(this,
                        "[Demo] " + urgencyLabel + " (" + selectedBloodType + ") disiarkan!",
                        Toast.LENGTH_LONG).show();
                finish();
                return;
            }

            if (mAuth.getCurrentUser() == null) return;
            String hospitalId = mAuth.getCurrentUser().getUid();

            btnBroadcast.setEnabled(false);
            btnBroadcast.setText("Menyiarkan...");

            dbRef.child("Users").addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot usersSnap) {
                    DataSnapshot hospSnap = usersSnap.child(hospitalId);
                    String hospitalName = hospSnap.child("name").getValue(String.class);
                    if (hospitalName == null || hospitalName.isEmpty()) hospitalName = "Rumah Sakit";

                    String city = hospSnap.child("addressCity").getValue(String.class);
                    String district = hospSnap.child("addressDistrict").getValue(String.class);
                    String locText = (district != null && !district.isEmpty() && city != null && !city.isEmpty())
                            ? (district + ", " + city)
                            : (city != null ? city : "Lokasi Rumah Sakit");

                    // Kumpulkan email & nomor HP seluruh pendonor terdaftar untuk opsi siaran luar aplikasi
                    List<String> donorEmails = new ArrayList<>();
                    List<String> donorPhones = new ArrayList<>();
                    for (DataSnapshot u : usersSnap.getChildren()) {
                        if ("DONOR".equals(u.child("role").getValue(String.class))) {
                            String em = u.child("email").getValue(String.class);
                            String ph = u.child("phone").getValue(String.class);
                            if (em != null && em.contains("@")) donorEmails.add(em.trim());
                            if (ph != null && !ph.trim().isEmpty()) donorPhones.add(ph.trim());
                        }
                    }

                    DatabaseReference newReqRef = dbRef.child("emergency_requests").push();
                    String reqId = newReqRef.getKey();
                    long now = System.currentTimeMillis();

                    Map<String, Object> requestMap = new HashMap<>();
                    requestMap.put("requestId", reqId);
                    requestMap.put("hospitalId", hospitalId);
                    requestMap.put("hospitalName", hospitalName);
                    requestMap.put("locationLabel", locText);
                    requestMap.put("bloodType", selectedBloodType);
                    requestMap.put("bagsNeeded", bags);
                    requestMap.put("targetBags", bags);
                    requestMap.put("collectedBags", 0L);
                    requestMap.put("message", message);
                    requestMap.put("timestamp", now);
                    requestMap.put("status", "ACTIVE");
                    requestMap.put("urgency", selectedUrgency);
                    requestMap.put("urgencyLabel", urgencyLabel);
                    requestMap.put("isEmergency", isEmergency);
                    requestMap.put("urgencyLevel", urgencyLevel);

                    final String finalHospitalName = hospitalName;

                    newReqRef.setValue(requestMap)
                            .addOnSuccessListener(a -> {
                                Map<String, Object> notifMap = new HashMap<>();
                                notifMap.put("requestId", reqId);
                                notifMap.put("hospitalId", hospitalId);
                                notifMap.put("hospitalName", finalHospitalName);
                                notifMap.put("bloodType", selectedBloodType);
                                notifMap.put("bagsNeeded", bags);
                                notifMap.put("targetBags", bags);
                                notifMap.put("collectedBags", 0L);
                                notifMap.put("urgencyLabel", urgencyLabel);
                                notifMap.put("message", message);
                                notifMap.put("timestamp", now);
                                dbRef.child("broadcast_notifications").child(reqId).setValue(notifMap);

                                Toast.makeText(CreateRequestActivity.this,
                                        "Siaran Darurat (" + urgencyLabel + ") berhasil dikirim!",
                                        Toast.LENGTH_LONG).show();
                                finish();
                            });
                }

                @Override
                public void onCancelled(@NonNull DatabaseError e) {
                    btnBroadcast.setEnabled(true);
                }
            });
        });
    }

    private void loadHospitalStock() {
        if (DemoSessionManager.isDemoMode()) return;
        if (mAuth.getCurrentUser() == null) return;
        String hospId = mAuth.getCurrentUser().getUid();

        dbRef.child("Users").child(hospId).child("stock")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        hospitalStockMap.clear();
                        for (String bt : bloodTypes) {
                            String valStr = snapshot.child(bt).getValue(String.class);
                            int val = 0;
                            if (valStr != null) {
                                try { val = Integer.parseInt(valStr.trim()); } catch (Exception ignored) {}
                            }
                            hospitalStockMap.put(bt, val);
                        }
                        updateBloodButtonsUI();
                    }
                    @Override public void onCancelled(@NonNull DatabaseError error) {}
                });
    }

    private void selectUrgency(String level) {
        selectedUrgency = level;

        int colorWhite = getResources().getColor(R.color.white, getTheme());
        int colorInk = getResources().getColor(R.color.ink, getTheme());
        int colorInkSoft = getResources().getColor(R.color.ink_soft, getTheme());
        int colorUrgentSoft = getResources().getColor(R.color.urgent_soft, getTheme());
        int colorAmber = getResources().getColor(R.color.amber, getTheme());
        int colorVerified = getResources().getColor(R.color.verified, getTheme());

        btnUrgencyHigh.setBackgroundResource(R.drawable.bg_seg_item_on);
        btnUrgencyMid.setBackgroundResource(R.drawable.bg_seg_item_on);
        btnUrgencyLow.setBackgroundResource(R.drawable.bg_seg_item_on);

        tvHighTitle.setTextColor(colorInk);
        tvHighSub.setTextColor(colorInkSoft);
        tvMidTitle.setTextColor(colorInk);
        tvMidSub.setTextColor(colorInkSoft);
        tvLowTitle.setTextColor(colorInk);
        tvLowSub.setTextColor(colorInkSoft);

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

    private void updateBloodButtonsUI() {
        int colorSelected = getResources().getColor(R.color.urgent, getTheme());
        int colorUnselected = getResources().getColor(R.color.line, getTheme());
        int colorWhite = getResources().getColor(R.color.white, getTheme());
        int colorInk = getResources().getColor(R.color.ink, getTheme());

        boolean selectedWarning = false;
        String warningText = "";

        for (int i = 0; i < bloodButtons.length; i++) {
            Button btn = bloodButtons[i];
            String bt = bloodTypes[i];
            int stockCount = hospitalStockMap.containsKey(bt) ? hospitalStockMap.get(bt) : 0;

            if (stockCount >= STOCK_UPPER_BOUND) {
                // Zona 1: Stok Berlebih / Batas Atas (>= 15 kantong) -> Nonaktifkan tombol
                btn.setEnabled(false);
                btn.setAlpha(0.45f);
                ViewCompat.setBackgroundTintList(btn, ColorStateList.valueOf(colorUnselected));
                btn.setTextColor(Color.parseColor("#9E9E9E"));
                if (bt.equals(selectedBloodType)) {
                    selectedBloodType = "";
                }
            } else {
                btn.setEnabled(true);
                btn.setAlpha(1.0f);
                if (bt.equals(selectedBloodType)) {
                    ViewCompat.setBackgroundTintList(btn, ColorStateList.valueOf(colorSelected));
                    btn.setBackgroundColor(colorSelected);
                    btn.setTextColor(colorWhite);

                    if (stockCount >= STOCK_WARNING_THRESHOLD) {
                        // Zona 2: Stok Cukup / Waspada (6 – 14 kantong) -> Tampilkan banner peringatan
                        selectedWarning = true;
                        warningText = "Perhatian: Stok darah " + bt + " di RS saat ini masih tersedia " + stockCount + " kantong. Pastikan siaran darurat memang diperlukan.";
                    }
                    // Zona 3: Stok Menipis / Kritis (0 – 5 kantong) -> Aktif normal tanpa hambatan
                } else {
                    ViewCompat.setBackgroundTintList(btn, ColorStateList.valueOf(colorUnselected));
                    btn.setBackgroundColor(colorUnselected);
                    btn.setTextColor(colorInk);
                }
            }
            btn.invalidate();
        }

        if (cardStockWarning != null && tvStockWarningMsg != null) {
            if (selectedWarning) {
                cardStockWarning.setVisibility(android.view.View.VISIBLE);
                tvStockWarningMsg.setText(warningText);
            } else {
                cardStockWarning.setVisibility(android.view.View.GONE);
            }
        }
    }
}