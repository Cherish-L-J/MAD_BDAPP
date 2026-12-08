package com.example.emergency_blood_donation_app;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.media.RingtoneManager;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.google.firebase.database.ChildEventListener;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class AppNotificationManager {

    public static final String CHANNEL_EMERGENCY = "bdapp_emergency_channel";
    public static final String CHANNEL_STATUS    = "bdapp_status_channel";
    public static final String CHANNEL_CHAT      = "bdapp_chat_channel";

    private static final String PREF_NAME = "bdapp_notified_events";

    private static String activeChatRoomId = null;
    private static String listeningUid = null;
    private static String listeningRole = null;

    private static DatabaseReference dbRef;
    private static ChildEventListener emergencyListener;
    private static ChildEventListener normalBroadcastListener;
    private static ValueEventListener donorApplicantsListener;
    private static ValueEventListener hospitalApplicantsListener;
    private static ValueEventListener chatsListener;

    private static final Map<String, String> knownDonorStatusMap = new HashMap<>();
    private static final Map<String, String> knownHospitalAppMap = new HashMap<>();
    private static final Map<String, Long> knownChatLastTsMap = new HashMap<>();
    private static boolean initialChatSnapshotLoaded = false;
    private static boolean initialHospitalSnapshotLoaded = false;

    private AppNotificationManager() {}

    public static void setActiveChatRoomId(String roomId) {
        activeChatRoomId = roomId;
    }

    public static void createNotificationChannels(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = context.getSystemService(NotificationManager.class);
            if (nm == null) return;

            NotificationChannel emergencyCh = new NotificationChannel(
                    CHANNEL_EMERGENCY,
                    "Permintaan Darah Darurat",
                    NotificationManager.IMPORTANCE_HIGH
            );
            emergencyCh.setDescription("Notifikasi broadcast darurat dan pengajuan pendonor baru");
            emergencyCh.enableVibration(true);
            emergencyCh.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), null);

            NotificationChannel statusCh = new NotificationChannel(
                    CHANNEL_STATUS,
                    "Status Donor & Checkup",
                    NotificationManager.IMPORTANCE_HIGH
            );
            statusCh.setDescription("Notifikasi persetujuan tiket QR, check-in, dan hasil checkup");
            statusCh.enableVibration(true);

            NotificationChannel chatCh = new NotificationChannel(
                    CHANNEL_CHAT,
                    "Pesan Chat",
                    NotificationManager.IMPORTANCE_HIGH
            );
            chatCh.setDescription("Notifikasi pesan masuk antara Pendonor dan Rumah Sakit");
            chatCh.enableVibration(true);

            nm.createNotificationChannel(emergencyCh);
            nm.createNotificationChannel(statusCh);
            nm.createNotificationChannel(chatCh);
        }
    }

    public static synchronized void startListening(Context context, String uid, String role) {
        if (uid == null || uid.isEmpty() || role == null || role.isEmpty()) return;
        if (DemoSessionManager.isDemoMode()) return;

        Context appCtx = context.getApplicationContext();
        createNotificationChannels(appCtx);

        if (uid.equals(listeningUid) && role.equals(listeningRole)) {
            return;
        }

        stopListening();
        listeningUid = uid;
        listeningRole = role;
        dbRef = FirebaseDatabase.getInstance(DonationFlowHelper.DB_URL).getReference();

        long sessionStartedAt = System.currentTimeMillis();

        if ("DONOR".equals(role)) {
            attachDonorListeners(appCtx, uid, sessionStartedAt);
        } else if ("HOSPITAL".equals(role)) {
            attachHospitalListeners(appCtx, uid, sessionStartedAt);
        }
        attachChatListener(appCtx, uid, role);
    }

    public static synchronized void stopListening() {
        if (dbRef != null) {
            if (emergencyListener != null) {
                dbRef.child("emergency_requests").removeEventListener(emergencyListener);
            }
            if (normalBroadcastListener != null) {
                dbRef.child("normal_broadcasts").removeEventListener(normalBroadcastListener);
            }
            if (donorApplicantsListener != null) {
                dbRef.child("applicants").removeEventListener(donorApplicantsListener);
            }
            if (hospitalApplicantsListener != null) {
                dbRef.removeEventListener(hospitalApplicantsListener);
            }
            if (chatsListener != null) {
                dbRef.child("chats").removeEventListener(chatsListener);
            }
        }
        emergencyListener = null;
        normalBroadcastListener = null;
        donorApplicantsListener = null;
        hospitalApplicantsListener = null;
        chatsListener = null;
        knownDonorStatusMap.clear();
        knownHospitalAppMap.clear();
        knownChatLastTsMap.clear();
        initialChatSnapshotLoaded = false;
        initialHospitalSnapshotLoaded = false;
        listeningUid = null;
        listeningRole = null;
    }

    // =========================================================================
    // 1. LISTENER PIHAK PENDONOR
    // =========================================================================

    private static void attachDonorListeners(Context ctx, String donorUid, long sessionStartMs) {
        // A. Broadcast Darurat Baru
        emergencyListener = new ChildEventListener() {
            @Override
            public void onChildAdded(@NonNull DataSnapshot snapshot, String previousChildName) {
                handleEmergencyBroadcastForDonor(ctx, snapshot, sessionStartMs);
            }

            @Override
            public void onChildChanged(@NonNull DataSnapshot snapshot, String previousChildName) {
                handleEmergencyBroadcastForDonor(ctx, snapshot, sessionStartMs);
            }

            @Override public void onChildRemoved(@NonNull DataSnapshot snapshot) {}
            @Override public void onChildMoved(@NonNull DataSnapshot snapshot, String previousChildName) {}
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        dbRef.child("emergency_requests").addChildEventListener(emergencyListener);

        // B. Broadcast Stok Biasa
        normalBroadcastListener = new ChildEventListener() {
            @Override
            public void onChildAdded(@NonNull DataSnapshot snapshot, String previousChildName) {
                handleNormalBroadcastForDonor(ctx, donorUid, snapshot, sessionStartMs);
            }

            @Override
            public void onChildChanged(@NonNull DataSnapshot snapshot, String previousChildName) {
                handleNormalBroadcastForDonor(ctx, donorUid, snapshot, sessionStartMs);
            }

            @Override public void onChildRemoved(@NonNull DataSnapshot snapshot) {}
            @Override public void onChildMoved(@NonNull DataSnapshot snapshot, String previousChildName) {}
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        dbRef.child("normal_broadcasts").addChildEventListener(normalBroadcastListener);

        // C. Perubahan Status Pengajuan Donor (APPROVED, ARRIVED, COMPLETED, NOT_ELIGIBLE, CANCELLED)
        donorApplicantsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                for (DataSnapshot reqSnap : snapshot.getChildren()) {
                    String reqId = reqSnap.getKey();
                    if (reqId == null) continue;
                    DataSnapshot myApp = reqSnap.child(donorUid);
                    if (!myApp.exists()) continue;

                    String status = myApp.child("status").getValue(String.class);
                    if (status == null) continue;

                    String hospName = myApp.child("hospitalName").getValue(String.class);
                    if (hospName == null || hospName.isEmpty()) hospName = "Rumah Sakit";
                    String bloodType = myApp.child("bloodType").getValue(String.class);
                    if (bloodType == null) bloodType = "-";

                    String prevStatus = knownDonorStatusMap.put(reqId, status);
                    if (prevStatus == null) {
                        // Saat pertama kali membuka aplikasi, beri notifikasi hanya jika status APPROVED belum pernah dinotifikasikan
                        if (DonationFlowHelper.STATUS_APPROVED.equals(status)
                                && !wasEventNotified(ctx, "donor_status_" + reqId + "_" + status)) {
                            markEventNotified(ctx, "donor_status_" + reqId + "_" + status);
                            notifyDonorStatusChanged(ctx, reqId, hospName, bloodType, status);
                        }
                        continue;
                    }

                    if (!prevStatus.equals(status)) {
                        String eventKey = "donor_status_" + reqId + "_" + status;
                        if (!wasEventNotified(ctx, eventKey)) {
                            markEventNotified(ctx, eventKey);
                            notifyDonorStatusChanged(ctx, reqId, hospName, bloodType, status);
                        }
                    }
                }
            }

            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        dbRef.child("applicants").addValueEventListener(donorApplicantsListener);
    }

    private static void handleEmergencyBroadcastForDonor(Context ctx, DataSnapshot snap, long sessionStartMs) {
        String reqId = snap.getKey();
        if (reqId == null) return;
        String status = snap.child("status").getValue(String.class);
        if (!"ACTIVE".equals(status)) return;

        Long ts = snap.child("timestamp").getValue(Long.class);
        long reqTs = (ts != null) ? ts : 0L;
        if (reqTs < sessionStartMs - 15000L) return;

        String eventKey = "emerg_" + reqId;
        if (wasEventNotified(ctx, eventKey)) return;
        markEventNotified(ctx, eventKey);

        String hospName  = snap.child("hospitalName").getValue(String.class);
        String bloodType = snap.child("bloodType").getValue(String.class);
        Long bags        = snap.child("bagsNeeded").getValue(Long.class);
        String message   = snap.child("message").getValue(String.class);
        Long urgLvl      = snap.child("urgencyLevel").getValue(Long.class);
        String urgLabel  = snap.child("urgencyLabel").getValue(String.class);

        String title = "🚨 Permintaan Darah " + (bloodType != null ? bloodType : "")
                + " (" + (bags != null ? bags : 1) + " Kantong)";
        String body = (hospName != null ? hospName : "Rumah Sakit")
                + (message != null && !message.isEmpty() ? " — " + message : " membutuhkan donor segera.");

        Intent intent = new Intent(ctx, RequestDetailActivity.class);
        intent.putExtra(RequestDetailActivity.EXTRA_REQUEST_ID, reqId);
        intent.putExtra(RequestDetailActivity.EXTRA_HOSPITAL_NAME, hospName != null ? hospName : "Rumah Sakit");
        intent.putExtra(RequestDetailActivity.EXTRA_BLOOD_TYPE, bloodType != null ? bloodType : "-");
        intent.putExtra(RequestDetailActivity.EXTRA_BAGS_NEEDED, bags != null ? bags : 1L);
        intent.putExtra(RequestDetailActivity.EXTRA_MESSAGE, message != null ? message : "");
        intent.putExtra(RequestDetailActivity.EXTRA_TIMESTAMP, reqTs);
        intent.putExtra(RequestDetailActivity.EXTRA_URGENCY_LEVEL, urgLvl != null ? urgLvl.intValue() : 1);
        intent.putExtra(RequestDetailActivity.EXTRA_URGENCY_LABEL, urgLabel != null ? urgLabel : "SANGAT URGENT");
        intent.putExtra(RequestDetailActivity.EXTRA_BAGS_URGENT, true);

        showNotification(ctx, CHANNEL_EMERGENCY, eventKey.hashCode(), title, body, intent);
    }

    private static void handleNormalBroadcastForDonor(Context ctx, String donorUid, DataSnapshot bSnap, long sessionStartMs) {
        String hospId = bSnap.getKey();
        if (hospId == null) return;
        if (!"ACTIVE".equals(bSnap.child("status").getValue(String.class))) return;

        Long ts = bSnap.child("timestamp").getValue(Long.class);
        long bTs = (ts != null) ? ts : 0L;
        if (bTs < sessionStartMs - 15000L) return;

        String eventKey = "normal_" + hospId + "_" + bTs;
        if (wasEventNotified(ctx, eventKey)) return;

        Set<String> neededSet = new HashSet<>();
        for (DataSnapshot n : bSnap.child("needs").getChildren()) {
            if (Boolean.TRUE.equals(n.getValue(Boolean.class)) && n.getKey() != null) {
                neededSet.add(n.getKey());
            }
        }
        if (neededSet.isEmpty()) return;

        String hospName = bSnap.child("hospitalName").getValue(String.class);
        String finalHospName = (hospName != null && !hospName.isEmpty()) ? hospName : "Rumah Sakit";

        dbRef.child("Users").child(donorUid).child("bloodType")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        String myBlood = snapshot.getValue(String.class);
                        if (myBlood != null && BloodCompatibilityHelper.hospitalNeedsDonor(myBlood, neededSet)) {
                            markEventNotified(ctx, eventKey);
                            Intent intent = new Intent(ctx, MainActivity.class);
                            showNotification(ctx, CHANNEL_STATUS, eventKey.hashCode(),
                                    "🩸 Kebutuhan Stok Darah (" + myBlood + ")",
                                    finalHospName + " membuka penerimaan donor darah sesuai golongan darah Anda.",
                                    intent);
                        }
                    }
                    @Override public void onCancelled(@NonNull DatabaseError error) {}
                });
    }

    private static void notifyDonorStatusChanged(Context ctx, String reqId, String hospName, String bloodType, String status) {
        String title;
        String body;
        Intent intent;

        switch (status) {
            case DonationFlowHelper.STATUS_APPROVED:
                title = "✅ Pengajuan Donor Disetujui!";
                body = hospName + " menyetujui Anda. Buka Tiket QR dan segera menuju lokasi RS.";
                intent = new Intent(ctx, TicketActivity.class);
                intent.putExtra("HOSPITAL_NAME", hospName);
                intent.putExtra("BLOOD_TYPE", bloodType);
                intent.putExtra("REQUEST_ID", reqId);
                break;

            case DonationFlowHelper.STATUS_ARRIVED:
                title = "🩺 Kehadiran Terverifikasi";
                body = "Anda tercatat sudah tiba di " + hospName + ". Silakan lanjut ke tahap checkup.";
                intent = new Intent(ctx, MainActivity.class);
                break;

            case DonationFlowHelper.STATUS_COMPLETED:
                title = "🎉 Donor Darah Selesai!";
                body = "Terima kasih telah mendonorkan darah di " + hospName + ". Sertifikat & riwayat diperbarui.";
                intent = new Intent(ctx, HistoryActivity.class);
                break;

            case DonationFlowHelper.STATUS_NOT_ELIGIBLE:
                title = "ℹ️ Hasil Checkup Medis";
                body = "Berdasarkan pemeriksaan di " + hospName + ", Anda belum memenuhi syarat donor kali ini.";
                intent = new Intent(ctx, HistoryActivity.class);
                break;

            case "CANCELLED":
                title = "⚠️ Permintaan Darah Dibatalkan";
                body = hospName + " telah membatalkan permintaan darah darurat ini.";
                intent = new Intent(ctx, MainActivity.class);
                break;

            default:
                return;
        }

        showNotification(ctx, CHANNEL_STATUS, ("st_" + reqId + "_" + status).hashCode(), title, body, intent);
    }

    // =========================================================================
    // 2. LISTENER PIHAK RUMAH SAKIT
    // =========================================================================

    private static void attachHospitalListeners(Context ctx, String hospitalUid, long sessionStartMs) {
        hospitalApplicantsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot rootSnap) {
                List<String> myActiveReqIds = new ArrayList<>();
                Map<String, String> reqBloodMap = new HashMap<>();

                for (DataSnapshot req : rootSnap.child("emergency_requests").getChildren()) {
                    String hId = req.child("hospitalId").getValue(String.class);
                    String st  = req.child("status").getValue(String.class);
                    if (hospitalUid.equals(hId) && "ACTIVE".equals(st) && req.getKey() != null) {
                        myActiveReqIds.add(req.getKey());
                        reqBloodMap.put(req.getKey(), req.child("bloodType").getValue(String.class));
                    }
                }

                Set<String> currentKeys = new HashSet<>();

                for (String reqId : myActiveReqIds) {
                    DataSnapshot appReqSnap = rootSnap.child("applicants").child(reqId);
                    String reqBlood = reqBloodMap.get(reqId);

                    for (DataSnapshot donorApp : appReqSnap.getChildren()) {
                        String donorUid = donorApp.getKey();
                        if (donorUid == null) continue;
                        String status = donorApp.child("status").getValue(String.class);
                        if (status == null) continue;

                        String compositeKey = reqId + "_" + donorUid;
                        currentKeys.add(compositeKey);

                        String donorName = donorApp.child("donorName").getValue(String.class);
                        if (donorName == null || donorName.isEmpty()) {
                            donorName = rootSnap.child("Users").child(donorUid).child("name").getValue(String.class);
                        }
                        if (donorName == null || donorName.isEmpty()) donorName = "Pendonor";

                        String dBlood = donorApp.child("bloodType").getValue(String.class);
                        if (dBlood == null || dBlood.isEmpty()) dBlood = (reqBlood != null ? reqBlood : "-");

                        String prevStatus = knownHospitalAppMap.put(compositeKey, status);

                        if (!initialHospitalSnapshotLoaded) {
                            continue;
                        }

                        if (prevStatus == null && DonationFlowHelper.STATUS_PENDING.equals(status)) {
                            String eventKey = "hosp_new_app_" + compositeKey;
                            if (!wasEventNotified(ctx, eventKey)) {
                                markEventNotified(ctx, eventKey);
                                Intent intent = new Intent(ctx, DonorApplicantsActivity.class);
                                intent.putExtra("BROADCAST_ID", reqId);
                                showNotification(ctx, CHANNEL_EMERGENCY, eventKey.hashCode(),
                                        "🩸 Pendonor Baru Mengajukan Diri!",
                                        donorName + " (" + dBlood + ") siap mendonor. Ketuk untuk meninjau & menyetujui.",
                                        intent);
                            }
                        } else if (prevStatus != null && !prevStatus.equals(status)
                                && DonationFlowHelper.STATUS_ARRIVED.equals(status)) {
                            String eventKey = "hosp_arrived_" + compositeKey;
                            if (!wasEventNotified(ctx, eventKey)) {
                                markEventNotified(ctx, eventKey);
                                Intent intent = new Intent(ctx, DonorApplicantsActivity.class);
                                intent.putExtra("BROADCAST_ID", reqId);
                                showNotification(ctx, CHANNEL_STATUS, eventKey.hashCode(),
                                        "📍 Pendonor Tiba di Rumah Sakit",
                                        donorName + " (" + dBlood + ") sudah check-in dan siap menjalani pemeriksaan.",
                                        intent);
                            }
                        }
                    }
                }

                // Deteksi jika pendonor yang sudah disetujui tiba-tiba membatalkan kehadiran (dihapus dari applicants)
                if (initialHospitalSnapshotLoaded) {
                    List<String> removedKeys = new ArrayList<>();
                    for (Map.Entry<String, String> entry : knownHospitalAppMap.entrySet()) {
                        if (!currentKeys.contains(entry.getKey())) {
                            String oldStatus = entry.getValue();
                            String[] parts = entry.getKey().split("_", 2);
                            if (parts.length == 2 && myActiveReqIds.contains(parts[0])
                                    && (DonationFlowHelper.STATUS_APPROVED.equals(oldStatus)
                                    || DonationFlowHelper.STATUS_ARRIVED.equals(oldStatus))) {
                                Intent intent = new Intent(ctx, DonorApplicantsActivity.class);
                                intent.putExtra("BROADCAST_ID", parts[0]);
                                showNotification(ctx, CHANNEL_EMERGENCY, ("cancel_" + entry.getKey()).hashCode(),
                                        "⚠️ Pendonor Membatalkan Kehadiran",
                                        "Pendonor terpilih membatalkan kedatangan. Silakan pilih pendonor lain dari antrean.",
                                        intent);
                            }
                            removedKeys.add(entry.getKey());
                        }
                    }
                    for (String rk : removedKeys) {
                        knownHospitalAppMap.remove(rk);
                    }
                }

                initialHospitalSnapshotLoaded = true;
            }

            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        dbRef.addValueEventListener(hospitalApplicantsListener);
    }

    // =========================================================================
    // 3. LISTENER PESAN CHAT MASUK (UNTUK PENDONOR & RUMAH SAKIT)
    // =========================================================================

    private static void attachChatListener(Context ctx, String myUid, String myRole) {
        chatsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                for (DataSnapshot chatSnap : snapshot.getChildren()) {
                    String roomId = chatSnap.getKey();
                    if (roomId == null) continue;

                    String donorId = chatSnap.child("donorId").getValue(String.class);
                    String hospId  = chatSnap.child("hospitalId").getValue(String.class);
                    boolean isParticipant = myUid.equals(donorId) || myUid.equals(hospId)
                            || roomId.startsWith(myUid + "_") || roomId.endsWith("_" + myUid);
                    if (!isParticipant) continue;

                    // Cari pesan terbaru dalam room
                    DataSnapshot latestMsgSnap = null;
                    long latestTs = 0L;
                    for (DataSnapshot m : chatSnap.child("messages").getChildren()) {
                        Long ts = m.child("timestamp").getValue(Long.class);
                        long mTs = (ts != null) ? ts : 0L;
                        if (mTs >= latestTs) {
                            latestTs = mTs;
                            latestMsgSnap = m;
                        }
                    }

                    if (latestMsgSnap == null || latestTs == 0L) continue;

                    Long prevKnownTs = knownChatLastTsMap.put(roomId, latestTs);
                    if (!initialChatSnapshotLoaded || prevKnownTs == null || latestTs <= prevKnownTs) {
                        continue;
                    }

                    String senderId = latestMsgSnap.child("senderId").getValue(String.class);
                    if (myUid.equals(senderId)) continue; // Jangan notifikasi pesan milik sendiri
                    if (roomId.equals(activeChatRoomId)) continue; // Jangan bunyi jika user sedang membuka room ini

                    Boolean isRead = latestMsgSnap.child("read").getValue(Boolean.class);
                    if (Boolean.TRUE.equals(isRead)) continue;

                    String msgType = latestMsgSnap.child("type").getValue(String.class);
                    String rawText = latestMsgSnap.child("text").getValue(String.class);
                    String preview;
                    if ("audio".equals(msgType)) {
                        preview = "🎤 Mengirim pesan suara";
                    } else if ("video".equals(msgType)) {
                        preview = "🎥 Mengirim pesan video";
                    } else if ("image".equals(msgType)) {
                        preview = "📷 Mengirim foto";
                    } else if ("document".equals(msgType)) {
                        preview = "📄 Mengirim dokumen";
                    } else {
                        preview = ChatCrypto.decrypt(rawText != null ? rawText : "Pesan baru", roomId);
                    }

                    String partnerName;
                    String partnerUid;
                    if ("DONOR".equals(myRole)) {
                        partnerName = chatSnap.child("hospitalName").getValue(String.class);
                        if (partnerName == null || partnerName.isEmpty()) partnerName = "Rumah Sakit";
                        partnerUid = (hospId != null && !hospId.isEmpty()) ? hospId : (senderId != null ? senderId : "");
                    } else {
                        partnerName = chatSnap.child("donorName").getValue(String.class);
                        if (partnerName == null || partnerName.isEmpty()) partnerName = "Pendonor";
                        partnerUid = (donorId != null && !donorId.isEmpty()) ? donorId : (senderId != null ? senderId : "");
                    }

                    String eventKey = "chat_" + roomId + "_" + latestTs;
                    if (wasEventNotified(ctx, eventKey)) continue;
                    markEventNotified(ctx, eventKey);

                    Intent chatIntent = new Intent(ctx, ChatRoomActivity.class);
                    chatIntent.putExtra("ROOM_ID", roomId);
                    chatIntent.putExtra("CHAT_ID", roomId);
                    chatIntent.putExtra("HOSPITAL_NAME", partnerName);
                    chatIntent.putExtra("OTHER_NAME", partnerName);
                    chatIntent.putExtra("PARTNER_UID", partnerUid);
                    chatIntent.putExtra("CURRENT_USER_ID", myUid);

                    showNotification(ctx, CHANNEL_CHAT, eventKey.hashCode(),
                            "💬 " + partnerName, preview, chatIntent);
                }
                initialChatSnapshotLoaded = true;
            }

            @Override public void onCancelled(@NonNull DatabaseError error) {}
        };
        dbRef.child("chats").addValueEventListener(chatsListener);
    }

    // =========================================================================
    // HELPER RENDER NOTIFIKASI SISTEM ANDROID
    // =========================================================================

    private static void showNotification(Context context, String channelId, int notifId,
                                         String title, String body, Intent targetIntent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                return;
            }
        }

        targetIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pendingIntent = PendingIntent.getActivity(context, notifId, targetIntent, flags);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent);

        NotificationManagerCompat.from(context).notify(notifId, builder.build());
    }

    private static boolean wasEventNotified(Context ctx, String key) {
        SharedPreferences prefs = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(key, false);
    }

    private static void markEventNotified(Context ctx, String key) {
        SharedPreferences prefs = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        prefs.edit().putBoolean(key, true).apply();
    }
}