package com.example.emergency_blood_donation_app;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends AppCompatActivity {

    private FirebaseAuth mAuth;
    private DatabaseReference dbRef;

    private TextView tvWelcome, tvSubInfo, tvTotalDonation, tvLastDonation, tvEligibilityStatus;
    private View btnCustomerService;
    private LinearLayout requestListContainer;
    private LinearLayout normalRequestContainer;
    private LinearLayout ongoingContainer;
    private LinearLayout ongoingSection;

    // ===== GPS =====
    private String currentName = null;
    private String currentBloodType = null;
    private String currentStatusVerif = null;
    private double currentLat = Double.NaN;
    private double currentLng = Double.NaN;
    private boolean locationRequestInFlight = false;
    private LocationHelper.LiveTracker homeLocationTracker;

    private final ActivityResultLauncher<String[]> locationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                Boolean fine   = result.get(Manifest.permission.ACCESS_FINE_LOCATION);
                Boolean coarse = result.get(Manifest.permission.ACCESS_COARSE_LOCATION);
                boolean granted = Boolean.TRUE.equals(fine) || Boolean.TRUE.equals(coarse);
                if (granted) {
                    if (!Boolean.TRUE.equals(fine)) promptPrecisionPermission();
                    refreshLocation();
                } else if (currentBloodType != null) {
                    setSubInfo("Izin lokasi ditolak", false);
                    if (LocationHelper.isPermanentlyDenied(MainActivity.this)) {
                        new androidx.appcompat.app.AlertDialog.Builder(MainActivity.this)
                                .setTitle("Izin lokasi diblokir")
                                .setMessage("Aktifkan izin Lokasi di pengaturan aplikasi.")
                                .setPositiveButton("Buka pengaturan", (d, w) -> {
                                    try { startActivity(LocationHelper.appSettingsIntent(MainActivity.this)); }
                                    catch (Exception ignored) { }
                                })
                                .setNegativeButton("Nanti", null)
                                .show();
                    }
                }
            });

    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (isGranted && mAuth != null && mAuth.getCurrentUser() != null) {
                    AppNotificationManager.startListening(this, mAuth.getCurrentUser().getUid(), "DONOR");
                }
            });

    private String targetBroadcastId = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance("https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app").getReference();

        tvWelcome = findViewById(R.id.tv_welcome);
        tvSubInfo = findViewById(R.id.tv_sub_info);
        tvTotalDonation = findViewById(R.id.tv_total_donation);
        tvLastDonation = findViewById(R.id.tv_last_donation);
        tvEligibilityStatus = findViewById(R.id.tv_eligibility_status);
        btnCustomerService = findViewById(R.id.btn_customer_service);
        requestListContainer   = findViewById(R.id.emergency_request_container);
        normalRequestContainer = findViewById(R.id.non_emergency_request_container);
        ongoingContainer       = findViewById(R.id.ongoing_container);
        ongoingSection         = findViewById(R.id.ongoing_section);

        handleIncomingIntent(getIntent());

        if (DemoSessionManager.isDemoMode()) {
            String role = DemoSessionManager.getCurrentRole();
            if ("HOSPITAL".equals(role)) {
                startActivity(new Intent(MainActivity.this, HospitalHomeActivity.class));
                finish();
                return;
            }
            tvWelcome.setText("Halo, " + DemoSessionManager.getCurrentName() + " (Demo)");
            tvSubInfo.setText(DemoSessionManager.DEMO_DONOR_BLOOD + " · Demo · Terverifikasi");
            tvTotalDonation.setText("6×");
            tvLastDonation.setText("12 Sep 2026");
            tvEligibilityStatus.setText("Layak donor");
            CustomerServiceHelper.hide(btnCustomerService);
            loadDemoEmergencyRequests();
            setupBottomNav();
            return;
        }

        if (targetBroadcastId != null && !targetBroadcastId.isEmpty() && mAuth.getCurrentUser() == null) {
            GuestModeManager.setGuestMode(this, true);
        }

        if (mAuth.getCurrentUser() == null) {
            if (GuestModeManager.isGuestMode(this)) {
                setupGuestModeUI();
                return;
            } else {
                startActivity(new Intent(MainActivity.this, LoginActivity.class));
                finish();
                return;
            }
        }

        GuestModeManager.clearGuestMode(this);

        ensureLocationPermission();

        String userId = mAuth.getCurrentUser().getUid();
        dbRef.child("Users").child(userId).addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (isFinishing() || isDestroyed()) return;
                if (snapshot.exists()) {
                    String name = snapshot.child("name").getValue(String.class);
                    String role = snapshot.child("role").getValue(String.class);
                    String bloodType = snapshot.child("bloodType").getValue(String.class);
                    String isVerified = snapshot.child("isVerified").getValue(String.class);
                    Long totalDonor = snapshot.child("totalDonation").getValue(Long.class);
                    String lastDonation = snapshot.child("lastDonationDate").getValue(String.class);

                    if ("DONOR".equals(role)) {
                        boolean firstLoad = (currentBloodType == null);
                        tvWelcome.setText("Halo, " + name);
                        String statusVerif = (isVerified != null && isVerified.equals("true")) ? "Terverifikasi" : "Menunggu Verifikasi";

                        currentName = name;
                        currentBloodType = (bloodType != null && !bloodType.isEmpty()) ? bloodType : "Gol. darah";
                        currentStatusVerif = statusVerif;
                        CustomerServiceHelper.bind(btnCustomerService, MainActivity.this,
                                role, userId, name != null ? name : "Pendonor");

                        tvTotalDonation.setText((totalDonor != null ? totalDonor : 0) + "x");
                        tvLastDonation.setText(lastDonation != null && !lastDonation.isEmpty() ? lastDonation : "-");

                        if (firstLoad) {
                            setSubInfo("Mencari lokasi...", false);
                            ensureLocationPermission();
                            ensureNotificationPermissionAndListen(userId);
                            loadOngoingDonations(userId);
                            loadEmergencyRequests();
                            loadNormalStockRequests();
                        }
                    } else {
                        startActivity(new Intent(MainActivity.this, HospitalHomeActivity.class));
                        finish();
                    }
                }
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        });

        setupBottomNav();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingIntent(intent);
        if (mAuth.getCurrentUser() == null && GuestModeManager.isGuestMode(this)) {
            setupGuestModeUI();
        } else if (mAuth.getCurrentUser() != null) {
            loadEmergencyRequests();
            loadNormalStockRequests();
            if (targetBroadcastId != null && !targetBroadcastId.isEmpty()) {
                Intent detailIntent = new Intent(this, RequestDetailActivity.class);
                detailIntent.putExtra(RequestDetailActivity.EXTRA_REQUEST_ID, targetBroadcastId);
                startActivity(detailIntent);
            }
        }
    }

    private void handleIncomingIntent(Intent intent) {
        if (intent == null) return;
        if (intent.getData() != null) {
            String bId = extractBroadcastIdFromUri(intent.getData());
            if (bId != null && !bId.isEmpty()) {
                targetBroadcastId = bId;
            }
        }
        if (targetBroadcastId == null || targetBroadcastId.isEmpty()) {
            String bId = intent.getStringExtra(RequestDetailActivity.EXTRA_REQUEST_ID);
            if (bId == null || bId.isEmpty()) {
                bId = intent.getStringExtra("EXTRA_BROADCAST_ID");
            }
            if (bId != null && !bId.isEmpty()) {
                targetBroadcastId = bId;
            }
        }
    }

    private String extractBroadcastIdFromUri(android.net.Uri uri) {
        if (uri == null) return null;
        if ("bloodrescue".equalsIgnoreCase(uri.getScheme())) {
            if ("broadcast".equalsIgnoreCase(uri.getHost())) {
                List<String> pathSegments = uri.getPathSegments();
                if (pathSegments != null && !pathSegments.isEmpty()) {
                    return pathSegments.get(0);
                }
                String queryId = uri.getQueryParameter("id");
                if (queryId != null && !queryId.isEmpty()) return queryId;
                queryId = uri.getQueryParameter("broadcastId");
                if (queryId != null && !queryId.isEmpty()) return queryId;
            }
        }
        List<String> segments = uri.getPathSegments();
        if (segments != null && !segments.isEmpty()) {
            for (int i = 0; i < segments.size(); i++) {
                if ("broadcast".equalsIgnoreCase(segments.get(i)) && i + 1 < segments.size()) {
                    return segments.get(i + 1);
                }
            }
        }
        String fragment = uri.getFragment();
        if (fragment != null) {
            int idx = fragment.indexOf("/broadcast/");
            if (idx != -1) {
                String sub = fragment.substring(idx + "/broadcast/".length());
                int endIdx = sub.indexOf('/');
                if (endIdx != -1) sub = sub.substring(0, endIdx);
                int qIdx = sub.indexOf('?');
                if (qIdx != -1) sub = sub.substring(0, qIdx);
                if (!sub.isEmpty()) return sub;
            }
        }
        String uriStr = uri.toString();
        int idx = uriStr.indexOf("/broadcast/");
        if (idx != -1) {
            String sub = uriStr.substring(idx + "/broadcast/".length());
            int endIdx = sub.indexOf('/');
            if (endIdx != -1) sub = sub.substring(0, endIdx);
            int qIdx = sub.indexOf('?');
            if (qIdx != -1) sub = sub.substring(0, qIdx);
            if (!sub.isEmpty()) return sub;
        }
        return null;
    }

    private void setupGuestModeUI() {
        tvWelcome.setText("Halo, Tamu");
        setSubInfo("Mode Tamu (Lihat Saja)", false);
        tvTotalDonation.setText("0×");
        tvLastDonation.setText("-");
        tvEligibilityStatus.setText("Mode Tamu");
        CustomerServiceHelper.hide(btnCustomerService);
        if (ongoingSection != null) {
            ongoingSection.setVisibility(View.GONE);
        }
        loadEmergencyRequests();
        loadNormalStockRequests();
        setupBottomNav();

        if (targetBroadcastId != null && !targetBroadcastId.isEmpty()) {
            Intent detailIntent = new Intent(this, RequestDetailActivity.class);
            detailIntent.putExtra(RequestDetailActivity.EXTRA_REQUEST_ID, targetBroadcastId);
            startActivity(detailIntent);
        }
    }

    private void ensureNotificationPermissionAndListen(String uid) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            }
        }
        AppNotificationManager.startListening(this, uid, "DONOR");
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (DemoSessionManager.isDemoMode()) return;
        if (mAuth != null && mAuth.getCurrentUser() != null && "DONOR".equals(currentStatusVerif != null ? "DONOR" : "")) {
            AppNotificationManager.startListening(this, mAuth.getCurrentUser().getUid(), "DONOR");
        }
        if (currentBloodType == null) return;
        if (LocationHelper.hasPermission(this)) {
            refreshLocation();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (homeLocationTracker != null) {
            homeLocationTracker.stop();
            homeLocationTracker = null;
        }
    }

    private void setupBottomNav() {
        BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation);
        if (bottomNav == null) return;
        bottomNav.setSelectedItemId(R.id.nav_home);
        bottomNav.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_home) {
                return true;
            } else if (itemId == R.id.nav_map) {
                if (GuestModeManager.requireAuthOrWarn(this, "melihat peta lokasi donor")) {
                    startActivity(new Intent(MainActivity.this, DonorMapActivity.class));
                    overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                    return true;
                }
                return false;
            } else if (itemId == R.id.nav_chat) {
                if (GuestModeManager.requireAuthOrWarn(this, "membuka menu obrolan")) {
                    startActivity(new Intent(MainActivity.this, ChatListActivity.class));
                    overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                    return true;
                }
                return false;
            } else if (itemId == R.id.nav_profile) {
                if (GuestModeManager.requireAuthOrWarn(this, "melihat profil akun")) {
                    startActivity(new Intent(MainActivity.this, ProfileActivity.class));
                    overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                    return true;
                }
                return false;
            }
            return false;
        });
    }

    private void ensureLocationPermission() {
        if (LocationHelper.hasPermission(this)) {
            if (!LocationHelper.hasFinePermission(this)) {
                promptPrecisionPermission();
            }
            refreshLocation();
            return;
        }

        if (LocationHelper.isPermanentlyDenied(this)) {
            new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("Izin lokasi diblokir")
                    .setMessage("Aktifkan izin Lokasi untuk aplikasi ini supaya posisi Anda bisa ditampilkan.")
                    .setPositiveButton("Buka pengaturan", (d, w) -> {
                        try { startActivity(LocationHelper.appSettingsIntent(this)); } catch (Exception ignored) { }
                    })
                    .setNegativeButton("Nanti", null)
                    .show();
            return;
        }

        LocationHelper.markPermissionAsked(this);
        locationPermissionLauncher.launch(new String[]{
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
        });
    }

    private void promptPrecisionPermission() {
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Aktifkan lokasi presisi")
                .setMessage("Lokasi Anda saat ini hanya perkiraan (bisa meleset beberapa kilometer). "
                        + "Pilih \"Lokasi presisi\" agar posisi akurat.")
                .setPositiveButton("Aktifkan", (d, w) -> {
                    LocationHelper.markPermissionAsked(this);
                    locationPermissionLauncher.launch(new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                    });
                })
                .setNegativeButton("Buka pengaturan", (d, w) -> {
                    try { startActivity(LocationHelper.appSettingsIntent(this)); } catch (Exception ignored) { }
                })
                .show();
    }

    private void setSubInfo(String locationText, boolean clickableRetry) {
        if (tvSubInfo == null) return;
        String blood = (currentBloodType != null) ? currentBloodType : "Darah";
        String verif = (currentStatusVerif != null) ? currentStatusVerif : "";
        tvSubInfo.setText(verif.isEmpty()
                ? blood + " • " + locationText
                : blood + " • " + locationText + " • " + verif);
        tvSubInfo.setOnClickListener(clickableRetry ? v -> refreshLocation() : null);
    }

    private void refreshLocation() {
        if (currentBloodType == null) return;
        if (isFinishing() || isDestroyed()) return;

        if (!LocationHelper.hasPermission(this)) {
            setSubInfo("Izin lokasi ditolak", false);
            return;
        }

        if (!LocationHelper.isLocationEnabled(this)) {
            setSubInfo("GPS nonaktif — ketuk untuk aktifkan", false);
            tvSubInfo.setOnClickListener(v -> openLocationSettings());
            return;
        }

        if (homeLocationTracker != null && homeLocationTracker.isRunning()) return;

        locationRequestInFlight = true;
        setSubInfo("Mencari lokasi...", false);

        Intent serviceIntent = new Intent(this, LocationTrackingService.class);
        androidx.core.content.ContextCompat.startForegroundService(this, serviceIntent);

        homeLocationTracker = LocationHelper.watch(this, new LocationHelper.LiveListener() {
            @Override
            public void onLocation(double lat, double lng, String label, long timeMs, float accuracyM) {
                if (isFinishing() || isDestroyed()) return;
                locationRequestInFlight = false;

                currentLat = lat;
                currentLng = lng;
                String shown = (label != null && !label.isEmpty())
                        ? label
                        : LocationHelper.formatCoordinates(lat, lng);
                setSubInfo(shown, false);

                publishDonorLocation(lat, lng);
            }

            @Override
            public void onUnavailable(String reason) {
                if (isFinishing() || isDestroyed()) return;
                locationRequestInFlight = false;

                if (LocationHelper.REASON_PERMISSION_DENIED.equals(reason)) {
                    setSubInfo("Izin lokasi ditolak", false);
                } else if (LocationHelper.REASON_GPS_DISABLED.equals(reason)) {
                    setSubInfo("GPS nonaktif — ketuk untuk aktifkan", true);
                    tvSubInfo.setOnClickListener(v -> openLocationSettings());
                } else {
                    setSubInfo("Lokasi tidak tersedia — ketuk untuk coba lagi", true);
                }
            }
        });
    }

    private void openLocationSettings() {
        try {
            startActivity(LocationHelper.locationSettingsIntent(this));
        } catch (Exception e) {
            Toast.makeText(this, "Tidak bisa membuka pengaturan lokasi", Toast.LENGTH_SHORT).show();
        }
    }

    private void publishDonorLocation(double lat, double lng) {
        if (mAuth == null || mAuth.getCurrentUser() == null) return;
        if (DemoSessionManager.isDemoMode()) return;
        try {
            String uid = mAuth.getCurrentUser().getUid();
            Map<String, Object> data = new HashMap<>();
            if (currentName != null) data.put("name", currentName);
            if (currentBloodType != null) data.put("bloodType", currentBloodType);
            data.put("lat", lat);
            data.put("lng", lng);
            data.put("updatedAt", System.currentTimeMillis());
            dbRef.child("available_donors").child(uid).updateChildren(data);
        } catch (Exception ignored) {}
    }

    private void loadOngoingDonations(String uid) {
        dbRef.child("applicants")
                .addValueEventListener(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        ongoingContainer.removeAllViews();
                        ongoingSection.setVisibility(View.GONE);
                        int[] count = {0};

                        for (DataSnapshot reqSnap : snapshot.getChildren()) {
                            String requestId = reqSnap.getKey();
                            if (requestId == null) continue;

                            for (DataSnapshot donorSnap : reqSnap.getChildren()) {
                                String donorUid = donorSnap.child("donorUid").getValue(String.class);
                                if (donorUid == null) donorUid = donorSnap.getKey();
                                String status = donorSnap.child("status").getValue(String.class);

                                if (!uid.equals(donorUid)) continue;

                                boolean isOngoingStatus =
                                        DonationFlowHelper.STATUS_APPROVED.equals(status)
                                                || DonationFlowHelper.STATUS_ARRIVED.equals(status)
                                                || DonationFlowHelper.STATUS_DONATING.equals(status);
                                if (!isOngoingStatus) continue;

                                String hn         = donorSnap.child("hospitalName").getValue(String.class);
                                String bt         = donorSnap.child("bloodType").getValue(String.class);
                                Long   at         = donorSnap.child("applyTime").getValue(Long.class);
                                String arriveTime = donorSnap.child("arriveTime").getValue(String.class);

                                final String finalReqId      = requestId;
                                final String finalHn         = hn != null ? hn : "Rumah Sakit";
                                final String finalBt         = bt != null ? bt : "?";
                                final long   finalAt         = at != null ? at : 0;
                                final String finalAppStatus  = status;
                                final String finalArriveTime = arriveTime;

                                dbRef.child("emergency_requests").child(finalReqId)
                                        .addListenerForSingleValueEvent(new ValueEventListener() {
                                            @Override
                                            public void onDataChange(@NonNull DataSnapshot reqData) {
                                                String reqStatus  = reqData.child("status").getValue(String.class);
                                                Long   bags       = reqData.child("bagsNeeded").getValue(Long.class);
                                                String msg        = reqData.child("message").getValue(String.class);
                                                String hospitalId = reqData.child("hospitalId").getValue(String.class);

                                                if (!"ACTIVE".equals(reqStatus)) return;

                                                count[0]++;
                                                ongoingSection.setVisibility(View.VISIBLE);
                                                addOngoingCard(finalReqId, hospitalId, finalHn, finalBt,
                                                        bags != null ? bags : 1,
                                                        msg  != null ? msg  : "",
                                                        finalAt, uid, finalAppStatus, finalArriveTime);
                                            }
                                            @Override public void onCancelled(@NonNull DatabaseError e) {}
                                        });
                            }
                        }
                    }
                    @Override public void onCancelled(@NonNull DatabaseError e) {}
                });
    }

    private void addOngoingCard(String requestId, String hospitalId, String hospitalName,
                                String bloodType, long bags, String message, long approvedTime,
                                String donorUid, String applicantStatus, String arriveTime) {
        View view = LayoutInflater.from(this)
                .inflate(R.layout.item_ongoing_request, ongoingContainer, false);

        com.google.android.material.card.MaterialCardView card =
                view.findViewById(R.id.card_ongoing_request);
        TextView tvBadge    = view.findViewById(R.id.tv_ongoing_badge);
        TextView tvBlood    = view.findViewById(R.id.tv_ongoing_blood);
        TextView tvHospital = view.findViewById(R.id.tv_ongoing_hospital);
        TextView tvBags     = view.findViewById(R.id.tv_ongoing_bags);
        TextView tvMessage  = view.findViewById(R.id.tv_ongoing_message);
        TextView tvTimer    = view.findViewById(R.id.tv_ongoing_timer);
        Button btnChat      = view.findViewById(R.id.btn_ongoing_chat);
        Button btnTicket    = view.findViewById(R.id.btn_ongoing_ticket);
        Button btnCancel    = view.findViewById(R.id.btn_ongoing_cancel);

        int colorVerified     = getResources().getColor(R.color.verified, getTheme());
        int colorVerifiedSoft = getResources().getColor(R.color.verified_soft, getTheme());
        int colorAmber        = getResources().getColor(R.color.amber, getTheme());
        int colorAmberSoft    = getResources().getColor(R.color.amber_soft, getTheme());

        tvBlood.setText(bloodType);
        tvHospital.setText(hospitalName);
        tvBags.setText(bags + " kantong dibutuhkan");

        if (DonationFlowHelper.STATUS_ARRIVED.equals(applicantStatus)) {
            card.setStrokeColor(colorAmber);
            card.setCardBackgroundColor(colorAmberSoft);
            tvBadge.setText("● SUDAH TIBA · CHECKUP");
            tvBadge.setTextColor(colorAmber);
            tvBadge.setBackgroundResource(R.drawable.bg_badge_amber);
            tvBlood.setTextColor(colorAmber);
            tvTimer.setTextColor(colorAmber);
            tvMessage.setText("Kedatangan terverifikasi. Ikuti checkup kesehatan di RS.");
            btnTicket.setText("🩺 Status Checkup");
            btnTicket.setOnClickListener(v -> {
                Intent intent = new Intent(MainActivity.this, CheckupActivity.class);
                intent.putExtra(CheckupActivity.EXTRA_HOSPITAL_NAME, hospitalName);
                intent.putExtra(CheckupActivity.EXTRA_HOSPITAL_ID,   hospitalId);
                intent.putExtra(CheckupActivity.EXTRA_BLOOD_TYPE,    bloodType);
                intent.putExtra(CheckupActivity.EXTRA_ARRIVE_TIME,   arriveTime);
                intent.putExtra(CheckupActivity.EXTRA_REQUEST_ID,    requestId);
                startActivity(intent);
            });
        } else if (DonationFlowHelper.STATUS_DONATING.equals(applicantStatus)) {
            card.setStrokeColor(colorVerified);
            card.setCardBackgroundColor(colorVerifiedSoft);
            tvBadge.setText("● SEDANG MENDONORKAN DARAH");
            tvBadge.setTextColor(colorVerified);
            tvBadge.setBackgroundResource(R.drawable.bg_badge_ok);
            tvBlood.setTextColor(colorVerified);
            tvTimer.setTextColor(colorVerified);
            tvMessage.setText("Checkup layak! Jika sudah selesai donor, scan QR dari RS.");
            btnTicket.setText("📷 Scan QR RS");
            btnTicket.setOnClickListener(v -> {
                Intent intent = new Intent(MainActivity.this, CheckupActivity.class);
                intent.putExtra(CheckupActivity.EXTRA_HOSPITAL_NAME, hospitalName);
                intent.putExtra(CheckupActivity.EXTRA_HOSPITAL_ID,   hospitalId);
                intent.putExtra(CheckupActivity.EXTRA_BLOOD_TYPE,    bloodType);
                intent.putExtra(CheckupActivity.EXTRA_ARRIVE_TIME,   arriveTime);
                intent.putExtra(CheckupActivity.EXTRA_REQUEST_ID,    requestId);
                intent.putExtra(CheckupActivity.EXTRA_AUTO_SCAN,     true);
                startActivity(intent);
            });
            btnCancel.setVisibility(View.GONE);
        } else {
            tvBadge.setText("● DONOR DISETUJUI");
            tvMessage.setText(message.isEmpty() ? "Segera menuju RS dan tunjukkan Tiket QR" : message);
            btnTicket.setText("🎫 Tiket QR");
            btnTicket.setOnClickListener(v -> {
                Intent intent = new Intent(MainActivity.this, TicketActivity.class);
                intent.putExtra("HOSPITAL_NAME", hospitalName);
                intent.putExtra("BLOOD_TYPE",    bloodType);
                intent.putExtra("REQUEST_ID",    requestId);
                startActivity(intent);
            });
        }

        if (approvedTime > 0) {
            android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
            Runnable[] timerRun = {null};
            timerRun[0] = () -> {
                if (!view.isAttachedToWindow()) return;
                long elapsed = (System.currentTimeMillis() - approvedTime) / 1000;
                long hr = elapsed / 3600, mn = (elapsed % 3600) / 60, sc = elapsed % 60;
                tvTimer.setText(String.format(Locale.getDefault(),
                        "%02d:%02d:%02d", hr, mn, sc));
                h.postDelayed(timerRun[0], 1000);
            };
            h.post(timerRun[0]);
        }

        btnChat.setOnClickListener(v -> {
            dbRef.child("chats").addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    for (DataSnapshot chat : snapshot.getChildren()) {
                        String chatDonorId  = chat.child("donorId").getValue(String.class);
                        String chatReqId    = chat.child("requestId").getValue(String.class);
                        String chatHospName = chat.child("hospitalName").getValue(String.class);
                        String chatHospId   = chat.child("hospitalId").getValue(String.class);

                        boolean matchByReq = donorUid.equals(chatDonorId) && requestId.equals(chatReqId);
                        boolean matchByHosp = donorUid.equals(chatDonorId)
                                && hospitalId != null && hospitalId.equals(chatHospId);
                        if (matchByReq || matchByHosp) {
                            Intent intent = new Intent(MainActivity.this, ChatRoomActivity.class);
                            intent.putExtra("CHAT_ID",     chat.getKey());
                            intent.putExtra("OTHER_NAME",  chatHospName != null ? chatHospName : hospitalName);
                            intent.putExtra("SENDER_ROLE", "DONOR");
                            intent.putExtra("SENDER_ID",   donorUid);
                            startActivity(intent);
                            return;
                        }
                    }
                    if (hospitalId != null && !hospitalId.isEmpty()) {
                        String chatId = hospitalId.compareTo(donorUid) < 0
                                ? hospitalId + "_" + donorUid
                                : donorUid + "_" + hospitalId;
                        Intent intent = new Intent(MainActivity.this, ChatRoomActivity.class);
                        intent.putExtra("CHAT_ID",     chatId);
                        intent.putExtra("OTHER_NAME",  hospitalName);
                        intent.putExtra("SENDER_ROLE", "DONOR");
                        intent.putExtra("SENDER_ID",   donorUid);
                        startActivity(intent);
                    } else {
                        startActivity(new Intent(MainActivity.this, ChatListActivity.class));
                    }
                }
                @Override public void onCancelled(@NonNull DatabaseError e) {}
            });
        });

        btnCancel.setOnClickListener(v -> {
            CancellationHelper.showCancellationDialog(MainActivity.this, false, reason -> {
                cancelOngoingDonation(requestId, donorUid, view, reason);
            });
        });

        ongoingContainer.addView(view);
    }

    private void cancelOngoingDonation(String requestId, String donorUid, View cardView, String reason) {
        long now = System.currentTimeMillis();
        dbRef.child("applicants").child(requestId).child(donorUid)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snap) {
                        String hName = snap.child("hospitalName").getValue(String.class);
                        String bType = snap.child("bloodType").getValue(String.class);
                        String dateStr = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(new Date(now));
                        String timeStr = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(now));

                        Map<String, Object> cancelHistory = new HashMap<>();
                        cancelHistory.put("hospitalName", hName != null ? hName : "Rumah Sakit");
                        cancelHistory.put("bloodType", bType != null ? bType : "-");
                        cancelHistory.put("date", dateStr);
                        cancelHistory.put("arriveTime", timeStr);
                        cancelHistory.put("timestamp", now);
                        cancelHistory.put("requestId", requestId);
                        cancelHistory.put("status", "DIBATALKAN");
                        cancelHistory.put("cancelReason", reason);
                        cancelHistory.put("cancelledBy", "Pendonor");
                        cancelHistory.put("cancelledAt", now);
                        cancelHistory.put("rejectionReason", reason);
                        dbRef.child("donorHistory").child(donorUid).push().setValue(cancelHistory);

                        dbRef.child("applicants").child(requestId).child(donorUid).removeValue();
                    }
                    @Override public void onCancelled(@NonNull DatabaseError error) {}
                });

        dbRef.child("emergency_requests").child(requestId)
                .child("donorOnWayCount")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot s) {
                        Long cur = s.getValue(Long.class);
                        long updated = (cur != null && cur > 0) ? cur - 1 : 0;
                        dbRef.child("emergency_requests").child(requestId)
                                .child("donorOnWayCount").setValue(updated);
                    }
                    @Override public void onCancelled(@NonNull DatabaseError e) {}
                });

        dbRef.child("checkins").child(donorUid).removeValue();

        if (cardView.getParent() instanceof android.view.ViewGroup) {
            ((android.view.ViewGroup) cardView.getParent()).removeView(cardView);
        }

        if (ongoingContainer.getChildCount() == 0) {
            ongoingSection.setVisibility(View.GONE);
        }

        Toast.makeText(this, "Kehadiran dibatalkan & dicatat di riwayat. RS telah diberi tahu.", Toast.LENGTH_SHORT).show();
    }

    private void loadDemoEmergencyRequests() {
        List<RequestData> demoList = new ArrayList<>();

        RequestData r1 = new RequestData();
        r1.id = "demo-req-1"; r1.bloodType = "O+"; r1.bagsNeeded = 4;
        r1.hospitalName = "RS Siloam Cikarang"; r1.isEmergency = true;
        r1.urgencyLevel = 1; r1.timestamp = System.currentTimeMillis() - 3600000L;
        r1.status = "ACTIVE";
        demoList.add(r1);

        RequestData r2 = new RequestData();
        r2.id = "demo-req-2"; r2.bloodType = "A+"; r2.bagsNeeded = 2;
        r2.hospitalName = "RS Mitra Keluarga"; r2.isEmergency = true;
        r2.urgencyLevel = 1; r2.timestamp = System.currentTimeMillis() - 1800000L;
        r2.status = "ACTIVE";
        demoList.add(r2);

        requestListContainer.removeAllViews();
        for (RequestData req : demoList) {
            addRequestToView(req, true);
        }
    }

    private void loadEmergencyRequests() {
        requestListContainer.removeAllViews();
        TextView tvLoading = new TextView(this);
        tvLoading.setText("Memuat permintaan...");
        tvLoading.setTextColor(getResources().getColor(R.color.ink_soft, getTheme()));
        tvLoading.setPadding(0, 8, 0, 8);
        requestListContainer.addView(tvLoading);

        dbRef.child("emergency_requests").addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<RequestData> requestList = new ArrayList<>();

                for (DataSnapshot child : snapshot.getChildren()) {
                    String status = child.child("status").getValue(String.class);
                    if (!"ACTIVE".equals(status)) continue;
                    if (targetBroadcastId != null && !targetBroadcastId.isEmpty() && !child.getKey().equals(targetBroadcastId)) {
                        continue;
                    }

                    RequestData req = new RequestData();
                    req.id          = child.getKey();
                    req.bloodType   = child.child("bloodType").getValue(String.class);
                    req.message     = child.child("message").getValue(String.class);
                    req.status      = status;
                    req.hospitalName = child.child("hospitalName").getValue(String.class);
                    if (req.hospitalName == null || req.hospitalName.isEmpty()) {
                        req.hospitalName = "Rumah Sakit";
                    }

                    Long bags = child.child("targetBags").getValue(Long.class);
                    if (bags == null) bags = child.child("bagsNeeded").getValue(Long.class);
                    req.targetBags = (bags != null) ? bags : 1;
                    req.bagsNeeded = req.targetBags;

                    Long collected = child.child("collectedBags").getValue(Long.class);
                    req.collectedBags = (collected != null) ? collected : 0;

                    Long ts = child.child("timestamp").getValue(Long.class);
                    req.timestamp = (ts != null) ? ts : 0;

                    req.urgencyLabel = child.child("urgencyLabel").getValue(String.class);
                    Long urgLvl = child.child("urgencyLevel").getValue(Long.class);
                    if (urgLvl != null) {
                        req.urgencyLevel = urgLvl.intValue();
                        req.isEmergency  = (urgLvl <= 2);
                    } else {
                        if (req.bagsNeeded >= 3) {
                            req.urgencyLevel = 1;
                            req.isEmergency  = true;
                        } else {
                            req.urgencyLevel = 3;
                            req.isEmergency  = false;
                        }
                    }

                    requestList.add(req);
                }

                Collections.sort(requestList, (r1, r2) -> {
                    if (r1.urgencyLevel != r2.urgencyLevel) return Integer.compare(r1.urgencyLevel, r2.urgencyLevel);
                    return Long.compare(r2.timestamp, r1.timestamp);
                });

                requestListContainer.removeAllViews();

                if (requestList.isEmpty()) {
                    TextView empty = new TextView(MainActivity.this);
                    empty.setText("Tidak ada permintaan darurat saat ini.");
                    empty.setTextColor(getResources().getColor(R.color.ink_soft, getTheme()));
                    empty.setPadding(0, 8, 0, 8);
                    requestListContainer.addView(empty);
                } else {
                    for (RequestData req : requestList) {
                        addRequestToView(req, true);
                    }
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                requestListContainer.removeAllViews();
                TextView tvError = new TextView(MainActivity.this);
                tvError.setText("Gagal memuat permintaan: " + error.getMessage());
                tvError.setTextColor(getResources().getColor(R.color.urgent, getTheme()));
                requestListContainer.addView(tvError);
            }
        });
    }

    private void addRequestToView(RequestData req, boolean toEmergencyContainer) {
        LinearLayout targetContainer = toEmergencyContainer
                ? requestListContainer : normalRequestContainer;
        View view = LayoutInflater.from(this).inflate(
                R.layout.item_emergency_request, targetContainer, false);

        TextView tvPriority = view.findViewById(R.id.tv_item_priority);
        TextView tvBlood    = view.findViewById(R.id.tv_item_blood);
        TextView tvHospital = view.findViewById(R.id.tv_item_hospital);
        TextView tvTimer    = view.findViewById(R.id.tv_item_timer);
        Button   btnAccept  = view.findViewById(R.id.btn_item_accept);
        com.google.android.material.card.MaterialCardView card =
                view.findViewById(R.id.card_request);

        int colorUrgent       = getResources().getColor(R.color.urgent,        getTheme());
        int colorUrgentSoft   = getResources().getColor(R.color.urgent_soft,   getTheme());
        int colorAmber        = getResources().getColor(R.color.amber,         getTheme());
        int colorAmberSoft    = getResources().getColor(R.color.amber_soft,    getTheme());
        int colorVerified     = getResources().getColor(R.color.verified,      getTheme());
        int colorVerifiedSoft = getResources().getColor(R.color.verified_soft, getTheme());
        int colorWhite        = getResources().getColor(android.R.color.white, getTheme());

        final String badgeText;
        final int accentColor;
        final int softColor;
        if (req.urgencyLevel == 1) {
            badgeText   = (req.urgencyLabel != null && !req.urgencyLabel.isEmpty())
                    ? "● " + req.urgencyLabel : "● SANGAT URGENT";
            accentColor = colorUrgent;
            softColor   = colorUrgentSoft;
        } else if (req.urgencyLevel == 2) {
            badgeText   = (req.urgencyLabel != null && !req.urgencyLabel.isEmpty())
                    ? "● " + req.urgencyLabel : "● URGENT BIASA";
            accentColor = colorAmber;
            softColor   = colorAmberSoft;
        } else {
            badgeText   = (req.urgencyLabel != null && !req.urgencyLabel.isEmpty())
                    ? "● " + req.urgencyLabel : "● KEBUTUHAN DARAH BIASA";
            accentColor = colorVerified;
            softColor   = colorVerifiedSoft;
        }

        tvPriority.setText(badgeText);
        tvPriority.setBackgroundColor(softColor);
        tvPriority.setTextColor(accentColor);
        if (tvTimer != null) tvTimer.setTextColor(accentColor);
        card.setCardBackgroundColor(softColor);
        btnAccept.setBackgroundColor(accentColor);
        btnAccept.setTextColor(colorWhite);
        tvBlood.setText(req.bloodType + " · Terkumpul " + req.collectedBags + " / " + req.targetBags + " kantong");
        tvHospital.setText(req.hospitalName);

        if (tvTimer != null) {
            if (req.timestamp > 0) {
                long elapsed = (System.currentTimeMillis() - req.timestamp) / 1000;
                long h = elapsed / 3600;
                long m = (elapsed % 3600) / 60;
                long se = elapsed % 60;
                tvTimer.setText(String.format(Locale.getDefault(), "%02d:%02d:%02d", h, m, se));
            } else {
                tvTimer.setVisibility(View.GONE);
            }
        }

        btnAccept.setOnClickListener(v -> {
            Intent intent = new Intent(MainActivity.this, RequestDetailActivity.class);
            intent.putExtra(RequestDetailActivity.EXTRA_HOSPITAL_NAME, req.hospitalName);
            intent.putExtra(RequestDetailActivity.EXTRA_BLOOD_TYPE,    req.bloodType);
            intent.putExtra(RequestDetailActivity.EXTRA_BAGS_NEEDED,   req.bagsNeeded);
            intent.putExtra(RequestDetailActivity.EXTRA_MESSAGE,       req.message);
            intent.putExtra(RequestDetailActivity.EXTRA_TIMESTAMP,     req.timestamp);
            intent.putExtra(RequestDetailActivity.EXTRA_BAGS_URGENT,   req.isEmergency);
            intent.putExtra(RequestDetailActivity.EXTRA_URGENCY_LEVEL, req.urgencyLevel);
            intent.putExtra(RequestDetailActivity.EXTRA_URGENCY_LABEL, req.urgencyLabel);
            intent.putExtra(RequestDetailActivity.EXTRA_REQUEST_ID,    req.id);
            startActivity(intent);
        });

        targetContainer.addView(view);
    }

    private void loadNormalStockRequests() {
        String myUid = (mAuth != null && mAuth.getCurrentUser() != null) ? mAuth.getCurrentUser().getUid() : "";

        dbRef.addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot rootSnap) {
                if (isFinishing() || isDestroyed()) return;
                normalRequestContainer.removeAllViews();

                boolean isGuest = GuestModeManager.isGuestMode(MainActivity.this);

                // Evaluasi 7 kriteria kelayakan donor secara real-time
                DonorEligibilityHelper.EligibilityResult eligibility =
                        DonorEligibilityHelper.evaluate(rootSnap, myUid);

                if (tvEligibilityStatus != null) {
                    if (isGuest) {
                        tvEligibilityStatus.setText("Mode Tamu");
                    } else {
                        tvEligibilityStatus.setText(eligibility.badgeText);
                        if (eligibility.isEligible) {
                            tvEligibilityStatus.setBackgroundResource(R.drawable.bg_badge_ok);
                            tvEligibilityStatus.setTextColor(getResources().getColor(R.color.verified, getTheme()));
                        } else {
                            tvEligibilityStatus.setBackgroundColor(android.graphics.Color.parseColor("#FFEBEE"));
                            tvEligibilityStatus.setTextColor(android.graphics.Color.parseColor("#C62828"));
                        }
                        tvEligibilityStatus.setOnClickListener(v ->
                                new androidx.appcompat.app.AlertDialog.Builder(MainActivity.this)
                                        .setTitle("Status Kelayakan Donor")
                                        .setMessage(eligibility.detailReason)
                                        .setPositiveButton("Mengerti", null)
                                        .show()
                        );
                    }
                }

                // Aturan: Jika status TIDAK LAYAK (dan bukan Guest Mode), semua Permintaan Biasa dihilangkan
                if (!isGuest && !eligibility.isEligible) {
                    TextView tvIneligibleNote = new TextView(MainActivity.this);
                    tvIneligibleNote.setText("Permintaan darah biasa disembunyikan karena status Anda saat ini tidak layak donor (" + eligibility.detailReason + ")");
                    tvIneligibleNote.setTextColor(getResources().getColor(R.color.ink_soft, getTheme()));
                    tvIneligibleNote.setTextSize(12f);
                    tvIneligibleNote.setPadding(0, 6, 0, 8);
                    normalRequestContainer.addView(tvIneligibleNote);
                    return;
                }

                String donorBlood = currentBloodType;
                if ((donorBlood == null || donorBlood.equals("Gol. darah")) && !myUid.isEmpty()) {
                    String btFromDb = rootSnap.child("Users").child(myUid).child("bloodType").getValue(String.class);
                    if (btFromDb != null) donorBlood = btFromDb;
                }

                int matchedCount = 0;
                for (DataSnapshot bSnap : rootSnap.child("normal_broadcasts").getChildren()) {
                    String status = bSnap.child("status").getValue(String.class);
                    if (!"ACTIVE".equals(status)) continue;

                    String hospId = bSnap.child("hospitalId").getValue(String.class);
                    if (hospId == null || hospId.isEmpty()) hospId = bSnap.getKey();
                    if (hospId == null) continue;

                    if (targetBroadcastId != null && !targetBroadcastId.isEmpty()
                            && !targetBroadcastId.equals(bSnap.getKey())
                            && !targetBroadcastId.equals(hospId)) {
                        continue;
                    }

                    DataSnapshot hospUserSnap = rootSnap.child("Users").child(hospId);
                    String hospName = bSnap.child("hospitalName").getValue(String.class);
                    if (hospName == null || hospName.isEmpty()) {
                        hospName = hospUserSnap.child("name").getValue(String.class);
                    }
                    if (hospName == null || hospName.isEmpty()) hospName = "Rumah Sakit";

                    String locLabel = bSnap.child("locationLabel").getValue(String.class);
                    if (locLabel == null || locLabel.isEmpty()) {
                        String city = hospUserSnap.child("addressCity").getValue(String.class);
                        locLabel = (city != null && !city.isEmpty()) ? city : "Lokasi Rumah Sakit";
                    }

                    Double hLat = bSnap.child("lat").getValue(Double.class);
                    Double hLng = bSnap.child("lng").getValue(Double.class);
                    if (hLat == null || hLat == 0.0) hLat = hospUserSnap.child("lat").getValue(Double.class);
                    if (hLng == null || hLng == 0.0) hLng = hospUserSnap.child("lng").getValue(Double.class);

                    java.util.LinkedHashSet<String> neededSet = new java.util.LinkedHashSet<>();
                    DataSnapshot needsSnap = bSnap.child("needs");
                    for (DataSnapshot n : needsSnap.getChildren()) {
                        if (Boolean.TRUE.equals(n.getValue(Boolean.class)) && n.getKey() != null) {
                            neededSet.add(n.getKey());
                        }
                    }

                    if (!isGuest) {
                        if (donorBlood == null || !BloodCompatibilityHelper.hospitalNeedsDonor(donorBlood, neededSet)) {
                            continue;
                        }
                    }

                    matchedCount++;
                    View cardView = LayoutInflater.from(MainActivity.this)
                            .inflate(R.layout.item_normal_stock_request, normalRequestContainer, false);

                    TextView tvHospName = cardView.findViewById(R.id.tv_normal_hospital_name);
                    TextView tvNeeded   = cardView.findViewById(R.id.tv_normal_needed_blood);
                    TextView tvLoc      = cardView.findViewById(R.id.tv_normal_location);
                    TextView tvDist     = cardView.findViewById(R.id.tv_normal_distance);
                    Button btnRoute     = cardView.findViewById(R.id.btn_normal_route);
                    Button btnChat      = cardView.findViewById(R.id.btn_normal_chat);

                    tvHospName.setText(hospName);
                    tvNeeded.setText(BloodCompatibilityHelper.formatHospitalNeededBloodText(donorBlood != null ? donorBlood : "Semua", neededSet));
                    tvLoc.setText("Lokasi: " + locLabel);

                    if (!Double.isNaN(currentLat) && !Double.isNaN(currentLng) && hLat != null && hLng != null && hLat != 0.0) {
                        float[] res = new float[1];
                        android.location.Location.distanceBetween(currentLat, currentLng, hLat, hLng, res);
                        double distKm = res[0] / 1000.0;
                        int estMin = Math.max(1, (int) Math.round((distKm * 1.3 / 30.0) * 60.0));
                        String distStr = (distKm < 1.0)
                                ? Math.max(10, Math.round(distKm * 1000)) + " m"
                                : String.format(Locale.getDefault(), "%.2f km", distKm);
                        tvDist.setText("📍 " + distStr + " • ±" + estMin + " mnt");
                    } else {
                        tvDist.setText("📍 Aktif");
                    }

                    final String finalHospId = hospId;
                    final String finalHospName = hospName;

                    btnRoute.setOnClickListener(v -> {
                        if (GuestModeManager.isGuestMode(MainActivity.this)) {
                            GuestModeManager.requireAuthOrWarn(MainActivity.this, "melihat rute ke rumah sakit");
                            return;
                        }
                        Intent mapIntent = new Intent(MainActivity.this, DonorMapActivity.class);
                        mapIntent.putExtra("FOCUS_HOSPITAL_UID", finalHospId);
                        startActivity(mapIntent);
                    });

                    btnChat.setOnClickListener(v -> {
                        if (GuestModeManager.isGuestMode(MainActivity.this)) {
                            GuestModeManager.requireAuthOrWarn(MainActivity.this, "membuka obrolan rumah sakit");
                            return;
                        }
                        String roomId = (myUid.compareTo(finalHospId) < 0)
                                ? (myUid + "_" + finalHospId)
                                : (finalHospId + "_" + myUid);
                        Intent chatIntent = new Intent(MainActivity.this, ChatRoomActivity.class);
                        chatIntent.putExtra("ROOM_ID", roomId);
                        chatIntent.putExtra("HOSPITAL_NAME", finalHospName);
                        chatIntent.putExtra("PARTNER_UID", finalHospId);
                        chatIntent.putExtra("CURRENT_USER_ID", myUid);
                        startActivity(chatIntent);
                    });

                    normalRequestContainer.addView(cardView);
                }

                if (matchedCount == 0) {
                    TextView empty = new TextView(MainActivity.this);
                    empty.setText("Tidak ada permintaan biasa yang sesuai golongan darah Anda saat ini.");
                    empty.setTextColor(getResources().getColor(R.color.ink_soft, getTheme()));
                    empty.setPadding(0, 8, 0, 8);
                    normalRequestContainer.addView(empty);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    private static class RequestData {
        String id, bloodType, message, status, hospitalName, urgencyLabel;
        long bagsNeeded;
        long targetBags;
        long collectedBags;
        long timestamp;
        boolean isEmergency;
        int urgencyLevel;
        float distanceMeters;
    }
}