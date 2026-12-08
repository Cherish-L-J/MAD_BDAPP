package com.example.emergency_blood_donation_app;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Base64;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.card.MaterialCardView;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.HashMap;
import java.util.Map;

public class AdminKycActivity extends AppCompatActivity {

    private static final String DB_URL = "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app";

    private DatabaseReference dbRef;
    private LinearLayout listContainer;
    private Button btnPending, btnVerified, btnAll;
    private String currentFilter = "PENDING"; // PENDING | VERIFIED | ALL
    private DataSnapshot latestUsersSnap;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_kyc);

        dbRef = FirebaseDatabase.getInstance(DB_URL).getReference();
        listContainer = findViewById(R.id.admin_kyc_list_container);
        btnPending = findViewById(R.id.btn_filter_kyc_pending);
        btnVerified = findViewById(R.id.btn_filter_kyc_verified);
        btnAll = findViewById(R.id.btn_filter_kyc_all);

        findViewById(R.id.btn_back_admin_kyc).setOnClickListener(v -> finish());

        btnPending.setOnClickListener(v -> setFilter("PENDING"));
        btnVerified.setOnClickListener(v -> setFilter("VERIFIED"));
        btnAll.setOnClickListener(v -> setFilter("ALL"));

        dbRef.child("Users").addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (isFinishing() || isDestroyed()) return;
                latestUsersSnap = snapshot;
                renderUsers();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    private void setFilter(String filter) {
        currentFilter = filter;
        updateTabButton(btnPending, "PENDING".equals(filter));
        updateTabButton(btnVerified, "VERIFIED".equals(filter));
        updateTabButton(btnAll, "ALL".equals(filter));
        renderUsers();
    }

    private void updateTabButton(Button btn, boolean active) {
        btn.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                Color.parseColor(active ? "#C62828" : "#E6E4E7")));
        btn.setTextColor(Color.parseColor(active ? "#FFFFFF" : "#1C1B1F"));
    }

    private void renderUsers() {
        listContainer.removeAllViews();
        if (latestUsersSnap == null) return;

        int shown = 0;
        for (DataSnapshot uSnap : latestUsersSnap.getChildren()) {
            String uid = uSnap.getKey();
            if (uid == null) continue;

            String role = uSnap.child("role").getValue(String.class);
            if ("ADMIN".equalsIgnoreCase(role)) continue;

            String isVerified = uSnap.child("isVerified").getValue(String.class);
            boolean verified = "true".equalsIgnoreCase(isVerified);

            if ("PENDING".equals(currentFilter) && verified) continue;
            if ("VERIFIED".equals(currentFilter) && !verified) continue;

            shown++;
            addUserKycCard(uid, uSnap);
        }

        if (shown == 0) {
            TextView empty = new TextView(this);
            empty.setText("Tidak ada data pengguna pada kategori ini.");
            empty.setTextColor(Color.parseColor("#667781"));
            empty.setPadding(8, 32, 8, 32);
            empty.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
            listContainer.addView(empty);
        }
    }

    private void addUserKycCard(String uid, DataSnapshot uSnap) {
        String role = uSnap.child("role").getValue(String.class);
        boolean isHospital = "HOSPITAL".equalsIgnoreCase(role);

        String name = uSnap.child("name").getValue(String.class);
        if (name == null || name.isEmpty()) name = isHospital ? "Rumah Sakit" : "Pendonor";
        String email = uSnap.child("email").getValue(String.class);
        String phone = uSnap.child("phone").getValue(String.class);
        String city = uSnap.child("addressCity").getValue(String.class);
        String isVerified = uSnap.child("isVerified").getValue(String.class);
        String rejectionReason = uSnap.child("rejectionReason").getValue(String.class);

        boolean verified = "true".equalsIgnoreCase(isVerified);
        boolean rejected = "rejected".equalsIgnoreCase(isVerified);

        MaterialCardView card = new MaterialCardView(this);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardParams.bottomMargin = 28;
        card.setLayoutParams(cardParams);
        card.setRadius(28f);
        card.setCardElevation(0f);
        card.setCardBackgroundColor(Color.parseColor("#FDF6F6"));
        card.setStrokeColor(Color.parseColor("#EFE2E2"));
        card.setStrokeWidth(2);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(36, 32, 36, 32);

        // Baris atas: Role + Status
        TextView tvRoleStatus = new TextView(this);
        String roleLabel = isHospital ? "RUMAH SAKIT" : "PENDONOR";
        String statusLabel = verified ? "TERVERIFIKASI" : (rejected ? "DITOLAK" : "MENUNGGU VERIFIKASI");
        tvRoleStatus.setText(roleLabel + " • " + statusLabel);
        tvRoleStatus.setTextSize(11f);
        tvRoleStatus.setTypeface(null, android.graphics.Typeface.BOLD);
        tvRoleStatus.setTextColor(Color.parseColor(verified ? "#2E7D32" : (rejected ? "#C62828" : "#E65100")));
        root.addView(tvRoleStatus);

        TextView tvName = new TextView(this);
        tvName.setText(name);
        tvName.setTextSize(17f);
        tvName.setTypeface(null, android.graphics.Typeface.BOLD);
        tvName.setTextColor(Color.parseColor("#1C1B1F"));
        root.addView(tvName);

        TextView tvMeta = new TextView(this);
        StringBuilder meta = new StringBuilder();
        meta.append("Email: ").append(email != null ? email : "-");
        meta.append("\nNo. HP: ").append(phone != null ? phone : "-");
        meta.append("\nKota: ").append(city != null ? city : "-");
        if (isHospital) {
            String licenseNo = uSnap.child("licenseNumber").getValue(String.class);
            meta.append("\nNo. Surat Izin RS: ").append(licenseNo != null && !licenseNo.isEmpty() ? licenseNo : "Belum diisi");
        } else {
            String blood = uSnap.child("bloodType").getValue(String.class);
            String birthPlace = uSnap.child("birthPlace").getValue(String.class);
            String birthDate = uSnap.child("birthDate").getValue(String.class);
            meta.append("\nGol. Darah: ").append(blood != null ? blood : "-");
            meta.append("\nTTL: ").append(birthPlace != null ? birthPlace : "-").append(", ").append(birthDate != null ? birthDate : "-");
        }
        if (rejectionReason != null && !rejectionReason.trim().isEmpty()) {
            meta.append("\nAlasan Penolakan Terakhir: ").append(rejectionReason);
        }
        tvMeta.setText(meta.toString());
        tvMeta.setTextSize(13f);
        tvMeta.setTextColor(Color.parseColor("#424242"));
        tvMeta.setPadding(0, 10, 0, 14);
        root.addView(tvMeta);

        // Preview Dokumen Gambar
        if (isHospital) {
            String licenseB64 = uSnap.child("licensePhotoBase64").getValue(String.class);
            addDocumentPreview(root, "Foto Surat Izin Rumah Sakit:", licenseB64);
        } else {
            String ktpB64 = uSnap.child("ktpPhotoBase64").getValue(String.class);
            String selfieB64 = uSnap.child("selfiePhotoBase64").getValue(String.class);
            addDocumentPreview(root, "Foto KTP Pendonor:", ktpB64);
            addDocumentPreview(root, "Foto Selfie Pendonor:", selfieB64);
        }

        // Tombol Aksi Setujui & Tolak
        LinearLayout actionRow = new LinearLayout(this);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        actionRow.setPadding(0, 16, 0, 0);

        Button btnApprove = new Button(this);
        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, 115, 1f);
        p1.rightMargin = 12;
        btnApprove.setLayoutParams(p1);
        btnApprove.setText("Setujui KYC");
        btnApprove.setAllCaps(false);
        btnApprove.setTextColor(Color.WHITE);
        btnApprove.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.parseColor("#2E7D32")));

        Button btnReject = new Button(this);
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(0, 115, 1f);
        btnReject.setLayoutParams(p2);
        btnReject.setText("Tolak / Revisi");
        btnReject.setAllCaps(false);
        btnReject.setTextColor(Color.WHITE);
        btnReject.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.parseColor("#C62828")));

        btnApprove.setOnClickListener(v -> {
            Map<String, Object> updates = new HashMap<>();
            updates.put("isVerified", "true");
            updates.put("rejectionReason", "");
            dbRef.child("Users").child(uid).updateChildren(updates)
                    .addOnSuccessListener(aVoid -> Toast.makeText(this, "Akun berhasil diverifikasi!", Toast.LENGTH_SHORT).show());
        });

        final String finalName = name;
        btnReject.setOnClickListener(v -> {
            EditText inputReason = new EditText(this);
            inputReason.setHint("Contoh: Foto KTP buram / Nomor izin tidak terbaca");
            new AlertDialog.Builder(this)
                    .setTitle("Tolak Verifikasi (" + finalName + ")")
                    .setMessage("Masukkan alasan agar pengguna dapat memperbaiki dokumen:")
                    .setView(inputReason)
                    .setPositiveButton("Kirim Penolakan", (d, w) -> {
                        String reason = inputReason.getText().toString().trim();
                        if (reason.isEmpty()) reason = "Dokumen belum memenuhi syarat verifikasi KYC.";
                        Map<String, Object> updates = new HashMap<>();
                        updates.put("isVerified", "rejected");
                        updates.put("rejectionReason", reason);
                        dbRef.child("Users").child(uid).updateChildren(updates)
                                .addOnSuccessListener(aVoid -> Toast.makeText(this, "Penolakan & alasan dikirim ke user", Toast.LENGTH_SHORT).show());
                    })
                    .setNegativeButton("Batal", null)
                    .show();
        });

        actionRow.addView(btnApprove);
        actionRow.addView(btnReject);
        root.addView(actionRow);

        card.addView(root);
        listContainer.addView(card);
    }

    private void addDocumentPreview(LinearLayout parent, String label, String base64Str) {
        TextView tvLabel = new TextView(this);
        tvLabel.setText(label);
        tvLabel.setTextSize(12f);
        tvLabel.setTypeface(null, android.graphics.Typeface.BOLD);
        tvLabel.setTextColor(Color.parseColor("#1C1B1F"));
        tvLabel.setPadding(0, 8, 0, 6);
        parent.addView(tvLabel);

        Bitmap bmp = decodeBase64(base64Str);
        if (bmp != null) {
            ImageView iv = new ImageView(this);
            iv.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 360));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageBitmap(bmp);
            parent.addView(iv);
        } else {
            TextView tvMissing = new TextView(this);
            tvMissing.setText("• Dokumen belum diunggah oleh pengguna.");
            tvMissing.setTextSize(12f);
            tvMissing.setTextColor(Color.parseColor("#C62828"));
            parent.addView(tvMissing);
        }
    }

    private Bitmap decodeBase64(String b64) {
        if (b64 == null || b64.trim().isEmpty()) return null;
        try {
            byte[] bytes = Base64.decode(b64, Base64.DEFAULT);
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        } catch (Exception e) {
            return null;
        }
    }
}