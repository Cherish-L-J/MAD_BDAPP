package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.location.Location;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class DonorApplicantsActivity extends AppCompatActivity {

    private static final String DB_URL = "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app";

    private LinearLayout applicantsContainer;
    private LinearLayout layoutSelectedInfo;
    private TextView tvSelectedStatus, tvReqSummary, tvSelName, tvSelEta, tvSelDest;
    private Button btnFinishProcess, btnDonorArrived, btnCancelBroadcast;

    private ImageView ivStep1, ivStep2, ivStep3;
    private TextView tvStep1, tvStep2, tvStep3;

    private String expandedDonorUid = null;
    private DonorApplicant selectedDonor = null;

    private final List<DonorApplicant> applicantsList = new ArrayList<>();
    private ActivityResultLauncher<Intent> checkinLauncher;

    private DatabaseReference dbRef;
    private ValueEventListener rootApplicantsListener;
    private String broadcastId = "";
    private String hospitalUid = "";
    private String hospitalName = "Rumah Sakit";
    private double hospitalLat = 0.0;
    private double hospitalLng = 0.0;

    private DatabaseReference donorLocRef;
    private ValueEventListener donorLocListener;

    private final ExecutorService routeExecutor = Executors.newSingleThreadExecutor();
    private double lastRoutedDonorLat = Double.NaN;
    private double lastRoutedDonorLng = Double.NaN;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_donor_applicant);

        dbRef = FirebaseDatabase.getInstance(DB_URL).getReference();
        broadcastId = getIntent().getStringExtra("BROADCAST_ID");
        if (broadcastId == null) broadcastId = "";

        if (FirebaseAuth.getInstance().getCurrentUser() != null) {
            hospitalUid = FirebaseAuth.getInstance().getCurrentUser().getUid();
        }

        checkinLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        boolean isRejected = result.getData().getBooleanExtra("REJECT_DONOR", false);
                        if (isRejected) {
                            stopLiveDonorTracking();
                            selectedDonor = null;
                            expandedDonorUid = null;
                            resetSelectedPanel();
                        }
                    }
                }
        );

        tvReqSummary = findViewById(R.id.tv_req_summary);
        btnCancelBroadcast = findViewById(R.id.btn_cancel_broadcast);
        btnDonorArrived    = findViewById(R.id.btn_donor_arrived);
        applicantsContainer = findViewById(R.id.applicants_container);
        layoutSelectedInfo = findViewById(R.id.layout_selected_info);
        tvSelectedStatus = findViewById(R.id.tv_selected_status);
        tvSelName = findViewById(R.id.tv_sel_name);
        tvSelEta = findViewById(R.id.tv_sel_eta);
        tvSelDest = findViewById(R.id.tv_sel_dest);
        btnFinishProcess = findViewById(R.id.btn_finish_process);

        ivStep1 = findViewById(R.id.iv_step1);
        ivStep2 = findViewById(R.id.iv_step2);
        ivStep3 = findViewById(R.id.iv_step3);
        tvStep1 = findViewById(R.id.tv_step1);
        tvStep2 = findViewById(R.id.tv_step2);
        tvStep3 = findViewById(R.id.tv_step3);

        resetSelectedPanel();

        if (btnCancelBroadcast != null) {
            btnCancelBroadcast.setOnClickListener(v -> confirmCancelBroadcast());
        }

        if (btnDonorArrived != null) {
            btnDonorArrived.setOnClickListener(v -> confirmDonorArrivedManual());
        }

        btnFinishProcess.setOnClickListener(v -> {
            if (selectedDonor != null) {
                Intent intent = new Intent(DonorApplicantsActivity.this, ScanDonorActivity.class);
                intent.putExtra("EXPECTED_DONOR_UID", selectedDonor.uid);
                startActivity(intent);
            } else {
                Toast.makeText(this, "Pilih pendonor terlebih dahulu", Toast.LENGTH_SHORT).show();
            }
        });

        loadHospitalAndApplicantsRealtime();
    }

    private void confirmDonorArrivedManual() {
        if (selectedDonor == null) return;
        new AlertDialog.Builder(this)
                .setTitle("Konfirmasi Pendonor Tiba?")
                .setMessage("Konfirmasi bahwa pendonor " + selectedDonor.name + " (" + selectedDonor.bloodType + ") telah tiba di " + hospitalName + " untuk melanjutkan ke pemindaian QR / input UID?")
                .setPositiveButton("Ya, Pendonor Tiba", (dialog, which) -> {
                    String arriveTime = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());

                    selectedDonor.status = DonationFlowHelper.STATUS_ARRIVED;

                    dbRef.child("applicants").child(broadcastId).child(selectedDonor.uid)
                            .child("status").setValue(DonationFlowHelper.STATUS_ARRIVED);
                    dbRef.child("applicants").child(broadcastId).child(selectedDonor.uid)
                            .child("arriveTime").setValue(arriveTime);

                    Map<String, Object> checkin = new HashMap<>();
                    checkin.put("donorUid",     selectedDonor.uid);
                    checkin.put("donorName",    selectedDonor.name);
                    checkin.put("bloodType",    selectedDonor.bloodType);
                    checkin.put("hospitalId",   hospitalUid);
                    checkin.put("hospitalName", hospitalName);
                    checkin.put("requestId",    broadcastId);
                    checkin.put("arriveTime",   arriveTime);
                    checkin.put("arrivedAt",    System.currentTimeMillis());
                    checkin.put("status",       DonationFlowHelper.STATUS_ARRIVED);
                    dbRef.child("checkins").child(selectedDonor.uid).setValue(checkin);

                    DonationFlowHelper.appendHospitalMessageToChat(
                            dbRef, hospitalUid, hospitalName,
                            selectedDonor.uid, selectedDonor.name,
                            broadcastId,
                            "Pendonor " + selectedDonor.name + " telah dikonfirmasi tiba di " + hospitalName + ". Silakan lanjutkan pemindaian QR."
                    );

                    // Aktifkan tombol Scan QR di antrean & buka halaman ScanDonorActivity
                    btnFinishProcess.setEnabled(true);
                    btnFinishProcess.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#388E3C")));
                    btnFinishProcess.setText("Siap Donor (Scan QR)");
                    tvSelEta.setText("Pendonor telah dikonfirmasi tiba secara manual");
                    tvSelEta.setTextColor(Color.parseColor("#2E7D32"));

                    ivStep3.setImageResource(android.R.drawable.checkbox_on_background);
                    tvStep3.setText("Siap Scan QR");
                    tvStep3.setTextColor(Color.parseColor("#2E7D32"));

                    Intent intent = new Intent(DonorApplicantsActivity.this, ScanDonorActivity.class);
                    intent.putExtra("EXPECTED_DONOR_UID", selectedDonor.uid);
                    startActivity(intent);
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void confirmCancelBroadcast() {
        if (broadcastId.isEmpty()) return;
        new AlertDialog.Builder(this)
                .setTitle("Batalkan Emergency Broadcast?")
                .setMessage("Permintaan darah ini akan dihapus dari daftar aktif dan tidak lagi ditampilkan kepada pendonor.")
                .setPositiveButton("Ya, Batalkan", (dialog, which) -> {
                    long now = System.currentTimeMillis();
                    String dateStr = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(new Date(now));
                    String timeStr = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(now));

                    dbRef.child("emergency_requests").child(broadcastId).child("status").setValue("CANCELLED");
                    dbRef.child("emergency_requests").child(broadcastId).child("cancelledAt").setValue(now);
                    dbRef.child("broadcast_notifications").child(broadcastId).removeValue();
                    dbRef.child("applicants").child(broadcastId).addListenerForSingleValueEvent(new ValueEventListener() {
                        @Override
                        public void onDataChange(@NonNull DataSnapshot snapshot) {
                            for (DataSnapshot app : snapshot.getChildren()) {
                                String dUid = app.getKey();
                                String bType = app.child("bloodType").getValue(String.class);
                                app.getRef().child("status").setValue("CANCELLED");
                                if (dUid != null) {
                                    dbRef.child("checkins").child(dUid).removeValue();

                                    Map<String, Object> cancelHist = new HashMap<>();
                                    cancelHist.put("hospitalName", hospitalName);
                                    cancelHist.put("bloodType", bType != null ? bType : "-");
                                    cancelHist.put("date", dateStr);
                                    cancelHist.put("arriveTime", timeStr);
                                    cancelHist.put("timestamp", now);
                                    cancelHist.put("requestId", broadcastId);
                                    cancelHist.put("status", "DIBATALKAN");
                                    cancelHist.put("rejectionReason", "Permintaan darah darurat ini telah dibatalkan oleh pihak " + hospitalName + ".");
                                    dbRef.child("donorHistory").child(dUid).push().setValue(cancelHist);
                                }
                            }
                            Toast.makeText(DonorApplicantsActivity.this,
                                    "Emergency broadcast telah dibatalkan.", Toast.LENGTH_SHORT).show();
                            finish();
                        }
                        @Override public void onCancelled(@NonNull DatabaseError error) { finish(); }
                    });
                })
                .setNegativeButton("Tidak", null)
                .show();
    }

    private void resetSelectedPanel() {
        tvSelectedStatus.setVisibility(View.VISIBLE);
        layoutSelectedInfo.setVisibility(View.GONE);
        if (btnDonorArrived != null) btnDonorArrived.setVisibility(View.GONE);
        btnFinishProcess.setEnabled(false);
        btnFinishProcess.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#BDBDBD")));
        btnFinishProcess.setText("Menunggu Pendonor Tiba...");

        ivStep1.setImageResource(android.R.drawable.checkbox_off_background);
        tvStep1.setText("Pilih Pendonor");
        tvStep1.setTextColor(Color.parseColor("#888888"));

        ivStep2.setImageResource(android.R.drawable.checkbox_off_background);
        tvStep2.setText("Menunggu Kehadiran");
        tvStep2.setTextColor(Color.parseColor("#888888"));

        ivStep3.setImageResource(android.R.drawable.checkbox_off_background);
        tvStep3.setText("Verifikasi");
        tvStep3.setTextColor(Color.parseColor("#888888"));
    }

    private void loadHospitalAndApplicantsRealtime() {
        if (broadcastId.isEmpty()) return;

        rootApplicantsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot rootSnap) {
                if (isFinishing() || isDestroyed()) return;

                DataSnapshot reqSnap = rootSnap.child("emergency_requests").child(broadcastId);
                String reqStatus = reqSnap.child("status").getValue(String.class);
                if ("CANCELLED".equals(reqStatus) || "COMPLETED".equals(reqStatus)) {
                    finish();
                    return;
                }

                String reqBlood = reqSnap.child("bloodType").getValue(String.class);
                String reqHospId = reqSnap.child("hospitalId").getValue(String.class);
                if (reqHospId != null && !reqHospId.isEmpty()) hospitalUid = reqHospId;

                DataSnapshot hospSnap = rootSnap.child("Users").child(hospitalUid);
                String hName = hospSnap.child("name").getValue(String.class);
                if (hName != null && !hName.isEmpty()) hospitalName = hName;
                Double hLat = hospSnap.child("lat").getValue(Double.class);
                Double hLng = hospSnap.child("lng").getValue(Double.class);
                if (hLat != null) hospitalLat = hLat;
                if (hLng != null) hospitalLng = hLng;
                if (tvSelDest != null) tvSelDest.setText("Tujuan: " + hospitalName);

                applicantsList.clear();
                DataSnapshot appRoot = rootSnap.child("applicants").child(broadcastId);

                for (DataSnapshot appSnap : appRoot.getChildren()) {
                    String status = appSnap.child("status").getValue(String.class);
                    if ("REJECTED".equals(status)
                            || "NOT_ELIGIBLE".equals(status)
                            || "CANCELLED".equals(status)
                            || "COMPLETED".equals(status)) {
                        continue;
                    }

                    String dUid = appSnap.getKey();
                    if (dUid == null) continue;

                    DataSnapshot userSnap = rootSnap.child("Users").child(dUid);
                    String dName = appSnap.child("donorName").getValue(String.class);
                    if (dName == null) dName = userSnap.child("name").getValue(String.class);
                    String dBlood = appSnap.child("bloodType").getValue(String.class);
                    if (dBlood == null) dBlood = userSnap.child("bloodType").getValue(String.class);

                    Long totalDon = appSnap.child("totalDonation").getValue(Long.class);
                    if (totalDon == null) totalDon = userSnap.child("totalDonation").getValue(Long.class);

                    String lastDon = appSnap.child("lastDonationDate").getValue(String.class);
                    if (lastDon == null) lastDon = userSnap.child("lastDonationDate").getValue(String.class);

                    String height = appSnap.child("height").getValue(String.class);
                    if (height == null) height = userSnap.child("height").getValue(String.class);

                    String weight = appSnap.child("weight").getValue(String.class);
                    if (weight == null) weight = userSnap.child("weight").getValue(String.class);

                    Long applyTime = appSnap.child("applyTime").getValue(Long.class);

                    Double dLat = rootSnap.child("available_donors").child(dUid).child("lat").getValue(Double.class);
                    Double dLng = rootSnap.child("available_donors").child(dUid).child("lng").getValue(Double.class);
                    float distKm = 0f;
                    if (dLat != null && dLng != null && hospitalLat != 0.0) {
                        float[] res = new float[1];
                        Location.distanceBetween(dLat, dLng, hospitalLat, hospitalLng, res);
                        distKm = res[0] / 1000.0f;
                    } else {
                        Double savedDist = appSnap.child("distanceKm").getValue(Double.class);
                        if (savedDist != null) distKm = savedDist.floatValue();
                    }

                    DonorApplicant item = new DonorApplicant();
                    item.uid = dUid;
                    item.name = (dName != null && !dName.isEmpty()) ? dName : "Pendonor";
                    item.bloodType = (dBlood != null) ? dBlood : "-";
                    item.isVerified = true;
                    item.totalDonations = (totalDon != null) ? totalDon.intValue() : 0;
                    item.lastDonationDate = (lastDon != null && !lastDon.isEmpty() && !"-".equals(lastDon)) ? lastDon : "Belum pernah donor";
                    item.height = (height != null && !height.isEmpty()) ? height : "-";
                    item.weight = (weight != null && !weight.isEmpty()) ? weight : "-";
                    item.applyTime = (applyTime != null) ? applyTime : System.currentTimeMillis();
                    item.distanceKm = distKm;
                    item.status = (status != null) ? status : "PENDING";

                    applicantsList.add(item);

                    if ("APPROVED".equals(item.status) || "ARRIVED".equals(item.status) || "DONATING".equals(item.status)) {
                        if (selectedDonor == null || !selectedDonor.uid.equals(item.uid)) {
                            selectedDonor = item;
                            startLiveDonorTracking(item);
                        }
                    }
                }

                // Jika pendonor yang sedang terpilih membatalkan atau dinyatakan tidak layak saat checkup
                if (selectedDonor != null) {
                    boolean stillActive = false;
                    for (DonorApplicant item : applicantsList) {
                        if (item.uid.equals(selectedDonor.uid)) {
                            stillActive = true;
                            break;
                        }
                    }
                    if (!stillActive) {
                        stopLiveDonorTracking();
                        selectedDonor = null;
                        expandedDonorUid = null;
                        resetSelectedPanel();
                    }
                }

                if (tvReqSummary != null) {
                    Long targetBags = reqSnap.child("targetBags").getValue(Long.class);
                    if (targetBags == null) targetBags = reqSnap.child("bagsNeeded").getValue(Long.class);
                    Long collectedBags = reqSnap.child("collectedBags").getValue(Long.class);
                    long col = (collectedBags != null) ? collectedBags : 0L;
                    long tgt = (targetBags != null) ? targetBags : 1L;

                    tvReqSummary.setText((reqBlood != null ? reqBlood : "-") + " • Terkumpul "
                            + col + " / " + tgt + " Kantong • "
                            + applicantsList.size() + " Pengajuan");
                }

                refreshApplicantsList();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        dbRef.addValueEventListener(rootApplicantsListener);
    }

    private void refreshApplicantsList() {
        applicantsContainer.removeAllViews();
        Collections.sort(applicantsList, (a1, a2) -> Float.compare(a1.distanceKm, a2.distanceKm));

        if (applicantsList.isEmpty()) {
            TextView tvEmpty = new TextView(this);
            tvEmpty.setText("Belum ada pendonor yang mengajukan diri untuk permintaan ini.");
            tvEmpty.setTextColor(Color.parseColor("#667781"));
            tvEmpty.setPadding(16, 24, 16, 24);
            applicantsContainer.addView(tvEmpty);
            return;
        }

        for (DonorApplicant applicant : applicantsList) {
            addApplicantToView(applicant);
        }
    }

    private void addApplicantToView(DonorApplicant applicant) {
        View view = LayoutInflater.from(this).inflate(R.layout.item_applicants, applicantsContainer, false);

        TextView tvName = view.findViewById(R.id.tv_app_name);
        TextView tvDetails = view.findViewById(R.id.tv_app_details);
        TextView tvDistance = view.findViewById(R.id.tv_app_distance);

        LinearLayout layoutExpand = view.findViewById(R.id.layout_expand);
        TextView tvExpTime = view.findViewById(R.id.tv_exp_time);
        TextView tvExpLast = view.findViewById(R.id.tv_exp_last_donation);
        TextView tvExpBody = view.findViewById(R.id.tv_exp_body);
        Button btnSelect = view.findViewById(R.id.btn_select_applicant);
        Button btnChat = view.findViewById(R.id.btn_chat_applicant);
        MaterialCardView card = view.findViewById(R.id.card_applicant);

        tvName.setText(applicant.name);
        tvDetails.setText(applicant.bloodType + " • Terverifikasi • " + applicant.totalDonations + "x donor");

        boolean isThisSelected = (selectedDonor != null && selectedDonor.uid.equals(applicant.uid))
                || "APPROVED".equals(applicant.status)
                || "ARRIVED".equals(applicant.status)
                || "DONATING".equals(applicant.status);

        boolean isAnotherActive = (selectedDonor != null && !selectedDonor.uid.equals(applicant.uid));

        if (isThisSelected) {
            tvDistance.setText("Terpilih");
            tvDistance.setTextColor(Color.parseColor("#388E3C"));
            btnSelect.setEnabled(false);
            btnSelect.setText("✓ Sudah Disetujui");
            btnSelect.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#388E3C")));
        } else if (isAnotherActive) {
            String distStr = (applicant.distanceKm < 1.0f)
                    ? Math.max(10, Math.round(applicant.distanceKm * 1000)) + " m"
                    : String.format(Locale.getDefault(), "%.2f km", applicant.distanceKm);
            tvDistance.setText(distStr);
            tvDistance.setTextColor(Color.parseColor("#9E9E9E"));
            btnSelect.setEnabled(false);
            btnSelect.setText("Sedang memproses pendonor lain");
            btnSelect.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#9E9E9E")));
        } else {
            String distStr = (applicant.distanceKm < 1.0f)
                    ? Math.max(10, Math.round(applicant.distanceKm * 1000)) + " m"
                    : String.format(Locale.getDefault(), "%.2f km", applicant.distanceKm);
            tvDistance.setText(distStr);
            tvDistance.setTextColor(Color.parseColor("#D32F2F"));
            btnSelect.setEnabled(true);
            btnSelect.setText("✓ Setujui");
            btnSelect.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#D32F2F")));
        }

        SimpleDateFormat sdf = new SimpleDateFormat("HH:mm · dd MMM yyyy", Locale.getDefault());
        tvExpTime.setText("Mendaftar: " + sdf.format(new Date(applicant.applyTime)));
        tvExpLast.setText("Total donor: " + applicant.totalDonations + "× • Terakhir donor: " + applicant.lastDonationDate);
        tvExpBody.setText("Tinggi: " + applicant.height + " cm · Berat: " + applicant.weight + " kg");

        boolean isExpanded = applicant.uid.equals(expandedDonorUid);
        layoutExpand.setVisibility(isExpanded ? View.VISIBLE : View.GONE);

        card.setOnClickListener(v -> {
            if (applicant.uid.equals(expandedDonorUid)) {
                expandedDonorUid = null;
            } else {
                expandedDonorUid = applicant.uid;
            }
            refreshApplicantsList();
        });

        btnSelect.setOnClickListener(v -> {
            if (selectedDonor != null && !selectedDonor.uid.equals(applicant.uid)) {
                Toast.makeText(this, "Tidak dapat memilih lebih dari 1 pendonor bersamaan. Selesaikan pendonor saat ini terlebih dahulu.", Toast.LENGTH_SHORT).show();
                return;
            }
            expandedDonorUid = null;
            selectedDonor = applicant;

            dbRef.child("applicants").child(broadcastId).child(applicant.uid)
                    .child("status").setValue("APPROVED");
            dbRef.child("emergency_requests").child(broadcastId)
                    .child("selectedDonorUid").setValue(applicant.uid);

            Toast.makeText(this, applicant.name + " disetujui! Kode QR telah dikirim ke pendonor.", Toast.LENGTH_SHORT).show();
            startLiveDonorTracking(applicant);
            refreshApplicantsList();
        });

        btnChat.setOnClickListener(v -> {
            String roomId = (hospitalUid.compareTo(applicant.uid) < 0)
                    ? (hospitalUid + "_" + applicant.uid)
                    : (applicant.uid + "_" + hospitalUid);
            Intent chatIntent = new Intent(DonorApplicantsActivity.this, ChatRoomActivity.class);
            chatIntent.putExtra("ROOM_ID", roomId);
            chatIntent.putExtra("HOSPITAL_NAME", applicant.name);
            chatIntent.putExtra("PARTNER_UID", applicant.uid);
            chatIntent.putExtra("CURRENT_USER_ID", hospitalUid);
            startActivity(chatIntent);
        });

        applicantsContainer.addView(view);
    }

    private void startLiveDonorTracking(DonorApplicant applicant) {
        stopLiveDonorTracking();
        lastRoutedDonorLat = Double.NaN;
        lastRoutedDonorLng = Double.NaN;

        tvSelectedStatus.setVisibility(View.GONE);
        layoutSelectedInfo.setVisibility(View.VISIBLE);
        if (btnDonorArrived != null) btnDonorArrived.setVisibility(View.VISIBLE);
        tvSelName.setText(applicant.name + " (" + applicant.bloodType + ")");

        ivStep1.setImageResource(android.R.drawable.checkbox_on_background);
        tvStep1.setText("Pendonor Terpilih");
        tvStep1.setTextColor(Color.parseColor("#388E3C"));

        ivStep2.setImageResource(android.R.drawable.checkbox_on_background);
        tvStep2.setText("Menunggu Kehadiran");
        tvStep2.setTextColor(Color.parseColor("#1976D2"));

        tvSelEta.setText("Menghitung rute perjalanan nyata...");
        btnFinishProcess.setEnabled(false);
        btnFinishProcess.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#BDBDBD")));
        btnFinishProcess.setText("Menunggu Pendonor Tiba...");

        donorLocRef = dbRef.child("available_donors").child(applicant.uid);
        donorLocListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                Double dLat = snapshot.child("lat").getValue(Double.class);
                Double dLng = snapshot.child("lng").getValue(Double.class);
                if (dLat != null && dLng != null && hospitalLat != 0.0) {
                    if (!Double.isNaN(lastRoutedDonorLat)) {
                        float[] moved = new float[1];
                        Location.distanceBetween(lastRoutedDonorLat, lastRoutedDonorLng, dLat, dLng, moved);
                        if (moved[0] < 15.0f) return;
                    }
                    lastRoutedDonorLat = dLat;
                    lastRoutedDonorLng = dLng;
                    fetchRoadRouteAndEta(applicant, dLat, dLng, hospitalLat, hospitalLng);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        donorLocRef.addValueEventListener(donorLocListener);
    }

    private void fetchRoadRouteAndEta(DonorApplicant applicant, double startLat, double startLng,
                                      double endLat, double endLng) {
        routeExecutor.execute(() -> {
            double routeMeters = -1;
            double routeSeconds = -1;
            try {
                String urlStr = String.format(Locale.US,
                        "https://router.project-osrm.org/route/v1/driving/%.6f,%.6f;%.6f,%.6f?overview=false",
                        startLng, startLat, endLng, endLat);
                HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
                conn.setConnectTimeout(6000);
                conn.setReadTimeout(6000);
                conn.setRequestProperty("User-Agent", "EmergencyBloodDonationApp/1.0");

                if (conn.getResponseCode() == 200) {
                    BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) sb.append(line);
                    reader.close();

                    JSONObject json = new JSONObject(sb.toString());
                    JSONArray routes = json.optJSONArray("routes");
                    if (routes != null && routes.length() > 0) {
                        JSONObject r0 = routes.getJSONObject(0);
                        routeMeters = r0.optDouble("distance", -1);
                        routeSeconds = r0.optDouble("duration", -1);
                    }
                }
                conn.disconnect();
            } catch (Exception ignored) {}

            if (routeMeters < 0 || routeSeconds < 0) {
                float[] straight = new float[1];
                Location.distanceBetween(startLat, startLng, endLat, endLng, straight);
                routeMeters = straight[0] * 1.6;
                routeSeconds = (routeMeters / 1000.0) / 22.0 * 3600.0;
            }

            final double finalMeters = routeMeters;
            final double finalSeconds = routeSeconds;

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                applicant.distanceKm = (float) (finalMeters / 1000.0);
                updateRoadEtaAndButton(finalMeters, finalSeconds);
            });
        });
    }

    private void updateRoadEtaAndButton(double roadMeters, double roadSeconds) {
        int etaMinutes = (int) Math.ceil(roadSeconds / 60.0);
        if (roadSeconds <= 45) etaMinutes = 0;

        String distText = (roadMeters < 1000.0)
                ? Math.max(10, Math.round(roadMeters)) + " m"
                : String.format(Locale.getDefault(), "%.2f km", roadMeters / 1000.0);

        boolean isManuallyArrived = (selectedDonor != null
                && DonationFlowHelper.STATUS_ARRIVED.equals(selectedDonor.status));

        if (isManuallyArrived || roadSeconds <= 60.0 || roadMeters <= 120.0) {
            btnFinishProcess.setEnabled(true);
            btnFinishProcess.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#388E3C")));
            btnFinishProcess.setText("Siap Donor (Scan QR)");
            tvSelEta.setText(isManuallyArrived
                    ? "Pendonor telah dikonfirmasi tiba di RS"
                    : "Pendonor telah tiba di sekitar RS (" + distText + " via rute)");
            tvSelEta.setTextColor(Color.parseColor("#2E7D32"));

            ivStep3.setImageResource(android.R.drawable.checkbox_on_background);
            tvStep3.setText("Siap Scan QR");
            tvStep3.setTextColor(Color.parseColor("#2E7D32"));
        } else {
            btnFinishProcess.setEnabled(false);
            btnFinishProcess.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#BDBDBD")));
            btnFinishProcess.setText("Menunggu Pendonor Tiba...");
            tvSelEta.setText("Estimasi Tiba: " + etaMinutes + " menit (" + distText + " via rute)");
            tvSelEta.setTextColor(Color.parseColor("#54656F"));

            ivStep3.setImageResource(android.R.drawable.checkbox_off_background);
            tvStep3.setText("Verifikasi");
            tvStep3.setTextColor(Color.parseColor("#888888"));
        }
    }

    private void stopLiveDonorTracking() {
        if (donorLocRef != null && donorLocListener != null) {
            donorLocRef.removeEventListener(donorLocListener);
            donorLocRef = null;
            donorLocListener = null;
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopLiveDonorTracking();
        routeExecutor.shutdownNow();
        if (dbRef != null && rootApplicantsListener != null) {
            dbRef.removeEventListener(rootApplicantsListener);
        }
    }
}