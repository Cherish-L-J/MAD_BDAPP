package com.example.emergency_blood_donation_app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.HashMap;
import java.util.Map;

public class LocationTrackingService extends Service {

    private static final String DB_URL = "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app";
    private static final String CHANNEL_ID = "sss_realtime_gps_channel";
    private static final int NOTIFICATION_ID = 9001;

    private LocationHelper.LiveTracker liveTracker;
    private DatabaseReference dbRef;
    private String userUid;
    private String userName = "Pendonor";
    private String bloodType = "";
    private String userRole = "DONOR";

    @Override
    public void onCreate() {
        super.onCreate();
        dbRef = FirebaseDatabase.getInstance(DB_URL).getReference();
        if (FirebaseAuth.getInstance().getCurrentUser() != null) {
            userUid = FirebaseAuth.getInstance().getCurrentUser().getUid();
        }
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Notification notification = buildNotification("Melacak lokasi darurat secara real-time...");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }

        if (userUid == null && FirebaseAuth.getInstance().getCurrentUser() != null) {
            userUid = FirebaseAuth.getInstance().getCurrentUser().getUid();
        }

        if (userUid != null) {
            dbRef.child("Users").child(userUid).addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snap) {
                    String n = snap.child("name").getValue(String.class);
                    String b = snap.child("bloodType").getValue(String.class);
                    String r = snap.child("role").getValue(String.class);
                    if (n != null && !n.isEmpty()) userName = n;
                    if (b != null) bloodType = b;
                    if (r != null) userRole = r;
                    startRealtimeGpsBroadcast();
                }

                @Override
                public void onCancelled(@NonNull DatabaseError error) {
                    startRealtimeGpsBroadcast();
                }
            });
        }

        return START_STICKY;
    }

    private void startRealtimeGpsBroadcast() {
        if (!LocationHelper.hasPermission(this) || !LocationHelper.isLocationEnabled(this)) return;
        if (liveTracker != null && liveTracker.isRunning()) return;

        liveTracker = LocationHelper.watch(this, new LocationHelper.LiveListener() {
            @Override
            public void onLocation(double lat, double lng, String label, long timeMs, float accuracyM) {
                if (userUid == null) return;

                String areaText = (label != null && !label.isEmpty())
                        ? label
                        : LocationHelper.formatCoordinates(lat, lng);

                // Perbarui teks notifikasi secara live
                NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                if (nm != null) {
                    nm.notify(NOTIFICATION_ID, buildNotification("Lokasi aktif: " + areaText));
                }

                if ("HOSPITAL".equals(userRole)) {
                    Map<String, Object> hospMap = new HashMap<>();
                    hospMap.put("lat", lat);
                    hospMap.put("lng", lng);
                    dbRef.child("Users").child(userUid).updateChildren(hospMap);
                } else {
                    Map<String, Object> donorMap = new HashMap<>();
                    donorMap.put("name", userName);
                    if (!bloodType.isEmpty()) donorMap.put("bloodType", bloodType);
                    donorMap.put("lat", lat);
                    donorMap.put("lng", lng);
                    donorMap.put("updatedAt", System.currentTimeMillis());
                    dbRef.child("available_donors").child(userUid).updateChildren(donorMap);
                }
            }

            @Override
            public void onUnavailable(String reason) {}
        });
    }

    private Notification buildNotification(String contentText) {
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this, 0, openIntent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Blood & Medicine Rescue · GPS Aktif")
                .setContentText(contentText)
                .setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Pelacakan Lokasi Darurat Real-Time",
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Menjaga sinkronisasi GPS real-time untuk donor darah darurat");
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (liveTracker != null) {
            liveTracker.stop();
            liveTracker = null;
        }
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}