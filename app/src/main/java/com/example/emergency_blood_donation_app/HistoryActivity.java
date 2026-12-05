package com.example.emergency_blood_donation_app;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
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

public class HistoryActivity extends AppCompatActivity {

    private LinearLayout historyContainer;
    private DatabaseReference dbRef;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history);

        historyContainer = findViewById(R.id.history_container);

        // Tombol kembali
        android.widget.ImageView btnBack = findViewById(R.id.btn_history_back);
        if (btnBack != null) btnBack.setOnClickListener(v -> finish());

        dbRef = FirebaseDatabase.getInstance(
                "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app")
                .getReference();

        if (DemoSessionManager.isDemoMode()) {
            // Mode demo — tampilkan data dummy
            addHistoryItem("DNR-482-0921", "12 Sep 2026", "RS Siloam Cikarang",
                    "Donor Darah · O+ · 350 ml");
            addHistoryItem("DNR-217-0822", "20 Jun 2026", "PMI Bekasi",
                    "Donor Darah · O+ · 350 ml");
            addHistoryItem("DNR-905-1123", "14 Mar 2026", "RS Mitra Keluarga",
                    "Donor Darah · O+ · 450 ml");
            return;
        }

        FirebaseAuth auth = FirebaseAuth.getInstance();
        if (auth.getCurrentUser() == null) {
            showEmpty("Silakan login untuk melihat riwayat.");
            return;
        }

        String uid = auth.getCurrentUser().getUid();
        showLoading();

        // Baca dari donorHistory/{uid}, urutkan berdasarkan timestamp terbaru
        dbRef.child("donorHistory").child(uid)
                .orderByChild("timestamp")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        historyContainer.removeAllViews();

                        if (!snapshot.exists() || snapshot.getChildrenCount() == 0) {
                            showEmpty("Belum ada riwayat donor.");
                            return;
                        }

                        // Iterasi terbalik (terbaru di atas)
                        java.util.List<DataSnapshot> items = new java.util.ArrayList<>();
                        for (DataSnapshot child : snapshot.getChildren()) {
                            items.add(child);
                        }
                        java.util.Collections.reverse(items);

                        for (DataSnapshot child : items) {
                            String hospital = child.child("hospitalName").getValue(String.class);
                            String blood    = child.child("bloodType").getValue(String.class);
                            String date     = child.child("date").getValue(String.class);
                            String time     = child.child("arriveTime").getValue(String.class);

                            String desc = "Donor Darah · "
                                    + (blood != null ? blood : "—")
                                    + (time != null ? " · pukul " + time : "");

                            String idShort = child.getKey() != null
                                    ? "DNR-" + child.getKey().substring(0,
                                        Math.min(child.getKey().length(), 6)).toUpperCase()
                                    : "—";

                            addHistoryItem(
                                    idShort,
                                    date  != null ? date  : "—",
                                    hospital != null ? hospital : "Rumah Sakit",
                                    desc);
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        historyContainer.removeAllViews();
                        showEmpty("Gagal memuat riwayat: " + error.getMessage());
                    }
                });
    }

    private void addHistoryItem(String id, String date, String hospital, String desc) {
        View view = LayoutInflater.from(this)
                .inflate(R.layout.item_history, historyContainer, false);

        TextView tvId       = view.findViewById(R.id.tv_history_id);
        TextView tvDate     = view.findViewById(R.id.tv_history_date);
        TextView tvHospital = view.findViewById(R.id.tv_history_hospital);
        TextView tvDesc     = view.findViewById(R.id.tv_history_desc);

        tvId.setText(id);
        tvDate.setText(date);
        tvHospital.setText(hospital);
        tvDesc.setText(desc);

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
