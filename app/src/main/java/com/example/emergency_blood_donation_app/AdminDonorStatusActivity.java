package com.example.emergency_blood_donation_app;

import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Layar Admin untuk melihat status kelayakan seluruh pendonor, mencari / memfilter,
 * dan membuka penangguhan (deferral) dengan alasan audit.
 * Mendukung deteksi 2 jenis penangguhan:
 * 1. Masa pemulihan wajib pasca-donor berhasil (Post-Donation Recovery Cooldown) -> Tombol buka penangguhan dikunci/disembunyikan.
 * 2. Penangguhan gagal checkup offline RS (Failed Offline Check-up Deferral) -> Admin dapat membuka penangguhan.
 */
public class AdminDonorStatusActivity extends AppCompatActivity {

    private static final String DB_URL = "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app";

    private static final String FILTER_ALL = "ALL";
    private static final String FILTER_DEFERRED = "DEFERRED";
    private static final String FILTER_ELIGIBLE = "ELIGIBLE";

    private DatabaseReference dbRef;
    private LinearLayout listContainer;
    private EditText etSearch;
    private Button btnFilterAll, btnFilterDeferred, btnFilterEligible;

    private DataSnapshot latestUsersSnap;
    private ValueEventListener usersListener;
    private String currentFilter = FILTER_ALL;
    private String searchQuery = "";
    private String adminUid = "";
    private String adminName = "Admin";

    private static class DonorDeferralInfo {
        boolean isDeferred;
        boolean isPostDonation;
        long remainingMs;
        String reason;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_donor_status);

        dbRef = FirebaseDatabase.getInstance(DB_URL).getReference();
        listContainer = findViewById(R.id.admin_donor_status_list);
        etSearch = findViewById(R.id.et_search_donor);
        btnFilterAll = findViewById(R.id.btn_filter_donor_all);
        btnFilterDeferred = findViewById(R.id.btn_filter_donor_deferred);
        btnFilterEligible = findViewById(R.id.btn_filter_donor_eligible);

        findViewById(R.id.btn_back_admin_donor_status).setOnClickListener(v -> {
            finish();
            overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
        });

        FirebaseUser adminUser = FirebaseAuth.getInstance().getCurrentUser();
        if (adminUser != null && adminUser.getUid() != null) {
            adminUid = adminUser.getUid();
            loadAdminName();
        }

        btnFilterAll.setOnClickListener(v -> setFilter(FILTER_ALL));
        btnFilterDeferred.setOnClickListener(v -> setFilter(FILTER_DEFERRED));
        btnFilterEligible.setOnClickListener(v -> setFilter(FILTER_ELIGIBLE));

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString().trim().toLowerCase(Locale.getDefault()) : "";
                renderDonors();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        usersListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (isFinishing() || isDestroyed()) return;
                latestUsersSnap = snapshot;
                renderDonors();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(AdminDonorStatusActivity.this,
                        "Gagal memuat data pendonor: " + error.getMessage(), Toast.LENGTH_SHORT).show();
            }
        };
        dbRef.child("Users").addValueEventListener(usersListener);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (dbRef != null && usersListener != null) {
            dbRef.child("Users").removeEventListener(usersListener);
        }
    }

    private void loadAdminName() {
        if (adminUid.isEmpty()) return;
        dbRef.child("Users").child(adminUid).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                String name = snapshot.child("name").getValue(String.class);
                if (name == null || name.trim().isEmpty()) {
                    name = snapshot.child("email").getValue(String.class);
                }
                if (name != null && !name.trim().isEmpty()) adminName = name;
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    private void setFilter(String filter) {
        currentFilter = filter;
        updateFilterButton(btnFilterAll, FILTER_ALL.equals(filter));
        updateFilterButton(btnFilterDeferred, FILTER_DEFERRED.equals(filter));
        updateFilterButton(btnFilterEligible, FILTER_ELIGIBLE.equals(filter));
        renderDonors();
    }

    private void updateFilterButton(Button btn, boolean active) {
        btn.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                Color.parseColor(active ? "#C62828" : "#E6E4E7")));
        btn.setTextColor(Color.parseColor(active ? "#FFFFFF" : "#1C1B1F"));
    }

    private DonorDeferralInfo evaluateDonorDeferral(DataSnapshot userSnap) {
        DonorDeferralInfo info = new DonorDeferralInfo();
        long now = System.currentTimeMillis();

        // 1. Check Post-Donation Recovery Cooldown fields
        Long cooldownUntil = userSnap.child("cooldownUntil").getValue(Long.class);
        Long nextEligibleDate = userSnap.child("nextEligibleDate").getValue(Long.class);
        String deferralType = userSnap.child("deferralType").getValue(String.class);
        String lastDonationAt = userSnap.child("lastDonationAt").getValue(String.class);
        if (lastDonationAt == null) {
            lastDonationAt = userSnap.child("lastDonationDate").getValue(String.class);
        }
        String deferralReason = userSnap.child("deferralReason").getValue(String.class);

        if (cooldownUntil != null && cooldownUntil > now) {
            info.isDeferred = true;
            info.isPostDonation = true;
            info.remainingMs = cooldownUntil - now;
            info.reason = (deferralReason != null && !deferralReason.isEmpty()) ? deferralReason : "Masa pemulihan wajib pasca-donor darah berhasil";
            return info;
        }

        if (nextEligibleDate != null && nextEligibleDate > now) {
            info.isDeferred = true;
            info.isPostDonation = true;
            info.remainingMs = nextEligibleDate - now;
            info.reason = (deferralReason != null && !deferralReason.isEmpty()) ? deferralReason : "Masa pemulihan wajib pasca-donor darah berhasil";
            return info;
        }

        if (deferralType != null) {
            String dtLower = deferralType.toLowerCase(Locale.getDefault());
            if (dtLower.contains("post") || dtLower.contains("success") || dtLower.contains("donation") || dtLower.contains("cooldown")) {
                info.isDeferred = true;
                info.isPostDonation = true;
                info.remainingMs = (cooldownUntil != null ? cooldownUntil : (nextEligibleDate != null ? nextEligibleDate : now + 60L*24L*3600L*1000L)) - now;
                info.reason = (deferralReason != null && !deferralReason.isEmpty()) ? deferralReason : "Masa pemulihan wajib pasca-donor darah berhasil";
                return info;
            }
        }

        // Check lastDonationDate 2-month mandatory recovery period rule
        Date lastDonDate = parseFlexibleDate(lastDonationAt);
        if (lastDonDate != null) {
            Calendar minNextCal = Calendar.getInstance();
            minNextCal.setTime(lastDonDate);
            minNextCal.add(Calendar.MONTH, 2);
            minNextCal.add(Calendar.DAY_OF_MONTH, 1);
            resetToStartOfDay(minNextCal);
            Calendar todayCal = Calendar.getInstance();
            resetToStartOfDay(todayCal);
            if (todayCal.before(minNextCal)) {
                info.isDeferred = true;
                info.isPostDonation = true;
                info.remainingMs = minNextCal.getTimeInMillis() - now;
                info.reason = "Masa pemulihan wajib 2 bulan pasca-donor terakhir (" + lastDonationAt + ")";
                return info;
            }
        }

        // 2. Check Failed Offline Check-up Deferral fields
        Long ineligibleUntil = userSnap.child("ineligibleUntil").getValue(Long.class);
        if (ineligibleUntil == null) {
            ineligibleUntil = userSnap.child("offlineDeferralUntil").getValue(Long.class);
        }
        String ineligibleReason = userSnap.child("ineligibleReason").getValue(String.class);
        if (ineligibleReason == null || ineligibleReason.isEmpty()) {
            ineligibleReason = userSnap.child("offlineDeferralReason").getValue(String.class);
        }

        if (ineligibleUntil != null && ineligibleUntil > now) {
            info.isDeferred = true;
            info.isPostDonation = false;
            info.remainingMs = ineligibleUntil - now;
            info.reason = (ineligibleReason != null && !ineligibleReason.isEmpty()) ? ineligibleReason : "Belum memenuhi syarat pemeriksaan fisik RS";
            return info;
        }

        info.isDeferred = false;
        return info;
    }

    private void renderDonors() {
        listContainer.removeAllViews();
        if (latestUsersSnap == null) return;

        int shown = 0;
        for (DataSnapshot userSnap : latestUsersSnap.getChildren()) {
            String uid = userSnap.getKey();
            if (uid == null) continue;

            String role = userSnap.child("role").getValue(String.class);
            if (!"DONOR".equalsIgnoreCase(role)) continue;

            String name = extractDonorName(userSnap);
            String email = valueOrDash(userSnap.child("email").getValue(String.class));
            String blood = valueOrDash(userSnap.child("bloodType").getValue(String.class));

            DonorDeferralInfo deferralInfo = evaluateDonorDeferral(userSnap);

            if (FILTER_DEFERRED.equals(currentFilter) && !deferralInfo.isDeferred) continue;
            if (FILTER_ELIGIBLE.equals(currentFilter) && deferralInfo.isDeferred) continue;

            if (!searchQuery.isEmpty()) {
                String haystack = (name + " " + email + " " + blood).toLowerCase(Locale.getDefault());
                if (!haystack.contains(searchQuery)) continue;
            }

            shown++;
            addDonorCard(uid, userSnap, name, email, blood, deferralInfo);
        }

        if (shown == 0) {
            TextView empty = new TextView(this);
            empty.setText("Tidak ada pendonor yang cocok dengan pencarian / filter ini.");
            empty.setTextColor(Color.parseColor("#667781"));
            empty.setTextSize(14f);
            empty.setPadding(dp(8), dp(32), dp(8), dp(32));
            empty.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
            listContainer.addView(empty);
        }
    }

    private void addDonorCard(String uid, DataSnapshot userSnap, String name, String email,
                              String blood, DonorDeferralInfo deferralInfo) {
        String isVerified = userSnap.child("isVerified").getValue(String.class);
        boolean verified = "true".equalsIgnoreCase(isVerified);
        boolean rejected = "rejected".equalsIgnoreCase(isVerified);

        MaterialCardView card = new MaterialCardView(this);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardParams.bottomMargin = dp(12);
        card.setLayoutParams(cardParams);
        card.setRadius(dp(14));
        card.setCardElevation(0f);
        card.setCardBackgroundColor(Color.parseColor("#FDF6F6"));
        card.setStrokeColor(Color.parseColor("#EFE2E2"));
        card.setStrokeWidth(1);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(14), dp(16), dp(14));

        // Baris nama + badge golongan darah
        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(android.view.Gravity.CENTER_VERTICAL);

        TextView tvName = new TextView(this);
        tvName.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tvName.setText(name);
        tvName.setTextSize(16f);
        tvName.setTypeface(null, android.graphics.Typeface.BOLD);
        tvName.setTextColor(Color.parseColor("#1C1B1F"));
        nameRow.addView(tvName);

        TextView tvBlood = new TextView(this);
        tvBlood.setText(blood);
        tvBlood.setTextSize(12f);
        tvBlood.setTypeface(null, android.graphics.Typeface.BOLD);
        tvBlood.setTextColor(Color.parseColor("#C62828"));
        tvBlood.setBackgroundResource(R.drawable.bg_badge_urgent);
        tvBlood.setPadding(dp(10), dp(4), dp(10), dp(4));
        nameRow.addView(tvBlood);
        root.addView(nameRow);

        TextView tvEmail = new TextView(this);
        tvEmail.setText(email);
        tvEmail.setTextSize(12.5f);
        tvEmail.setTextColor(Color.parseColor("#667781"));
        tvEmail.setPadding(0, dp(2), 0, dp(6));
        root.addView(tvEmail);

        // Status KYC
        TextView tvKyc = new TextView(this);
        String kycText;
        int kycColor;
        if (verified) {
            kycText = "KYC: Terverifikasi";
            kycColor = Color.parseColor("#2E7D32");
        } else if (rejected) {
            kycText = "KYC: Ditolak";
            kycColor = Color.parseColor("#C62828");
        } else {
            kycText = "KYC: Menunggu Verifikasi";
            kycColor = Color.parseColor("#E65100");
        }
        tvKyc.setText(kycText);
        tvKyc.setTextSize(12.5f);
        tvKyc.setTypeface(null, android.graphics.Typeface.BOLD);
        tvKyc.setTextColor(kycColor);
        root.addView(tvKyc);

        // Status kelayakan
        TextView tvEligibility = new TextView(this);
        if (deferralInfo.isDeferred) {
            tvEligibility.setText(deferralInfo.isPostDonation ? "Ditangguhkan (Pemulihan Donor Berhasil)" : "Tidak Layak / Ditangguhkan (Gagal Checkup)");
        } else {
            tvEligibility.setText("Layak Donor");
        }
        tvEligibility.setTextSize(13f);
        tvEligibility.setTypeface(null, android.graphics.Typeface.BOLD);
        tvEligibility.setTextColor(Color.parseColor(deferralInfo.isDeferred ? "#C62828" : "#2E7D32"));
        tvEligibility.setBackgroundResource(deferralInfo.isDeferred ? R.drawable.bg_badge_urgent : R.drawable.bg_badge_ok);
        tvEligibility.setPadding(dp(10), dp(5), dp(10), dp(5));
        LinearLayout.LayoutParams eligParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        eligParams.topMargin = dp(8);
        tvEligibility.setLayoutParams(eligParams);
        root.addView(tvEligibility);

        if (deferralInfo.isDeferred) {
            TextView tvRemaining = new TextView(this);
            tvRemaining.setText(formatRemaining(deferralInfo.remainingMs));
            tvRemaining.setTextSize(12.5f);
            tvRemaining.setTypeface(null, android.graphics.Typeface.BOLD);
            tvRemaining.setTextColor(Color.parseColor("#B5670F"));
            tvRemaining.setPadding(0, dp(6), 0, dp(2));
            root.addView(tvRemaining);

            if (deferralInfo.reason != null && !deferralInfo.reason.trim().isEmpty()) {
                TextView tvReason = new TextView(this);
                tvReason.setText("Alasan: " + deferralInfo.reason);
                tvReason.setTextSize(12.5f);
                tvReason.setTextColor(Color.parseColor("#424242"));
                tvReason.setPadding(0, dp(2), 0, dp(4));
                root.addView(tvReason);
            }

            if (deferralInfo.isPostDonation) {
                // Rule 2: Lock override button for successful donation cooldowns & show info notice
                TextView tvNotice = new TextView(this);
                tvNotice.setText("Masa pemulihan wajib pasca-donor berhasil (tidak dapat dibuka)");
                tvNotice.setTextSize(12f);
                tvNotice.setTypeface(null, android.graphics.Typeface.ITALIC);
                tvNotice.setTextColor(Color.parseColor("#B5670F"));
                tvNotice.setPadding(dp(10), dp(8), dp(10), dp(8));
                tvNotice.setBackgroundColor(Color.parseColor("#FFF3E0"));
                LinearLayout.LayoutParams noticeParams = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                noticeParams.topMargin = dp(8);
                tvNotice.setLayoutParams(noticeParams);
                root.addView(tvNotice);
            } else {
                // Rule 2: Allow override button ONLY for failed check-ups
                Button btnClear = new Button(this);
                LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(44));
                btnParams.topMargin = dp(8);
                btnClear.setLayoutParams(btnParams);
                btnClear.setText("Buka Penangguhan");
                btnClear.setAllCaps(false);
                btnClear.setTextSize(13f);
                btnClear.setTypeface(null, android.graphics.Typeface.BOLD);
                btnClear.setTextColor(Color.WHITE);
                btnClear.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                        Color.parseColor("#2E7D32")));
                btnClear.setOnClickListener(v -> showClearDeferralDialog(uid, name));
                root.addView(btnClear);
            }
        }

        card.addView(root);
        listContainer.addView(card);
    }

    private void showClearDeferralDialog(String donorUid, String donorName) {
        EditText inputReason = new EditText(this);
        inputReason.setHint("Contoh: Hasil pemeriksaan ulang sudah memenuhi syarat");
        inputReason.setMinLines(2);
        inputReason.setPadding(dp(16), dp(10), dp(16), dp(10));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Buka Penangguhan (" + donorName + ")")
                .setMessage("Masukkan alasan audit sebelum membuka penangguhan pendonor ini:")
                .setView(inputReason)
                .setPositiveButton("Buka Penangguhan", null)
                .setNegativeButton("Batal", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String reason = inputReason.getText().toString().trim();
                    if (reason.isEmpty()) {
                        Toast.makeText(this, "Alasan audit wajib diisi.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    clearDeferral(donorUid, reason, dialog);
                }));
        dialog.show();
    }

    private void clearDeferral(String donorUid, String reason, AlertDialog dialog) {
        Map<String, Object> updates = new HashMap<>();
        // Hapus penanda penangguhan gagal checkup agar pendonor bisa melamar lagi.
        updates.put("ineligibleUntil", null);
        updates.put("ineligibleReason", null);
        updates.put("ineligibleDurationText", null);
        updates.put("offlineDeferralUntil", null);
        updates.put("offlineDeferralReason", null);
        // Jejak audit.
        updates.put("deferralClearedBy", adminUid);
        updates.put("deferralClearedByName", adminName);
        updates.put("deferralClearedAt", System.currentTimeMillis());
        updates.put("deferralClearReason", reason);

        dbRef.child("Users").child(donorUid).updateChildren(updates)
                .addOnSuccessListener(aVoid -> {
                    dialog.dismiss();
                    Toast.makeText(this, "Penangguhan berhasil dibuka.", Toast.LENGTH_SHORT).show();
                })
                .addOnFailureListener(e -> Toast.makeText(this,
                        "Gagal membuka penangguhan: " + e.getMessage(), Toast.LENGTH_SHORT).show());
    }

    private String formatRemaining(long remainingMs) {
        long totalMinutes = remainingMs / 60000L;
        if (totalMinutes < 1) totalMinutes = 1;
        long totalHours = totalMinutes / 60L;
        long days = totalHours / 24L;
        long hours = totalHours % 24L;
        long minutes = totalMinutes % 60L;

        if (days > 0) {
            return "Sisa " + days + " hari " + hours + " jam";
        } else if (hours > 0) {
            return "Sisa " + hours + " jam " + minutes + " menit";
        } else {
            return "Sisa " + minutes + " menit";
        }
    }

    private void resetToStartOfDay(Calendar cal) {
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
    }

    private Date parseFlexibleDate(String raw) {
        if (raw == null) return null;
        String clean = raw.trim();
        if (clean.isEmpty() || "-".equals(clean) || clean.equalsIgnoreCase("Belum pernah donor")) {
            return null;
        }
        String[] patterns = {
                "dd MMM yyyy",
                "dd MMMM yyyy",
                "d MMM yyyy",
                "d MMMM yyyy",
                "yyyy-MM-dd",
                "dd/MM/yyyy",
                "dd-MM-yyyy"
        };
        Locale indonesianLocale = Locale.forLanguageTag("id-ID");
        Locale[] locales = {Locale.US, indonesianLocale, Locale.getDefault()};
        for (Locale loc : locales) {
            for (String pattern : patterns) {
                try {
                    SimpleDateFormat sdf = new SimpleDateFormat(pattern, loc);
                    sdf.setLenient(false);
                    return sdf.parse(clean);
                } catch (ParseException ignored) {}
            }
        }
        return null;
    }

    private String extractDonorName(DataSnapshot userSnap) {
        String name = userSnap.child("name").getValue(String.class);
        if (name == null || name.trim().isEmpty()) {
            name = userSnap.child("fullName").getValue(String.class);
        }
        if (name == null || name.trim().isEmpty()) {
            String email = userSnap.child("email").getValue(String.class);
            if (email != null && email.contains("@")) {
                name = email.substring(0, email.indexOf('@'));
            }
        }
        return (name != null && !name.trim().isEmpty()) ? name : "Pendonor";
    }

    private String valueOrDash(String value) {
        return (value != null && !value.trim().isEmpty()) ? value : "-";
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
