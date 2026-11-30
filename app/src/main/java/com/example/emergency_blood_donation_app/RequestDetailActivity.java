package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.util.Locale;

/**
 * RequestDetailActivity — D2: Detail permintaan darurat.
 * Ditampilkan setelah pendonor menekan "Lihat Permintaan" di beranda.
 * Jika pendonor menekan "Saya Bersedia Donor" → lanjut ke TicketActivity (QR).
 */
public class RequestDetailActivity extends AppCompatActivity {

    // Keys Intent yang dikirim dari MainActivity
    public static final String EXTRA_HOSPITAL_NAME = "HOSPITAL_NAME";
    public static final String EXTRA_BLOOD_TYPE    = "BLOOD_TYPE";
    public static final String EXTRA_BAGS_NEEDED   = "BAGS_NEEDED";
    public static final String EXTRA_MESSAGE       = "MESSAGE";
    public static final String EXTRA_TIMESTAMP     = "TIMESTAMP";
    public static final String EXTRA_BAGS_URGENT   = "IS_URGENT";
    public static final String EXTRA_REQUEST_ID    = "REQUEST_ID"; // ← tambahan

    private long timestamp;
    private final Handler timerHandler  = new Handler(Looper.getMainLooper());
    private Runnable timerRunnable;
    private TextView tvTimer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_request_detail);

        // Ambil semua data dari Intent
        String hospitalName = getIntent().getStringExtra(EXTRA_HOSPITAL_NAME);
        String bloodType    = getIntent().getStringExtra(EXTRA_BLOOD_TYPE);
        long   bags         = getIntent().getLongExtra(EXTRA_BAGS_NEEDED, 1);
        String message      = getIntent().getStringExtra(EXTRA_MESSAGE);
        timestamp           = getIntent().getLongExtra(EXTRA_TIMESTAMP, 0);
        boolean isUrgent    = getIntent().getBooleanExtra(EXTRA_BAGS_URGENT, false);

        // Referensi view
        TextView tvSub          = findViewById(R.id.tv_detail_sub);
        TextView tvBadge        = findViewById(R.id.tv_detail_badge);
        tvTimer                 = findViewById(R.id.tv_detail_timer);
        TextView tvBloodBig     = findViewById(R.id.tv_detail_blood_big);
        TextView tvBagsLabel    = findViewById(R.id.tv_detail_bags_label);
        TextView tvMsg          = findViewById(R.id.tv_detail_message);
        TextView tvHospitalName = findViewById(R.id.tv_detail_hospital_name);
        Button   btnWilling     = findViewById(R.id.btn_willing);
        Button   btnNotNow      = findViewById(R.id.btn_not_now);

        // AppBar subtitle
        tvSub.setText("Dekat kamu · —");

        // Badge warna sesuai urgency
        int colorUrgent    = getResources().getColor(R.color.urgent,      getTheme());
        int colorUrgentSoft= getResources().getColor(R.color.urgent_soft, getTheme());
        int colorAmber     = getResources().getColor(R.color.amber,       getTheme());
        int colorAmberSoft = getResources().getColor(R.color.amber_soft,  getTheme());

        if (isUrgent) {
            tvBadge.setText("● SANGAT MENDESAK");
            tvBadge.setTextColor(colorUrgent);
            tvBadge.setBackgroundColor(colorUrgentSoft);
            tvTimer.setTextColor(colorUrgent);
        } else {
            tvBadge.setText("● PERMINTAAN BIASA");
            tvBadge.setTextColor(colorAmber);
            tvBadge.setBackgroundColor(colorAmberSoft);
            tvTimer.setTextColor(colorAmber);
        }

        // Isi data
        tvBloodBig.setText(bloodType != null ? bloodType : "?");
        tvBloodBig.setTextColor(isUrgent ? colorUrgent : colorAmber);

        tvBagsLabel.setText(bags + " kantong dibutuhkan");

        tvMsg.setText((message != null && !message.isEmpty())
                ? message
                : "Tidak ada catatan tambahan.");

        tvHospitalName.setText(hospitalName != null ? hospitalName : "Rumah Sakit");

        // Tombol kembali
        findViewById(R.id.btn_back).setOnClickListener(v -> finish());

        // Tombol BERSEDIA → lanjut ke TicketActivity
        btnWilling.setOnClickListener(v -> {
            String requestId = getIntent().getStringExtra(EXTRA_REQUEST_ID);
            Intent intent = new Intent(this, TicketActivity.class);
            intent.putExtra("HOSPITAL_NAME", hospitalName);
            intent.putExtra("BLOOD_TYPE",    bloodType);
            intent.putExtra("REQUEST_ID",    requestId);
            startActivity(intent);
            finish();
        });

        // Tombol TIDAK BISA SEKARANG → kembali ke beranda
        btnNotNow.setOnClickListener(v -> {
            Toast.makeText(this, "Permintaan dilewati.", Toast.LENGTH_SHORT).show();
            finish();
        });

        // Mulai timer
        startTimer();
    }

    private void startTimer() {
        timerRunnable = new Runnable() {
            @Override
            public void run() {
                if (timestamp > 0) {
                    long elapsed = (System.currentTimeMillis() - timestamp) / 1000;
                    long h = elapsed / 3600;
                    long m = (elapsed % 3600) / 60;
                    long s = elapsed % 60;
                    tvTimer.setText(String.format(Locale.getDefault(),
                            "%02d:%02d:%02d", h, m, s));
                }
                timerHandler.postDelayed(this, 1000);
            }
        };
        timerHandler.post(timerRunnable);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (timerRunnable != null) timerHandler.removeCallbacks(timerRunnable);
    }
}
