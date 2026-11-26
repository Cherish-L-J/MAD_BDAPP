package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.provider.MediaStore;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

public class RegisterStep2Activity extends AppCompatActivity {

    private ImageView ivKtpPreview;
    private static final int REQUEST_IMAGE_CAPTURE_KTP = 200;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register_step2);

        ivKtpPreview = findViewById(R.id.iv_ktp_preview);
        Button btnTakeKtp = findViewById(R.id.btn_take_ktp);
        Button btnNext = findViewById(R.id.btn_next_to_step3);

        // Aksi Tombol Ambil Foto KTP
        btnTakeKtp.setOnClickListener(v -> {
            Intent takePicture = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            startActivityForResult(takePicture, REQUEST_IMAGE_CAPTURE_KTP);
        });

        // Aksi Tombol Selanjutnya (Ke Step 3)
        btnNext.setOnClickListener(v -> {
            // Nanti kita akan simpan data alamat dan foto ke Firebase di sini.
            // Untuk sekarang, kita langsung pindah ke Step 3.
            Intent intent = new Intent(RegisterStep2Activity.this, RegisterStep3Activity.class);
            startActivity(intent);
        });
    }

    // Menangkap hasil foto KTP
    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_IMAGE_CAPTURE_KTP && resultCode == RESULT_OK && data != null) {
            Bitmap photo = (Bitmap) data.getExtras().get("data");
            ivKtpPreview.setImageBitmap(photo); // Tampilkan foto KTP di layar
            Toast.makeText(this, "Foto KTP berhasil diambil", Toast.LENGTH_SHORT).show();
        }
    }
}