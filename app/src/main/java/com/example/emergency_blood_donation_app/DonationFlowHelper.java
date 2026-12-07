package com.example.emergency_blood_donation_app;

import android.content.Context;
import android.graphics.Bitmap;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.MutableData;
import com.google.firebase.database.Transaction;
import com.google.firebase.database.ValueEventListener;
import com.google.zxing.BarcodeFormat;
import com.journeyapps.barcodescanner.BarcodeEncoder;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Helper terpusat untuk alur status donor darah:
 * PENDING -> APPROVED -> ARRIVED (Checkup) -> DONATING -> COMPLETED / NOT_ELIGIBLE
 */
public final class DonationFlowHelper {

    public static final String DB_URL =
            "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app";

    public static final String STATUS_PENDING      = "PENDING";
    public static final String STATUS_APPROVED     = "APPROVED";
    public static final String STATUS_ARRIVED      = "ARRIVED";
    public static final String STATUS_DONATING     = "DONATING";
    public static final String STATUS_COMPLETED    = "COMPLETED";
    public static final String STATUS_NOT_ELIGIBLE = "NOT_ELIGIBLE";

    public static final String HOSPITAL_QR_PREFIX = "BDAPP_HOSPITAL_COMPLETE:";

    private DonationFlowHelper() {}

    public static DatabaseReference getDbRef() {
        return FirebaseDatabase.getInstance(DB_URL).getReference();
    }

    public static String buildHospitalQrContent(String hospitalUid) {
        return HOSPITAL_QR_PREFIX + (hospitalUid != null ? hospitalUid : "");
    }

    public static String parseHospitalUidFromQr(String qrContent) {
        if (qrContent == null) return null;
        String trimmed = qrContent.trim();
        if (!trimmed.startsWith(HOSPITAL_QR_PREFIX)) return null;
        String uid = trimmed.substring(HOSPITAL_QR_PREFIX.length()).trim();
        return uid.isEmpty() ? null : uid;
    }

    /**
     * Tampilkan dialog QR Code rumah sakit agar pendonor dapat melakukan scan
     * setelah selesai mendonorkan darah.
     */
    public static void showHospitalQrDialog(Context context, String hospitalUid, String hospitalName) {
        if (hospitalUid == null || hospitalUid.isEmpty()) {
            Toast.makeText(context, "ID Rumah Sakit tidak tersedia.", Toast.LENGTH_SHORT).show();
            return;
        }

        View view = LayoutInflater.from(context).inflate(R.layout.dialog_hospital_qr, null);
        TextView tvName = view.findViewById(R.id.tv_hosp_qr_name);
        ImageView ivQr  = view.findViewById(R.id.iv_hosp_qr_code);

        tvName.setText(hospitalName != null && !hospitalName.isEmpty() ? hospitalName : "Rumah Sakit");

        try {
            BarcodeEncoder encoder = new BarcodeEncoder();
            Bitmap bitmap = encoder.encodeBitmap(
                    buildHospitalQrContent(hospitalUid),
                    BarcodeFormat.QR_CODE,
                    520,
                    520);
            ivQr.setImageBitmap(bitmap);
        } catch (Exception e) {
            Toast.makeText(context, "Gagal membuat QR: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            return;
        }

        new AlertDialog.Builder(context)
                .setView(view)
                .setPositiveButton("Tutup", null)
                .show();
    }

    /**
     * Perbarui status applicant & checkins, lalu kirim pesan notifikasi ke chat (jika ada/perlu)
     * tanpa menutup atau menghapus percakapan.
     */
    public static void updateDonorStage(DatabaseReference dbRef,
                                        String requestId,
                                        String donorUid,
                                        String hospitalUid,
                                        String hospitalName,
                                        String donorName,
                                        String newStatus,
                                        String chatNotice) {
        if (requestId != null && !requestId.isEmpty() && donorUid != null && !donorUid.isEmpty()) {
            dbRef.child("applicants").child(requestId).child(donorUid)
                    .child("status").setValue(newStatus);
        }
        if (donorUid != null && !donorUid.isEmpty()) {
            dbRef.child("checkins").child(donorUid)
                    .child("status").setValue(newStatus);
        }

        if (STATUS_NOT_ELIGIBLE.equals(newStatus) && requestId != null && !requestId.isEmpty()) {
            decrementOnWayCount(dbRef, requestId);
        }

        if (chatNotice != null && !chatNotice.isEmpty()
                && hospitalUid != null && !hospitalUid.isEmpty()
                && donorUid != null && !donorUid.isEmpty()) {
            appendHospitalMessageToChat(dbRef, hospitalUid, hospitalName, donorUid, donorName, requestId, chatNotice);
        }
    }

    public static void decrementOnWayCount(DatabaseReference dbRef, String requestId) {
        if (requestId == null || requestId.isEmpty()) return;
        dbRef.child("emergency_requests").child(requestId).child("donorOnWayCount")
                .runTransaction(new Transaction.Handler() {
                    @NonNull
                    @Override
                    public Transaction.Result doTransaction(@NonNull MutableData mutableData) {
                        Long cur = mutableData.getValue(Long.class);
                        long updated = (cur != null && cur > 0) ? cur - 1 : 0;
                        mutableData.setValue(updated);
                        return Transaction.success(mutableData);
                    }

                    @Override
                    public void onComplete(DatabaseError error, boolean committed, DataSnapshot currentData) {}
                });
    }

    public static void appendHospitalMessageToChat(DatabaseReference dbRef,
                                                   String hospitalUid,
                                                   String hospitalName,
                                                   String donorUid,
                                                   String donorName,
                                                   String requestId,
                                                   String text) {
        String chatId = hospitalUid.compareTo(donorUid) < 0
                ? hospitalUid + "_" + donorUid
                : donorUid + "_" + hospitalUid;
        DatabaseReference chatRef = dbRef.child("chats").child(chatId);

        long now = System.currentTimeMillis();
        String timeStr = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(now));

        Map<String, Object> rootInfo = new HashMap<>();
        rootInfo.put("hospitalId", hospitalUid);
        if (hospitalName != null && !hospitalName.isEmpty()) rootInfo.put("hospitalName", hospitalName);
        rootInfo.put("donorId", donorUid);
        if (donorName != null && !donorName.isEmpty()) rootInfo.put("donorName", donorName);
        if (requestId != null && !requestId.isEmpty()) rootInfo.put("requestId", requestId);
        chatRef.updateChildren(rootInfo);

        Map<String, Object> meta = new HashMap<>();
        meta.put("lastMessage",   ChatCrypto.encrypt(text, chatId));  // ← terenkripsi
        meta.put("lastTimestamp", now);
        chatRef.child("meta").updateChildren(meta);

        // Enkripsi teks sebelum disimpan ke Firebase
        String encryptedText = ChatCrypto.encrypt(text, chatId);

        Map<String, Object> msg = new HashMap<>();
        msg.put("senderId",    hospitalUid);
        msg.put("senderRole",  "HOSPITAL");
        msg.put("type",        "text");
        msg.put("text",        encryptedText);  // ← terenkripsi
        msg.put("timestamp",   now);
        msg.put("timeStr",     timeStr);
        msg.put("read",        false);
        msg.put("edited",      false);
        chatRef.child("messages").child(String.valueOf(now)).setValue(msg);
    }

    /**
     * Selesaikan sesi donor setelah pendonor scan QR rumah sakit.
     * - Ubah status applicant & checkin -> COMPLETED
     * - Kurangi bagsNeeded (-1) secara atomik; jika <= 0, status request -> FULFILLED
     * - Catat ke donorHistory & naikkan totalDonation pendonor
     * - Percakapan chat TIDAK dihapus/dibereskan agar tetap tersimpan
     */
    public static void completeDonationAfterHospitalQrScan(DatabaseReference dbRef,
                                                           String requestId,
                                                           String donorUid,
                                                           String hospitalName,
                                                           String bloodType,
                                                           String arriveTime,
                                                           Runnable onComplete) {
        long now = System.currentTimeMillis();
        String today = new SimpleDateFormat("dd MMM yyyy", new Locale("id", "ID")).format(new Date(now));
        String finalArriveTime = (arriveTime != null && !arriveTime.isEmpty())
                ? arriveTime
                : new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(now));

        if (requestId != null && !requestId.isEmpty()) {
            dbRef.child("applicants").child(requestId).child(donorUid)
                    .child("status").setValue(STATUS_COMPLETED);
            dbRef.child("applicants").child(requestId).child(donorUid)
                    .child("completedAt").setValue(now);
            decrementOnWayCount(dbRef, requestId);

            DatabaseReference reqRef = dbRef.child("emergency_requests").child(requestId);
            reqRef.child("bagsNeeded").runTransaction(new Transaction.Handler() {
                @NonNull
                @Override
                public Transaction.Result doTransaction(@NonNull MutableData mutableData) {
                    Long current = mutableData.getValue(Long.class);
                    if (current == null) current = 1L;
                    long remaining = Math.max(current - 1, 0);
                    mutableData.setValue(remaining);
                    return Transaction.success(mutableData);
                }

                @Override
                public void onComplete(DatabaseError error, boolean committed, DataSnapshot currentData) {
                    if (committed && error == null) {
                        Long remaining = currentData.getValue(Long.class);
                        if (remaining != null && remaining <= 0) {
                            reqRef.child("status").setValue("FULFILLED");
                        }
                    }
                }
            });
        }

        if (donorUid != null && !donorUid.isEmpty()) {
            Map<String, Object> checkinUpdate = new HashMap<>();
            checkinUpdate.put("status", STATUS_COMPLETED);
            checkinUpdate.put("completedAt", now);
            dbRef.child("checkins").child(donorUid).updateChildren(checkinUpdate);

            Map<String, Object> historyItem = new HashMap<>();
            historyItem.put("hospitalName", hospitalName != null ? hospitalName : "Rumah Sakit");
            historyItem.put("bloodType",    bloodType   != null ? bloodType    : "—");
            historyItem.put("date",         today);
            historyItem.put("arriveTime",   finalArriveTime);
            historyItem.put("requestId",    requestId   != null ? requestId    : "");
            historyItem.put("timestamp",    now);
            dbRef.child("donorHistory").child(donorUid).push().setValue(historyItem);

            dbRef.child("Users").child(donorUid).child("totalDonation")
                    .runTransaction(new Transaction.Handler() {
                        @NonNull
                        @Override
                        public Transaction.Result doTransaction(@NonNull MutableData mutableData) {
                            Long curVal = mutableData.getValue(Long.class);
                            long current = curVal != null ? curVal : 0;
                            mutableData.setValue(current + 1);
                            return Transaction.success(mutableData);
                        }

                        @Override
                        public void onComplete(DatabaseError error, boolean committed, DataSnapshot currentData) {
                            dbRef.child("Users").child(donorUid).child("lastDonationDate")
                                    .setValue(today);

                            // Bersihkan node checkins dan applicant setelah semua data tercatat,
                            // agar donor bisa mendaftar ke permintaan baru tanpa blokir.
                            dbRef.child("checkins").child(donorUid).removeValue();
                            if (requestId != null && !requestId.isEmpty()) {
                                dbRef.child("applicants").child(requestId).child(donorUid).removeValue();
                            }

                            if (onComplete != null) onComplete.run();
                        }
                    });
        } else if (onComplete != null) {
            onComplete.run();
        }
    }
}
