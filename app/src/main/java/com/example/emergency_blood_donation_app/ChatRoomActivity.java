package com.example.emergency_blood_donation_app;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

public class ChatRoomActivity extends AppCompatActivity {

    private LinearLayout messageContainer;
    private EditText etInput;
    private ScrollView scrollMessages;
    private Button btnSend;
    private ImageButton btnMic, btnCamera;
    private LinearLayout layoutRecordingOverlay, layoutAttachmentPanel;
    private TextView tvRecordingTimer;
    private View touchOutsideArea; // Area Transparan

    private Handler handler = new Handler(Looper.getMainLooper());
    private boolean isRecording = false;
    private int seconds = 0;
    private Runnable timerRunnable;

    private static final int REQUEST_IMAGE_CAPTURE = 100;
    private static final int PERMISSION_REQUEST_CAMERA = 200;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat_room);

        messageContainer = findViewById(R.id.message_container);
        etInput = findViewById(R.id.et_chat_input);
        scrollMessages = findViewById(R.id.scroll_messages);
        btnSend = findViewById(R.id.btn_send_chat);
        btnMic = findViewById(R.id.btn_mic);
        btnCamera = findViewById(R.id.btn_camera);
        layoutRecordingOverlay = findViewById(R.id.layout_recording_overlay);
        tvRecordingTimer = findViewById(R.id.tv_recording_timer);
        layoutAttachmentPanel = findViewById(R.id.layout_attachment_panel);
        touchOutsideArea = findViewById(R.id.touch_outside_area); // Inisialisasi

        TextView tvTitle = findViewById(R.id.tv_chat_room_title);
        View btnBack = findViewById(R.id.btn_back_chat);
        ImageButton btnAttach = findViewById(R.id.btn_attach);

        String hospitalName = getIntent().getStringExtra("HOSPITAL_NAME");
        if (hospitalName != null) {
            tvTitle.setText(hospitalName);
        }

        addMessage("Halo, ada yang bisa kami bantu?", false);

        // Klik Area Transparan (di atas panel) untuk Menutup Panel
        touchOutsideArea.setOnClickListener(v -> {
            layoutAttachmentPanel.setVisibility(View.GONE);
            touchOutsideArea.setVisibility(View.GONE);
        });

        // Logika TextWatcher
        etInput.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (s.toString().trim().length() > 0) {
                    btnSend.setVisibility(View.VISIBLE);
                    btnMic.setVisibility(View.GONE);
                } else {
                    btnSend.setVisibility(View.GONE);
                    btnMic.setVisibility(View.VISIBLE);
                }
            }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });

        // Aksi Kirim Teks
        btnSend.setOnClickListener(v -> {
            String text = etInput.getText().toString().trim();
            if (!text.isEmpty()) {
                addMessage(text, true);
                etInput.setText("");
                hideKeyboard();
                scrollMessages.postDelayed(() -> {
                    addMessage("Pesan Anda sudah kami terima.", false);
                }, 1000);
            }
        });

        // Aksi Tombol Attach (+)
        btnAttach.setOnClickListener(v -> {
            if (layoutAttachmentPanel.getVisibility() == View.VISIBLE) {
                layoutAttachmentPanel.setVisibility(View.GONE);
                touchOutsideArea.setVisibility(View.GONE);
                etInput.requestFocus();
                showKeyboard();
            } else {
                hideKeyboard();
                layoutAttachmentPanel.setVisibility(View.VISIBLE);
                touchOutsideArea.setVisibility(View.VISIBLE); // Munculkan area transparan
                scrollMessages.postDelayed(() -> scrollMessages.fullScroll(View.FOCUS_DOWN), 100);
            }
        });

        // Aksi Tombol Kamera (Klik Sekali)
        btnCamera.setOnClickListener(v -> {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, PERMISSION_REQUEST_CAMERA);
            } else {
                openCamera();
            }
        });

        btnMic.setOnLongClickListener(v -> {
            startRecordingSimulation();
            return true;
        });

        btnMic.setOnTouchListener((v, event) -> {
            if (event.getAction() == android.view.MotionEvent.ACTION_UP) {
                if (isRecording) {
                    stopRecordingSimulation();
                }
            }
            return false;
        });

        btnBack.setOnClickListener(v -> {
            finish();
            overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
        });
    }

    private void openCamera() {
        try {
            Intent takePicture = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            if (takePicture.resolveActivity(getPackageManager()) != null) {
                startActivityForResult(takePicture, REQUEST_IMAGE_CAPTURE);
            } else {
                Toast.makeText(this, "Kamera tidak tersedia", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Toast.makeText(this, "Gagal membuka kamera", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_CAMERA && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            openCamera();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_IMAGE_CAPTURE && resultCode == RESULT_OK && data != null) {
            Bitmap photo = (Bitmap) data.getExtras().get("data");
            addImageMessage(photo, true);
        }
    }

    @Override
    public void onBackPressed() {
        if (layoutAttachmentPanel != null && layoutAttachmentPanel.getVisibility() == View.VISIBLE) {
            layoutAttachmentPanel.setVisibility(View.GONE);
            touchOutsideArea.setVisibility(View.GONE);
        } else {
            super.onBackPressed();
            overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
        }
    }

    private void showKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(etInput, InputMethodManager.SHOW_IMPLICIT);
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(etInput.getWindowToken(), 0);
    }

    private void startRecordingSimulation() {
        isRecording = true;
        seconds = 0;
        layoutRecordingOverlay.setVisibility(View.VISIBLE);
        tvRecordingTimer.setText("00:00");

        timerRunnable = new Runnable() {
            @Override
            public void run() {
                if (isRecording) {
                    seconds++;
                    int minutes = seconds / 60;
                    int secs = seconds % 60;
                    tvRecordingTimer.setText(String.format("%02d:%02d", minutes, secs));
                    handler.postDelayed(this, 1000);
                }
            }
        };
        handler.post(timerRunnable);
    }

    private void stopRecordingSimulation() {
        isRecording = false;
        layoutRecordingOverlay.setVisibility(View.GONE);
        handler.removeCallbacks(timerRunnable);
        Toast.makeText(this, "Rekaman Suara Terkirim (" + seconds + " detik)", Toast.LENGTH_SHORT).show();
    }

    private void addMessage(String text, boolean isMine) {
        View view = LayoutInflater.from(this).inflate(R.layout.item_message, messageContainer, false);
        TextView tvMessage = view.findViewById(R.id.tv_message_text);
        LinearLayout root = view.findViewById(R.id.message_root);
        LinearLayout bubble = view.findViewById(R.id.message_bubble);

        tvMessage.setText(text);
        tvMessage.setVisibility(View.VISIBLE);
        view.findViewById(R.id.iv_message_image).setVisibility(View.GONE);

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

    private void addImageMessage(Bitmap bitmap, boolean isMine) {
        View view = LayoutInflater.from(this).inflate(R.layout.item_message, messageContainer, false);
        TextView tvMessage = view.findViewById(R.id.tv_message_text);
        ImageView ivImage = view.findViewById(R.id.iv_message_image);
        LinearLayout root = view.findViewById(R.id.message_root);
        LinearLayout bubble = view.findViewById(R.id.message_bubble);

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

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (handler != null && timerRunnable != null) {
            handler.removeCallbacks(timerRunnable);
        }
    }
}