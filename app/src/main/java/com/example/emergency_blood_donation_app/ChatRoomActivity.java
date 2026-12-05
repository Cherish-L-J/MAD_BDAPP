package com.example.emergency_blood_donation_app;

import android.Manifest;
import android.content.pm.PackageManager;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import java.io.File;
import java.io.IOException;

public class ChatRoomActivity extends AppCompatActivity {

    // State Enum
    private enum RecordState { IDLE, HOLDING, LOCKED }

    private LinearLayout messageContainer, layoutNormal, layoutSliding, layoutLocked;
    private ScrollView scrollMessages;
    private EditText etInput;
    private ImageButton btnMic;

    private TextView tvTimerSliding, tvTimerLocked, tvPauseResumeText;
    private ImageView btnDeleteLocked, btnSendLocked, btnPreviewPlay, ivPauseResumeIcon;
    private LinearLayout btnPauseResumeCapsule;
    private TextView btnViewOnce;
    private DottedWaveformView dottedWaveform;

    private MediaRecorder mediaRecorder;
    private String audioFilePath;
    private RecordState currentState = RecordState.IDLE;
    private boolean isPaused = false;
    private boolean isViewOnce = false;
    private int seconds = 0;

    private float downX, downY;
    private long downTime;

    private Handler handler = new Handler(Looper.getMainLooper());
    private Runnable timerRunnable;
    private Runnable amplitudeRunnable;
    private MediaPlayer mediaPlayer;

    private static final int PERMISSION_REQUEST_AUDIO = 300;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat_room);

        // Inisialisasi UI
        messageContainer = findViewById(R.id.message_container);
        scrollMessages = findViewById(R.id.scroll_messages);
        etInput = findViewById(R.id.et_chat_input);
        btnMic = findViewById(R.id.btn_mic);

        layoutNormal = findViewById(R.id.layout_input_normal);
        layoutSliding = findViewById(R.id.layout_input_sliding);
        layoutLocked = findViewById(R.id.layout_input_locked);

        tvTimerSliding = findViewById(R.id.tv_timer_sliding);
        tvTimerLocked = findViewById(R.id.tv_timer_locked);
        btnDeleteLocked = findViewById(R.id.btn_delete_locked);
        btnSendLocked = findViewById(R.id.btn_send_locked);
        btnPreviewPlay = findViewById(R.id.btn_preview_play);
        btnViewOnce = findViewById(R.id.btn_view_once);
        btnPauseResumeCapsule = findViewById(R.id.btn_pause_resume_capsule);
        ivPauseResumeIcon = findViewById(R.id.iv_pause_resume_icon);
        tvPauseResumeText = findViewById(R.id.tv_pause_resume_text);
        dottedWaveform = findViewById(R.id.dotted_waveform);

        setupMicTouchListener();

        btnDeleteLocked.setOnClickListener(v -> cancelRecording());
        btnSendLocked.setOnClickListener(v -> stopRecordingAndSend());
        btnPauseResumeCapsule.setOnClickListener(v -> togglePauseResume());

        btnViewOnce.setOnClickListener(v -> {
            isViewOnce = !isViewOnce;
            btnViewOnce.setBackgroundResource(isViewOnce ? R.drawable.bg_circle_green : R.drawable.bg_circle_dashed_grey);
            btnViewOnce.setTextColor(isViewOnce ? 0xFFFFFFFF : 0xFF888888);
        });

        btnPreviewPlay.setOnClickListener(v -> playPreview());
    }

    private void setupMicTouchListener() {
        btnMic.setOnTouchListener((v, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    downX = event.getRawX();
                    downY = event.getRawY();
                    downTime = SystemClock.elapsedRealtime();
                    currentState = RecordState.HOLDING;

                    v.animate().scaleX(1.4f).scaleY(1.4f).setDuration(150)
                            .setInterpolator(new OvershootInterpolator()).start();
                    v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);

                    if (checkAudioPermission()) {
                        startRecording();
                    }
                    return true;

                case MotionEvent.ACTION_MOVE:
                    if (currentState == RecordState.HOLDING) {
                        float dx = event.getRawX() - downX;
                        float dy = event.getRawY() - downY;

                        // Lock
                        if (dy < -100) {
                            lockRecording();
                        }
                        // Cancel
                        else if (dx < -150) {
                            cancelRecording();
                        }
                    }
                    return true;

                case MotionEvent.ACTION_UP:
                    v.animate().scaleX(1f).scaleY(1f).setDuration(150).start();

                    if (currentState == RecordState.HOLDING) {
                        long duration = SystemClock.elapsedRealtime() - downTime;
                        if (duration < 200) {
                            lockRecording();
                        } else {
                            stopRecordingAndSend();
                        }
                    }
                    return true;
            }
            return false;
        });
    }

    private void startRecording() {
        currentState = RecordState.HOLDING;
        isPaused = false;
        seconds = 0;

        layoutNormal.setVisibility(View.GONE);
        layoutSliding.setVisibility(View.VISIBLE);
        layoutLocked.setVisibility(View.GONE);
        dottedWaveform.resetWaveform();

        File audioDir = getExternalFilesDir("VoiceNotes");
        if (!audioDir.exists()) audioDir.mkdirs();
        File audioFile = new File(audioDir, "VN_" + System.currentTimeMillis() + ".m4a");
        audioFilePath = audioFile.getAbsolutePath();

        mediaRecorder = new MediaRecorder();
        mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
        mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
        mediaRecorder.setOutputFile(audioFilePath);

        try {
            mediaRecorder.prepare();
            mediaRecorder.start();
            runTimer();
            runAmplitudeTracker();
        } catch (IOException e) {
            Toast.makeText(this, "Gagal memulai rekaman", Toast.LENGTH_SHORT).show();
            resetUI();
        }
    }

    private void lockRecording() {
        currentState = RecordState.LOCKED;
        layoutSliding.setVisibility(View.GONE);
        layoutLocked.setVisibility(View.VISIBLE);
    }

    private void stopRecordingAndSend() {
        if (mediaRecorder != null) {
            try { mediaRecorder.stop(); } catch (Exception ignored) {}
            mediaRecorder.release();
            mediaRecorder = null;
        }
        currentState = RecordState.IDLE;
        handler.removeCallbacks(timerRunnable);
        handler.removeCallbacks(amplitudeRunnable);

        addAudioMessage(audioFilePath, seconds, isViewOnce);
        resetUI();
    }

    private void cancelRecording() {
        if (mediaRecorder != null) {
            try { mediaRecorder.stop(); } catch (Exception ignored) {}
            mediaRecorder.release();
            mediaRecorder = null;
        }
        currentState = RecordState.IDLE;
        handler.removeCallbacks(timerRunnable);
        handler.removeCallbacks(amplitudeRunnable);

        File file = new File(audioFilePath);
        if (file.exists()) file.delete();

        resetUI();
    }

    private void togglePauseResume() {
        if (currentState == RecordState.LOCKED && mediaRecorder != null) {
            if (isPaused) {
                mediaRecorder.resume();
                isPaused = false;
                ivPauseResumeIcon.setImageResource(android.R.drawable.ic_media_pause);
                tvPauseResumeText.setText("Pause");
                btnPreviewPlay.setVisibility(View.GONE);
                runTimer();
                runAmplitudeTracker();
            } else {
                mediaRecorder.pause();
                isPaused = true;
                ivPauseResumeIcon.setImageResource(android.R.drawable.ic_btn_speak_now);
                tvPauseResumeText.setText("Resume");
                btnPreviewPlay.setVisibility(View.VISIBLE);
                handler.removeCallbacks(timerRunnable);
                handler.removeCallbacks(amplitudeRunnable);
            }
        }
    }

    private void playPreview() {
        // Logika play preview (bisa ditambahkan nanti)
    }

    private void runTimer() {
        timerRunnable = new Runnable() {
            @Override
            public void run() {
                if (currentState != RecordState.IDLE && !isPaused) {
                    seconds++;
                    int minutes = seconds / 60;
                    int secs = seconds % 60;
                    String time = String.format("%d:%02d", minutes, secs);
                    tvTimerSliding.setText(time);
                    tvTimerLocked.setText(time);
                    handler.postDelayed(this, 1000);
                }
            }
        };
        handler.post(timerRunnable);
    }

    private void runAmplitudeTracker() {
        amplitudeRunnable = new Runnable() {
            @Override
            public void run() {
                if (currentState != RecordState.IDLE && !isPaused && mediaRecorder != null) {
                    try {
                        float amp = (float) mediaRecorder.getMaxAmplitude() / 32767f;
                        dottedWaveform.addAmplitude(amp);
                    } catch (Exception ignored) {}
                    handler.postDelayed(this, 80); // Update setiap 80ms
                }
            }
        };
        handler.post(amplitudeRunnable);
    }

    private void resetUI() {
        layoutNormal.setVisibility(View.VISIBLE);
        layoutSliding.setVisibility(View.GONE);
        layoutLocked.setVisibility(View.GONE);
        ivPauseResumeIcon.setImageResource(android.R.drawable.ic_media_pause);
        tvPauseResumeText.setText("Pause");
        btnPreviewPlay.setVisibility(View.GONE);
        isViewOnce = false;
        btnViewOnce.setBackgroundResource(R.drawable.bg_circle_dashed_grey);
        btnViewOnce.setTextColor(0xFF888888);
        btnMic.setTranslationY(0f);
        btnMic.setScaleX(1f);
        btnMic.setScaleY(1f);
    }

    private boolean checkAudioPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO}, PERMISSION_REQUEST_AUDIO);
            return false;
        }
        return true;
    }

    private void addAudioMessage(String filePath, int duration, boolean viewOnce) {
        View view = LayoutInflater.from(this).inflate(R.layout.item_chat_audio, messageContainer, false);
        TextView tvDuration = view.findViewById(R.id.tv_audio_duration);
        ImageView ivPlay = view.findViewById(R.id.iv_play_audio);

        tvDuration.setText(String.format("%d:%02d", duration / 60, duration % 60));

        ivPlay.setOnClickListener(v -> {
            try {
                MediaPlayer mp = new MediaPlayer();
                mp.setDataSource(filePath);
                mp.prepare();
                mp.start();
                Toast.makeText(this, "Memutar audio...", Toast.LENGTH_SHORT).show();
            } catch (IOException e) {
                e.printStackTrace();
            }
        });

        messageContainer.addView(view);
        scrollMessages.post(() -> scrollMessages.fullScroll(View.FOCUS_DOWN));
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_AUDIO && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Izin diberikan, silakan coba lagi", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (handler != null) {
            if (timerRunnable != null) handler.removeCallbacks(timerRunnable);
            if (amplitudeRunnable != null) handler.removeCallbacks(amplitudeRunnable);
        }
        if (mediaRecorder != null) {
            try { mediaRecorder.stop(); } catch (Exception ignored) {}
            mediaRecorder.release();
            mediaRecorder = null;
        }
        if (mediaPlayer != null) {
            mediaPlayer.release();
            mediaPlayer = null;
        }
    }
}