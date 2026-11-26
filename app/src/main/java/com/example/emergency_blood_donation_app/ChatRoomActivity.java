package com.example.emergency_blood_donation_app;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

public class ChatRoomActivity extends AppCompatActivity {

    private LinearLayout messageContainer;
    private EditText etInput;
    private ScrollView scrollMessages;
    private Button btnSend;
    private ImageButton btnMic;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat_room);

        messageContainer = findViewById(R.id.message_container);
        etInput = findViewById(R.id.et_chat_input);
        scrollMessages = findViewById(R.id.scroll_messages);
        btnSend = findViewById(R.id.btn_send_chat);
        btnMic = findViewById(R.id.btn_mic);
        ImageButton btnAttach = findViewById(R.id.btn_attach);

        TextView tvTitle = findViewById(R.id.tv_chat_room_title);
        View btnBack = findViewById(R.id.btn_back_chat);

        // Ambil nama RS dari Intent
        String hospitalName = getIntent().getStringExtra("HOSPITAL_NAME");
        if (hospitalName != null) {
            tvTitle.setText(hospitalName);
        }

        // Pesan pembuka dari RS
        addMessage("Halo, ada yang bisa kami bantu terkait donor darah?", false);

        // Logika TextWatcher (Kirim vs Mic)
        etInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (s.toString().trim().length() > 0) {
                    btnSend.setVisibility(View.VISIBLE);
                    btnMic.setVisibility(View.GONE);
                } else {
                    btnSend.setVisibility(View.GONE);
                    btnMic.setVisibility(View.VISIBLE);
                }
            }
            @Override
            public void afterTextChanged(Editable s) {}
        });

        // Aksi Tombol Kirim
        btnSend.setOnClickListener(v -> {
            String text = etInput.getText().toString().trim();
            if (!text.isEmpty()) {
                addMessage(text, true);
                etInput.setText("");

                // Sembunyikan keyboard setelah kirim
                android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
                if (imm != null) {
                    imm.hideSoftInputFromWindow(etInput.getWindowToken(), 0);
                }

                // Simulasi balasan otomatis
                scrollMessages.postDelayed(() -> {
                    addMessage("Baik, pesan Anda sudah kami terima. Terima kasih!", false);
                }, 1000);
            }
        });

        // Aksi Tombol Lampiran (Simulasi)
        btnAttach.setOnClickListener(v -> {
            Toast.makeText(this, "Membuka Galeri / File... (Simulasi)", Toast.LENGTH_SHORT).show();
        });

        // Aksi Tombol Mic (Simulasi)
        btnMic.setOnClickListener(v -> {
            Toast.makeText(this, "Merekam pesan suara... (Simulasi)", Toast.LENGTH_SHORT).show();
        });

        // 1. Logika Tombol Kamera (Membuka Kamera HP)
        ImageButton btnCamera = findViewById(R.id.btn_camera);
        btnCamera.setOnClickListener(v -> {
            // Minta izin kamera jika belum
            if (androidx.core.content.ContextCompat.checkSelfPermission(this, android.Manifest.permission.CAMERA) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                androidx.core.app.ActivityCompat.requestPermissions(this, new String[]{android.Manifest.permission.CAMERA}, 200);
            } else {
                // Buka aplikasi kamera bawaan
                android.content.Intent takePicture = new android.content.Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE);
                startActivityForResult(takePicture, 100);
            }
        });

        // 2. Logika Tombol Mic (Simulasi Rekam Suara)
        btnMic.setOnClickListener(v -> {
            if (androidx.core.content.ContextCompat.checkSelfPermission(this, android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                androidx.core.app.ActivityCompat.requestPermissions(this, new String[]{android.Manifest.permission.RECORD_AUDIO}, 300);
            } else {
                Toast.makeText(this, "Mulai merekam... (Gesture slide belum aktif)", Toast.LENGTH_SHORT).show();
                // Nanti kita tambahkan MediaRecorder di sini
            }
        });

        // Aksi Tombol Back
        btnBack.setOnClickListener(v -> {
            finish();
            overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
        });
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, android.content.Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == 100 && resultCode == RESULT_OK && data != null) {
            // Ambil gambar (sebagai Bitmap)
            android.graphics.Bitmap photo = (android.graphics.Bitmap) data.getExtras().get("data");
            if (photo != null) {
                // Tampilkan gambar ke dalam chat
                addImageMessage(photo, true);
            }
        }
    }

    private void addMessage(String text, boolean isMine) {
        View view = LayoutInflater.from(this).inflate(R.layout.item_message, messageContainer, false);
        TextView tvMessage = view.findViewById(R.id.tv_message_text);
        LinearLayout root = view.findViewById(R.id.message_root);
        LinearLayout bubble = view.findViewById(R.id.message_bubble);

        tvMessage.setText(text);

        if (isMine) {
            root.setGravity(Gravity.END);
            bubble.setBackgroundResource(R.drawable.bubble_me);
        } else {
            root.setGravity(Gravity.START);
            bubble.setBackgroundResource(R.drawable.bubble_other);
        }

        messageContainer.addView(view);
        scrollMessages.post(() -> scrollMessages.fullScroll(View.FOCUS_DOWN));
    }

    private void addImageMessage(android.graphics.Bitmap bitmap, boolean isMine) {
        View view = LayoutInflater.from(this).inflate(R.layout.item_message, messageContainer, false);
        TextView tvMessage = view.findViewById(R.id.tv_message_text);
        android.widget.ImageView ivImage = view.findViewById(R.id.iv_message_image);
        LinearLayout root = view.findViewById(R.id.message_root);
        LinearLayout bubble = view.findViewById(R.id.message_bubble);

        // Sembunyikan teks, tampilkan gambar
        tvMessage.setVisibility(View.GONE);
        ivImage.setVisibility(View.VISIBLE);
        ivImage.setImageBitmap(bitmap);

        if (isMine) {
            root.setGravity(Gravity.END);
            bubble.setBackgroundResource(R.drawable.bubble_me);
        } else {
            root.setGravity(Gravity.START);
            bubble.setBackgroundResource(R.drawable.bubble_other);
        }

        messageContainer.addView(view);
        scrollMessages.post(() -> scrollMessages.fullScroll(View.FOCUS_DOWN));
    }
}