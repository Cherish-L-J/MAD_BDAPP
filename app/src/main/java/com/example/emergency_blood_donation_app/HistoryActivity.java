package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class HistoryActivity extends AppCompatActivity {

    private LinearLayout historyContainer;
    private DatabaseReference dbRef;

    // Admin UI elements
    private LinearLayout layoutAdminControls;
    private Button btnTabBroadcasts, btnTabDonations;
    private EditText etAdminSearch;
    private Spinner spinnerStatusFilter;
    private ScrollView scrollHistory;
    private TextView tvHistoryTitle, tvHistorySubtitle;

    private String adminCurrentTab = "BROADCASTS"; // "BROADCASTS" or "DONATIONS"
    private String adminSearchQuery = "";
    private String adminStatusFilter = "Semua";

    private final List<DonorHistoryEntry> adminBroadcastEntries = new ArrayList<>();
    private final List<DonorHistoryEntry> adminDonationEntries = new ArrayList<>();

    private static class DonorHistoryEntry {
        String idShort;
        String statusLabel;
        String dateStr;
        String hospitalName;
        String desc;
        String infoBody;
        String noteLabel;
        String noteBody;
        long timestamp;
        String rawStatus;
        String searchKey;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history);

        historyContainer = findViewById(R.id.history_container);
        scrollHistory = findViewById(R.id.scroll_history);
        layoutAdminControls = findViewById(R.id.layout_admin_controls);
        btnTabBroadcasts = findViewById(R.id.btn_tab_broadcasts);
        btnTabDonations = findViewById(R.id.btn_tab_donations);
        etAdminSearch = findViewById(R.id.et_admin_search);
        spinnerStatusFilter = findViewById(R.id.spinner_status_filter);
        tvHistoryTitle = findViewById(R.id.tv_history_title);
        tvHistorySubtitle = findViewById(R.id.tv_history_subtitle);

        ImageView btnBack = findViewById(R.id.btn_history_back);
        if (btnBack != null) btnBack.setOnClickListener(v -> finish());

        dbRef = FirebaseDatabase.getInstance(
                        "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app")
                .getReference();

        if (DemoSessionManager.isDemoMode()) {
            addHistoryItem(
                    "DNR-482-0921", "BERHASIL", "12 Sep 2026", "RS Siloam Cikarang",
                    "Donor Darah · O+ · 350 ml",
                    "Tanggal Donor: 12 Sep 2026\nRumah Sakit: RS Siloam Cikarang\nGolongan Darah: O+\nStatus: Selesai & Terverifikasi",
                    "INFORMASI PASCA-DONOR",
                    "Donasi darah Anda telah tercatat. Pastikan istirahat cukup dan perbanyak konsumsi air putih."
            );
            return;
        }

        FirebaseAuth auth = FirebaseAuth.getInstance();
        if (auth.getCurrentUser() == null) {
            showEmpty("Silakan login untuk melihat riwayat.");
            return;
        }

        String uid = auth.getCurrentUser().getUid();
        showLoading();

        dbRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot rootSnap) {
                if (isFinishing() || isDestroyed()) return;
                String userRole = rootSnap.child("Users").child(uid).child("role").getValue(String.class);
                if (userRole == null) userRole = "DONOR";

                if ("ADMIN".equalsIgnoreCase(userRole)) {
                    setupAdminUI();
                    loadAdminGlobalHistory(rootSnap);
                } else if ("HOSPITAL".equalsIgnoreCase(userRole)) {
                    if (tvHistoryTitle != null) tvHistoryTitle.setText("Riwayat Broadcast RS");
                    if (tvHistorySubtitle != null) tvHistorySubtitle.setText("Daftar siaran darurat selesai / dibatalkan");
                    loadHospitalBroadcastHistory(rootSnap, uid);
                } else {
                    if (tvHistoryTitle != null) tvHistoryTitle.setText("Riwayat Donor");
                    if (tvHistorySubtitle != null) tvHistorySubtitle.setText("Semua riwayat donor kamu");
                    loadDonorHistory(rootSnap, uid);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                historyContainer.removeAllViews();
                showEmpty("Gagal memuat riwayat: " + error.getMessage());
            }
        });
    }

    private void setupAdminUI() {
        if (layoutAdminControls != null) {
            layoutAdminControls.setVisibility(View.VISIBLE);
        }
        if (tvHistoryTitle != null) tvHistoryTitle.setText("Riwayat Global Admin");
        if (tvHistorySubtitle != null) tvHistorySubtitle.setText("Semua siaran RS dan riwayat donasi pendonor");

        // Adjust ScrollView top margin for admin controls
        if (scrollHistory != null) {
            ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) scrollHistory.getLayoutParams();
            float density = getResources().getDisplayMetrics().density;
            params.topMargin = Math.round(165 * density);
            scrollHistory.setLayoutParams(params);
        }

        btnTabBroadcasts.setOnClickListener(v -> {
            adminCurrentTab = "BROADCASTS";
            updateAdminTabButtons();
            renderAdminHistoryUI();
        });

        btnTabDonations.setOnClickListener(v -> {
            adminCurrentTab = "DONATIONS";
            updateAdminTabButtons();
            renderAdminHistoryUI();
        });

        etAdminSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                adminSearchQuery = s.toString().trim().toLowerCase();
                renderAdminHistoryUI();
            }
        });

        String[] statuses = {"Semua", "Berhasil", "Dibatalkan", "Gagal", "Berjalan"};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, statuses);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerStatusFilter.setAdapter(adapter);
        spinnerStatusFilter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                adminStatusFilter = statuses[position];
                renderAdminHistoryUI();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private void updateAdminTabButtons() {
        boolean isBroadcasts = "BROADCASTS".equals(adminCurrentTab);
        btnTabBroadcasts.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.parseColor(isBroadcasts ? "#C62828" : "#E5E7EB")));
        btnTabBroadcasts.setTextColor(Color.parseColor(isBroadcasts ? "#FFFFFF" : "#333333"));

        btnTabDonations.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.parseColor(!isBroadcasts ? "#C62828" : "#E5E7EB")));
        btnTabDonations.setTextColor(Color.parseColor(!isBroadcasts ? "#FFFFFF" : "#333333"));
    }

    private void loadDonorHistory(DataSnapshot rootSnap, String uid) {
        historyContainer.removeAllViews();

        List<DonorHistoryEntry> entries = new ArrayList<>();
        Set<String> recordedRequestIds = new HashSet<>();

        DataSnapshot historySnap = rootSnap.child("donorHistory").child(uid);
        for (DataSnapshot child : historySnap.getChildren()) {
            String reqId = child.child("requestId").getValue(String.class);
            if (reqId != null && !reqId.isEmpty()) {
                recordedRequestIds.add(reqId);
            }

            String hospital        = child.child("hospitalName").getValue(String.class);
            String blood           = child.child("bloodType").getValue(String.class);
            String date            = child.child("date").getValue(String.class);
            String time            = child.child("arriveTime").getValue(String.class);
            String rawStatus       = child.child("status").getValue(String.class);
            String rejectionReason = child.child("rejectionReason").getValue(String.class);
            String cancelReason    = child.child("cancelReason").getValue(String.class);
            String cancelledBy     = child.child("cancelledBy").getValue(String.class);
            Long cancelledAt       = child.child("cancelledAt").getValue(Long.class);
            Long ts                = child.child("timestamp").getValue(Long.class);

            String idShort = child.getKey() != null
                    ? "DNR-" + child.getKey().substring(0, Math.min(child.getKey().length(), 6)).toUpperCase()
                    : "DNR-";

            entries.add(buildDonorEntry(
                    idShort,
                    rawStatus,
                    hospital,
                    blood,
                    date,
                    time,
                    rejectionReason,
                    cancelReason,
                    cancelledBy,
                    cancelledAt != null ? cancelledAt : 0L,
                    ts != null ? ts : 0L
            ));
        }

        SimpleDateFormat dateFmt = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault());
        SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm", Locale.getDefault());

        for (DataSnapshot reqAppRoot : rootSnap.child("applicants").getChildren()) {
            String reqId = reqAppRoot.getKey();
            if (reqId == null || recordedRequestIds.contains(reqId)) continue;

            DataSnapshot appSnap = reqAppRoot.child(uid);
            if (!appSnap.exists()) continue;

            String appStatus = appSnap.child("status").getValue(String.class);
            boolean isOldFailed = "NOT_ELIGIBLE".equalsIgnoreCase(appStatus)
                    || "REJECTED".equalsIgnoreCase(appStatus)
                    || "GAGAL".equalsIgnoreCase(appStatus);
            boolean isOldCancelled = "CANCELLED".equalsIgnoreCase(appStatus)
                    || "DIBATALKAN".equalsIgnoreCase(appStatus);

            if (!isOldFailed && !isOldCancelled) continue;

            DataSnapshot reqInfo = rootSnap.child("emergency_requests").child(reqId);
            String hospital = appSnap.child("hospitalName").getValue(String.class);
            if (hospital == null || hospital.isEmpty()) {
                hospital = reqInfo.child("hospitalName").getValue(String.class);
            }
            String blood = appSnap.child("bloodType").getValue(String.class);
            if (blood == null || blood.isEmpty()) {
                blood = rootSnap.child("Users").child(uid).child("bloodType").getValue(String.class);
            }

            Long applyTs = appSnap.child("applyTime").getValue(Long.class);
            if (applyTs == null) applyTs = reqInfo.child("timestamp").getValue(Long.class);
            long tsVal = applyTs != null ? applyTs : 0L;

            String dateStr = tsVal > 0 ? dateFmt.format(new Date(tsVal)) : "—";
            String timeStr = appSnap.child("arriveTime").getValue(String.class);
            if ((timeStr == null || timeStr.isEmpty()) && tsVal > 0) {
                timeStr = timeFmt.format(new Date(tsVal));
            }

            String reason = appSnap.child("rejectionReason").getValue(String.class);
            String cancelReason = appSnap.child("cancelReason").getValue(String.class);
            String cancelledBy = appSnap.child("cancelledBy").getValue(String.class);
            Long cancelledAt = appSnap.child("cancelledAt").getValue(Long.class);
            String idShort = "DNR-" + reqId.substring(0, Math.min(reqId.length(), 6)).toUpperCase();

            entries.add(buildDonorEntry(
                    idShort,
                    appStatus,
                    hospital,
                    blood,
                    dateStr,
                    timeStr,
                    reason,
                    cancelReason,
                    cancelledBy,
                    cancelledAt != null ? cancelledAt : 0L,
                    tsVal
            ));
        }

        if (entries.isEmpty()) {
            showEmpty("Belum ada riwayat donor.");
            return;
        }

        entries.sort((a, b) -> Long.compare(b.timestamp, a.timestamp));

        for (DonorHistoryEntry item : entries) {
            addHistoryItem(
                    item.idShort,
                    item.statusLabel,
                    item.dateStr,
                    item.hospitalName,
                    item.desc,
                    item.infoBody,
                    item.noteLabel,
                    item.noteBody
            );
        }
    }

    private void loadAdminGlobalHistory(DataSnapshot rootSnap) {
        adminBroadcastEntries.clear();
        adminDonationEntries.clear();

        SimpleDateFormat dateFmt = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault());
        SimpleDateFormat fullFmt = new SimpleDateFormat("dd MMM yyyy · HH:mm", Locale.getDefault());

        // 1. Load all hospital broadcasts from emergency_requests
        for (DataSnapshot req : rootSnap.child("emergency_requests").getChildren()) {
            String reqId = req.getKey() != null ? req.getKey() : "";
            String status = req.child("status").getValue(String.class);
            if (status == null) status = "ACTIVE";

            boolean isCancelled = "CANCELLED".equals(status);
            boolean isCompleted = "COMPLETED".equals(status);
            String statusLabel = isCancelled ? "DIBATALKAN" : (isCompleted ? "BERHASIL" : "BERJALAN");

            String blood = req.child("bloodType").getValue(String.class);
            Long bags = req.child("bagsNeeded").getValue(Long.class);
            if (bags == null) bags = req.child("targetBags").getValue(Long.class);
            Long collected = req.child("collectedBags").getValue(Long.class);
            if (collected == null) collected = 0L;

            String urgencyLabel = req.child("urgencyLabel").getValue(String.class);
            String message = req.child("message").getValue(String.class);
            String cancelReason = req.child("cancelReason").getValue(String.class);
            String cancelledBy = req.child("cancelledBy").getValue(String.class);

            String hospId = req.child("hospitalId").getValue(String.class);
            String hospitalName = req.child("hospitalName").getValue(String.class);
            if ((hospitalName == null || hospitalName.isEmpty()) && hospId != null) {
                hospitalName = rootSnap.child("Users").child(hospId).child("name").getValue(String.class);
            }
            if (hospitalName == null || hospitalName.isEmpty()) hospitalName = "Rumah Sakit";

            Long createdTs = req.child("timestamp").getValue(Long.class);
            Long completedTs = req.child("completedAt").getValue(Long.class);
            Long cancelledTs = req.child("cancelledAt").getValue(Long.class);

            long tsVal = createdTs != null ? createdTs : System.currentTimeMillis();
            long endTs = isCancelled
                    ? (cancelledTs != null ? cancelledTs : tsVal)
                    : (isCompleted && completedTs != null ? completedTs : tsVal);

            String dateShort = dateFmt.format(new Date(endTs));
            String createdStr = (createdTs != null && createdTs > 0) ? fullFmt.format(new Date(createdTs)) : "-";

            String bStr = blood != null ? blood : "-";
            long bagCount = bags != null ? bags : 1;
            String title = hospitalName + " (" + bStr + " · " + collected + "/" + bagCount + " Kantong)";
            String desc = (urgencyLabel != null && !urgencyLabel.isEmpty() ? urgencyLabel + " · " : "")
                    + (isCancelled ? "Broadcast Dibatalkan" : (isCompleted ? "Broadcast Selesai" : "Broadcast Berjalan"));

            String idShort = !reqId.isEmpty()
                    ? "REQ-" + reqId.substring(0, Math.min(reqId.length(), 6)).toUpperCase()
                    : "REQ-";

            StringBuilder participantsBuilder = new StringBuilder();
            DataSnapshot appSnapRoot = rootSnap.child("applicants").child(reqId);
            for (DataSnapshot appChild : appSnapRoot.getChildren()) {
                String dUid = appChild.getKey();
                String dName = rootSnap.child("Users").child(dUid != null ? dUid : "").child("name").getValue(String.class);
                String aStatus = appChild.child("status").getValue(String.class);
                if (dName != null && !dName.isEmpty()) {
                    participantsBuilder.append("\n- ").append(dName).append(" (Status: ").append(aStatus != null ? aStatus : "PENDING").append(")");
                }
            }
            String participantsStr = participantsBuilder.length() > 0 ? participantsBuilder.toString() : "\n- Belum ada pendaftar";

            String infoBody = "Rumah Sakit: " + hospitalName + "\n"
                    + "Golongan Darah: " + bStr + " (" + collected + "/" + bagCount + " kantong terkumpul)\n"
                    + "Tingkat Urgensi: " + (urgencyLabel != null ? urgencyLabel : "-") + "\n"
                    + "Waktu Dibuat: " + createdStr + "\n"
                    + "Status: " + statusLabel
                    + (isCancelled && cancelledBy != null && !cancelledBy.isEmpty() ? "\nDibatalkan Oleh: " + cancelledBy : "")
                    + "\nDaftar Partisipan / Pengaju:" + participantsStr;

            String noteLabel = isCancelled ? "STATUS PEMBATALAN BROADCAST" : "CATATAN & PARTISIPAN";
            String noteBody = isCancelled
                    ? "Alasan Pembatalan:\n" + (cancelReason != null && !cancelReason.isEmpty() ? cancelReason : "Broadcast dibatalkan oleh pihak rumah sakit.")
                      + (cancelledBy != null && !cancelledBy.isEmpty() ? "\n\nDibatalkan oleh: " + cancelledBy : "")
                      + (cancelledTs != null && cancelledTs > 0 ? "\nWaktu: " + fullFmt.format(new Date(cancelledTs)) : "")
                    : ((message != null && !message.isEmpty()) ? "Catatan: " + message : "Kebutuhan darah dipantau secara real-time.");

            DonorHistoryEntry entry = new DonorHistoryEntry();
            entry.idShort = idShort;
            entry.statusLabel = statusLabel;
            entry.dateStr = dateShort;
            entry.hospitalName = title;
            entry.desc = desc;
            entry.infoBody = infoBody;
            entry.noteLabel = noteLabel;
            entry.noteBody = noteBody;
            entry.timestamp = endTs;
            entry.rawStatus = status;
            entry.searchKey = (hospitalName + " " + bStr + " " + idShort + " " + statusLabel + " " + desc).toLowerCase();
            adminBroadcastEntries.add(entry);
        }

        // 2. Load all donor history records from donorHistory
        DataSnapshot donorHistoryRoot = rootSnap.child("donorHistory");
        for (DataSnapshot donorSnap : donorHistoryRoot.getChildren()) {
            String donorUid = donorSnap.getKey();
            String donorName = rootSnap.child("Users").child(donorUid != null ? donorUid : "").child("name").getValue(String.class);
            if (donorName == null || donorName.isEmpty()) donorName = "Pendonor";

            for (DataSnapshot child : donorSnap.getChildren()) {
                String hospital = child.child("hospitalName").getValue(String.class);
                String blood = child.child("bloodType").getValue(String.class);
                String date = child.child("date").getValue(String.class);
                String time = child.child("arriveTime").getValue(String.class);
                String rawStatus = child.child("status").getValue(String.class);
                String rejectionReason = child.child("rejectionReason").getValue(String.class);
                String cancelReason = child.child("cancelReason").getValue(String.class);
                String cancelledBy = child.child("cancelledBy").getValue(String.class);
                Long cancelledAt = child.child("cancelledAt").getValue(Long.class);
                Long ts = child.child("timestamp").getValue(Long.class);

                String idShort = child.getKey() != null
                        ? "DNR-" + child.getKey().substring(0, Math.min(child.getKey().length(), 6)).toUpperCase()
                        : "DNR-";

                DonorHistoryEntry entry = buildDonorEntry(
                        idShort, rawStatus, hospital, blood, date, time,
                        rejectionReason, cancelReason, cancelledBy,
                        cancelledAt != null ? cancelledAt : 0L,
                        ts != null ? ts : 0L
                );
                // Make Donor Name Prominent: "<Donor Name> → <Hospital Name>"
                entry.hospitalName = donorName + " → " + entry.hospitalName;
                entry.searchKey = (entry.hospitalName + " " + donorName + " " + blood + " " + idShort + " " + entry.statusLabel).toLowerCase();
                adminDonationEntries.add(entry);
            }
        }

        // 3. Load active/ongoing applications from applicants
        DataSnapshot applicantsRoot = rootSnap.child("applicants");
        for (DataSnapshot reqAppRoot : applicantsRoot.getChildren()) {
            String reqId = reqAppRoot.getKey();
            DataSnapshot reqInfo = rootSnap.child("emergency_requests").child(reqId != null ? reqId : "");
            String reqHospital = reqInfo.child("hospitalName").getValue(String.class);
            if (reqHospital == null || reqHospital.isEmpty()) reqHospital = "Rumah Sakit";
            String reqBlood = reqInfo.child("bloodType").getValue(String.class);

            for (DataSnapshot appSnap : reqAppRoot.getChildren()) {
                String donorUid = appSnap.getKey();
                String appStatus = appSnap.child("status").getValue(String.class);
                if (appStatus == null) appStatus = "PENDING";

                String donorName = rootSnap.child("Users").child(donorUid != null ? donorUid : "").child("name").getValue(String.class);
                if (donorName == null || donorName.isEmpty()) donorName = "Pendonor";

                String hospital = appSnap.child("hospitalName").getValue(String.class);
                if (hospital == null || hospital.isEmpty()) hospital = reqHospital;
                String blood = appSnap.child("bloodType").getValue(String.class);
                if (blood == null || blood.isEmpty()) blood = reqBlood;

                Long applyTs = appSnap.child("applyTime").getValue(Long.class);
                if (applyTs == null) applyTs = reqInfo.child("timestamp").getValue(Long.class);
                long tsVal = applyTs != null ? applyTs : System.currentTimeMillis();

                String dateStr = dateFmt.format(new Date(tsVal));

                String idShort = "APP-" + (reqId != null && reqId.length() >= 4 ? reqId.substring(0, 4) : "REQ") + "-" + (donorUid != null && donorUid.length() >= 4 ? donorUid.substring(0, 4) : "DNR");

                String statusLabel = "BERJALAN";
                if ("COMPLETED".equalsIgnoreCase(appStatus)) statusLabel = "BERHASIL";
                else if ("CANCELLED".equalsIgnoreCase(appStatus) || "DIBATALKAN".equalsIgnoreCase(appStatus)) statusLabel = "DIBATALKAN";
                else if ("NOT_ELIGIBLE".equalsIgnoreCase(appStatus) || "REJECTED".equalsIgnoreCase(appStatus) || "GAGAL".equalsIgnoreCase(appStatus)) statusLabel = "GAGAL";

                String infoBody = "Pendonor: " + donorName + "\n"
                        + "Rumah Sakit: " + hospital + "\n"
                        + "Golongan Darah: " + (blood != null ? blood : "-") + "\n"
                        + "Waktu Pengajuan: " + fullFmt.format(new Date(tsVal)) + "\n"
                        + "Status Pengajuan: " + appStatus;

                DonorHistoryEntry entry = new DonorHistoryEntry();
                entry.idShort = idShort;
                entry.statusLabel = statusLabel;
                entry.dateStr = dateStr;
                // Make Donor Name Prominent: "<Donor Name> → <Hospital Name>"
                entry.hospitalName = donorName + " → " + hospital;
                entry.desc = "Pengajuan Donasi · " + (blood != null ? blood : "-") + " · Status: " + appStatus;
                entry.infoBody = infoBody;
                entry.noteLabel = "STATUS PROSES DONASI";
                entry.noteBody = "Pengajuan sedang berlangsung atau tercatat dalam sistem dengan status: " + appStatus;
                entry.timestamp = tsVal;
                entry.rawStatus = appStatus;
                entry.searchKey = (hospital + " " + donorName + " " + blood + " " + idShort + " " + statusLabel + " " + appStatus).toLowerCase();

                adminDonationEntries.add(entry);
            }
        }

        adminBroadcastEntries.sort((a, b) -> Long.compare(b.timestamp, a.timestamp));
        adminDonationEntries.sort((a, b) -> Long.compare(b.timestamp, a.timestamp));

        renderAdminHistoryUI();
    }

    private void renderAdminHistoryUI() {
        historyContainer.removeAllViews();
        List<DonorHistoryEntry> sourceList = "BROADCASTS".equals(adminCurrentTab) ? adminBroadcastEntries : adminDonationEntries;
        List<DonorHistoryEntry> filtered = new ArrayList<>();

        for (DonorHistoryEntry item : sourceList) {
            // Apply search filter
            if (!adminSearchQuery.isEmpty()) {
                if (item.searchKey == null || !item.searchKey.contains(adminSearchQuery)) {
                    continue;
                }
            }
            // Apply status filter
            if (!"Semua".equals(adminStatusFilter)) {
                boolean match = false;
                if ("Berhasil".equalsIgnoreCase(adminStatusFilter) && "BERHASIL".equalsIgnoreCase(item.statusLabel)) match = true;
                else if ("Dibatalkan".equalsIgnoreCase(adminStatusFilter) && "DIBATALKAN".equalsIgnoreCase(item.statusLabel)) match = true;
                else if ("Gagal".equalsIgnoreCase(adminStatusFilter) && "GAGAL".equalsIgnoreCase(item.statusLabel)) match = true;
                else if ("Berjalan".equalsIgnoreCase(adminStatusFilter) && "BERJALAN".equalsIgnoreCase(item.statusLabel)) match = true;
                if (!match) continue;
            }
            filtered.add(item);
        }

        if (filtered.isEmpty()) {
            showEmpty("Tidak ada data riwayat yang sesuai dengan filter.");
            return;
        }

        for (DonorHistoryEntry item : filtered) {
            addHistoryItem(
                    item.idShort,
                    item.statusLabel,
                    item.dateStr,
                    item.hospitalName,
                    item.desc,
                    item.infoBody,
                    item.noteLabel,
                    item.noteBody
            );
        }
    }

    private DonorHistoryEntry buildDonorEntry(String idShort, String rawStatus, String hospital,
                                              String blood, String date, String time,
                                              String rejectionReason, String cancelReason,
                                              String cancelledBy, long cancelledAt, long timestamp) {
        boolean isCancelled = "DIBATALKAN".equalsIgnoreCase(rawStatus)
                || "CANCELLED".equalsIgnoreCase(rawStatus);
        boolean isFailed = "GAGAL".equalsIgnoreCase(rawStatus)
                || "NOT_ELIGIBLE".equalsIgnoreCase(rawStatus)
                || "REJECTED".equalsIgnoreCase(rawStatus);
        boolean isOngoing = "PENDING".equalsIgnoreCase(rawStatus)
                || "APPROVED".equalsIgnoreCase(rawStatus)
                || "ARRIVED".equalsIgnoreCase(rawStatus)
                || "DONATING".equalsIgnoreCase(rawStatus)
                || "BERJALAN".equalsIgnoreCase(rawStatus);

        String statusLabel = isCancelled ? "DIBATALKAN" : (isFailed ? "GAGAL" : (isOngoing ? "BERJALAN" : "BERHASIL"));

        String hName = (hospital != null && !hospital.isEmpty()) ? hospital : "Rumah Sakit";
        String bStr  = (blood != null && !blood.isEmpty()) ? blood : "—";
        String dStr  = (date != null && !date.isEmpty()) ? date : "—";
        String tStr  = (time != null && !time.isEmpty()) ? time : "-";

        String prefixDesc = isCancelled ? "Sesi Dibatalkan · "
                : (isFailed ? "Pemeriksaan Offline · " : (isOngoing ? "Proses Berjalan · " : "Donor Darah · "));
        String desc = prefixDesc + bStr + (time != null && !time.isEmpty() ? " · pukul " + time : "");

        SimpleDateFormat fullFmt = new SimpleDateFormat("dd MMM yyyy · HH:mm", Locale.getDefault());
        String cancelledAtStr = cancelledAt > 0 ? fullFmt.format(new Date(cancelledAt)) : tStr;

        String sessionStatusText = isCancelled ? "Sesi Donor Dibatalkan"
                : (isFailed ? "Tidak Lolos Skrining Offline" : (isOngoing ? "Sedang Berjalan (" + rawStatus + ")" : "Donor Darah Selesai"));

        String infoBody = "Tanggal: " + dStr + "\n"
                + "Waktu Tercatat: " + tStr + "\n"
                + "Rumah Sakit: " + hName + "\n"
                + "Golongan Darah: " + bStr + "\n"
                + "Status Sesi: " + sessionStatusText
                + (isCancelled && cancelledBy != null && !cancelledBy.isEmpty() ? "\nDibatalkan Oleh: " + cancelledBy : "")
                + (isCancelled && cancelledAt > 0 ? "\nWaktu Pembatalan: " + cancelledAtStr : "");

        String noteLabel;
        String noteBody;
        if (isCancelled) {
            noteLabel = "KETERANGAN PEMBATALAN";
            String reasonText = (cancelReason != null && !cancelReason.isEmpty()) ? cancelReason
                    : ((rejectionReason != null && !rejectionReason.isEmpty()) ? rejectionReason : "Sesi donor darah ini dibatalkan sebelum proses pengambilan darah dilakukan.");
            noteBody = "Alasan Pembatalan:\n" + reasonText
                    + (cancelledBy != null && !cancelledBy.isEmpty() ? "\n\nDibatalkan oleh: " + cancelledBy : "")
                    + (cancelledAt > 0 ? "\nWaktu: " + cancelledAtStr : "");
        } else if (isFailed) {
            noteLabel = "ALASAN GAGAL PEMERIKSAAN / CHECK-UP";
            noteBody = (rejectionReason != null && !rejectionReason.isEmpty())
                    ? rejectionReason + "\n\nAnda dapat mencoba mendonorkan darah kembali setelah kondisi fisik pulih (penangguhan sementara 24 jam)."
                    : "Hasil skrining kesehatan offline / check-up belum memenuhi standar kelayakan donor saat itu.";
        } else if (isOngoing) {
            noteLabel = "STATUS PROSES DONASI";
            noteBody = "Donasi atau pengajuan ini sedang dalam tahap proses (" + rawStatus + "). Silakan ikuti instruksi di lokasi rumah sakit.";
        } else {
            noteLabel = "INFORMASI & CATATAN DONOR";
            noteBody = "Kontribusi donasi darah telah diverifikasi oleh pihak " + hName
                    + ".\n\nTerima kasih atas kepedulian Anda menyelamatkan sesama.";
        }

        DonorHistoryEntry entry = new DonorHistoryEntry();
        entry.idShort = idShort;
        entry.statusLabel = statusLabel;
        entry.dateStr = dStr;
        entry.hospitalName = hName;
        entry.desc = desc;
        entry.infoBody = infoBody;
        entry.noteLabel = noteLabel;
        entry.noteBody = noteBody;
        entry.timestamp = timestamp;
        entry.rawStatus = rawStatus;
        return entry;
    }

    private void loadHospitalBroadcastHistory(DataSnapshot rootSnap, String hospitalUid) {
        historyContainer.removeAllViews();

        List<DataSnapshot> reqItems = new ArrayList<>();
        for (DataSnapshot req : rootSnap.child("emergency_requests").getChildren()) {
            String hId = req.child("hospitalId").getValue(String.class);
            String status = req.child("status").getValue(String.class);
            if (!hospitalUid.equals(hId)) continue;
            if ("COMPLETED".equals(status) || "CANCELLED".equals(status)) {
                reqItems.add(req);
            }
        }

        if (reqItems.isEmpty()) {
            showEmpty("Belum ada riwayat siaran darurat yang selesai atau dibatalkan.");
            return;
        }

        reqItems.sort((a, b) -> {
            Long t1 = getEffectiveTime(a);
            Long t2 = getEffectiveTime(b);
            return Long.compare(t2, t1);
        });

        SimpleDateFormat dateFmt = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault());
        SimpleDateFormat fullFmt = new SimpleDateFormat("dd MMM yyyy · HH:mm", Locale.getDefault());

        for (DataSnapshot req : reqItems) {
            String reqId = req.getKey() != null ? req.getKey() : "";
            String status = req.child("status").getValue(String.class);
            boolean isCancelled = "CANCELLED".equals(status);
            String statusLabel = isCancelled ? "DIBATALKAN" : "BERHASIL";

            String blood = req.child("bloodType").getValue(String.class);
            Long bags = req.child("bagsNeeded").getValue(Long.class);
            String urgencyLabel = req.child("urgencyLabel").getValue(String.class);
            String message = req.child("message").getValue(String.class);
            String cancelReason = req.child("cancelReason").getValue(String.class);
            String cancelledBy = req.child("cancelledBy").getValue(String.class);

            Long createdTs = req.child("timestamp").getValue(Long.class);
            Long completedTs = req.child("completedAt").getValue(Long.class);
            Long cancelledTs = req.child("cancelledAt").getValue(Long.class);

            long endTs = isCancelled
                    ? (cancelledTs != null ? cancelledTs : (createdTs != null ? createdTs : System.currentTimeMillis()))
                    : (completedTs != null ? completedTs : (createdTs != null ? createdTs : System.currentTimeMillis()));

            String dateShort = dateFmt.format(new Date(endTs));
            String createdStr = (createdTs != null && createdTs > 0) ? fullFmt.format(new Date(createdTs)) : "-";
            String endStr = fullFmt.format(new Date(endTs));

            String bStr = blood != null ? blood : "-";
            long bagCount = bags != null ? bags : 1;
            String title = "Kebutuhan Darah " + bStr + " (" + bagCount + " Kantong)";
            String desc = (urgencyLabel != null && !urgencyLabel.isEmpty() ? urgencyLabel + " · " : "")
                    + (isCancelled ? "Dibatalkan pada " + endStr : "Selesai pada " + endStr);

            String idShort = !reqId.isEmpty()
                    ? "REQ-" + reqId.substring(0, Math.min(reqId.length(), 6)).toUpperCase()
                    : "REQ-";

            String selectedDonorUid = req.child("selectedDonorUid").getValue(String.class);
            String donorLine = "";
            if (!isCancelled && selectedDonorUid != null && !selectedDonorUid.isEmpty()) {
                String dName = rootSnap.child("Users").child(selectedDonorUid).child("name").getValue(String.class);
                if (dName != null && !dName.isEmpty()) {
                    donorLine = "\nPendonor Terverifikasi: " + dName;
                }
            }

            String infoBody = "Golongan Darah: " + bStr + " (" + bagCount + " kantong)\n"
                    + "Tingkat Urgensi: " + (urgencyLabel != null ? urgencyLabel : "Darurat") + "\n"
                    + "Waktu Siaran Dibuat: " + createdStr + "\n"
                    + (isCancelled ? "Waktu Dibatalkan: " + endStr : "Waktu Kasus Selesai: " + endStr)
                    + (cancelledBy != null && !cancelledBy.isEmpty() ? "\nDibatalkan Oleh: " + cancelledBy : "")
                    + donorLine;

            String noteLabel = isCancelled ? "STATUS PEMBATALAN SIARAN" : "CATATAN KASUS";
            String noteBody = isCancelled
                    ? "Alasan Pembatalan:\n" + (cancelReason != null && !cancelReason.isEmpty() ? cancelReason : "Siaran permintaan darurat ini telah dibatalkan oleh pihak rumah sakit dan tidak lagi tampil kepada pendonor.")
                      + (cancelledBy != null && !cancelledBy.isEmpty() ? "\n\nDibatalkan oleh: " + cancelledBy : "")
                      + (cancelledTs != null && cancelledTs > 0 ? "\nWaktu: " + fullFmt.format(new Date(cancelledTs)) : "")
                    : ((message != null && !message.isEmpty())
                    ? "Catatan Permintaan: " + message + "\n\nKebutuhan darah telah terpenuhi dan kasus ditutup."
                    : "Kebutuhan darah pada permintaan darurat ini telah terpenuhi dan kasus ditutup.");

            addHistoryItem(idShort, statusLabel, dateShort, title, desc, infoBody, noteLabel, noteBody);
        }
    }

    private long getEffectiveTime(DataSnapshot req) {
        Long c = req.child("completedAt").getValue(Long.class);
        if (c != null) return c;
        Long x = req.child("cancelledAt").getValue(Long.class);
        if (x != null) return x;
        Long t = req.child("timestamp").getValue(Long.class);
        return t != null ? t : 0L;
    }

    private void addHistoryItem(String id, String statusLabel, String date, String hospital, String desc,
                                String infoBody, String noteLabel, String noteBody) {
        View view = LayoutInflater.from(this)
                .inflate(R.layout.item_history, historyContainer, false);

        TextView tvId          = view.findViewById(R.id.tv_history_id);
        TextView tvStatusBadge = view.findViewById(R.id.tv_history_status_badge);
        TextView tvDate        = view.findViewById(R.id.tv_history_date);
        TextView tvHospital    = view.findViewById(R.id.tv_history_hospital);
        TextView tvDesc        = view.findViewById(R.id.tv_history_desc);

        tvId.setText(id);
        tvDate.setText(date);
        tvHospital.setText(hospital);
        tvDesc.setText(desc);

        if (tvStatusBadge != null) {
            tvStatusBadge.setText(statusLabel);
            if ("BERHASIL".equalsIgnoreCase(statusLabel)) {
                tvStatusBadge.setBackgroundColor(Color.parseColor("#E8F5E9"));
                tvStatusBadge.setTextColor(Color.parseColor("#2E7D32"));
            } else if ("DIBATALKAN".equalsIgnoreCase(statusLabel)) {
                tvStatusBadge.setBackgroundColor(Color.parseColor("#FFF3E0"));
                tvStatusBadge.setTextColor(Color.parseColor("#E65100"));
            } else if ("BERJALAN".equalsIgnoreCase(statusLabel)) {
                tvStatusBadge.setBackgroundColor(Color.parseColor("#E3F2FD"));
                tvStatusBadge.setTextColor(Color.parseColor("#1565C0"));
            } else {
                tvStatusBadge.setBackgroundColor(Color.parseColor("#FFEBEE"));
                tvStatusBadge.setTextColor(Color.parseColor("#C62828"));
            }
        }

        view.setOnClickListener(v -> {
            Intent detailIntent = new Intent(HistoryActivity.this, HistoryDetailActivity.class);
            detailIntent.putExtra(HistoryDetailActivity.EXTRA_ID, id);
            detailIntent.putExtra(HistoryDetailActivity.EXTRA_STATUS, statusLabel);
            detailIntent.putExtra(HistoryDetailActivity.EXTRA_TITLE, hospital);
            detailIntent.putExtra(HistoryDetailActivity.EXTRA_SUBTITLE, desc);
            detailIntent.putExtra(HistoryDetailActivity.EXTRA_INFO_BODY, infoBody);
            detailIntent.putExtra(HistoryDetailActivity.EXTRA_NOTE_LABEL, noteLabel);
            detailIntent.putExtra(HistoryDetailActivity.EXTRA_NOTE_BODY, noteBody);
            startActivity(detailIntent);
        });

        historyContainer.addView(view);
    }

    private void showLoading() {
        historyContainer.removeAllViews();
        TextView tv = new TextView(this);
        tv.setText("Memuat riwayat…");
        tv.setTextColor(getResources().getColor(R.color.ink_soft, getTheme()));
        tv.setPadding(0, 24, 0, 0);
        historyContainer.addView(tv);
    }

    private void showEmpty(String msg) {
        TextView tv = new TextView(this);
        tv.setText(msg);
        tv.setTextColor(getResources().getColor(R.color.ink_soft, getTheme()));
        tv.setPadding(0, 24, 0, 0);
        historyContainer.addView(tv);
    }
}
