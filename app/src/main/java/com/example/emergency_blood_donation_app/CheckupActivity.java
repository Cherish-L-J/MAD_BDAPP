package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class CheckupActivity extends AppCompatActivity {

    public static final String EXTRA_HOSPITAL_NAME = "HOSPITAL_NAME";
    public static final String EXTRA_BLOOD_TYPE    = "BLOOD_TYPE";
    public static final String EXTRA_ARRIVE_TIME   = "ARRIVE_TIME";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_checkup);

        String hospitalName = getIntent().getStringExtra(EXTRA_HOSPITAL_NAME);
        String bloodType    = getIntent().getStringExtra(EXTRA_BLOOD_TYPE);
        String arriveTime   = getIntent().getStringExtra(EXTRA_ARRIVE_TIME);

        if (arriveTime == null) {
            arriveTime = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
        }

        TextView tvHospital     = findViewById(R.id.tv_checkup_hospital);
        TextView tvHospitalName = findViewById(R.id.tv_checkup_hospital_name);
        TextView tvBlood        = findViewById(R.id.tv_checkup_blood);
        TextView tvTime         = findViewById(R.id.tv_checkup_time);
        TextView tvArriveTime   = findViewById(R.id.tv_checkup_arrive_time);

        tvHospital.setText(hospitalName != null ? hospitalName : "Rumah Sakit");
        tvHospitalName.setText(hospitalName != null ? hospitalName : "Rumah Sakit");
        tvBlood.setText(bloodType != null ? bloodType : "—");
        tvTime.setText(arriveTime);
        tvArriveTime.setText("Dikonfirmasi pukul " + arriveTime);

        Button btnHome = findViewById(R.id.btn_checkup_home);
        btnHome.setOnClickListener(v -> {
            startActivity(new Intent(this, MainActivity.class));
            finishAffinity();
        });
    }

    // Jangan bisa back — pendonor sudah di dalam RS
    @Override
    public void onBackPressed() {
        // tidak melakukan apa-apa — cegah kembali ke layar tiket
    }
}
