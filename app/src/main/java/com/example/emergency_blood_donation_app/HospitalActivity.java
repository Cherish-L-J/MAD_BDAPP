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

public class HospitalActivity extends AppCompatActivity {

    private static final String DB_URL = "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app";

    private MapView mMap;
    private DatabaseReference dbRef;
    private String currentHospitalUid = "";
    private String currentHospitalName = "Rumah Sakit";
    private String currentHospitalLabel = "Lokasi Rumah Sakit";
    private String neededBloodType = "";
    private GeoPoint hospitalLocation = null;
    private float lastAccuracyM = -1f;
    private boolean isHospitalVerified = false;

    private TextView tvHospLocState, tvHospLocLabel, tvHospLocCoords;
    private Button btnSearchDonor;

    private Marker hospitalMarker;
    private Polyline activeRouteLine;
    private final Map<String, Marker> liveDonorMarkers = new HashMap<>();
    private ValueEventListener liveDonorsListener;
    private LocationHelper.LiveTracker hospitalLocationTracker;
    private boolean firstGpsFixDone = false;
    private boolean followMe = true;
    private boolean isScanningActive = false;

    private Button[] bloodButtons;
    private final String[] bloodTypes = {"A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"};
    private final int[] buttonIds = {
            R.id.btn_a_plus, R.id.btn_a_minus, R.id.btn_b_plus, R.id.btn_b_minus,
            R.id.btn_ab_plus, R.id.btn_ab_minus, R.id.btn_o_plus, R.id.btn_o_minus
    };

    private final ActivityResultLauncher<String[]> locationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                Boolean fine = result.get(Manifest.permission.ACCESS_FINE_LOCATION);
                Boolean coarse = result.get(Manifest.permission.ACCESS_COARSE_LOCATION);
                if (Boolean.TRUE.equals(fine) || Boolean.TRUE.equals(coarse)) {
                    startHospitalLocationTracking();
                } else {
                    Toast.makeText(this, "Izin lokasi diperlukan untuk mendeteksi posisi Rumah Sakit", Toast.LENGTH_LONG).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Configuration.getInstance().load(getApplicationContext(), getSharedPreferences("osmdroid", MODE_PRIVATE));
        Configuration.getInstance().setUserAgentValue(App.OSM_USER_AGENT);

        setContentView(R.layout.activity_hospital);

        dbRef = FirebaseDatabase.getInstance(DB_URL).getReference();
        if (DemoSessionManager.isDemoMode()) {
            currentHospitalUid = DemoSessionManager.DEMO_HOSPITAL_UID;
            isHospitalVerified = true;
        } else if (FirebaseAuth.getInstance().getCurrentUser() != null) {
            currentHospitalUid = FirebaseAuth.getInstance().getCurrentUser().getUid();
        }

        tvHospLocState = findViewById(R.id.tv_hosp_location_state);
        tvHospLocLabel = findViewById(R.id.tv_hosp_location_label);
        tvHospLocCoords = findViewById(R.id.tv_hosp_location_coords);
        btnSearchDonor = findViewById(R.id.btn_search_donor);
        if (!isHospitalVerified) {
            btnSearchDonor.setAlpha(0.55f);
        }

        mMap = findViewById(R.id.map);
        mMap.setTileSource(new EsriStreetTileSource());
        mMap.setMultiTouchControls(true);
        mMap.getController().setZoom(15.0);
        mMap.getController().setCenter(new GeoPoint(-6.2857, 107.1704));

        mMap.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                followMe = false;
                InfoWindow.closeAllInfoWindowsOn(mMap);
            }
            return false;
        });

        findViewById(R.id.btn_hospital_locate_me).setOnClickListener(v -> {
            followMe = true;
            if (hospitalLocation != null) {
                mMap.getController().animateTo(hospitalLocation);
                mMap.getController().setZoom(15.5);
                LocationSpotlightHelper.highlightUserLocation(this, mMap, hospitalLocation);
                Toast.makeText(this, "Lokasi RS: " + currentHospitalLabel, Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Mencari lokasi GPS...", Toast.LENGTH_SHORT).show();
                startHospitalLocationTracking();
            }
        });

        loadHospitalProfileAndStartTracking();

        bloodButtons = new Button[buttonIds.length];
        for (int i = 0; i < buttonIds.length; i++) {
            bloodButtons[i] = findViewById(buttonIds[i]);
            final int index = i;
            bloodButtons[i].setOnClickListener(v -> {
                neededBloodType = bloodTypes[index];
                updateBloodButtonsUI();
            });
        }

        btnSearchDonor.setOnClickListener(v -> {
            if (!isHospitalVerified) {
                Toast.makeText(this, "Akun Rumah Sakit belum terverifikasi KYC. Radar pendonor belum dapat digunakan.", Toast.LENGTH_LONG).show();
                return;
            }
            if (neededBloodType.isEmpty()) {
                Toast.makeText(this, "Pilih golongan darah terlebih dahulu", Toast.LENGTH_SHORT).show();
                return;
            }
            if (hospitalLocation == null) {
                Toast.makeText(this, "Menunggu sinyal GPS Rumah Sakit...", Toast.LENGTH_SHORT).show();
                startHospitalLocationTracking();
                return;
            }
            isScanningActive = true;
            followMe = true;
            mMap.getController().animateTo(hospitalLocation);
            startRadarAnimation();
            new Handler(Looper.getMainLooper()).postDelayed(this::startRealtimeDonorTracking, 1800);
        });

        BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation_hospital);
        bottomNav.setSelectedItemId(R.id.nav_map);
        bottomNav.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_home) {
                startActivity(new Intent(HospitalActivity.this, HospitalHomeActivity.class));
                finish();
                return true;
            } else if (itemId == R.id.nav_map) {
                return true;
            } else if (itemId == R.id.nav_chat) {
                startActivity(new Intent(HospitalActivity.this, ChatListActivity.class));
                finish();
                return true;
            } else if (itemId == R.id.nav_profile) {
                startActivity(new Intent(HospitalActivity.this, ProfileActivity.class));
                finish();
                return true;
            }
            return false;
        });
    }

    private String formatDistanceAndDuration(double distanceKm, int minutes) {
        String distText = (distanceKm < 1.0)
                ? Math.max(10, Math.round(distanceKm * 1000)) + " m"
                : String.format(Locale.getDefault(), "%.2f km", distanceKm);
        return "📍 " + distText + " • ±" + Math.max(1, minutes) + " menit perjalanan";
    }

    private void updateHospitalLocationCard() {
        if (hospitalLocation == null) {
            tvHospLocState.setText("Mencari lokasi…");
            tvHospLocLabel.setText("GPS belum aktif");
            tvHospLocCoords.setText("—");
            return;
        }
        String akurasi = (lastAccuracyM >= 0) ? " · ±" + Math.round(lastAccuracyM) + " m" : "";
        tvHospLocState.setText("Lokasi ditemukan");
        tvHospLocLabel.setText(currentHospitalLabel);
        tvHospLocCoords.setText(
                LocationHelper.formatCoordinates(hospitalLocation.getLatitude(), hospitalLocation.getLongitude()) + akurasi);
    }

    private void loadHospitalProfileAndStartTracking() {
        if (!currentHospitalUid.isEmpty() && !DemoSessionManager.isDemoMode()) {
            dbRef.child("Users").child(currentHospitalUid).addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snap) {
                    String name = snap.child("name").getValue(String.class);
                    if (name != null && !name.isEmpty()) currentHospitalName = name;

                    String isVerified = snap.child("isVerified").getValue(String.class);
                    isHospitalVerified = "true".equalsIgnoreCase(isVerified);
                    btnSearchDonor.setAlpha(isHospitalVerified ? 1.0f : 0.55f);

                    Double savedLat = snap.child("lat").getValue(Double.class);
                    Double savedLng = snap.child("lng").getValue(Double.class);
                    if (savedLat != null && savedLng != null && savedLat != 0.0 && hospitalLocation == null) {
                        hospitalLocation = new GeoPoint(savedLat, savedLng);
                        mMap.getController().setCenter(hospitalLocation);
                        placeHospitalMarker();
                        updateHospitalLocationCard();
                    }
                    ensurePermissionAndTrack();
                }

                @Override
                public void onCancelled(@NonNull DatabaseError error) {
                    ensurePermissionAndTrack();
                }
            });
        } else {
            ensurePermissionAndTrack();
        }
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
        startHospitalLocationTracking();
    }

    private void startHospitalLocationTracking() {
        if (!LocationHelper.hasPermission(this)) return;
        if (!LocationHelper.isLocationEnabled(this)) {
            Toast.makeText(this, "Aktifkan GPS di pengaturan perangkat", Toast.LENGTH_LONG).show();
            return;
        }
        if (hospitalLocationTracker != null && hospitalLocationTracker.isRunning()) return;

        hospitalLocationTracker = LocationHelper.watch(this, new LocationHelper.LiveListener() {
            @Override
            public void onLocation(double lat, double lng, String label, long timeMs, float accuracyM) {
                if (isFinishing() || isDestroyed()) return;

                hospitalLocation = new GeoPoint(lat, lng);
                lastAccuracyM = accuracyM;
                currentHospitalLabel = (label != null && !label.isEmpty())
                        ? label
                        : LocationHelper.formatCoordinates(lat, lng);

                placeHospitalMarker();
                updateHospitalLocationCard();
                saveAndPublishHospitalCoords(lat, lng);

                if (!firstGpsFixDone) {
                    firstGpsFixDone = true;
                    mMap.getController().animateTo(hospitalLocation);
                    mMap.getController().setZoom(15.0);
                } else if (followMe) {
                    mMap.getController().animateTo(hospitalLocation);
                }
            }

            @Override
            public void onUnavailable(String reason) {
                if (isFinishing() || isDestroyed()) return;
                updateHospitalLocationCard();
            }
        });
    }

    private void saveAndPublishHospitalCoords(double lat, double lng) {
        if (currentHospitalUid.isEmpty()) return;
        Map<String, Object> coords = new HashMap<>();
        coords.put("lat", lat);
        coords.put("lng", lng);
        dbRef.child("Users").child(currentHospitalUid).updateChildren(coords);
    }

    private void placeHospitalMarker() {
        if (hospitalLocation == null) return;
        if (hospitalMarker == null) {
            hospitalMarker = new Marker(mMap);
            hospitalMarker.setIcon(MapMarkerIconHelper.createHospitalPin(this));
            hospitalMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
            mMap.getOverlays().add(hospitalMarker);
        }
        hospitalMarker.setPosition(hospitalLocation);
        hospitalMarker.setTitle(currentHospitalName);
        hospitalMarker.setSnippet(currentHospitalLabel);
        mMap.invalidate();
    }

    private void startRealtimeDonorTracking() {
        if (!isHospitalVerified) return;
        if (liveDonorsListener != null) {
            dbRef.removeEventListener(liveDonorsListener);
        }

        liveDonorsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot rootSnap) {
                if (!isScanningActive || isFinishing() || hospitalLocation == null) return;

                for (Marker oldM : liveDonorMarkers.values()) {
                    mMap.getOverlays().remove(oldM);
                }
                liveDonorMarkers.clear();

                DataSnapshot donorsSnap = rootSnap.child("available_donors");
                int found = 0;

                for (DataSnapshot child : donorsSnap.getChildren()) {
                    String donorUid = child.getKey();
                    if (donorUid == null || donorUid.equals(currentHospitalUid)) continue;

                    String name = child.child("name").getValue(String.class);
                    String blood = child.child("bloodType").getValue(String.class);
                    Double lat = child.child("lat").getValue(Double.class);
                    Double lng = child.child("lng").getValue(Double.class);

                    if (lat == null || lng == null || blood == null) continue;
                    if (!BloodCompatibilityHelper.canDonateTo(blood, neededBloodType)) continue;

                    DonorEligibilityHelper.EligibilityResult eligibility =
                            DonorEligibilityHelper.evaluate(rootSnap, donorUid);
                    if (!eligibility.isEligible) {
                        continue;
                    }

                    GeoPoint donorPt = new GeoPoint(lat, lng);
                    float[] res = new float[1];
                    Location.distanceBetween(hospitalLocation.getLatitude(), hospitalLocation.getLongitude(), lat, lng, res);
                    double distKm = res[0] / 1000.0;
                    int estMinutes = Math.max(1, (int) Math.round((distKm * 1.3 / 30.0) * 60.0));

                    String displayName = (name != null && !name.isEmpty()) ? name : "Pendonor Aktif";
                    String initialDistStr = formatDistanceAndDuration(distKm, estMinutes);

                    Marker donorMarker = new Marker(mMap);
                    donorMarker.setPosition(donorPt);
                    donorMarker.setIcon(MapMarkerIconHelper.createDonorPin(HospitalActivity.this, blood));
                    donorMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);

                    donorMarker.setInfoWindow(new InfoWindow(R.layout.custom_map_infowindow, mMap) {
                        @Override
                        public void onOpen(Object item) {
                            InfoWindow.closeAllInfoWindowsOn(mMap);
                            TextView tvTitle = mView.findViewById(R.id.bubble_title);
                            TextView tvBadge = mView.findViewById(R.id.bubble_badge);
                            TextView tvSubtitle = mView.findViewById(R.id.bubble_subtitle);
                            TextView tvDist = mView.findViewById(R.id.bubble_distance);
                            Button btnRoute = mView.findViewById(R.id.btn_popup_route);
                            Button btnChat = mView.findViewById(R.id.btn_popup_chat);

                            tvTitle.setText(displayName);
                            tvBadge.setText("Gol. " + blood);
                            tvSubtitle.setText("Pendonor Aktif · Siap Donor");
                            tvDist.setText(initialDistStr);

                            btnRoute.setOnClickListener(v -> {
                                Toast.makeText(HospitalActivity.this, "Memuat jalur rute pendonor...", Toast.LENGTH_SHORT).show();
                                FreeRoutingHelper.fetchRouteAndEta(mMap, donorPt, hospitalLocation, (routeLine, realDistKm, realMin) -> {
                                    if (activeRouteLine != null) mMap.getOverlays().remove(activeRouteLine);
                                    activeRouteLine = routeLine;
                                    mMap.getOverlays().add(0, activeRouteLine);
                                    tvDist.setText(formatDistanceAndDuration(realDistKm, realMin));
                                    BoundingBox box = BoundingBox.fromGeoPoints(Arrays.asList(donorPt, hospitalLocation));
                                    mMap.zoomToBoundingBox(box.increaseByScale(1.4f), true);
                                    mMap.invalidate();
                                });
                            });

                            btnChat.setOnClickListener(v -> {
                                String roomId = (currentHospitalUid.compareTo(donorUid) < 0)
                                        ? (currentHospitalUid + "_" + donorUid)
                                        : (donorUid + "_" + currentHospitalUid);
                                Intent intent = new Intent(HospitalActivity.this, ChatRoomActivity.class);
                                intent.putExtra("ROOM_ID", roomId);
                                intent.putExtra("HOSPITAL_NAME", displayName + " (" + blood + ")");
                                intent.putExtra("PARTNER_UID", donorUid);
                                intent.putExtra("CURRENT_USER_ID", currentHospitalUid);
                                startActivity(intent);
                            });
                        }

                        @Override
                        public void onClose() {}
                    });

                    donorMarker.setOnMarkerClickListener((m, mapView) -> {
                        if (m.isInfoWindowShown()) m.closeInfoWindow();
                        else m.showInfoWindow();
                        return true;
                    });

                    liveDonorMarkers.put(donorUid, donorMarker);
                    mMap.getOverlays().add(donorMarker);
                    found++;
                }

                mMap.invalidate();
                if (found == 0) {
                    Toast.makeText(HospitalActivity.this,
                            "Belum ada pendonor aktif & layak golongan " + neededBloodType,
                            Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };

        dbRef.addValueEventListener(liveDonorsListener);
    }

    private void startRadarAnimation() {
        if (hospitalLocation == null) return;
        final Polygon radarCircle = new Polygon(mMap);
        radarCircle.setPoints(Polygon.pointsAsCircle(hospitalLocation, 10.0));
        radarCircle.setFillColor(Color.argb(50, 211, 47, 47));
        radarCircle.setStrokeColor(Color.parseColor("#D32F2F"));
        radarCircle.setStrokeWidth(4f);
        mMap.getOverlays().add(radarCircle);

        ValueAnimator animator = ValueAnimator.ofFloat(10f, 3500f);
        animator.setDuration(1800);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(animation -> {
            float radius = (float) animation.getAnimatedValue();
            radarCircle.setPoints(Polygon.pointsAsCircle(hospitalLocation, radius));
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
            if (bloodTypes[i].equals(neededBloodType)) {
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
        startHospitalLocationTracking();
    }

    @Override
    protected void onPause() {
        super.onPause();
        mMap.onPause();
        if (hospitalLocationTracker != null) {
            hospitalLocationTracker.stop();
            hospitalLocationTracker = null;
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (dbRef != null && liveDonorsListener != null) {
            dbRef.removeEventListener(liveDonorsListener);
        }
    }
}