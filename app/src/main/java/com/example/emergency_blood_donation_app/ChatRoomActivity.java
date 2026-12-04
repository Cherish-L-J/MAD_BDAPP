package com.example.emergency_blood_donation_app;

import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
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
    private LinearLayout layoutRecordingOverlay, layoutAttachmentPanel;
    private TextView tvRecordingTimer;

    private Handler handler = new Handler(Looper.getMainLooper());
    private boolean isRecording = false;
    private int seconds = 0;
    private Runnable timerRunnable;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat_room);

        messageContainer = findViewById(R.id.message_container);
        etInput = findViewById(R.id.et_chat_input);
        scrollMessages = findViewById(R.id.scroll_messages);
        btnSend = findViewById(R.id.btn_send_chat);
        btnMic = findViewById(R.id.btn_mic);
        layoutRecordingOverlay = findViewById(R.id.layout_recording_overlay);
        tvRecordingTimer = findViewById(R.id.tv_recording_timer);
        layoutAttachmentPanel = findViewById(R.id.layout_attachment_panel);

        TextView tvTitle = findViewById(R.id.tv_chat_room_title);
        View btnBack = findViewById(R.id.btn_back_chat);
        ImageButton btnAttach = findViewById(R.id.btn_attach);

        // Ambil nama RS dari Intent
        String hospitalName = getIntent().getStringExtra("HOSPITAL_NAME");
        if (hospitalName != null) {
            tvTitle.setText(hospitalName);
        }

        // Pesan pembuka
        addMessage("Halo, ada yang bisa kami bantu?", false);

        // 1. FITUR KLIK DI LUAR PANEL UNTUK MENUTUP
        scrollMessages.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                if (layoutAttachmentPanel.getVisibility() == View.VISIBLE) {
                    layoutAttachmentPanel.setVisibility(View.GONE);
                    return true; // Konsumsi event agar tidak menggulir
                }
            }
            return false;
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

        // Aksi Kirim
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
                etInput.requestFocus();
                showKeyboard();
            } else {
                hideKeyboard();
                layoutAttachmentPanel.setVisibility(View.VISIBLE);
                scrollMessages.postDelayed(() -> scrollMessages.fullScroll(View.FOCUS_DOWN), 100);
            }
        });

        // Aksi Tombol Mic (Long Press)
        btnMic.setOnLongClickListener(v -> {
            startRecordingSimulation();
            return true;
        });

        btnMic.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_UP) {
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

    // 2. OVERRIDE TOMBOL BACK ANDROID
    @Override
    public void onBackPressed() {
        if (layoutAttachmentPanel != null && layoutAttachmentPanel.getVisibility() == View.VISIBLE) {
            // Jika panel terbuka, tutup panelnya saja
            layoutAttachmentPanel.setVisibility(View.GONE);
        } else {
            // Jika panel tertutup, baru keluar dari room chat
            super.onBackPressed();
            overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
        }
    }

    private void showKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.showSoftInput(etInput, InputMethodManager.SHOW_IMPLICIT);
        }
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(etInput.getWindowToken(), 0);
        }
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