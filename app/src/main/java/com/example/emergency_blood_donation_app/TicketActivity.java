package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.zxing.BarcodeFormat;
import com.journeyapps.barcodescanner.BarcodeEncoder;

public class TicketActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ticket);

        TextView tvHospital = findViewById(R.id.tv_ticket_hospital);
        ImageView ivQr = findViewById(R.id.iv_qr_code);
        Button btnFinish = findViewById(R.id.btn_finish_donor);

        // Ambil nama RS dari intent (nanti bisa disesuaikan dari database)
        String hospitalName = getIntent().getStringExtra("HOSPITAL_NAME");
        if (hospitalName != null) {
            tvHospital.setText("Rumah Sakit: " + hospitalName);
        }

        // Tombol cancel (baru di layout, tidak ada di logika lama)
        Button btnCancel = findViewById(R.id.btn_cancel_ticket);
        if (btnCancel != null) {
            btnCancel.setOnClickListener(v -> {
                android.widget.Toast.makeText(this, "Kehadiran dibatalkan.", android.widget.Toast.LENGTH_SHORT).show();
                finish();
            });
        }

        // Generate QR Code
        try {
            // ===== DEMO MODE =====
            String qrContent;
            if (DemoSessionManager.isDemoMode()) {
                qrContent = DemoSessionManager.getCurrentUid();
            } else {
                // Kita gunakan ID pendonor unik sebagai isi QR Code
                qrContent = FirebaseAuth.getInstance().getCurrentUser().getUid();
            }
            // ===== AKHIR DEMO MODE =====
            BarcodeEncoder barcodeEncoder = new BarcodeEncoder();
            Bitmap bitmap = barcodeEncoder.encodeBitmap(qrContent, BarcodeFormat.QR_CODE, 400, 400);
            ivQr.setImageBitmap(bitmap);
        } catch (Exception e) {
            e.printStackTrace();
        }

        btnFinish.setOnClickListener(v -> {
            // Kembali ke halaman utama
            startActivity(new Intent(TicketActivity.this, MainActivity.class));
            finish();
        });
    }
}