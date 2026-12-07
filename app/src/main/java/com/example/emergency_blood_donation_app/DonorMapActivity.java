package com.example.emergency_blood_donation_app;

import android.Manifest;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class DonorMapActivity extends AppCompatActivity {

    private static final String DB_URL = "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app";
    private static final GeoPoint FALLBACK_CENTER = new GeoPoint(-6.2857, 107.1704);
    private static final double DEFAULT_ZOOM = 15.0;

    private MapView mMap;
    private TextView tvLocationState;
    private TextView tvLocationLabel;
    private TextView tvLocationCoords;
    private View btnLocateMe;

    private GeoPoint donorLocation = null;
    private String myLocationLabel = "";
    private float lastAccuracyM = -1f;
    private boolean firstGpsFixDone = false;
    private boolean followMe = true;

    private Marker myLocationMarker;
    private Polygon myAccuracyCircle;
    private final List<Marker> hospitalMarkers = new ArrayList<>();
    private Polyline activeRouteLine;

    private LocationHelper.LiveTracker locationTracker;
    private String myDonorBloodType = "";
    private String focusHospitalUid = null;
    private boolean isMyAccountEligible = true;
    private String myIneligibleReason = "";

    private DatabaseReference dbRef;
    private ValueEventListener mapDataListener;

    private final ActivityResultLauncher<String[]> locationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                Boolean fine = result.get(Manifest.permission.ACCESS_FINE_LOCATION);
                Boolean coarse = result.get(Manifest.permission.ACCESS_COARSE_LOCATION);
                if (Boolean.TRUE.equals(fine)) {
                    startLocationTracking(false);
                } else if (Boolean.TRUE.equals(coarse)) {
                    startLocationTracking(false);
                    showPrecisionDialog();
                } else {
                    Toast.makeText(this, "Izin lokasi diperlukan agar peta dapat menampilkan posisi Anda.", Toast.LENGTH_LONG).show();
                    if (LocationHelper.isPermanentlyDenied(this)) {
                        showPermissionBlockedDialog();
                    }
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Configuration.getInstance().load(
                getApplicationContext(),
                getSharedPreferences("osmdroid", MODE_PRIVATE)
        );
        Configuration.getInstance().setUserAgentValue(App.OSM_USER_AGENT);

        setContentView(R.layout.activity_donor_map);

        dbRef = FirebaseDatabase.getInstance(DB_URL).getReference();
        focusHospitalUid = getIntent().getStringExtra("FOCUS_HOSPITAL_UID");

        tvLocationState = findViewById(R.id.tv_location_state);
        tvLocationLabel = findViewById(R.id.tv_location_label);
        tvLocationCoords = findViewById(R.id.tv_location_coords);
        btnLocateMe = findViewById(R.id.btn_locate_me);

        mMap = findViewById(R.id.map_donor);
        mMap.setTileSource(new EsriStreetTileSource());
        mMap.setUseDataConnection(true);
        mMap.setTilesScaledToDpi(true);
        mMap.setMultiTouchControls(true);
        mMap.getController().setZoom(DEFAULT_ZOOM);
        mMap.getController().setCenter(FALLBACK_CENTER);

        mMap.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                followMe = false;
                InfoWindow.closeAllInfoWindowsOn(mMap);
            }
            return false;
        });

        btnLocateMe.setOnClickListener(v -> {
            followMe = true;
            if (donorLocation != null) {
                mMap.getController().animateTo(donorLocation);
                mMap.getController().setZoom(15.5);
                mMap.invalidate();
                LocationSpotlightHelper.highlightUserLocation(this, mMap, donorLocation);
                String lbl = !myLocationLabel.isEmpty() ? myLocationLabel : "Posisi Anda saat ini";
                Toast.makeText(this, "Lokasi Anda: " + lbl, Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Mencari sinyal GPS...", Toast.LENGTH_SHORT).show();
                startLocationTracking(true);
            }
        });

        Button btnScan = findViewById(R.id.btn_refresh_radar);
        btnScan.setOnClickListener(v -> {
            followMe = true;
            if (donorLocation != null) {
                mMap.getController().animateTo(donorLocation);
                startRadarAnimation();
            } else {
                startLocationTracking(true);
            }
            drawContent();
            if (!isMyAccountEligible && focusHospitalUid == null) {
                Toast.makeText(this,
                        "Status Anda saat ini tidak layak donor (" + myIneligibleReason + ").",
                        Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(this, "Memindai rumah sakit yang sesuai golongan darah Anda...", Toast.LENGTH_SHORT).show();
            }
        });

        setupBottomNav();
        drawContent();
        startLocationTracking(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (mMap != null) {
            mMap.onResume();
            mMap.setUseDataConnection(true);
            mMap.invalidate();
        }
        startLocationTracking(false);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (mMap != null) {
            mMap.onPause();
        }
        stopLocationTracking();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (dbRef != null && mapDataListener != null) {
            dbRef.removeEventListener(mapDataListener);
        }
    }

    private void setupBottomNav() {
        BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation_donor);
        bottomNav.setSelectedItemId(R.id.nav_map);
        bottomNav.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_home) {
                startActivity(new Intent(DonorMapActivity.this, MainActivity.class));
                finish();
                return true;
            } else if (itemId == R.id.nav_map) {
                return true;
            } else if (itemId == R.id.nav_chat) {
                startActivity(new Intent(DonorMapActivity.this, ChatListActivity.class));
                finish();
                return true;
            } else if (itemId == R.id.nav_profile) {
                startActivity(new Intent(DonorMapActivity.this, ProfileActivity.class));
                finish();
                return true;
            }
            return false;
        });
    }

    private void startLocationTracking(boolean fromUser) {
        if (!LocationHelper.hasPermission(this)) {
            if (fromUser) {
                if (LocationHelper.isPermanentlyDenied(this)) {
                    showPermissionBlockedDialog();
                } else {
                    LocationHelper.markPermissionAsked(this);
                    locationPermissionLauncher.launch(new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                    });
                }
            } else if (!LocationHelper.wasPermissionAsked(this)) {
                LocationHelper.markPermissionAsked(this);
                locationPermissionLauncher.launch(new String[]{
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                });
            }
            updateLocationCard();
            return;
        }

        if (!LocationHelper.isLocationEnabled(this)) {
            tvLocationState.setText("GPS tidak aktif");
            tvLocationLabel.setText("Aktifkan GPS perangkat");
            tvLocationCoords.setText("—");
            if (fromUser) {
                startActivity(LocationHelper.locationSettingsIntent(this));
            }
            return;
        }

        if (locationTracker != null && locationTracker.isRunning()) return;

        locationTracker = LocationHelper.watch(this, new LocationHelper.LiveListener() {
            @Override
            public void onLocation(double lat, double lng, String label, long timeMs, float accuracyM) {
                if (isFinishing() || isDestroyed()) return;

                GeoPoint prevLocation = donorLocation;
                donorLocation = new GeoPoint(lat, lng);
                lastAccuracyM = accuracyM;
                myLocationLabel = (label != null && !label.isEmpty())
                        ? label
                        : LocationHelper.formatCoordinates(lat, lng);

                updateLocationCard();
                updateMyLocationMarker(donorLocation, "Lokasi Anda", myLocationLabel);
                publishDonorLocationToFirebase(lat, lng);

                if (!firstGpsFixDone) {
                    firstGpsFixDone = true;
                    if (focusHospitalUid == null) {
                        mMap.getController().setCenter(donorLocation);
                        mMap.getController().setZoom(DEFAULT_ZOOM);
                    }
                    mMap.invalidate();
                    drawContent();
                } else if (followMe && focusHospitalUid == null) {
                    boolean jumpedFar = false;
                    if (prevLocation != null) {
                        float[] d = new float[1];
                        Location.distanceBetween(prevLocation.getLatitude(), prevLocation.getLongitude(), lat, lng, d);
                        jumpedFar = d[0] > 300f;
                    }
                    if (jumpedFar) {
                        mMap.getController().setCenter(donorLocation);
                    } else {
                        mMap.getController().animateTo(donorLocation);
                    }
                    mMap.invalidate();
                }
            }

            @Override
            public void onUnavailable(String reason) {
                if (isFinishing() || isDestroyed()) return;
                updateLocationCard();
            }
        });
    }

    private void stopLocationTracking() {
        if (locationTracker != null) {
            locationTracker.stop();
            locationTracker = null;
        }
    }

    private void updateLocationCard() {
        if (donorLocation == null) {
            tvLocationState.setText("Mencari lokasi…");
            tvLocationLabel.setText("GPS belum aktif");
            tvLocationCoords.setText("—");
            return;
        }
        String akurasi = (lastAccuracyM >= 0) ? " · ±" + Math.round(lastAccuracyM) + " m" : "";
        tvLocationState.setText("Lokasi ditemukan");
        tvLocationLabel.setText(myLocationLabel);
        tvLocationCoords.setText(
                LocationHelper.formatCoordinates(donorLocation.getLatitude(), donorLocation.getLongitude()) + akurasi
        );
    }

    private void publishDonorLocationToFirebase(double lat, double lng) {
        if (DemoSessionManager.isDemoMode()) return;
        if (FirebaseAuth.getInstance().getCurrentUser() == null) return;
        String uid = FirebaseAuth.getInstance().getCurrentUser().getUid();
        Map<String, Object> updates = new HashMap<>();
        updates.put("lat", lat);
        updates.put("lng", lng);
        updates.put("updatedAt", System.currentTimeMillis());
        dbRef.child("available_donors").child(uid).updateChildren(updates);
    }

    private void updateMyLocationMarker(GeoPoint point, String title, String snippet) {
        if (myLocationMarker == null) {
            myLocationMarker = new Marker(mMap);
            myLocationMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER);
            GradientDrawable dot = new GradientDrawable();
            dot.setShape(GradientDrawable.OVAL);
            dot.setColor(Color.parseColor("#D32F2F"));
            dot.setStroke(Math.round(3 * getResources().getDisplayMetrics().density), Color.WHITE);
            int size = Math.round(18 * getResources().getDisplayMetrics().density);
            dot.setSize(size, size);
            myLocationMarker.setIcon(dot);
            mMap.getOverlays().add(myLocationMarker);
        }
        myLocationMarker.setPosition(point);
        myLocationMarker.setTitle(title);
        myLocationMarker.setSnippet(snippet);

        if (lastAccuracyM > 5f) {
            if (myAccuracyCircle == null) {
                myAccuracyCircle = new Polygon(mMap);
                myAccuracyCircle.setFillColor(Color.argb(30, 211, 47, 47));
                myAccuracyCircle.setStrokeColor(Color.argb(90, 211, 47, 47));
                myAccuracyCircle.setStrokeWidth(2f);
                mMap.getOverlays().add(0, myAccuracyCircle);
            }
            myAccuracyCircle.setPoints(Polygon.pointsAsCircle(point, lastAccuracyM));
        }
        mMap.invalidate();
    }

    private String formatDistanceAndDuration(double distanceKm, int minutes) {
        String distText = (distanceKm < 1.0)
                ? Math.max(10, Math.round(distanceKm * 1000)) + " m"
                : String.format(Locale.getDefault(), "%.2f km", distanceKm);
        return "📍 " + distText + " • ±" + Math.max(1, minutes) + " menit perjalanan";
    }

    private void drawContent() {
        for (Marker m : hospitalMarkers) mMap.getOverlays().remove(m);
        hospitalMarkers.clear();

        if (donorLocation != null) {
            String snippet = !myLocationLabel.isEmpty() ? myLocationLabel : "Anda berada di sini";
            updateMyLocationMarker(donorLocation, "Lokasi Anda", snippet);
        }

        GeoPoint base = (donorLocation != null) ? donorLocation : FALLBACK_CENTER;
        String myUid = (FirebaseAuth.getInstance().getCurrentUser() != null)
                ? FirebaseAuth.getInstance().getCurrentUser().getUid() : "";

        if (mapDataListener != null) {
            dbRef.removeEventListener(mapDataListener);
        }

        mapDataListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot rootSnap) {
                if (isFinishing() || isDestroyed()) return;
                for (Marker m : hospitalMarkers) mMap.getOverlays().remove(m);
                hospitalMarkers.clear();

                // Evaluasi kelayakan donor saat ini
                DonorEligibilityHelper.EligibilityResult eligibility =
                        DonorEligibilityHelper.evaluate(rootSnap, myUid);
                isMyAccountEligible = eligibility.isEligible;
                myIneligibleReason = eligibility.detailReason;

                // Jika pendonor TIDAK LAYAK dan tidak sedang membuka rute sesi darurat aktif,
                // jangan tampilkan marker rumah sakit di radar peta
                if (!isMyAccountEligible && focusHospitalUid == null) {
                    mMap.invalidate();
                    return;
                }

                if (!myUid.isEmpty()) {
                    String bt = rootSnap.child("Users").child(myUid).child("bloodType").getValue(String.class);
                    if (bt != null && !bt.isEmpty()) {
                        myDonorBloodType = bt;
                    }
                }

                Map<String, LinkedHashSet<String>> hospitalNeededMap = new HashMap<>();
                for (DataSnapshot reqSnap : rootSnap.child("emergency_requests").getChildren()) {
                    if (!"ACTIVE".equals(reqSnap.child("status").getValue(String.class))) continue;
                    String hId = reqSnap.child("hospitalId").getValue(String.class);
                    String bt = reqSnap.child("bloodType").getValue(String.class);
                    if (hId != null && bt != null && !bt.isEmpty()) {
                        hospitalNeededMap.computeIfAbsent(hId, k -> new LinkedHashSet<>()).add(bt);
                    }
                }

                for (DataSnapshot bSnap : rootSnap.child("normal_broadcasts").getChildren()) {
                    if (!"ACTIVE".equals(bSnap.child("status").getValue(String.class))) continue;
                    String hId = bSnap.child("hospitalId").getValue(String.class);
                    if (hId == null || hId.isEmpty()) hId = bSnap.getKey();
                    if (hId == null) continue;
                    for (DataSnapshot n : bSnap.child("needs").getChildren()) {
                        if (Boolean.TRUE.equals(n.getValue(Boolean.class)) && n.getKey() != null) {
                            hospitalNeededMap.computeIfAbsent(hId, k -> new LinkedHashSet<>()).add(n.getKey());
                        }
                    }
                }

                for (DataSnapshot uSnap : rootSnap.child("Users").getChildren()) {
                    if (!"HOSPITAL".equals(uSnap.child("role").getValue(String.class))) continue;

                    String hospUid = uSnap.getKey();
                    if (hospUid == null) continue;

                    String hospName = uSnap.child("name").getValue(String.class);
                    if (hospName == null || hospName.isEmpty()) hospName = "Rumah Sakit";

                    Double lat = uSnap.child("lat").getValue(Double.class);
                    Double lng = uSnap.child("lng").getValue(Double.class);
                    if (lat == null || lng == null || lat == 0.0) continue;

                    LinkedHashSet<String> neededSet = hospitalNeededMap.getOrDefault(hospUid, new LinkedHashSet<>());
                    DataSnapshot stockStatus = uSnap.child("stock_status");
                    for (DataSnapshot st : stockStatus.getChildren()) {
                        if (Boolean.TRUE.equals(st.getValue(Boolean.class)) && st.getKey() != null) {
                            neededSet.add(st.getKey());
                        }
                    }

                    boolean isFocusedHospital = (focusHospitalUid != null && focusHospitalUid.equals(hospUid));
                    if (!isFocusedHospital && !myDonorBloodType.isEmpty()
                            && !BloodCompatibilityHelper.hospitalNeedsDonor(myDonorBloodType, neededSet)) {
                        continue;
                    }

                    CharSequence formattedNeededText = BloodCompatibilityHelper.formatHospitalNeededBloodText(myDonorBloodType, neededSet);
                    addRSMarker(new GeoPoint(lat, lng), hospUid, hospName, formattedNeededText, base, myUid);
                }
                mMap.invalidate();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        dbRef.addValueEventListener(mapDataListener);
    }

    private void addRSMarker(GeoPoint point, String hospUid, String title, CharSequence formattedNeededText, GeoPoint from, String myUid) {
        Marker marker = new Marker(mMap);
        marker.setPosition(point);
        marker.setIcon(MapMarkerIconHelper.createHospitalPin(this));
        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);

        float[] results = new float[1];
        Location.distanceBetween(from.getLatitude(), from.getLongitude(), point.getLatitude(), point.getLongitude(), results);
        double distKm = results[0] / 1000.0;
        int estMin = Math.max(1, (int) Math.round((distKm * 1.3 / 30.0) * 60.0));
        String initialDistStr = formatDistanceAndDuration(distKm, estMin);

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
                tvBadge.setText("RS");
                tvSubtitle.setTypeface(null, Typeface.NORMAL);
                tvSubtitle.setText(formattedNeededText);
                tvDist.setText(initialDistStr);

                btnRoute.setOnClickListener(v -> {
                    GeoPoint startPt = (donorLocation != null) ? donorLocation : from;
                    Toast.makeText(DonorMapActivity.this, "Menampilkan rute menuju " + title + "...", Toast.LENGTH_SHORT).show();
                    FreeRoutingHelper.fetchRouteAndEta(mMap, startPt, point, (routeLine, realDistKm, realMin) -> {
                        if (activeRouteLine != null) mMap.getOverlays().remove(activeRouteLine);
                        activeRouteLine = routeLine;
                        mMap.getOverlays().add(0, activeRouteLine);
                        tvDist.setText(formatDistanceAndDuration(realDistKm, realMin));
                        BoundingBox box = BoundingBox.fromGeoPoints(Arrays.asList(startPt, point));
                        mMap.zoomToBoundingBox(box.increaseByScale(1.4f), true);
                        mMap.invalidate();
                    });
                });

                btnChat.setOnClickListener(v -> {
                    String roomId = (myUid.compareTo(hospUid) < 0) ? (myUid + "_" + hospUid) : (hospUid + "_" + myUid);
                    Intent intent = new Intent(DonorMapActivity.this, ChatRoomActivity.class);
                    intent.putExtra("ROOM_ID", roomId);
                    intent.putExtra("HOSPITAL_NAME", title);
                    intent.putExtra("PARTNER_UID", hospUid);
                    intent.putExtra("CURRENT_USER_ID", myUid);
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

        hospitalMarkers.add(marker);
        mMap.getOverlays().add(marker);

        if (focusHospitalUid != null && focusHospitalUid.equals(hospUid)) {
            focusHospitalUid = null;
            mMap.getController().animateTo(point);
            marker.showInfoWindow();
            GeoPoint startPt = (donorLocation != null) ? donorLocation : from;
            FreeRoutingHelper.fetchRouteAndEta(mMap, startPt, point, (routeLine, realDistKm, realMin) -> {
                if (activeRouteLine != null) mMap.getOverlays().remove(activeRouteLine);
                activeRouteLine = routeLine;
                mMap.getOverlays().add(0, activeRouteLine);
                BoundingBox box = BoundingBox.fromGeoPoints(Arrays.asList(startPt, point));
                mMap.zoomToBoundingBox(box.increaseByScale(1.4f), true);
                mMap.invalidate();
            });
        }
    }

    private void showPrecisionDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Aktifkan lokasi presisi")
                .setMessage("Saat ini izin lokasi hanya perkiraan. Aktifkan lokasi presisi agar jarak ke rumah sakit akurat.")
                .setPositiveButton("Aktifkan", (d, w) -> {
                    LocationHelper.markPermissionAsked(this);
                    locationPermissionLauncher.launch(new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                    });
                })
                .setNegativeButton("Nanti", null)
                .show();
    }

    private void showPermissionBlockedDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Izin lokasi diblokir")
                .setMessage("Buka pengaturan aplikasi untuk mengaktifkan izin lokasi.")
                .setPositiveButton("Buka Pengaturan", (d, w) -> {
                    try {
                        startActivity(LocationHelper.appSettingsIntent(this));
                    } catch (Exception ignored) {}
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    private void startRadarAnimation() {
        if (donorLocation == null) return;
        final Polygon radarCircle = new Polygon(mMap);
        radarCircle.setPoints(Polygon.pointsAsCircle(donorLocation, 10.0));
        radarCircle.setFillColor(Color.argb(45, 211, 47, 47));
        radarCircle.setStrokeColor(Color.parseColor("#D32F2F"));
        radarCircle.setStrokeWidth(4f);
        mMap.getOverlays().add(radarCircle);

        android.animation.ValueAnimator animator = android.animation.ValueAnimator.ofFloat(10f, 3500f);
        animator.setDuration(1800);
        animator.setInterpolator(new android.view.animation.LinearInterpolator());
        animator.addUpdateListener(animation -> {
            float radius = (float) animation.getAnimatedValue();
            radarCircle.setPoints(Polygon.pointsAsCircle(donorLocation, radius));
            mMap.invalidate();
        });
        animator.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                mMap.getOverlays().remove(radarCircle);
                mMap.invalidate();
            }
        });
        animator.start();
    }
}