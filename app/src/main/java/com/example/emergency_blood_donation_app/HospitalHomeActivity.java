package com.example.emergency_blood_donation_app;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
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

import java.util.HashMap;
import java.util.Map;

public class HospitalHomeActivity extends AppCompatActivity {

    private FirebaseAuth mAuth;
    private DatabaseReference dbRef;
    private TextView tvHospitalName, tvHospitalStatus;
    private View btnCustomerService;
    private LinearLayout activeRequestsContainer;
    private Button btnCreateEmergency, btnUpdateStock;

    private EditText etStockAPlus, etStockAMinus, etStockBPlus, etStockBMinus;
    private EditText etStockABPlus, etStockABMinus, etStockOPlus, etStockOMinus;
    private Switch switchAPlus, switchAMinus, switchBPlus, switchBMinus;
    private Switch switchABPlus, switchABMinus, switchOPlus, switchOMinus;
    private TextView tvWarningAPlus, tvWarningAMinus, tvWarningBPlus, tvWarningBMinus;
    private TextView tvWarningABPlus, tvWarningABMinus, tvWarningOPlus, tvWarningOMinus;

    private final Map<String, Integer> avgDailyUsageMap = new HashMap<>();
    private final String[] bloodTypes = {"A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"};

    private final android.os.Handler stockDebounceHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Map<String, Runnable> stockSaveRunnables = new HashMap<>();

    private String currentHospitalName = "Rumah Sakit";
    private String currentHospitalCity = "Mencari lokasi...";
    private String currentHospitalUid  = "";
    private double hospitalLat = 0.0;
    private double hospitalLng = 0.0;
    private boolean isBindingInitialStock = false;
    private boolean isHospitalVerified = false;
    private boolean listenersAttached = false;

    private LocationHelper.LiveTracker hospitalLocationTracker;

    private final ActivityResultLauncher<String[]> locationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                Boolean fine = result.get(Manifest.permission.ACCESS_FINE_LOCATION);
                Boolean coarse = result.get(Manifest.permission.ACCESS_COARSE_LOCATION);
                if (Boolean.TRUE.equals(fine) || Boolean.TRUE.equals(coarse)) {
                    startHospitalRealtimeLocation();
                }
            });

    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (isGranted && !currentHospitalUid.isEmpty()) {
                    AppNotificationManager.startListening(this, currentHospitalUid, "HOSPITAL");
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_hospital_home);

        mAuth = FirebaseAuth.getInstance();
        dbRef = FirebaseDatabase.getInstance("https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app").getReference();

        for (String bt : bloodTypes) avgDailyUsageMap.put(bt, 5);

        tvHospitalName = findViewById(R.id.tv_hospital_name);
        tvHospitalStatus = findViewById(R.id.tv_hospital_status);
        btnCustomerService = findViewById(R.id.btn_customer_service);
        activeRequestsContainer = findViewById(R.id.active_requests_container);
        btnCreateEmergency = findViewById(R.id.btn_create_emergency);
        btnUpdateStock = findViewById(R.id.btn_update_stock);

        initStockComponents();
        applyVerificationLock(false);

        if (DemoSessionManager.isDemoMode()) {
            currentHospitalUid  = DemoSessionManager.DEMO_HOSPITAL_UID;
            currentHospitalName = DemoSessionManager.DEMO_HOSPITAL_NAME;
            isHospitalVerified  = true;
            tvHospitalName.setText("Halo, " + currentHospitalName + " (Demo)");
            tvHospitalStatus.setText("Mode Demo • Terverifikasi");
            CustomerServiceHelper.hide(btnCustomerService);
            applyVerificationLock(true);
        } else if (mAuth.getCurrentUser() != null) {
            currentHospitalUid = mAuth.getCurrentUser().getUid();
            CustomerServiceHelper.bind(btnCustomerService, this, "HOSPITAL",
                    currentHospitalUid, currentHospitalName);
            ensureNotificationPermissionAndListen(currentHospitalUid);

            dbRef.child("Users").child(currentHospitalUid).addValueEventListener(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    if (snapshot.exists()) {
                        String name = snapshot.child("name").getValue(String.class);
                        String liveLabel = snapshot.child("currentLocationLabel").getValue(String.class);
                        String city = snapshot.child("addressCity").getValue(String.class);
                        String district = snapshot.child("addressDistrict").getValue(String.class);
                        String isVerified = snapshot.child("isVerified").getValue(String.class);
                        Double lat = snapshot.child("lat").getValue(Double.class);
                        Double lng = snapshot.child("lng").getValue(Double.class);

                        if (lat != null) hospitalLat = lat;
                        if (lng != null) hospitalLng = lng;
                        if (name != null && !name.isEmpty()) currentHospitalName = name;

                        if (liveLabel != null && !liveLabel.isEmpty()) {
                            currentHospitalCity = liveLabel;
                        } else if (currentHospitalCity.equals("Mencari lokasi...")) {
                            if (district != null && !district.isEmpty() && city != null && !city.isEmpty()) {
                                currentHospitalCity = district + ", " + city;
                            } else if (city != null && !city.isEmpty()) {
                                currentHospitalCity = city;
                            }
                        }

                        isHospitalVerified = "true".equalsIgnoreCase(isVerified);

                        tvHospitalName.setText("Halo, " + currentHospitalName);
                        updateHeaderSubtitle();
                        CustomerServiceHelper.bind(btnCustomerService, HospitalHomeActivity.this,
                                "HOSPITAL", currentHospitalUid, currentHospitalName);

                        DataSnapshot avgSnap = snapshot.child("avgDailyUsage");
                        for (String bt : bloodTypes) {
                            Object raw = avgSnap.child(bt).getValue();
                            int parsed = parsePositiveInt(raw, 5);
                            avgDailyUsageMap.put(bt, parsed);
                        }

                        loadStockAndSetupListeners(snapshot);
                        applyVerificationLock(isHospitalVerified);
                        loadActiveRequests();
                    }
                }
                @Override public void onCancelled(@NonNull DatabaseError error) {}
            });

            ensureLocationPermissionAndStart();
        }

        btnCreateEmergency.setOnClickListener(v -> {
            if (!isHospitalVerified) {
                Toast.makeText(this, "Akun Rumah Sakit belum terverifikasi KYC. Tidak dapat membuat permintaan darurat.", Toast.LENGTH_LONG).show();
                return;
            }
            startActivity(new Intent(HospitalHomeActivity.this, CreateRequestActivity.class));
        });

        btnUpdateStock.setOnClickListener(v -> {
            if (!isHospitalVerified) {
                Toast.makeText(this, "Akun Rumah Sakit belum terverifikasi KYC. Tidak dapat memperbarui stok darah.", Toast.LENGTH_LONG).show();
                return;
            }
            if (!currentHospitalUid.isEmpty() && !DemoSessionManager.isDemoMode()) {
                saveStock(currentHospitalUid);
            } else {
                Toast.makeText(this, "Stok diperbarui (Demo)", Toast.LENGTH_SHORT).show();
            }
        });

        BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation_hospital);
        bottomNav.setSelectedItemId(R.id.nav_home);
        bottomNav.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_home) {
                return true;
            } else if (itemId == R.id.nav_map) {
                startActivity(new Intent(HospitalHomeActivity.this, HospitalActivity.class));
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                return true;
            } else if (itemId == R.id.nav_chat) {
                startActivity(new Intent(HospitalHomeActivity.this, ChatListActivity.class));
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                return true;
            } else if (itemId == R.id.nav_profile) {
                startActivity(new Intent(HospitalHomeActivity.this, ProfileActivity.class));
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                return true;
            }
            return false;
        });
    }

    private void ensureNotificationPermissionAndListen(String hospUid) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            }
        }
        AppNotificationManager.startListening(this, hospUid, "HOSPITAL");
    }

    private void updateHeaderSubtitle() {
        if (DemoSessionManager.isDemoMode()) {
            tvHospitalStatus.setText("Mode Demo • Terverifikasi");
            return;
        }
        String statusVerif = isHospitalVerified ? "Terverifikasi" : "Menunggu Verifikasi";
        tvHospitalStatus.setText(currentHospitalCity + " • " + statusVerif);
    }

    private void ensureLocationPermissionAndStart() {
        if (!LocationHelper.hasPermission(this)) {
            LocationHelper.markPermissionAsked(this);
            locationPermissionLauncher.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            });
            return;
        }
        startHospitalRealtimeLocation();
    }

    private void startHospitalRealtimeLocation() {
        if (DemoSessionManager.isDemoMode() || currentHospitalUid.isEmpty()) return;
        if (!LocationHelper.hasPermission(this)) return;
        if (!LocationHelper.isLocationEnabled(this)) return;
        if (hospitalLocationTracker != null && hospitalLocationTracker.isRunning()) return;

        hospitalLocationTracker = LocationHelper.watch(this, new LocationHelper.LiveListener() {
            @Override
            public void onLocation(double lat, double lng, String label, long timeMs, float accuracyM) {
                if (isFinishing() || isDestroyed()) return;

                hospitalLat = lat;
                hospitalLng = lng;
                String resolvedLabel = (label != null && !label.isEmpty())
                        ? label
                        : LocationHelper.formatCoordinates(lat, lng);

                currentHospitalCity = resolvedLabel;
                updateHeaderSubtitle();

                Map<String, Object> locUpdate = new HashMap<>();
                locUpdate.put("lat", lat);
                locUpdate.put("lng", lng);
                locUpdate.put("currentLocationLabel", resolvedLabel);
                dbRef.child("Users").child(currentHospitalUid).updateChildren(locUpdate);

                if (isHospitalVerified) {
                    checkAndCreateNormalBroadcast(currentHospitalUid);
                }
            }

            @Override
            public void onUnavailable(String reason) {
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!DemoSessionManager.isDemoMode() && !currentHospitalUid.isEmpty()) {
            AppNotificationManager.startListening(this, currentHospitalUid, "HOSPITAL");
            startHospitalRealtimeLocation();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (hospitalLocationTracker != null) {
            hospitalLocationTracker.stop();
            hospitalLocationTracker = null;
        }
    }

    private void applyVerificationLock(boolean verified) {
        EditText[] allStockInputs = {
                etStockAPlus, etStockAMinus, etStockBPlus, etStockBMinus,
                etStockABPlus, etStockABMinus, etStockOPlus, etStockOMinus
        };
        Switch[] allSwitches = {
                switchAPlus, switchAMinus, switchBPlus, switchBMinus,
                switchABPlus, switchABMinus, switchOPlus, switchOMinus
        };
        TextView[] allWarnings = {
                tvWarningAPlus, tvWarningAMinus, tvWarningBPlus, tvWarningBMinus,
                tvWarningABPlus, tvWarningABMinus, tvWarningOPlus, tvWarningOMinus
        };

        if (!verified) {
            btnCreateEmergency.setAlpha(0.55f);
            btnUpdateStock.setAlpha(0.55f);

            isBindingInitialStock = true;
            for (int i = 0; i < allStockInputs.length; i++) {
                allStockInputs[i].setEnabled(false);
                allStockInputs[i].setAlpha(0.6f);

                allSwitches[i].setChecked(false);
                allSwitches[i].setEnabled(false);
                allSwitches[i].setAlpha(0.5f);

                allWarnings[i].setVisibility(View.VISIBLE);
                allWarnings[i].setTextColor(Color.parseColor("#757575"));
                allWarnings[i].setText("Terkunci: Menunggu verifikasi KYC oleh Admin.");
            }
            isBindingInitialStock = false;
        } else {
            btnCreateEmergency.setAlpha(1.0f);
            btnUpdateStock.setAlpha(1.0f);

            for (int i = 0; i < allStockInputs.length; i++) {
                allStockInputs[i].setEnabled(true);
                allStockInputs[i].setAlpha(1.0f);
                allSwitches[i].setAlpha(1.0f);
            }
        }
    }

    private int parsePositiveInt(Object val, int fallback) {
        if (val == null) return fallback;
        try {
            int n = Integer.parseInt(String.valueOf(val).trim());
            return n > 0 ? n : fallback;
        } catch (Exception e) {
            return fallback;
        }
    }

    private void initStockComponents() {
        etStockAPlus = findViewById(R.id.et_stock_a_plus);
        etStockAMinus = findViewById(R.id.et_stock_a_minus);
        etStockBPlus = findViewById(R.id.et_stock_b_plus);
        etStockBMinus = findViewById(R.id.et_stock_b_minus);
        etStockABPlus = findViewById(R.id.et_stock_ab_plus);
        etStockABMinus = findViewById(R.id.et_stock_ab_minus);
        etStockOPlus = findViewById(R.id.et_stock_o_plus);
        etStockOMinus = findViewById(R.id.et_stock_o_minus);

        switchAPlus = findViewById(R.id.switch_a_plus);
        switchAMinus = findViewById(R.id.switch_a_minus);
        switchBPlus = findViewById(R.id.switch_b_plus);
        switchBMinus = findViewById(R.id.switch_b_minus);
        switchABPlus = findViewById(R.id.switch_ab_plus);
        switchABMinus = findViewById(R.id.switch_ab_minus);
        switchOPlus = findViewById(R.id.switch_o_plus);
        switchOMinus = findViewById(R.id.switch_o_minus);

        tvWarningAPlus = findViewById(R.id.tv_warning_a_plus);
        tvWarningAMinus = findViewById(R.id.tv_warning_a_minus);
        tvWarningBPlus = findViewById(R.id.tv_warning_b_plus);
        tvWarningBMinus = findViewById(R.id.tv_warning_b_minus);
        tvWarningABPlus = findViewById(R.id.tv_warning_ab_plus);
        tvWarningABMinus = findViewById(R.id.tv_warning_ab_minus);
        tvWarningOPlus = findViewById(R.id.tv_warning_o_plus);
        tvWarningOMinus = findViewById(R.id.tv_warning_o_minus);
    }

    private void updateStockFieldIfUnfocused(EditText etStock, String value) {
        if (etStock != null && !etStock.hasFocus()) {
            etStock.setText(value != null ? value : "");
        }
    }

    private void loadStockAndSetupListeners(DataSnapshot snapshot) {
        isBindingInitialStock = true;
        if (snapshot.hasChild("stock")) {
            DataSnapshot stock = snapshot.child("stock");
            updateStockFieldIfUnfocused(etStockAPlus, stock.child("A+").getValue(String.class));
            updateStockFieldIfUnfocused(etStockAMinus, stock.child("A-").getValue(String.class));
            updateStockFieldIfUnfocused(etStockBPlus, stock.child("B+").getValue(String.class));
            updateStockFieldIfUnfocused(etStockBMinus, stock.child("B-").getValue(String.class));
            updateStockFieldIfUnfocused(etStockABPlus, stock.child("AB+").getValue(String.class));
            updateStockFieldIfUnfocused(etStockABMinus, stock.child("AB-").getValue(String.class));
            updateStockFieldIfUnfocused(etStockOPlus, stock.child("O+").getValue(String.class));
            updateStockFieldIfUnfocused(etStockOMinus, stock.child("O-").getValue(String.class));
        }

        if (isHospitalVerified) {
            DataSnapshot status = snapshot.child("stock_status");
            applySavedOrEvaluatedState(etStockAPlus, switchAPlus, tvWarningAPlus, "A+", status.child("A+").getValue(Boolean.class));
            applySavedOrEvaluatedState(etStockAMinus, switchAMinus, tvWarningAMinus, "A-", status.child("A-").getValue(Boolean.class));
            applySavedOrEvaluatedState(etStockBPlus, switchBPlus, tvWarningBPlus, "B+", status.child("B+").getValue(Boolean.class));
            applySavedOrEvaluatedState(etStockBMinus, switchBMinus, tvWarningBMinus, "B-", status.child("B-").getValue(Boolean.class));
            applySavedOrEvaluatedState(etStockABPlus, switchABPlus, tvWarningABPlus, "AB+", status.child("AB+").getValue(Boolean.class));
            applySavedOrEvaluatedState(etStockABMinus, switchABMinus, tvWarningABMinus, "AB-", status.child("AB-").getValue(Boolean.class));
            applySavedOrEvaluatedState(etStockOPlus, switchOPlus, tvWarningOPlus, "O+", status.child("O+").getValue(Boolean.class));
            applySavedOrEvaluatedState(etStockOMinus, switchOMinus, tvWarningOMinus, "O-", status.child("O-").getValue(Boolean.class));
        }
        isBindingInitialStock = false;

        if (!listenersAttached) {
            listenersAttached = true;
            setupStockListener(etStockAPlus, switchAPlus, tvWarningAPlus, "A+");
            setupStockListener(etStockAMinus, switchAMinus, tvWarningAMinus, "A-");
            setupStockListener(etStockBPlus, switchBPlus, tvWarningBPlus, "B+");
            setupStockListener(etStockBMinus, switchBMinus, tvWarningBMinus, "B-");
            setupStockListener(etStockABPlus, switchABPlus, tvWarningABPlus, "AB+");
            setupStockListener(etStockABMinus, switchABMinus, tvWarningABMinus, "AB-");
            setupStockListener(etStockOPlus, switchOPlus, tvWarningOPlus, "O+");
            setupStockListener(etStockOMinus, switchOMinus, tvWarningOMinus, "O-");
        }
    }

    private void applySavedOrEvaluatedState(EditText etStock, Switch toggle, TextView tvWarning, String bloodType, Boolean savedToggle) {
        String raw = etStock.getText().toString().trim();
        int minUsage = avgDailyUsageMap.getOrDefault(bloodType, 5);
        int maxStock = minUsage * 6;

        if (raw.isEmpty()) {
            toggle.setEnabled(true);
            toggle.setChecked(savedToggle != null ? savedToggle : false);
            tvWarning.setVisibility(View.GONE);
            return;
        }

        int currentStock = parsePositiveIntOrZero(raw);
        if (currentStock > maxStock) {
            toggle.setChecked(false);
            toggle.setEnabled(false);
            tvWarning.setVisibility(View.VISIBLE);
            tvWarning.setTextColor(Color.parseColor("#D32F2F"));
            tvWarning.setText("Stok melebihi batas bank darah (maks. " + maxStock + " kantong). Penerimaan ditutup.");
        } else if (currentStock < minUsage) {
            toggle.setEnabled(true);
            toggle.setChecked(savedToggle != null ? savedToggle : true);
            tvWarning.setVisibility(View.VISIBLE);
            tvWarning.setTextColor(Color.parseColor("#D32F2F"));
            tvWarning.setText("Stok di bawah rata-rata penggunaan harian (min. " + minUsage + " kantong). Butuh donor!");
        } else {
            toggle.setEnabled(true);
            toggle.setChecked(savedToggle != null ? savedToggle : false);
            tvWarning.setVisibility(View.VISIBLE);
            tvWarning.setTextColor(Color.parseColor("#2E7D32"));
            tvWarning.setText("Stok mencukupi rata-rata harian (" + minUsage + "–" + maxStock + " kantong).");
        }
    }

    private int parsePositiveIntOrZero(String s) {
        try {
            return Math.max(0, Integer.parseInt(s.trim()));
        } catch (Exception e) {
            return 0;
        }
    }

    private void setupStockListener(EditText etStock, Switch toggle, TextView tvWarning, String bloodType) {
        etStock.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (isBindingInitialStock || !isHospitalVerified) return;
                String stockStr = s.toString().trim();
                if (stockStr.isEmpty()) {
                    tvWarning.setVisibility(View.GONE);
                    toggle.setEnabled(true);
                } else {
                    int currentStock = parsePositiveIntOrZero(stockStr);
                    int minUsage = avgDailyUsageMap.getOrDefault(bloodType, 5);
                    int maxStock = minUsage * 6;

                    if (currentStock > maxStock) {
                        toggle.setChecked(false);
                        toggle.setEnabled(false);
                        tvWarning.setVisibility(View.VISIBLE);
                        tvWarning.setTextColor(Color.parseColor("#D32F2F"));
                        tvWarning.setText("Stok melebihi batas bank darah (maks. " + maxStock + " kantong). Tidak bisa menerima donor.");
                    } else if (currentStock < minUsage) {
                        toggle.setEnabled(true);
                        toggle.setChecked(true);
                        tvWarning.setVisibility(View.VISIBLE);
                        tvWarning.setTextColor(Color.parseColor("#D32F2F"));
                        tvWarning.setText("Stok di bawah rata-rata penggunaan harian (min. " + minUsage + " kantong). Butuh donor!");
                    } else {
                        toggle.setEnabled(true);
                        toggle.setChecked(false);
                        tvWarning.setVisibility(View.VISIBLE);
                        tvWarning.setTextColor(Color.parseColor("#2E7D32"));
                        tvWarning.setText("Stok mencukupi rata-rata harian (" + minUsage + "–" + maxStock + " kantong).");
                    }
                }

                Runnable existing = stockSaveRunnables.remove(bloodType);
                if (existing != null) {
                    stockDebounceHandler.removeCallbacks(existing);
                }

                if (!stockStr.isEmpty()) {
                    Runnable saveTask = () -> saveSingleStockSilently(bloodType, stockStr, toggle.isChecked());
                    stockSaveRunnables.put(bloodType, saveTask);
                    stockDebounceHandler.postDelayed(saveTask, 600);
                }
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        etStock.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus) {
                Runnable pending = stockSaveRunnables.remove(bloodType);
                if (pending != null) {
                    stockDebounceHandler.removeCallbacks(pending);
                }
                if (!isBindingInitialStock && isHospitalVerified && !currentHospitalUid.isEmpty()) {
                    String val = etStock.getText().toString().trim();
                    if (val.isEmpty()) {
                        val = "0";
                        isBindingInitialStock = true;
                        etStock.setText("0");
                        isBindingInitialStock = false;
                    }
                    saveSingleStockSilently(bloodType, val, toggle.isChecked());
                }
            }
        });

        etStock.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE
                    || actionId == android.view.inputmethod.EditorInfo.IME_ACTION_NEXT) {
                Runnable pending = stockSaveRunnables.remove(bloodType);
                if (pending != null) {
                    stockDebounceHandler.removeCallbacks(pending);
                }
                if (!isBindingInitialStock && isHospitalVerified && !currentHospitalUid.isEmpty()) {
                    String val = etStock.getText().toString().trim();
                    if (val.isEmpty()) {
                        val = "0";
                        isBindingInitialStock = true;
                        etStock.setText("0");
                        isBindingInitialStock = false;
                    }
                    saveSingleStockSilently(bloodType, val, toggle.isChecked());
                }
            }
            return false;
        });

        toggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isBindingInitialStock) return;
            if (!isHospitalVerified) {
                isBindingInitialStock = true;
                toggle.setChecked(false);
                isBindingInitialStock = false;
                Toast.makeText(HospitalHomeActivity.this, "Akun Rumah Sakit belum terverifikasi KYC.", Toast.LENGTH_SHORT).show();
                return;
            }
            saveToggleState(bloodType, isChecked);
            if (!currentHospitalUid.isEmpty()) {
                checkAndCreateNormalBroadcast(currentHospitalUid);
            }
        });
    }

    private void saveSingleStockSilently(String bloodType, String stockStr, boolean isChecked) {
        if (!isHospitalVerified || mAuth.getCurrentUser() == null || currentHospitalUid.isEmpty()) return;
        String userId = currentHospitalUid;
        dbRef.child("Users").child(userId).child("stock").child(bloodType).setValue(stockStr);
        dbRef.child("Users").child(userId).child("stock_status").child(bloodType).setValue(isChecked);
        checkAndCreateNormalBroadcast(userId);
    }

    private void saveToggleState(String bloodType, boolean isChecked) {
        if (!isHospitalVerified || mAuth.getCurrentUser() == null) return;
        String userId = mAuth.getCurrentUser().getUid();
        dbRef.child("Users").child(userId).child("stock_status").child(bloodType).setValue(isChecked);
    }

    private void saveStock(String userId) {
        if (!isHospitalVerified) return;
        Map<String, Object> stockMap = new HashMap<>();
        stockMap.put("A+", etStockAPlus.getText().toString().trim());
        stockMap.put("A-", etStockAMinus.getText().toString().trim());
        stockMap.put("B+", etStockBPlus.getText().toString().trim());
        stockMap.put("B-", etStockBMinus.getText().toString().trim());
        stockMap.put("AB+", etStockABPlus.getText().toString().trim());
        stockMap.put("AB-", etStockABMinus.getText().toString().trim());
        stockMap.put("O+", etStockOPlus.getText().toString().trim());
        stockMap.put("O-", etStockOMinus.getText().toString().trim());

        dbRef.child("Users").child(userId).child("stock").setValue(stockMap)
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(this, "Stok darah & kebutuhan donor diperbarui", Toast.LENGTH_SHORT).show();
                    checkAndCreateNormalBroadcast(userId);
                })
                .addOnFailureListener(e -> Toast.makeText(this, "Gagal: " + e.getMessage(), Toast.LENGTH_SHORT).show());
    }

    private void checkAndCreateNormalBroadcast(String hospitalId) {
        if (!isHospitalVerified) return;

        Map<String, Boolean> statusMap = new HashMap<>();
        statusMap.put("A+", switchAPlus.isChecked());
        statusMap.put("A-", switchAMinus.isChecked());
        statusMap.put("B+", switchBPlus.isChecked());
        statusMap.put("B-", switchBMinus.isChecked());
        statusMap.put("AB+", switchABPlus.isChecked());
        statusMap.put("AB-", switchABMinus.isChecked());
        statusMap.put("O+", switchOPlus.isChecked());
        statusMap.put("O-", switchOMinus.isChecked());

        boolean anyNeeded = false;
        for (Boolean b : statusMap.values()) {
            if (Boolean.TRUE.equals(b)) {
                anyNeeded = true;
                break;
            }
        }

        if (!anyNeeded) {
            dbRef.child("normal_broadcasts").child(hospitalId).removeValue();
            return;
        }

        Map<String, Object> broadcastData = new HashMap<>();
        broadcastData.put("hospitalId", hospitalId);
        broadcastData.put("hospitalName", currentHospitalName);
        broadcastData.put("locationLabel", currentHospitalCity);
        broadcastData.put("lat", hospitalLat);
        broadcastData.put("lng", hospitalLng);
        broadcastData.put("timestamp", System.currentTimeMillis());
        broadcastData.put("status", "ACTIVE");
        broadcastData.put("needs", statusMap);

        dbRef.child("normal_broadcasts").child(hospitalId).setValue(broadcastData);
    }

    private void loadActiveRequests() {
        if (mAuth.getCurrentUser() == null) return;
        dbRef.child("emergency_requests").orderByChild("hospitalId").equalTo(mAuth.getCurrentUser().getUid())
                .addValueEventListener(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        activeRequestsContainer.removeAllViews();
                        java.util.List<DataSnapshot> activeSnapshots = new java.util.ArrayList<>();

                        for (DataSnapshot child : snapshot.getChildren()) {
                            String status = child.child("status").getValue(String.class);
                            if ("ACTIVE".equals(status) && child.getKey() != null) {
                                activeSnapshots.add(child);
                            }
                        }

                        java.util.Collections.sort(activeSnapshots, (a, b) -> {
                            int lvlA = getUrgencyLevelFromSnapshot(a);
                            int lvlB = getUrgencyLevelFromSnapshot(b);
                            if (lvlA != lvlB) return Integer.compare(lvlA, lvlB);
                            Long tsA = a.child("timestamp").getValue(Long.class);
                            Long tsB = b.child("timestamp").getValue(Long.class);
                            return Long.compare(tsB != null ? tsB : 0L, tsA != null ? tsA : 0L);
                        });

                        for (DataSnapshot child : activeSnapshots) {
                            String reqId     = child.getKey();
                            String bloodType = child.child("bloodType").getValue(String.class);
                            int    urgLevel  = getUrgencyLevelFromSnapshot(child);

                            View view = LayoutInflater.from(HospitalHomeActivity.this)
                                    .inflate(R.layout.item_hospital_request, activeRequestsContainer, false);

                            com.google.android.material.card.MaterialCardView card =
                                    view.findViewById(R.id.card_hospital_request);
                            TextView tvTitle  = view.findViewById(R.id.tv_req_urgency_title);
                            TextView tvStatus = view.findViewById(R.id.tv_req_status);
                            TextView tvId     = view.findViewById(R.id.tv_req_id);
                            TextView tvBlood  = view.findViewById(R.id.tv_req_blood);
                            Button   btnDetail = view.findViewById(R.id.btn_req_action);

                            int cardColor;
                            String headerText;
                            if (urgLevel == 1) {
                                cardColor  = getResources().getColor(R.color.urgent, getTheme());
                                headerText = "🔴 SANGAT URGENT";
                            } else if (urgLevel == 2) {
                                cardColor  = getResources().getColor(R.color.amber, getTheme());
                                headerText = "🟡 URGENT BIASA";
                            } else {
                                cardColor  = getResources().getColor(R.color.verified, getTheme());
                                headerText = "🟢 KEBUTUHAN DARAH BIASA";
                            }

                            card.setCardBackgroundColor(cardColor);
                            tvTitle.setText(headerText);
                            tvStatus.setTextColor(cardColor);
                            btnDetail.setTextColor(cardColor);

                            Long targetBags    = child.child("targetBags").getValue(Long.class);
                            if (targetBags == null) targetBags = child.child("bagsNeeded").getValue(Long.class);
                            Long collectedBags = child.child("collectedBags").getValue(Long.class);
                            long col = (collectedBags != null) ? collectedBags : 0L;
                            long tgt = (targetBags != null) ? targetBags : 1L;

                            tvId.setText("ID: " + reqId);
                            tvBlood.setText("Butuh Darah " + bloodType + " • Terkumpul " + col + " / " + tgt + " Kantong");

                            btnDetail.setOnClickListener(v -> {
                                Intent intent = new Intent(HospitalHomeActivity.this, DonorApplicantsActivity.class);
                                intent.putExtra("BROADCAST_ID", reqId);
                                startActivity(intent);
                            });

                            activeRequestsContainer.addView(view);
                        }

                        if (activeSnapshots.isEmpty()) {
                            TextView empty = new TextView(HospitalHomeActivity.this);
                            empty.setText(isHospitalVerified
                                    ? "Tidak ada permintaan aktif."
                                    : "Tidak ada permintaan aktif. Selesaikan verifikasi KYC untuk membuat permintaan donor.");
                            empty.setPadding(0, 16, 0, 16);
                            activeRequestsContainer.addView(empty);
                        }
                    }
                    @Override public void onCancelled(@NonNull DatabaseError error) {}
                });
    }

    private int getUrgencyLevelFromSnapshot(DataSnapshot child) {
        Long urgLvl = child.child("urgencyLevel").getValue(Long.class);
        if (urgLvl != null) return urgLvl.intValue();
        Boolean isEmerg = child.child("isEmergency").getValue(Boolean.class);
        return (isEmerg == null || isEmerg) ? 1 : 3;
    }
}