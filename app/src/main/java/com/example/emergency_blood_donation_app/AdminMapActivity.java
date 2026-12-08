package com.example.emergency_blood_donation_app;

import android.Manifest;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.graphics.Color;
import android.location.Location;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.animation.LinearInterpolator;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import org.osmdroid.config.Configuration;
import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polygon;
import org.osmdroid.views.overlay.Polyline;
import org.osmdroid.views.overlay.infowindow.InfoWindow;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class AdminMapActivity extends AppCompatActivity {

    private static final String DB_URL = "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app";

    private MapView mMap;
    private DatabaseReference dbRef;
    private String currentAdminUid = "";
    private String currentAdminLabel = "Lokasi Admin";
    private String selectedBloodType = "";
    private GeoPoint adminLocation = null;
    private float lastAccuracyM = -1f;

    private TextView tvLocState, tvLocLabel, tvLocCoords;
    private Marker adminMarker;
    private Polyline activeRouteLine;
    private final Map<String, Marker> activeEntityMarkers = new HashMap<>();
    private ValueEventListener realtimeScanListener;
    private LocationHelper.LiveTracker locationTracker;
    private boolean firstGpsFixDone = false;
    private boolean followMe = true;
    private boolean isScanningActive = false;

    private Button[] bloodButtons;
    private final String[] bloodTypes = {"A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"};
    private final int[] buttonIds = {
            R.id.btn_admin_a_plus, R.id.btn_admin_a_minus, R.id.btn_admin_b_plus, R.id.btn_admin_b_minus,
            R.id.btn_admin_ab_plus, R.id.btn_admin_ab_minus, R.id.btn_admin_o_plus, R.id.btn_admin_o_minus
    };

    private final ActivityResultLauncher<String[]> locationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                Boolean fine = result.get(Manifest.permission.ACCESS_FINE_LOCATION);
                Boolean coarse = result.get(Manifest.permission.ACCESS_COARSE_LOCATION);
                if (Boolean.TRUE.equals(fine) || Boolean.TRUE.equals(coarse)) {
                    startAdminLocationTracking();
                } else {
                    Toast.makeText(this, "Izin lokasi diperlukan untuk memindai peta", Toast.LENGTH_LONG).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Configuration.getInstance().load(getApplicationContext(), getSharedPreferences("osmdroid", MODE_PRIVATE));
        Configuration.getInstance().setUserAgentValue(App.OSM_USER_AGENT);

        setContentView(R.layout.activity_admin_map);

        dbRef = FirebaseDatabase.getInstance(DB_URL).getReference();
        if (FirebaseAuth.getInstance().getCurrentUser() != null) {
            currentAdminUid = FirebaseAuth.getInstance().getCurrentUser().getUid();
        }

        tvLocState = findViewById(R.id.tv_admin_location_state);
        tvLocLabel = findViewById(R.id.tv_admin_location_label);
        tvLocCoords = findViewById(R.id.tv_admin_location_coords);

        mMap = findViewById(R.id.map_admin);
        mMap.setTileSource(new EsriStreetTileSource());
        mMap.setMultiTouchControls(true);
        mMap.getController().setZoom(14.5);
        mMap.getController().setCenter(new GeoPoint(-6.2857, 107.1704));

        mMap.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                followMe = false;
                InfoWindow.closeAllInfoWindowsOn(mMap);
            }
            return false;
        });

        findViewById(R.id.btn_admin_locate_me).setOnClickListener(v -> {
            followMe = true;
            if (adminLocation != null) {
                mMap.getController().animateTo(adminLocation);
                mMap.getController().setZoom(15.0);
                LocationSpotlightHelper.highlightUserLocation(this, mMap, adminLocation);
            } else {
                startAdminLocationTracking();
            }
        });

        ensurePermissionAndTrack();

        bloodButtons = new Button[buttonIds.length];
        for (int i = 0; i < buttonIds.length; i++) {
            bloodButtons[i] = findViewById(buttonIds[i]);
            final int index = i;
            bloodButtons[i].setOnClickListener(v -> {
                selectedBloodType = bloodTypes[index];
                updateBloodButtonsUI();
            });
        }

        findViewById(R.id.btn_admin_scan_all).setOnClickListener(v -> {
            if (selectedBloodType.isEmpty()) {
                Toast.makeText(this, "Pilih golongan darah terlebih dahulu", Toast.LENGTH_SHORT).show();
                return;
            }
            if (adminLocation == null) {
                Toast.makeText(this, "Menunggu sinyal GPS...", Toast.LENGTH_SHORT).show();
                startAdminLocationTracking();
                return;
            }
            isScanningActive = true;
            followMe = true;
            mMap.getController().animateTo(adminLocation);
            startRadarAnimation();
            new Handler(Looper.getMainLooper()).postDelayed(this::startRealtimeScanAll, 1600);
        });

        BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation_admin_map);
        bottomNav.setSelectedItemId(R.id.nav_map);
        bottomNav.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_home) {
                startActivity(new Intent(this, AdminHomeActivity.class));
                finish();
                return true;
            } else if (itemId == R.id.nav_map) {
                return true;
            } else if (itemId == R.id.nav_chat) {
                startActivity(new Intent(this, ChatListActivity.class));
                finish();
                return true;
            } else if (itemId == R.id.nav_profile) {
                startActivity(new Intent(this, ProfileActivity.class));
                finish();
                return true;
            }
            return false;
        });
    }

    private void ensurePermissionAndTrack() {
        if (!LocationHelper.hasPermission(this)) {
            LocationHelper.markPermissionAsked(this);
            locationPermissionLauncher.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            });
            return;
        }
        startAdminLocationTracking();
    }

    private void startAdminLocationTracking() {
        if (!LocationHelper.hasPermission(this) || !LocationHelper.isLocationEnabled(this)) return;
        if (locationTracker != null && locationTracker.isRunning()) return;

        locationTracker = LocationHelper.watch(this, new LocationHelper.LiveListener() {
            @Override
            public void onLocation(double lat, double lng, String label, long timeMs, float accuracyM) {
                if (isFinishing() || isDestroyed()) return;
                adminLocation = new GeoPoint(lat, lng);
                lastAccuracyM = accuracyM;
                currentAdminLabel = (label != null && !label.isEmpty()) ? label : LocationHelper.formatCoordinates(lat, lng);

                if (adminMarker == null) {
                    adminMarker = new Marker(mMap);
                    adminMarker.setIcon(MapMarkerIconHelper.createDonorPin(AdminMapActivity.this, "ADM"));
                    adminMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
                    mMap.getOverlays().add(adminMarker);
                }
                adminMarker.setPosition(adminLocation);
                adminMarker.setTitle("Admin (Anda)");
                adminMarker.setSnippet(currentAdminLabel);
                mMap.invalidate();

                String akurasi = (lastAccuracyM >= 0) ? " · ±" + Math.round(lastAccuracyM) + " m" : "";
                tvLocState.setText("Lokasi ditemukan");
                tvLocLabel.setText(currentAdminLabel);
                tvLocCoords.setText(LocationHelper.formatCoordinates(lat, lng) + akurasi);

                if (!firstGpsFixDone) {
                    firstGpsFixDone = true;
                    mMap.getController().animateTo(adminLocation);
                    mMap.getController().setZoom(14.5);
                } else if (followMe) {
                    mMap.getController().animateTo(adminLocation);
                }
            }

            @Override
            public void onUnavailable(String reason) {}
        });
    }

    private void startRealtimeScanAll() {
        if (realtimeScanListener != null) {
            dbRef.removeEventListener(realtimeScanListener);
        }

        realtimeScanListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot rootSnap) {
                if (!isScanningActive || isFinishing() || adminLocation == null) return;

                for (Marker oldM : activeEntityMarkers.values()) {
                    mMap.getOverlays().remove(oldM);
                }
                activeEntityMarkers.clear();

                int hospitalCount = 0;
                int donorCount = 0;

                // 1. Tampilkan SEMUA Rumah Sakit yang memiliki koordinat GPS
                for (DataSnapshot uSnap : rootSnap.child("Users").getChildren()) {
                    String uid = uSnap.getKey();
                    if (uid == null || uid.equals(currentAdminUid)) continue;
                    String role = uSnap.child("role").getValue(String.class);
                    if (!"HOSPITAL".equalsIgnoreCase(role)) continue;

                    Double lat = uSnap.child("lat").getValue(Double.class);
                    Double lng = uSnap.child("lng").getValue(Double.class);
                    if (lat == null || lng == null || (lat == 0.0 && lng == 0.0)) continue;

                    String hospName = uSnap.child("name").getValue(String.class);
                    if (hospName == null || hospName.isEmpty()) hospName = "Rumah Sakit";
                    String isVerified = uSnap.child("isVerified").getValue(String.class);
                    String verifBadge = "true".equalsIgnoreCase(isVerified) ? "Terverifikasi" : "Belum Verifikasi";
                    String stockStr = uSnap.child("stock").child(selectedBloodType).getValue(String.class);
                    String stockInfo = "Stok " + selectedBloodType + ": " + (stockStr != null && !stockStr.isEmpty() ? stockStr + " kantong" : "-");

                    GeoPoint hospPt = new GeoPoint(lat, lng);
                    double distKm = calcDistanceKm(adminLocation, hospPt);
                    int estMin = Math.max(1, (int) Math.round((distKm * 1.3 / 30.0) * 60.0));

                    Marker hospMarker = createEntityMarker(
                            hospPt,
                            MapMarkerIconHelper.createHospitalPin(AdminMapActivity.this),
                            hospName,
                            "RS · " + verifBadge,
                            stockInfo,
                            formatDistance(distKm, estMin),
                            uid
                    );
                    activeEntityMarkers.put("H_" + uid, hospMarker);
                    mMap.getOverlays().add(hospMarker);
                    hospitalCount++;
                }

                // 2. Tampilkan SEMUA Pendonor aktif yang golongan darahnya sesuai filter
                for (DataSnapshot dSnap : rootSnap.child("available_donors").getChildren()) {
                    String donorUid = dSnap.getKey();
                    if (donorUid == null || donorUid.equals(currentAdminUid)) continue;

                    String blood = dSnap.child("bloodType").getValue(String.class);
                    Double lat = dSnap.child("lat").getValue(Double.class);
                    Double lng = dSnap.child("lng").getValue(Double.class);
                    if (lat == null || lng == null || blood == null) continue;
                    if (!BloodCompatibilityHelper.canDonateTo(blood, selectedBloodType)) continue;

                    String name = dSnap.child("name").getValue(String.class);
                    if (name == null || name.isEmpty()) name = "Pendonor";

                    DonorEligibilityHelper.EligibilityResult elig = DonorEligibilityHelper.evaluate(rootSnap, donorUid);
                    String subText = "Pendonor · " + (elig.isEligible ? "Layak Donor" : "Belum Layak");

                    GeoPoint donorPt = new GeoPoint(lat, lng);
                    double distKm = calcDistanceKm(adminLocation, donorPt);
                    int estMin = Math.max(1, (int) Math.round((distKm * 1.3 / 30.0) * 60.0));

                    Marker donorMarker = createEntityMarker(
                            donorPt,
                            MapMarkerIconHelper.createDonorPin(AdminMapActivity.this, blood),
                            name,
                            "Gol. " + blood,
                            subText,
                            formatDistance(distKm, estMin),
                            donorUid
                    );
                    activeEntityMarkers.put("D_" + donorUid, donorMarker);
                    mMap.getOverlays().add(donorMarker);
                    donorCount++;
                }

                mMap.invalidate();
                Toast.makeText(AdminMapActivity.this,
                        "Ditemukan " + hospitalCount + " RS & " + donorCount + " Pendonor (Gol. " + selectedBloodType + ")",
                        Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };

        dbRef.addValueEventListener(realtimeScanListener);
    }

    private Marker createEntityMarker(GeoPoint targetPt, android.graphics.drawable.Drawable icon,
                                      String title, String badge, String subtitle,
                                      String distText, String partnerUid) {
        Marker marker = new Marker(mMap);
        marker.setPosition(targetPt);
        marker.setIcon(icon);
        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);

        marker.setInfoWindow(new InfoWindow(R.layout.custom_map_infowindow, mMap) {
            @Override
            public void onOpen(Object item) {
                InfoWindow.closeAllInfoWindowsOn(mMap);
                TextView tvTitle = mView.findViewById(R.id.bubble_title);
                TextView tvBadge = mView.findViewById(R.id.bubble_badge);
                TextView tvSubtitle = mView.findViewById(R.id.bubble_subtitle);
                TextView tvDist = mView.findViewById(R.id.bubble_distance);
                Button btnRoute = mView.findViewById(R.id.btn_popup_route);
                Button btnChat = mView.findViewById(R.id.btn_popup_chat);

                tvTitle.setText(title);
                tvBadge.setText(badge);
                tvSubtitle.setText(subtitle);
                tvDist.setText(distText);

                btnRoute.setOnClickListener(v -> {
                    if (adminLocation == null) return;
                    FreeRoutingHelper.fetchRouteAndEta(mMap, adminLocation, targetPt, (routeLine, realDistKm, realMin) -> {
                        if (activeRouteLine != null) mMap.getOverlays().remove(activeRouteLine);
                        activeRouteLine = routeLine;
                        mMap.getOverlays().add(0, activeRouteLine);
                        tvDist.setText(formatDistance(realDistKm, realMin));
                        BoundingBox box = BoundingBox.fromGeoPoints(Arrays.asList(adminLocation, targetPt));
                        mMap.zoomToBoundingBox(box.increaseByScale(1.4f), true);
                        mMap.invalidate();
                    });
                });

                btnChat.setOnClickListener(v -> {
                    String roomId = (currentAdminUid.compareTo(partnerUid) < 0)
                            ? (currentAdminUid + "_" + partnerUid)
                            : (partnerUid + "_" + currentAdminUid);
                    Intent intent = new Intent(AdminMapActivity.this, ChatRoomActivity.class);
                    intent.putExtra("ROOM_ID", roomId);
                    intent.putExtra("HOSPITAL_NAME", title);
                    intent.putExtra("PARTNER_UID", partnerUid);
                    intent.putExtra("CURRENT_USER_ID", currentAdminUid);
                    startActivity(intent);
                });
            }

            @Override
            public void onClose() {}
        });

        marker.setOnMarkerClickListener((m, mapView) -> {
            if (m.isInfoWindowShown()) m.closeInfoWindow();
            else m.showInfoWindow();
            return true;
        });

        return marker;
    }

    private double calcDistanceKm(GeoPoint a, GeoPoint b) {
        float[] res = new float[1];
        Location.distanceBetween(a.getLatitude(), a.getLongitude(), b.getLatitude(), b.getLongitude(), res);
        return res[0] / 1000.0;
    }

    private String formatDistance(double distanceKm, int minutes) {
        String distText = (distanceKm < 1.0)
                ? Math.max(10, Math.round(distanceKm * 1000)) + " m"
                : String.format(Locale.getDefault(), "%.2f km", distanceKm);
        return "📍 " + distText + " • ±" + Math.max(1, minutes) + " menit perjalanan";
    }

    private void startRadarAnimation() {
        if (adminLocation == null) return;
        final Polygon radarCircle = new Polygon(mMap);
        radarCircle.setPoints(Polygon.pointsAsCircle(adminLocation, 10.0));
        radarCircle.setFillColor(Color.argb(50, 211, 47, 47));
        radarCircle.setStrokeColor(Color.parseColor("#D32F2F"));
        radarCircle.setStrokeWidth(4f);
        mMap.getOverlays().add(radarCircle);

        ValueAnimator animator = ValueAnimator.ofFloat(10f, 3500f);
        animator.setDuration(1600);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(animation -> {
            float radius = (float) animation.getAnimatedValue();
            radarCircle.setPoints(Polygon.pointsAsCircle(adminLocation, radius));
            mMap.invalidate();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                mMap.getOverlays().remove(radarCircle);
                mMap.invalidate();
            }
        });
        animator.start();
    }

    private void updateBloodButtonsUI() {
        for (int i = 0; i < bloodButtons.length; i++) {
            if (bloodTypes[i].equals(selectedBloodType)) {
                bloodButtons[i].setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.parseColor("#D32F2F")));
                bloodButtons[i].setTextColor(Color.WHITE);
            } else {
                bloodButtons[i].setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.parseColor("#E0E0E0")));
                bloodButtons[i].setTextColor(Color.BLACK);
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        mMap.onResume();
        startAdminLocationTracking();
    }

    @Override
    protected void onPause() {
        super.onPause();
        mMap.onPause();
        if (locationTracker != null) {
            locationTracker.stop();
            locationTracker = null;
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (dbRef != null && realtimeScanListener != null) {
            dbRef.removeEventListener(realtimeScanListener);
        }
    }
}