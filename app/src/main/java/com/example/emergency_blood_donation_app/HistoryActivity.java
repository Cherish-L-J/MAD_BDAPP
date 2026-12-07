package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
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
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history);

        historyContainer = findViewById(R.id.history_container);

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
                String role = rootSnap.child("Users").child(uid).child("role").getValue(String.class);

                if ("HOSPITAL".equals(role)) {
                    loadHospitalBroadcastHistory(rootSnap, uid);
                } else {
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

    private void loadDonorHistory(DataSnapshot rootSnap, String uid) {
        historyContainer.removeAllViews();

        List<DonorHistoryEntry> entries = new ArrayList<>();
        Set<String> recordedRequestIds = new HashSet<>();

        // 1. Ambil seluruh catatan resmi di donorHistory/{uid}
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
                    ts != null ? ts : 0L
            ));
        }

        // 2. Tarik juga riwayat lama di applicants/{requestId}/{uid} yang GAGAL / DIBATALKAN
        //    (untuk pengujian yang terjadi sebelum pencatatan otomatis ke donorHistory ditambahkan)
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
            String idShort = "DNR-" + reqId.substring(0, Math.min(reqId.length(), 6)).toUpperCase();

            entries.add(buildDonorEntry(
                    idShort,
                    appStatus,
                    hospital,
                    blood,
                    dateStr,
                    timeStr,
                    reason,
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

    private DonorHistoryEntry buildDonorEntry(String idShort, String rawStatus, String hospital,
                                              String blood, String date, String time,
                                              String rejectionReason, long timestamp) {
        boolean isCancelled = "DIBATALKAN".equalsIgnoreCase(rawStatus)
                || "CANCELLED".equalsIgnoreCase(rawStatus);
        boolean isFailed = "GAGAL".equalsIgnoreCase(rawStatus)
                || "NOT_ELIGIBLE".equalsIgnoreCase(rawStatus)
                || "REJECTED".equalsIgnoreCase(rawStatus);

        String statusLabel = isCancelled ? "DIBATALKAN" : (isFailed ? "GAGAL" : "BERHASIL");

        String hName = (hospital != null && !hospital.isEmpty()) ? hospital : "Rumah Sakit";
        String bStr  = (blood != null && !blood.isEmpty()) ? blood : "—";
        String dStr  = (date != null && !date.isEmpty()) ? date : "—";
        String tStr  = (time != null && !time.isEmpty()) ? time : "-";

        String prefixDesc = isCancelled ? "Sesi Dibatalkan · "
                : (isFailed ? "Pemeriksaan Offline · " : "Donor Darah · ");
        String desc = prefixDesc + bStr + (time != null && !time.isEmpty() ? " · pukul " + time : "");

        String sessionStatusText = isCancelled ? "Sesi Donor Dibatalkan"
                : (isFailed ? "Tidak Lolos Skrining Offline" : "Donor Darah Selesai");

        String infoBody = "Tanggal: " + dStr + "\n"
                + "Waktu Tercatat: " + tStr + "\n"
                + "Rumah Sakit: " + hName + "\n"
                + "Golongan Darah: " + bStr + "\n"
                + "Status Sesi: " + sessionStatusText;

        String noteLabel;
        String noteBody;
        if (isCancelled) {
            noteLabel = "KETERANGAN PEMBATALAN";
            noteBody = (rejectionReason != null && !rejectionReason.isEmpty())
                    ? rejectionReason
                    : "Sesi donor darah ini dibatalkan sebelum proses pengambilan darah dilakukan.";
        } else if (isFailed) {
            noteLabel = "ALASAN GAGAL PEMERIKSAAN";
            noteBody = (rejectionReason != null && !rejectionReason.isEmpty())
                    ? rejectionReason + "\n\nAnda dapat mencoba mendonorkan darah kembali setelah kondisi fisik pulih (penangguhan sementara 24 jam)."
                    : "Hasil skrining kesehatan offline belum memenuhi standar kelayakan donor saat itu.";
        } else {
            noteLabel = "INFORMASI & CATATAN DONOR";
            noteBody = "Terima kasih atas kontribusi Anda! Donasi darah telah diverifikasi oleh pihak " + hName
                    + ".\n\nIngat untuk memperbanyak minum air putih, beristirahat cukup, dan menunggu minimal 2 bulan sebelum donor berikutnya.";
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
                    + donorLine;

            String noteLabel = isCancelled ? "STATUS PEMBATALAN SIARAN" : "CATATAN KASUS";
            String noteBody = isCancelled
                    ? "Siaran permintaan darurat ini telah dibatalkan oleh pihak rumah sakit dan tidak lagi tampil kepada pendonor."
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