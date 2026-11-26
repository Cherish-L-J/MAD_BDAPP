package com.example.emergency_blood_donation_app;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

public class HistoryActivity extends AppCompatActivity {

    private LinearLayout historyContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history);

        historyContainer = findViewById(R.id.history_container);

        // --- MENGISI DATA DUMMY UNTUK MELIHAT DESAIN ---
        addDummyHistory("DNR-482-0921", "12 Sep 2026", "RS Siloam Cikarang", "Donor Darah Rutin • 350 ml");
        addDummyHistory("DNR-217-0822", "20 Jun 2026", "PMI Bekasi", "Donor Darah Rutin • 350 ml");
        addDummyHistory("DNR-905-1123", "14 Mar 2026", "RS Mitra Keluarga", "Donor Darah Darurat • 450 ml");
        // ------------------------------------------------
    }

    private void addDummyHistory(String id, String date, String hospital, String desc) {
        View view = LayoutInflater.from(this).inflate(R.layout.item_history, historyContainer, false);

        TextView tvId = view.findViewById(R.id.tv_history_id);
        TextView tvDate = view.findViewById(R.id.tv_history_date);
        TextView tvHospital = view.findViewById(R.id.tv_history_hospital);
        TextView tvDesc = view.findViewById(R.id.tv_history_desc);

        tvId.setText("ID: " + id);
        tvDate.setText(date);
        tvHospital.setText(hospital);
        tvDesc.setText(desc);

        historyContainer.addView(view);
    }
}