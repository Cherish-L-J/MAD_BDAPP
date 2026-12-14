package com.example.emergency_blood_donation_app;

import android.Manifest;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.SurfaceTexture;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.media.ThumbnailUtils;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.speech.RecognizerIntent;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.util.Base64;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.OptIn;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.video.ExperimentalPersistentRecording;
import androidx.camera.video.FallbackStrategy;
import androidx.camera.video.FileOutputOptions;
import androidx.camera.video.Quality;
import androidx.camera.video.QualitySelector;
import androidx.camera.video.Recorder;
import androidx.camera.video.Recording;
import androidx.camera.video.VideoCapture;
import androidx.camera.video.VideoRecordEvent;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ChatRoomActivity extends AppCompatActivity {

    private static final String DB_URL = "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app";

    private enum RecordState { IDLE, HOLDING, LOCKED, CANCELLING }
    private enum DragAxis { NONE, HORIZONTAL, VERTICAL }

    private LinearLayout messageContainer, layoutNormal, layoutSliding, layoutLocked;
    private ScrollView scrollMessages;
    private EditText etInput;
    private ImageButton btnMic, btnCamera, btnAttach;

    // UI Lampiran (+)
    private FrameLayout attachmentMenuContainer;
    private boolean isAttachmentMenuOpen = false;

    // UI Voice Note
    private TextView tvTimerSliding, tvTimerLocked, tvPauseResumeText, tvSlideCancelHint, tvLockArrow;
    private ImageView btnDeleteLocked, btnSendLocked, ivPauseResumeIcon, ivLockIcon, ivSlidingTrash;
    private View dotRecording, dotRecordingLocked;
    private LinearLayout btnPauseResumeCapsule, layoutFloatingControls, lockCapsuleView;
    private FrameLayout floatingMicCircle;
    private DottedWaveformView dottedWaveform;

    // UI Video Note
    private FrameLayout overlayVideoRecording;
    private PreviewView cameraPreviewView;
    private CircularVideoProgressView videoRecordProgress;
    private TextView tvVideoTimer, tvVideoSlideCancel, tvVideoPauseText;
    private ImageView btnVideoCloseLocked, ivVideoPauseIcon;
    private LinearLayout videoLockCapsule, layoutVideoBottomHolding, layoutVideoBottomLocked, btnVideoPauseResume;
    private ImageButton btnVideoFlipHolding, btnVideoFlipLocked, btnVideoDeleteLocked, btnVideoSendLocked;

    // Audio Recorder State
    private MediaRecorder mediaRecorder;
    private String audioFilePath;
    private RecordState currentState = RecordState.IDLE;
    private DragAxis dragAxis = DragAxis.NONE;
    private boolean isPaused = false;
    private boolean isRecordingStarted = false;
    private int seconds = 0;
    private long downTime = 0;
    private long recordStartTimestamp = 0;
    private float downRawX, downRawY;
    private final Runnable longPressAudioRunnable = this::beginHoldAudioRecording;

    // Video Recorder State (CameraX)
    private RecordState videoState = RecordState.IDLE;
    private DragAxis videoDragAxis = DragAxis.NONE;
    private boolean isVideoPaused = false;
    private boolean isVideoCancelled = false;
    private boolean isFrontCamera = true;
    private long videoDownTime = 0;
    private long videoStartMs = 0;
    private float videoDownRawX, videoDownRawY;
    private ProcessCameraProvider cameraProvider;
    private VideoCapture<Recorder> videoCapture;
    private Recording activeRecording;
    private String currentVideoFilePath;
    private final Runnable longPressVideoRunnable = this::beginInstantVideoRecording;

    // Handlers & Players
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable timerRunnable;
    private Runnable amplitudeRunnable;
    private Runnable blinkRunnable;
    private Runnable bubblePlaybackRunnable;
    private Runnable videoTimerRunnable;

    private MediaPlayer activeBubblePlayer = null;
    private ImageView activeBubblePlayIcon = null;
    private DottedWaveformView activeBubbleWaveform = null;

    private MediaPlayer activeVideoBubblePlayer = null;
    private ImageView activeVideoPlayOverlay = null;
    private CircularVideoProgressView activeVideoProgressView = null;
    private Runnable videoBubbleProgressRunnable;

    // Identitas Chat & Firebase Realtime
    private String hospitalName = "RS Siloam Cikarang";
    private String roomId = "default_room";
    private String currentUserId = "anonymous";
    private boolean isCustomerServiceChat = false;
    private String customerServiceAdminUid = null;
    private boolean csGreetingInserted = false;
    private boolean hasSeenMessages = false;
    private boolean isClosingSession = false;
    private boolean currentUserIsAdmin = false;
    private ImageButton btnEndChatSession;
    private ValueEventListener chatRealtimeListener;
    private final List<ChatItem> chatHistory = new ArrayList<>();

    private static final int REQUEST_IMAGE_CAPTURE = 100;
    private static final int REQUEST_SPEECH_FALLBACK = 505;
    private static final int PERMISSION_REQUEST_CAMERA = 200;
    private static final int PERMISSION_REQUEST_AUDIO = 300;
    private static final int PERMISSION_REQUEST_VIDEO_MSG = 400;

    private static class ChatItem {
        String type; // "text", "audio", "video", "image", atau "document"
        String text;
        boolean isMine;
        String filePath;
        int durationSec;
        long timestamp;
        float[] waveform;
    }

    private final ActivityResultLauncher<String[]> documentPickerLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) {
                    handleSelectedDocument(uri);
                }
            });

    private final ActivityResultLauncher<PickVisualMediaRequest> galleryPickerLauncher =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri != null) {
                    handleSelectedGalleryMedia(uri);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat_room);

        messageContainer = findViewById(R.id.message_container);
        scrollMessages = findViewById(R.id.scroll_messages);
        etInput = findViewById(R.id.et_chat_input);
        btnMic = findViewById(R.id.btn_mic);
        btnCamera = findViewById(R.id.btn_camera);
        btnAttach = findViewById(R.id.btn_attach);
        attachmentMenuContainer = findViewById(R.id.attachment_menu_container);

        // Bind Audio Views
        layoutNormal = findViewById(R.id.layout_input_normal);
        layoutSliding = findViewById(R.id.layout_input_sliding);
        layoutLocked = findViewById(R.id.layout_input_locked);
        layoutFloatingControls = findViewById(R.id.layout_floating_controls);
        lockCapsuleView = findViewById(R.id.lock_capsule_view);
        floatingMicCircle = findViewById(R.id.floating_mic_circle);

        tvTimerSliding = findViewById(R.id.tv_timer_sliding);
        tvTimerLocked = findViewById(R.id.tv_timer_locked);
        tvSlideCancelHint = findViewById(R.id.tv_slide_cancel_hint);
        ivSlidingTrash = findViewById(R.id.iv_sliding_trash);
        dotRecording = findViewById(R.id.dot_recording);
        dotRecordingLocked = findViewById(R.id.dot_recording_locked);
        ivLockIcon = findViewById(R.id.iv_lock_icon);
        tvLockArrow = findViewById(R.id.tv_lock_arrow);

        btnDeleteLocked = findViewById(R.id.btn_delete_locked);
        btnSendLocked = findViewById(R.id.btn_send_locked);
        btnPauseResumeCapsule = findViewById(R.id.btn_pause_resume_capsule);
        ivPauseResumeIcon = findViewById(R.id.iv_pause_resume_icon);
        tvPauseResumeText = findViewById(R.id.tv_pause_resume_text);
        dottedWaveform = findViewById(R.id.dotted_waveform);

        // Bind Video Views
        overlayVideoRecording = findViewById(R.id.overlay_video_recording);
        cameraPreviewView = findViewById(R.id.camera_preview_view);
        videoRecordProgress = findViewById(R.id.video_record_progress);
        tvVideoTimer = findViewById(R.id.tv_video_timer);
        tvVideoSlideCancel = findViewById(R.id.tv_video_slide_cancel);
        tvVideoPauseText = findViewById(R.id.tv_video_pause_text);
        btnVideoCloseLocked = findViewById(R.id.btn_video_close_locked);
        ivVideoPauseIcon = findViewById(R.id.iv_video_pause_icon);
        videoLockCapsule = findViewById(R.id.video_lock_capsule);
        layoutVideoBottomHolding = findViewById(R.id.layout_video_bottom_holding);
        layoutVideoBottomLocked = findViewById(R.id.layout_video_bottom_locked);
        btnVideoPauseResume = findViewById(R.id.btn_video_pause_resume);
        btnVideoFlipHolding = findViewById(R.id.btn_video_flip_holding);
        btnVideoFlipLocked = findViewById(R.id.btn_video_flip_locked);
        btnVideoDeleteLocked = findViewById(R.id.btn_video_delete_locked);
        btnVideoSendLocked = findViewById(R.id.btn_video_send_locked);

        TextView tvTitle = findViewById(R.id.tv_chat_room_title);
        View btnBack = findViewById(R.id.btn_back_chat);

        String extraName = getIntent().getStringExtra("HOSPITAL_NAME");
        if (extraName == null || extraName.trim().isEmpty()) {
            extraName = getIntent().getStringExtra("OTHER_NAME");
        }
        if (extraName != null && !extraName.trim().isEmpty()) {
            hospitalName = extraName;
        }
        tvTitle.setText(hospitalName);

        String extraRoomId = getIntent().getStringExtra("ROOM_ID");
        if (extraRoomId == null || extraRoomId.trim().isEmpty()) {
            extraRoomId = getIntent().getStringExtra("CHAT_ID");
        }
        if (extraRoomId != null && !extraRoomId.trim().isEmpty()) {
            roomId = extraRoomId;
        } else {
            roomId = hospitalName.replaceAll("[.#$\\[\\]]", "_");
        }

        String extraUid = getIntent().getStringExtra("CURRENT_USER_ID");
        if (extraUid == null || extraUid.trim().isEmpty()) {
            extraUid = getIntent().getStringExtra("SENDER_ID");
        }
        if (extraUid != null && !extraUid.trim().isEmpty()) {
            currentUserId = extraUid;
        } else if (FirebaseAuth.getInstance().getCurrentUser() != null) {
            currentUserId = FirebaseAuth.getInstance().getCurrentUser().getUid();
        }

        isCustomerServiceChat = getIntent().getBooleanExtra(CustomerServiceHelper.EXTRA_IS_CS_CHAT, false);
        customerServiceAdminUid = getIntent().getStringExtra(CustomerServiceHelper.EXTRA_ADMIN_UID);

        btnEndChatSession = findViewById(R.id.btn_end_chat_session);
        if (btnEndChatSession != null) {
            btnEndChatSession.setOnClickListener(v -> confirmEndChatSession());
        }
        resolveCurrentUserRoleAndSetupAdminActions();

        loadChatHistory();

        // Setup tombol (+) lampiran
        btnAttach.setOnClickListener(v -> toggleAttachmentMenu());

        findViewById(R.id.opt_attach_document).setOnClickListener(v -> {
            hideAttachmentMenu();
            documentPickerLauncher.launch(new String[]{"*/*"});
        });

        findViewById(R.id.opt_attach_gallery).setOnClickListener(v -> {
            hideAttachmentMenu();
            galleryPickerLauncher.launch(new PickVisualMediaRequest.Builder()
                    .setMediaType(ActivityResultContracts.PickVisualMedia.ImageAndVideo.INSTANCE)
                    .build());
        });

        findViewById(R.id.opt_attach_camera).setOnClickListener(v -> {
            hideAttachmentMenu();
            openStandardCamera();
        });

        etInput.setOnClickListener(v -> hideAttachmentMenu());

        etInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (s.toString().trim().length() > 0) {
                    btnMic.setImageResource(android.R.drawable.ic_menu_send);
                } else {
                    btnMic.setImageResource(android.R.drawable.ic_btn_speak_now);
                }
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        setupMicAndSendListener();
        setupCameraTapAndHoldListener();

        btnDeleteLocked.setOnClickListener(v -> cancelRecordingWithTrashAnimation());
        btnSendLocked.setOnClickListener(v -> stopRecordingAndSend());
        btnPauseResumeCapsule.setOnClickListener(v -> togglePauseResume());

        View.OnClickListener flipListener = v -> {
            isFrontCamera = !isFrontCamera;
            bindCameraUseCases(false);
        };
        btnVideoFlipHolding.setOnClickListener(flipListener);
        btnVideoFlipLocked.setOnClickListener(flipListener);
        btnVideoDeleteLocked.setOnClickListener(v -> cancelVideoRecording());
        btnVideoCloseLocked.setOnClickListener(v -> cancelVideoRecording());
        btnVideoSendLocked.setOnClickListener(v -> stopVideoRecordingAndSend());
        btnVideoPauseResume.setOnClickListener(v -> toggleVideoPauseResume());

        btnBack.setOnClickListener(v -> {
            finish();
            overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        AppNotificationManager.setActiveChatRoomId(roomId);
    }

    @Override
    protected void onPause() {
        super.onPause();
        AppNotificationManager.setActiveChatRoomId(null);
    }

    private float dpToPx(float dp) {
        return dp * getResources().getDisplayMetrics().density;
    }

    // =========================================================================
    // BAGIAN 1: MENU LAMPIRAN (+) DOKUMEN, GALERI, KAMERA
    // =========================================================================

    private void toggleAttachmentMenu() {
        if (isAttachmentMenuOpen) {
            hideAttachmentMenu();
        } else {
            isAttachmentMenuOpen = true;
            attachmentMenuContainer.setVisibility(View.VISIBLE);
            attachmentMenuContainer.setAlpha(0f);
            attachmentMenuContainer.setTranslationY(dpToPx(20));
            attachmentMenuContainer.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(180)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
            btnAttach.animate().rotation(45f).setDuration(180).start();
        }
    }

    private void hideAttachmentMenu() {
        if (!isAttachmentMenuOpen) return;
        isAttachmentMenuOpen = false;
        btnAttach.animate().rotation(0f).setDuration(150).start();
        attachmentMenuContainer.animate()
                .alpha(0f)
                .translationY(dpToPx(20))
                .setDuration(140)
                .withEndAction(() -> attachmentMenuContainer.setVisibility(View.GONE))
                .start();
    }

    private void handleSelectedDocument(Uri uri) {
        String fileName = getFileNameFromUri(uri);
        File copiedFile = copyUriToLocalStorage(uri, "DOC_" + System.currentTimeMillis() + "_" + fileName);
        if (copiedFile == null || !copiedFile.exists()) {
            Toast.makeText(this, "Gagal membaca dokumen", Toast.LENGTH_SHORT).show();
            return;
        }
        String sizeInfo = formatFileSize(copiedFile.length()) + " • " + getFileExtension(fileName);
        addDocumentMessage(copiedFile.getAbsolutePath(), fileName, sizeInfo, System.currentTimeMillis(), true, true);
    }

    private void handleSelectedGalleryMedia(Uri uri) {
        String mimeType = getContentResolver().getType(uri);
        String fileName = getFileNameFromUri(uri);
        boolean isVideo = mimeType != null && mimeType.startsWith("video/");

        if (isVideo) {
            File copiedVideo = copyUriToLocalStorage(uri, "GAL_VID_" + System.currentTimeMillis() + ".mp4");
            if (copiedVideo != null && copiedVideo.exists()) {
                int duration = getAudioDurationSeconds(copiedVideo.getAbsolutePath());
                addVideoMessage(copiedVideo.getAbsolutePath(), duration, System.currentTimeMillis(), true, true);
            }
        } else {
            File copiedImg = copyUriToLocalStorage(uri, "GAL_IMG_" + System.currentTimeMillis() + "_" + fileName);
            if (copiedImg != null && copiedImg.exists()) {
                addGalleryImageMessage(copiedImg.getAbsolutePath(), System.currentTimeMillis(), true, true);
            }
        }
    }

    private File copyUriToLocalStorage(Uri uri, String targetName) {
        File dir = getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
        if (dir != null && !dir.exists()) dir.mkdirs();
        File destFile = new File(dir, targetName);
        try (InputStream in = getContentResolver().openInputStream(uri);
             OutputStream out = new FileOutputStream(destFile)) {
            if (in == null) return null;
            byte[] buf = new byte[4096];
            int len;
            while ((len = in.read(buf)) > 0) {
                out.write(buf, 0, len);
            }
            return destFile;
        } catch (Exception e) {
            return null;
        }
    }

    private String getFileNameFromUri(Uri uri) {
        String result = "File_Lampiran";
        try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (nameIndex >= 0) result = cursor.getString(nameIndex);
            }
        } catch (Exception ignored) {}
        return result;
    }

    private String getFileExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot >= 0 && dot < fileName.length() - 1) {
            return fileName.substring(dot + 1).toUpperCase(Locale.getDefault());
        }
        return "FILE";
    }

    private String formatFileSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        int exp = (int) (Math.log(bytes) / Math.log(1024));
        char pre = "KMGTPE".charAt(exp - 1);
        return String.format(Locale.getDefault(), "%.1f %sB", bytes / Math.pow(1024, exp), pre);
    }

    // =========================================================================
    // BAGIAN 2: KAMERA BIASA (TAP 1X) & INSTANT VIDEO MESSAGE (HOLD)
    // =========================================================================

    private void setupCameraTapAndHoldListener() {
        btnCamera.setOnTouchListener((v, event) -> {
            hideAttachmentMenu();
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (currentState != RecordState.IDLE || videoState != RecordState.IDLE) return true;
                    videoDownRawX = event.getRawX();
                    videoDownRawY = event.getRawY();
                    videoDownTime = SystemClock.elapsedRealtime();
                    videoDragAxis = DragAxis.NONE;
                    isVideoCancelled = false;

                    handler.postDelayed(longPressVideoRunnable, 250);
                    return true;

                case MotionEvent.ACTION_MOVE:
                    if (videoState == RecordState.HOLDING) {
                        float dx = event.getRawX() - videoDownRawX;
                        float dy = event.getRawY() - videoDownRawY;
                        float touchSlop = dpToPx(14);

                        if (videoDragAxis == DragAxis.NONE) {
                            if (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop) {
                                if (Math.abs(dx) >= Math.abs(dy) && dx < 0) {
                                    videoDragAxis = DragAxis.HORIZONTAL;
                                } else if (Math.abs(dy) > Math.abs(dx) && dy < 0) {
                                    videoDragAxis = DragAxis.VERTICAL;
                                }
                            }
                        }

                        if (videoDragAxis == DragAxis.HORIZONTAL) {
                            float clampedDx = Math.min(0f, dx);
                            tvVideoSlideCancel.setTranslationX(clampedDx * 0.7f);
                            float threshold = dpToPx(110);
                            float ratio = Math.min(1f, Math.abs(clampedDx) / threshold);
                            tvVideoSlideCancel.setAlpha(1f - ratio);
                            videoLockCapsule.setAlpha(Math.max(0f, 1f - ratio * 2f));

                            if (Math.abs(clampedDx) >= threshold) {
                                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                                cancelVideoRecording();
                            }
                        } else if (videoDragAxis == DragAxis.VERTICAL) {
                            float clampedDy = Math.min(0f, dy);
                            float threshold = dpToPx(85);
                            float ratio = Math.min(1f, Math.abs(clampedDy) / threshold);
                            videoLockCapsule.setTranslationY(-clampedDy * 0.25f);
                            videoLockCapsule.setScaleY(1f - ratio * 0.2f);

                            if (Math.abs(clampedDy) >= threshold) {
                                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                                lockVideoRecording();
                            }
                        }
                    }
                    return true;

                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    handler.removeCallbacks(longPressVideoRunnable);
                    long elapsed = SystemClock.elapsedRealtime() - videoDownTime;

                    if (videoState == RecordState.IDLE && elapsed < 250) {
                        openStandardCamera();
                    } else if (videoState == RecordState.HOLDING) {
                        float totalDx = event.getRawX() - videoDownRawX;
                        if (totalDx < -dpToPx(90)) {
                            cancelVideoRecording();
                        } else {
                            stopVideoRecordingAndSend();
                        }
                    }
                    return true;
            }
            return false;
        });
    }

    private void openStandardCamera() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, PERMISSION_REQUEST_CAMERA);
            return;
        }
        try {
            Intent cameraIntent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            if (cameraIntent.resolveActivity(getPackageManager()) != null) {
                startActivityForResult(cameraIntent, REQUEST_IMAGE_CAPTURE);
            } else {
                Toast.makeText(this, "Aplikasi kamera tidak ditemukan", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Toast.makeText(this, "Gagal membuka kamera", Toast.LENGTH_SHORT).show();
        }
    }

    private void beginInstantVideoRecording() {
        if (!hasCameraAndAudioPermissions()) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO},
                    PERMISSION_REQUEST_VIDEO_MSG);
            return;
        }

        btnCamera.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        videoState = RecordState.HOLDING;
        isVideoPaused = false;
        isVideoCancelled = false;

        overlayVideoRecording.setVisibility(View.VISIBLE);
        layoutVideoBottomHolding.setVisibility(View.VISIBLE);
        layoutVideoBottomLocked.setVisibility(View.GONE);
        btnVideoCloseLocked.setVisibility(View.GONE);
        videoLockCapsule.setVisibility(View.VISIBLE);
        videoLockCapsule.setAlpha(1f);
        videoLockCapsule.setScaleY(1f);
        videoLockCapsule.setTranslationY(0f);
        tvVideoSlideCancel.setTranslationX(0f);
        tvVideoSlideCancel.setAlpha(1f);
        tvVideoTimer.setText("0:00");
        videoRecordProgress.setProgress(0f);

        bindCameraUseCases(true);
    }

    private void bindCameraUseCases(boolean startNewRecording) {
        ListenableFuture<ProcessCameraProvider> cameraProviderFuture = ProcessCameraProvider.getInstance(this);
        cameraProviderFuture.addListener(() -> {
            try {
                cameraProvider = cameraProviderFuture.get();
                CameraSelector cameraSelector = isFrontCamera
                        ? CameraSelector.DEFAULT_FRONT_CAMERA
                        : CameraSelector.DEFAULT_BACK_CAMERA;

                if (!cameraProvider.hasCamera(cameraSelector)) {
                    Toast.makeText(this, "Kamera tersebut tidak tersedia", Toast.LENGTH_SHORT).show();
                    isFrontCamera = !isFrontCamera;
                    return;
                }

                cameraProvider.unbindAll();

                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(cameraPreviewView.getSurfaceProvider());

                if (startNewRecording || videoCapture == null) {
                    Recorder recorder = new Recorder.Builder()
                            .setQualitySelector(QualitySelector.fromOrderedList(
                                    Arrays.asList(Quality.SD, Quality.LOWEST, Quality.HD),
                                    FallbackStrategy.lowerQualityOrHigherThan(Quality.LOWEST)
                            ))
                            .build();
                    videoCapture = VideoCapture.withOutput(recorder);
                    cameraProvider.bindToLifecycle(this, cameraSelector, preview, videoCapture);
                    if (startNewRecording) {
                        startCameraXRecording();
                    }
                } else {
                    cameraProvider.bindToLifecycle(this, cameraSelector, preview, videoCapture);
                }
            } catch (Exception e) {
                Toast.makeText(this, "Kamera tidak tersedia: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                resetVideoUI();
            }
        }, ContextCompat.getMainExecutor(this));
    }

    @OptIn(markerClass = ExperimentalPersistentRecording.class)
    private void startCameraXRecording() {
        File videoDir = getExternalFilesDir(Environment.DIRECTORY_MOVIES);
        if (videoDir != null && !videoDir.exists()) videoDir.mkdirs();
        File videoFile = new File(videoDir, "VID_MSG_" + System.currentTimeMillis() + ".mp4");
        currentVideoFilePath = videoFile.getAbsolutePath();

        FileOutputOptions outputOptions = new FileOutputOptions.Builder(videoFile).build();
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        videoStartMs = SystemClock.elapsedRealtime();
        startVideoTimerAndRing();

        activeRecording = videoCapture.getOutput()
                .prepareRecording(this, outputOptions)
                .asPersistentRecording()
                .withAudioEnabled()
                .start(ContextCompat.getMainExecutor(this), recordEvent -> {
                    if (recordEvent instanceof VideoRecordEvent.Finalize) {
                        VideoRecordEvent.Finalize finalizeEvent = (VideoRecordEvent.Finalize) recordEvent;
                        if (isVideoCancelled || finalizeEvent.hasError()) {
                            if (videoFile.exists()) {
                                //noinspection ResultOfMethodCallIgnored
                                videoFile.delete();
                            }
                        } else if (videoFile.exists() && videoFile.length() > 1000) {
                            int durationSec = getAudioDurationSeconds(currentVideoFilePath);
                            addVideoMessage(currentVideoFilePath, durationSec, System.currentTimeMillis(), true, true);
                        }
                        resetVideoUI();
                    }
                });
    }

    private void startVideoTimerAndRing() {
        videoTimerRunnable = new Runnable() {
            @Override
            public void run() {
                if (videoState != RecordState.IDLE && !isVideoPaused) {
                    long elapsedMs = SystemClock.elapsedRealtime() - videoStartMs;
                    int secs = (int) (elapsedMs / 1000L);
                    tvVideoTimer.setText(String.format(Locale.getDefault(), "%d:%02d", secs / 60, secs % 60));

                    float progress = Math.min(1f, elapsedMs / 60000f);
                    videoRecordProgress.setProgress(progress);

                    if (elapsedMs >= 60000L) {
                        stopVideoRecordingAndSend();
                        return;
                    }
                    handler.postDelayed(this, 60);
                }
            }
        };
        handler.post(videoTimerRunnable);
    }

    private void lockVideoRecording() {
        if (videoState != RecordState.HOLDING) return;
        videoState = RecordState.LOCKED;
        videoLockCapsule.setVisibility(View.GONE);
        layoutVideoBottomHolding.setVisibility(View.GONE);
        layoutVideoBottomLocked.setVisibility(View.VISIBLE);
        btnVideoCloseLocked.setVisibility(View.VISIBLE);
    }

    private void toggleVideoPauseResume() {
        if (activeRecording == null) return;
        if (isVideoPaused) {
            activeRecording.resume();
            isVideoPaused = false;
            ivVideoPauseIcon.setImageResource(android.R.drawable.ic_media_pause);
            tvVideoPauseText.setText("Pause");
            startVideoTimerAndRing();
        } else {
            activeRecording.pause();
            isVideoPaused = true;
            ivVideoPauseIcon.setImageResource(android.R.drawable.ic_media_play);
            tvVideoPauseText.setText("Resume");
            if (videoTimerRunnable != null) handler.removeCallbacks(videoTimerRunnable);
        }
    }

    private void stopVideoRecordingAndSend() {
        if (videoTimerRunnable != null) handler.removeCallbacks(videoTimerRunnable);
        isVideoCancelled = false;
        if (activeRecording != null) {
            activeRecording.stop();
            activeRecording = null;
        } else {
            resetVideoUI();
        }
    }

    private void cancelVideoRecording() {
        if (videoTimerRunnable != null) handler.removeCallbacks(videoTimerRunnable);
        isVideoCancelled = true;
        if (activeRecording != null) {
            activeRecording.stop();
            activeRecording = null;
        }
        resetVideoUI();
    }

    private void resetVideoUI() {
        if (videoTimerRunnable != null) handler.removeCallbacks(videoTimerRunnable);
        if (cameraProvider != null) {
            cameraProvider.unbindAll();
        }
        overlayVideoRecording.setVisibility(View.GONE);
        ivVideoPauseIcon.setImageResource(android.R.drawable.ic_media_pause);
        tvVideoPauseText.setText("Pause");
        videoState = RecordState.IDLE;
        videoDragAxis = DragAxis.NONE;
        isVideoPaused = false;
    }

    private boolean isMediaTooLargeForUpload(String filePath) {
        if (filePath == null || filePath.isEmpty()) return false;
        File f = new File(filePath);
        if (f.exists() && f.length() > 3_500_000L) {
            Toast.makeText(this, "Ukuran file melebihi batas 3,5 MB untuk dikirim via chat", Toast.LENGTH_LONG).show();
            return true;
        }
        return false;
    }

    private void addVideoMessage(String filePath, int duration, long timestamp, boolean isMine, boolean saveToStorage) {
        if (saveToStorage) {
            if (isMediaTooLargeForUpload(filePath)) return;
            ChatItem item = new ChatItem();
            item.type = "video";
            item.isMine = isMine;
            item.filePath = filePath;
            item.durationSec = duration;
            item.timestamp = timestamp;
            chatHistory.add(item);
            saveChatHistory();
        }

        View view = LayoutInflater.from(this).inflate(R.layout.item_chat_video, messageContainer, false);
        LinearLayout rootWrapper = (LinearLayout) view;
        rootWrapper.setGravity(isMine ? Gravity.END : Gravity.START);

        TextureView textureView = view.findViewById(R.id.texture_video_bubble);
        ImageView ivThumb = view.findViewById(R.id.iv_video_thumb);
        ImageView ivPlayOverlay = view.findViewById(R.id.iv_video_play_overlay);
        ImageView ivMuteIcon = view.findViewById(R.id.iv_video_mute_icon);
        CircularVideoProgressView progressRing = view.findViewById(R.id.video_bubble_progress);
        TextView tvDuration = view.findViewById(R.id.tv_video_duration);
        TextView tvTime = view.findViewById(R.id.tv_video_time);

        tvDuration.setText(String.format(Locale.getDefault(), "%d:%02d", duration / 60, duration % 60));
        tvTime.setText(DateFormat.format("HH:mm", timestamp));

        Bitmap thumb = ThumbnailUtils.createVideoThumbnail(filePath, MediaStore.Images.Thumbnails.MINI_KIND);
        if (thumb != null) {
            ivThumb.setImageBitmap(thumb);
        }

        view.findViewById(R.id.card_video_circle).setOnClickListener(v -> {
            if (activeVideoBubblePlayer != null && activeVideoPlayOverlay == ivPlayOverlay && activeVideoBubblePlayer.isPlaying()) {
                stopActiveVideoBubblePlayer();
                return;
            }

            File videoFile = new File(filePath);
            if (!videoFile.exists() || videoFile.length() == 0) {
                Toast.makeText(this, "File video tidak tersedia", Toast.LENGTH_SHORT).show();
                return;
            }

            stopActiveBubblePlayer();
            stopActiveVideoBubblePlayer();

            if (textureView.isAvailable()) {
                startPlayingVideoInBubble(filePath, textureView.getSurfaceTexture(), ivThumb, ivPlayOverlay, ivMuteIcon, progressRing);
            } else {
                textureView.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
                    @Override
                    public void onSurfaceTextureAvailable(@NonNull SurfaceTexture surface, int width, int height) {
                        startPlayingVideoInBubble(filePath, surface, ivThumb, ivPlayOverlay, ivMuteIcon, progressRing);
                    }
                    @Override public void onSurfaceTextureSizeChanged(@NonNull SurfaceTexture surface, int width, int height) {}
                    @Override public boolean onSurfaceTextureDestroyed(@NonNull SurfaceTexture surface) { return true; }
                    @Override public void onSurfaceTextureUpdated(@NonNull SurfaceTexture surface) {}
                });
            }
        });

        messageContainer.addView(view);
        scrollMessages.post(() -> scrollMessages.fullScroll(View.FOCUS_DOWN));
    }

    private void startPlayingVideoInBubble(String filePath, SurfaceTexture surfaceTexture,
                                           ImageView ivThumb, ImageView ivPlayOverlay,
                                           ImageView ivMuteIcon, CircularVideoProgressView progressRing) {
        try {
            MediaPlayer mp = new MediaPlayer();
            mp.setDataSource(filePath);
            mp.setSurface(new Surface(surfaceTexture));
            mp.prepare();
            mp.start();

            ivThumb.setVisibility(View.GONE);
            ivPlayOverlay.setVisibility(View.GONE);
            ivMuteIcon.setImageResource(android.R.drawable.ic_lock_silent_mode_off);

            activeVideoBubblePlayer = mp;
            activeVideoPlayOverlay = ivPlayOverlay;
            activeVideoProgressView = progressRing;

            videoBubbleProgressRunnable = new Runnable() {
                @Override
                public void run() {
                    if (activeVideoBubblePlayer == mp && mp.isPlaying()) {
                        float prog = (float) mp.getCurrentPosition() / Math.max(1, mp.getDuration());
                        progressRing.setProgress(prog);
                        handler.postDelayed(this, 50);
                    }
                }
            };
            handler.post(videoBubbleProgressRunnable);

            mp.setOnCompletionListener(m -> {
                if (videoBubbleProgressRunnable != null) handler.removeCallbacks(videoBubbleProgressRunnable);
                ivThumb.setVisibility(View.VISIBLE);
                ivPlayOverlay.setVisibility(View.VISIBLE);
                ivMuteIcon.setImageResource(android.R.drawable.ic_lock_silent_mode);
                progressRing.setProgress(0f);
                m.release();
                if (activeVideoBubblePlayer == m) {
                    activeVideoBubblePlayer = null;
                    activeVideoPlayOverlay = null;
                    activeVideoProgressView = null;
                }
            });
        } catch (Exception e) {
            Toast.makeText(this, "Gagal memutar video", Toast.LENGTH_SHORT).show();
        }
    }

    private void stopActiveVideoBubblePlayer() {
        if (videoBubbleProgressRunnable != null) {
            handler.removeCallbacks(videoBubbleProgressRunnable);
        }
        if (activeVideoBubblePlayer != null) {
            try {
                if (activeVideoBubblePlayer.isPlaying()) activeVideoBubblePlayer.stop();
                activeVideoBubblePlayer.release();
            } catch (Exception ignored) {}
            activeVideoBubblePlayer = null;
        }
        if (activeVideoPlayOverlay != null) {
            activeVideoPlayOverlay.setVisibility(View.VISIBLE);
            activeVideoPlayOverlay = null;
        }
        if (activeVideoProgressView != null) {
            activeVideoProgressView.setProgress(0f);
            activeVideoProgressView = null;
        }
    }

    private boolean hasCameraAndAudioPermissions() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                && ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    // =========================================================================
    // BAGIAN 3: VOICE NOTE & SPEECH-TO-TEXT (TAP 1X PILIH MODE, TAHAN REKAM)
    // =========================================================================

    private void setupMicAndSendListener() {
        btnMic.setOnTouchListener((v, event) -> {
            hideAttachmentMenu();
            String typedText = etInput.getText().toString().trim();
            if (!typedText.isEmpty() && currentState == RecordState.IDLE) {
                if (event.getAction() == MotionEvent.ACTION_UP) {
                    etInput.setText("");
                    sendTextMessage(typedText, true);
                }
                return true;
            }

            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (currentState != RecordState.IDLE || videoState != RecordState.IDLE) return true;
                    downRawX = event.getRawX();
                    downRawY = event.getRawY();
                    downTime = SystemClock.elapsedRealtime();
                    dragAxis = DragAxis.NONE;

                    // Jika pengguna menahan tombol mic >= 240ms, otomatis masuk mode rekam Voice Note
                    handler.postDelayed(longPressAudioRunnable, 240);
                    return true;

                case MotionEvent.ACTION_MOVE:
                    if (currentState != RecordState.HOLDING) return true;

                    float dx = event.getRawX() - downRawX;
                    float dy = event.getRawY() - downRawY;
                    float touchSlop = dpToPx(14);

                    if (dragAxis == DragAxis.NONE) {
                        if (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop) {
                            if (Math.abs(dx) >= Math.abs(dy) && dx < 0) {
                                dragAxis = DragAxis.HORIZONTAL;
                            } else if (Math.abs(dy) > Math.abs(dx) && dy < 0) {
                                dragAxis = DragAxis.VERTICAL;
                            }
                        }
                    }

                    if (dragAxis == DragAxis.HORIZONTAL) {
                        float clampedDx = Math.min(0f, dx);
                        floatingMicCircle.setTranslationX(clampedDx);
                        tvSlideCancelHint.setTranslationX(clampedDx * 0.65f);

                        float cancelThreshold = dpToPx(110);
                        float ratio = Math.min(1f, Math.abs(clampedDx) / cancelThreshold);
                        tvSlideCancelHint.setAlpha(1f - ratio);
                        lockCapsuleView.setAlpha(Math.max(0f, 1f - (ratio * 2f)));

                        if (Math.abs(clampedDx) >= cancelThreshold) {
                            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                            cancelRecordingWithTrashAnimation();
                        }
                    } else if (dragAxis == DragAxis.VERTICAL) {
                        float clampedDy = Math.min(0f, dy);
                        float lockThreshold = dpToPx(85);
                        float ratio = Math.min(1f, Math.abs(clampedDy) / lockThreshold);

                        floatingMicCircle.setTranslationY(clampedDy * 0.75f);
                        lockCapsuleView.setTranslationY(-clampedDy * 0.25f);
                        lockCapsuleView.setScaleY(1f - (ratio * 0.22f));
                        tvLockArrow.setAlpha(1f - ratio);

                        if (Math.abs(clampedDy) >= lockThreshold) {
                            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                            animateLockAndSwitchToLockedPanel();
                        }
                    }
                    return true;

                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    handler.removeCallbacks(longPressAudioRunnable);
                    long holdDuration = SystemClock.elapsedRealtime() - downTime;

                    if (currentState == RecordState.IDLE && holdDuration < 240) {
                        // Klik 1 kali: tampilkan opsi Voice Message vs Speech-to-Text
                        showMicModeOptions();
                    } else if (currentState == RecordState.HOLDING) {
                        float totalDx = event.getRawX() - downRawX;
                        if (totalDx < -dpToPx(90)) {
                            cancelRecordingWithTrashAnimation();
                        } else {
                            stopRecordingAndSend();
                        }
                    }
                    return true;
            }
            return false;
        });
    }

    private void beginHoldAudioRecording() {
        if (currentState != RecordState.IDLE || videoState != RecordState.IDLE) return;
        if (!checkAudioPermission()) return;

        dragAxis = DragAxis.NONE;
        currentState = RecordState.HOLDING;
        btnMic.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);

        if (startRecording()) {
            showFloatingHoldUI();
        } else {
            resetUI();
        }
    }

    private void showMicModeOptions() {
        PopupMenu popup = new PopupMenu(this, btnMic);
        popup.getMenu().add(0, 1, 0, "🎤 Rekam Voice Note");
        popup.getMenu().add(0, 2, 1, "🗣️ Speech-to-Text (Multi-bahasa)");

        popup.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                startLockedVoiceNoteFromMenu();
                return true;
            } else if (item.getItemId() == 2) {
                startSpeechToTextFromMenu();
                return true;
            }
            return false;
        });
        popup.show();
    }

    private void startLockedVoiceNoteFromMenu() {
        if (!checkAudioPermission()) return;
        if (startRecording()) {
            currentState = RecordState.LOCKED;
            layoutNormal.setVisibility(View.GONE);
            layoutSliding.setVisibility(View.GONE);
            layoutFloatingControls.setVisibility(View.GONE);
            layoutLocked.setVisibility(View.VISIBLE);
        } else {
            resetUI();
        }
    }

    private void startSpeechToTextFromMenu() {
        if (!checkAudioPermission()) return;
        SpeechToTextHelper.showDictationDialog(this, recognizedText -> {
            String existing = etInput.getText().toString();
            String combined = existing.trim().isEmpty()
                    ? recognizedText
                    : existing.trim() + " " + recognizedText;
            etInput.setText(combined);
            etInput.setSelection(combined.length());
            etInput.requestFocus();
        });
    }

    private void showFloatingHoldUI() {
        layoutNormal.setVisibility(View.GONE);
        layoutSliding.setVisibility(View.VISIBLE);
        layoutLocked.setVisibility(View.GONE);

        tvSlideCancelHint.setTranslationX(0f);
        tvSlideCancelHint.setAlpha(1f);

        layoutFloatingControls.setVisibility(View.VISIBLE);
        floatingMicCircle.setTranslationX(0f);
        floatingMicCircle.setTranslationY(0f);
        floatingMicCircle.setScaleX(0.3f);
        floatingMicCircle.setScaleY(0.3f);
        floatingMicCircle.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(180)
                .setInterpolator(new OvershootInterpolator(1.4f))
                .start();

        lockCapsuleView.setVisibility(View.VISIBLE);
        lockCapsuleView.setTranslationY(dpToPx(24));
        lockCapsuleView.setScaleY(1f);
        lockCapsuleView.setAlpha(0f);
        ivLockIcon.setImageResource(android.R.drawable.ic_lock_idle_lock);
        tvLockArrow.setAlpha(1f);
        lockCapsuleView.animate()
                .translationY(0f)
                .alpha(1f)
                .setDuration(220)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    private void animateLockAndSwitchToLockedPanel() {
        if (currentState != RecordState.HOLDING) return;
        currentState = RecordState.LOCKED;

        ivLockIcon.setImageResource(android.R.drawable.ic_secure);
        ivLockIcon.setColorFilter(0xFF388E3C);

        AnimatorSet lockAnim = new AnimatorSet();
        ObjectAnimator scaleX = ObjectAnimator.ofFloat(lockCapsuleView, "scaleX", 1f, 1.25f, 0f);
        ObjectAnimator scaleY = ObjectAnimator.ofFloat(lockCapsuleView, "scaleY", 0.8f, 1.25f, 0f);
        ObjectAnimator micScaleX = ObjectAnimator.ofFloat(floatingMicCircle, "scaleX", 1f, 0f);
        ObjectAnimator micScaleY = ObjectAnimator.ofFloat(floatingMicCircle, "scaleY", 1f, 0f);
        lockAnim.playTogether(scaleX, scaleY, micScaleX, micScaleY);
        lockAnim.setDuration(200);
        lockAnim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                ivLockIcon.clearColorFilter();
                lockCapsuleView.setScaleX(1f);
                lockCapsuleView.setScaleY(1f);
                floatingMicCircle.setScaleX(1f);
                floatingMicCircle.setScaleY(1f);
                floatingMicCircle.setTranslationX(0f);
                floatingMicCircle.setTranslationY(0f);
                layoutFloatingControls.setVisibility(View.GONE);
                layoutSliding.setVisibility(View.GONE);
                layoutLocked.setVisibility(View.VISIBLE);
            }
        });
        lockAnim.start();
    }

    private void cancelRecordingWithTrashAnimation() {
        if (currentState == RecordState.CANCELLING || currentState == RecordState.IDLE) return;
        currentState = RecordState.CANCELLING;

        stopMediaRecorderSafely(true);

        layoutLocked.setVisibility(View.GONE);
        layoutSliding.setVisibility(View.VISIBLE);
        lockCapsuleView.setVisibility(View.GONE);
        tvSlideCancelHint.setAlpha(0f);
        ivSlidingTrash.setVisibility(View.VISIBLE);

        layoutFloatingControls.setVisibility(View.VISIBLE);
        floatingMicCircle.setBackgroundResource(R.drawable.bg_circle_red);

        float targetLeftX = -(getResources().getDisplayMetrics().widthPixels - dpToPx(88));

        ObjectAnimator jumpUp = ObjectAnimator.ofFloat(floatingMicCircle, "translationY", floatingMicCircle.getTranslationY(), -dpToPx(75));
        jumpUp.setDuration(160);
        jumpUp.setInterpolator(new DecelerateInterpolator());

        ObjectAnimator moveLeft = ObjectAnimator.ofFloat(floatingMicCircle, "translationX", floatingMicCircle.getTranslationX(), targetLeftX);
        moveLeft.setDuration(320);

        ObjectAnimator dropIn = ObjectAnimator.ofFloat(floatingMicCircle, "translationY", -dpToPx(75), 0f);
        dropIn.setStartDelay(160);
        dropIn.setDuration(160);
        dropIn.setInterpolator(new AccelerateInterpolator());

        ObjectAnimator shrinkX = ObjectAnimator.ofFloat(floatingMicCircle, "scaleX", 1f, 0.2f);
        ObjectAnimator shrinkY = ObjectAnimator.ofFloat(floatingMicCircle, "scaleY", 1f, 0.2f);
        shrinkX.setStartDelay(180);
        shrinkY.setStartDelay(180);
        shrinkX.setDuration(140);
        shrinkY.setDuration(140);

        ObjectAnimator trashShake = ObjectAnimator.ofFloat(ivSlidingTrash, "rotation", 0f, -20f, 20f, -10f, 0f);
        trashShake.setStartDelay(220);
        trashShake.setDuration(220);

        AnimatorSet set = new AnimatorSet();
        set.playTogether(jumpUp, moveLeft, dropIn, shrinkX, shrinkY, trashShake);
        set.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                floatingMicCircle.setBackgroundResource(R.drawable.bg_circle_green);
                ivSlidingTrash.setVisibility(View.GONE);
                resetUI();
            }
        });
        set.start();
    }

    private boolean startRecording() {
        isPaused = false;
        isRecordingStarted = false;
        seconds = 0;
        tvTimerSliding.setText("0:00");
        tvTimerLocked.setText("0:00");
        dottedWaveform.resetWaveform();

        File audioDir = getExternalFilesDir(Environment.DIRECTORY_MUSIC);
        if (audioDir != null && !audioDir.exists()) {
            audioDir.mkdirs();
        }
        File audioFile = new File(audioDir, "VN_" + System.currentTimeMillis() + ".m4a");
        audioFilePath = audioFile.getAbsolutePath();

        try {
            mediaRecorder = new MediaRecorder();
            mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            mediaRecorder.setAudioEncodingBitRate(128000);
            mediaRecorder.setAudioSamplingRate(44100);
            mediaRecorder.setOutputFile(audioFilePath);

            mediaRecorder.prepare();
            mediaRecorder.start();
            isRecordingStarted = true;
            recordStartTimestamp = SystemClock.elapsedRealtime();

            runTimer();
            runAmplitudeTracker();
            runBlinkingDot();
            return true;
        } catch (Exception e) {
            Toast.makeText(this, "Mikrofon tidak tersedia: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            stopMediaRecorderSafely(true);
            return false;
        }
    }

    private void stopMediaRecorderSafely(boolean deleteFile) {
        if (timerRunnable != null) handler.removeCallbacks(timerRunnable);
        if (amplitudeRunnable != null) handler.removeCallbacks(amplitudeRunnable);
        if (blinkRunnable != null) handler.removeCallbacks(blinkRunnable);

        if (mediaRecorder != null) {
            if (isRecordingStarted) {
                try {
                    mediaRecorder.stop();
                } catch (RuntimeException e) {
                    deleteFile = true;
                }
            }
            try {
                mediaRecorder.reset();
                mediaRecorder.release();
            } catch (Exception ignored) {}
            mediaRecorder = null;
            isRecordingStarted = false;
        }

        if (deleteFile && audioFilePath != null) {
            File file = new File(audioFilePath);
            if (file.exists()) {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
        }
    }

    private void stopRecordingAndSend() {
        long elapsedMs = SystemClock.elapsedRealtime() - recordStartTimestamp;
        boolean tooShort = elapsedMs < 650;

        stopMediaRecorderSafely(tooShort);

        if (!tooShort && audioFilePath != null) {
            File file = new File(audioFilePath);
            if (file.exists() && file.length() > 500) {
                int duration = getAudioDurationSeconds(audioFilePath);
                float[] recordedWave = dottedWaveform.getAmplitudes();
                addAudioMessage(audioFilePath, duration, System.currentTimeMillis(), recordedWave, true, true);
            } else if (file.exists()) {
                //noinspection ResultOfMethodCallIgnored
                file.delete();
            }
        }

        resetUI();
    }

    private void togglePauseResume() {
        if (currentState == RecordState.LOCKED && mediaRecorder != null) {
            if (isPaused) {
                mediaRecorder.resume();
                isPaused = false;
                ivPauseResumeIcon.setImageResource(android.R.drawable.ic_media_pause);
                tvPauseResumeText.setText("Pause");
                runTimer();
                runAmplitudeTracker();
                runBlinkingDot();
            } else {
                mediaRecorder.pause();
                isPaused = true;
                ivPauseResumeIcon.setImageResource(android.R.drawable.ic_btn_speak_now);
                tvPauseResumeText.setText("Resume");
                if (timerRunnable != null) handler.removeCallbacks(timerRunnable);
                if (amplitudeRunnable != null) handler.removeCallbacks(amplitudeRunnable);
                if (blinkRunnable != null) handler.removeCallbacks(blinkRunnable);
                dotRecordingLocked.setAlpha(1f);
            }
        }
    }

    private void runTimer() {
        timerRunnable = new Runnable() {
            @Override
            public void run() {
                if (currentState != RecordState.IDLE && !isPaused) {
                    int minutes = seconds / 60;
                    int secs = seconds % 60;
                    String time = String.format(Locale.getDefault(), "%d:%02d", minutes, secs);
                    tvTimerSliding.setText(time);
                    tvTimerLocked.setText(time);
                    seconds++;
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
                        float amp = (float) mediaRecorder.getMaxAmplitude();
                        dottedWaveform.addAmplitude(amp);
                    } catch (Exception ignored) {}
                    handler.postDelayed(this, 80);
                }
            }
        };
        handler.post(amplitudeRunnable);
    }

    private void runBlinkingDot() {
        blinkRunnable = new Runnable() {
            boolean visible = true;
            @Override
            public void run() {
                if (currentState != RecordState.IDLE && !isPaused) {
                    float targetAlpha = visible ? 0.25f : 1.0f;
                    dotRecording.setAlpha(targetAlpha);
                    dotRecordingLocked.setAlpha(targetAlpha);
                    visible = !visible;
                    handler.postDelayed(this, 450);
                }
            }
        };
        handler.post(blinkRunnable);
    }

    private void resetUI() {
        layoutNormal.setVisibility(View.VISIBLE);
        layoutSliding.setVisibility(View.GONE);
        layoutLocked.setVisibility(View.GONE);
        layoutFloatingControls.setVisibility(View.GONE);

        floatingMicCircle.setTranslationX(0f);
        floatingMicCircle.setTranslationY(0f);
        floatingMicCircle.setScaleX(1f);
        floatingMicCircle.setScaleY(1f);
        lockCapsuleView.setTranslationY(0f);
        lockCapsuleView.setScaleX(1f);
        lockCapsuleView.setScaleY(1f);
        lockCapsuleView.setAlpha(1f);

        btnMic.setVisibility(View.VISIBLE);
        btnMic.setAlpha(1f);
        btnMic.setTranslationX(0f);
        btnMic.setTranslationY(0f);
        btnMic.setScaleX(1f);
        btnMic.setScaleY(1f);

        ivPauseResumeIcon.setImageResource(android.R.drawable.ic_media_pause);
        tvPauseResumeText.setText("Pause");

        currentState = RecordState.IDLE;
        dragAxis = DragAxis.NONE;
    }

    private int getAudioDurationSeconds(String filePath) {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(filePath);
            String time = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            long ms = Long.parseLong(time);
            return Math.max(1, (int) Math.round(ms / 1000.0));
        } catch (Exception e) {
            return Math.max(1, seconds);
        } finally {
            try { retriever.release(); } catch (Exception ignored) {}
        }
    }

    private boolean checkAudioPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO}, PERMISSION_REQUEST_AUDIO);
            return false;
        }
        return true;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_AUDIO && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Izin mikrofon aktif, ketuk tombol mic untuk memilih mode suara", Toast.LENGTH_SHORT).show();
        } else if (requestCode == PERMISSION_REQUEST_CAMERA && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            openStandardCamera();
        } else if (requestCode == PERMISSION_REQUEST_VIDEO_MSG && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Izin kamera & suara aktif, tahan tombol kamera untuk video message", Toast.LENGTH_SHORT).show();
        }
    }

    @android.annotation.SuppressLint("ThreadConstraint")
    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_IMAGE_CAPTURE && resultCode == RESULT_OK && data != null && data.getExtras() != null) {
            Bitmap photo = (Bitmap) data.getExtras().get("data");
            if (photo != null) {
                long now = System.currentTimeMillis();
                File imgDir = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
                if (imgDir != null && !imgDir.exists()) imgDir.mkdirs();
                File imgFile = new File(imgDir, "CAM_" + now + ".jpg");
                try (FileOutputStream out = new FileOutputStream(imgFile)) {
                    photo.compress(Bitmap.CompressFormat.JPEG, 90, out);
                    addGalleryImageMessage(imgFile.getAbsolutePath(), now, true, true);
                } catch (Exception ignored) {}
            }
        } else if (requestCode == REQUEST_SPEECH_FALLBACK && resultCode == RESULT_OK && data != null) {
            ArrayList<String> matches = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (matches != null && !matches.isEmpty()) {
                String recognizedText = matches.get(0);
                String existing = etInput.getText().toString();
                String combined = existing.trim().isEmpty()
                        ? recognizedText
                        : existing.trim() + " " + recognizedText;
                etInput.setText(combined);
                etInput.setSelection(combined.length());
                etInput.requestFocus();
            }
        }
    }

    private void sendTextMessage(String text, boolean isMine) {
        long now = System.currentTimeMillis();
        String msgKey = String.valueOf(now);

        String encrypted = ChatCrypto.encrypt(text, roomId);

        Map<String, Object> msgMap = new HashMap<>();
        msgMap.put("senderId",  currentUserId);
        msgMap.put("type",      "text");
        msgMap.put("text",      encrypted);
        msgMap.put("timestamp", now);
        msgMap.put("read",      false);
        msgMap.put("edited",    false);
        getChatDatabaseRef().child("messages").child(msgKey).setValue(msgMap);

        Map<String, Object> metaMap = new HashMap<>();
        metaMap.put("lastMessage",  ChatCrypto.encrypt(text, roomId));
        metaMap.put("lastTimestamp", now);
        getChatDatabaseRef().child("meta").updateChildren(metaMap);

        renderTextMessage(text, true, msgKey, false);
    }

    private void renderTextMessage(String text, boolean isMine, String msgKey, boolean isEdited) {
        View view = LayoutInflater.from(this).inflate(R.layout.item_message, messageContainer, false);
        TextView tvMessage = view.findViewById(R.id.tv_message_text);
        TextView tvTime    = view.findViewById(R.id.tv_message_time);
        TextView tvEdited  = view.findViewById(R.id.tv_message_edited);
        LinearLayout root   = view.findViewById(R.id.message_root);
        LinearLayout bubble = view.findViewById(R.id.message_bubble);

        tvMessage.setText(text);
        tvMessage.setVisibility(View.VISIBLE);
        view.findViewById(R.id.iv_message_image).setVisibility(View.GONE);

        try {
            long ts = Long.parseLong(msgKey);
            tvTime.setText(android.text.format.DateFormat.format("HH:mm", ts));
        } catch (NumberFormatException ignored) {
            tvTime.setText("");
        }

        if (isEdited) {
            tvEdited.setVisibility(View.VISIBLE);
        } else {
            tvEdited.setVisibility(View.GONE);
        }

        if (isMine) {
            root.setGravity(Gravity.END);
            bubble.setBackgroundResource(R.drawable.bubble_me);
        } else {
            root.setGravity(Gravity.START);
            bubble.setBackgroundResource(R.drawable.bubble_other);
        }

        if (isMine && msgKey != null && !msgKey.isEmpty()) {
            bubble.setOnLongClickListener(v -> {
                showMessageOptions(text, msgKey, bubble, tvMessage, tvEdited);
                return true;
            });
        }

        messageContainer.addView(view);
        scrollMessages.post(() -> scrollMessages.fullScroll(View.FOCUS_DOWN));
    }

    private void showMessageOptions(String currentText, String msgKey,
                                    LinearLayout bubble, TextView tvMessage, TextView tvEdited) {
        bubble.animate().scaleX(1.04f).scaleY(1.04f).setDuration(80).withEndAction(() ->
                bubble.animate().scaleX(1f).scaleY(1f).setDuration(80).start()
        ).start();

        String[] options = {"✏️  Edit pesan", "🗑️  Hapus pesan"};
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        showEditDialog(currentText, msgKey, bubble, tvMessage, tvEdited);
                    } else {
                        confirmDeleteMessage(msgKey, bubble);
                    }
                })
                .show();
    }

    private void showEditDialog(String currentText, String msgKey,
                                LinearLayout bubble, TextView tvMessage, TextView tvEdited) {
        android.widget.EditText etEdit = new android.widget.EditText(this);
        etEdit.setText(currentText);
        etEdit.setSelection(currentText.length());
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        etEdit.setPadding(pad, pad / 2, pad, pad / 2);

        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Edit pesan")
                .setView(etEdit)
                .setPositiveButton("Simpan", (d, w) -> {
                    String newText = etEdit.getText().toString().trim();
                    if (newText.isEmpty()) {
                        Toast.makeText(this, "Pesan tidak boleh kosong", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (newText.equals(currentText)) return;

                    String encrypted = ChatCrypto.encrypt(newText, roomId);
                    Map<String, Object> updates = new HashMap<>();
                    updates.put("text",   encrypted);
                    updates.put("edited", true);
                    getChatDatabaseRef().child("messages").child(msgKey).updateChildren(updates)
                            .addOnSuccessListener(a -> {
                                tvMessage.setText(newText);
                                tvEdited.setVisibility(View.VISIBLE);
                            })
                            .addOnFailureListener(e ->
                                    Toast.makeText(this, "Gagal mengedit: " + e.getMessage(),
                                            Toast.LENGTH_SHORT).show());
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void confirmDeleteMessage(String msgKey, LinearLayout bubble) {
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Hapus pesan?")
                .setMessage("Pesan akan dihapus untuk semua pihak.")
                .setPositiveButton("Hapus", (d, w) ->
                        getChatDatabaseRef().child("messages").child(msgKey).removeValue()
                                .addOnSuccessListener(a -> {
                                    View parent = (View) bubble.getParent();
                                    if (parent != null && parent.getParent() == messageContainer) {
                                        messageContainer.removeView(parent);
                                    }
                                })
                                .addOnFailureListener(e ->
                                        Toast.makeText(this, "Gagal menghapus: " + e.getMessage(),
                                                Toast.LENGTH_SHORT).show()))
                .setNegativeButton("Batal", null)
                .show();
    }

    private void addGalleryImageMessage(String imagePath, long timestamp, boolean isMine, boolean saveToStorage) {
        if (saveToStorage) {
            if (isMediaTooLargeForUpload(imagePath)) return;
            ChatItem item = new ChatItem();
            item.type = "image";
            item.isMine = isMine;
            item.filePath = imagePath;
            item.timestamp = timestamp;
            chatHistory.add(item);
            saveChatHistory();
        }

        View view = LayoutInflater.from(this).inflate(R.layout.item_message, messageContainer, false);
        TextView tvMessage = view.findViewById(R.id.tv_message_text);
        ImageView ivImage = view.findViewById(R.id.iv_message_image);
        LinearLayout root = view.findViewById(R.id.message_root);
        LinearLayout bubble = view.findViewById(R.id.message_bubble);

        tvMessage.setVisibility(View.GONE);
        ivImage.setVisibility(View.VISIBLE);
        ivImage.setImageURI(Uri.fromFile(new File(imagePath)));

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

    private void addDocumentMessage(String filePath, String docName, String docInfo, long timestamp, boolean isMine, boolean saveToStorage) {
        if (saveToStorage) {
            if (isMediaTooLargeForUpload(filePath)) return;
            ChatItem item = new ChatItem();
            item.type = "document";
            item.isMine = isMine;
            item.filePath = filePath;
            item.text = docName + "||" + docInfo;
            item.timestamp = timestamp;
            chatHistory.add(item);
            saveChatHistory();
        }

        View view = LayoutInflater.from(this).inflate(R.layout.item_chat_document, messageContainer, false);
        LinearLayout rootWrapper = (LinearLayout) view;
        rootWrapper.setGravity(isMine ? Gravity.END : Gravity.START);

        LinearLayout bubbleRoot = view.findViewById(R.id.bubble_document_root);
        bubbleRoot.setBackgroundResource(isMine ? R.drawable.bubble_me : R.drawable.bubble_other);

        TextView tvName = view.findViewById(R.id.tv_doc_name);
        TextView tvInfo = view.findViewById(R.id.tv_doc_info);
        TextView tvTime = view.findViewById(R.id.tv_doc_time);

        tvName.setText(docName);
        tvInfo.setText(docInfo);
        tvTime.setText(DateFormat.format("HH:mm", timestamp));

        bubbleRoot.setOnClickListener(v -> {
            File f = new File(filePath);
            if (!f.exists()) {
                Toast.makeText(this, "File dokumen tidak ditemukan", Toast.LENGTH_SHORT).show();
                return;
            }
            Toast.makeText(this, "File tersimpan: " + docName, Toast.LENGTH_SHORT).show();
        });

        messageContainer.addView(view);
        scrollMessages.post(() -> scrollMessages.fullScroll(View.FOCUS_DOWN));
    }

    private void addAudioMessage(String filePath, int duration, long timestamp, float[] waveData, boolean isMine, boolean saveToStorage) {
        if (saveToStorage) {
            if (isMediaTooLargeForUpload(filePath)) return;
            ChatItem item = new ChatItem();
            item.type = "audio";
            item.isMine = isMine;
            item.filePath = filePath;
            item.durationSec = duration;
            item.timestamp = timestamp;
            item.waveform = waveData;
            chatHistory.add(item);
            saveChatHistory();
        }

        View view = LayoutInflater.from(this).inflate(R.layout.item_chat_audio, messageContainer, false);
        LinearLayout rootWrapper = (LinearLayout) view;
        rootWrapper.setGravity(isMine ? Gravity.END : Gravity.START);

        TextView tvDuration = view.findViewById(R.id.tv_audio_duration);
        TextView tvTime = view.findViewById(R.id.tv_audio_time);
        ImageView ivPlay = view.findViewById(R.id.iv_play_audio);
        DottedWaveformView waveform = view.findViewById(R.id.dotted_waveform_bubble);

        tvDuration.setText(String.format(Locale.getDefault(), "%d:%02d", duration / 60, duration % 60));
        tvTime.setText(DateFormat.format("HH:mm", timestamp));

        waveform.setBubbleColors();
        if (waveData != null && waveData.length > 0) {
            waveform.setAmplitudes(waveData);
        } else {
            for (int i = 0; i < 36; i++) {
                waveform.addAmplitude((float) (Math.random() * 4000 + 800));
            }
        }
        waveform.resetPlayback();

        ivPlay.setOnClickListener(v -> {
            if (activeBubblePlayer != null && activeBubblePlayIcon == ivPlay && activeBubblePlayer.isPlaying()) {
                stopActiveBubblePlayer();
                return;
            }

            File audioFile = new File(filePath);
            if (!audioFile.exists() || audioFile.length() == 0) {
                Toast.makeText(this, "File audio tidak tersedia", Toast.LENGTH_SHORT).show();
                return;
            }

            stopActiveBubblePlayer();
            stopActiveVideoBubblePlayer();

            try {
                MediaPlayer mp = new MediaPlayer();
                mp.setDataSource(filePath);
                mp.prepare();
                mp.start();

                activeBubblePlayer = mp;
                activeBubblePlayIcon = ivPlay;
                activeBubbleWaveform = waveform;

                ivPlay.setImageResource(android.R.drawable.ic_media_pause);

                bubblePlaybackRunnable = new Runnable() {
                    @Override
                    public void run() {
                        if (activeBubblePlayer == mp && mp.isPlaying()) {
                            float prog = (float) mp.getCurrentPosition() / Math.max(1, mp.getDuration());
                            waveform.setProgress(prog);
                            handler.postDelayed(this, 50);
                        }
                    }
                };
                handler.post(bubblePlaybackRunnable);

                mp.setOnCompletionListener(m -> {
                    if (bubblePlaybackRunnable != null) handler.removeCallbacks(bubblePlaybackRunnable);
                    ivPlay.setImageResource(android.R.drawable.ic_media_play);
                    waveform.resetPlayback();
                    m.release();
                    if (activeBubblePlayer == m) {
                        activeBubblePlayer = null;
                        activeBubblePlayIcon = null;
                        activeBubbleWaveform = null;
                    }
                });
            } catch (Exception e) {
                Toast.makeText(this, "Gagal memutar audio", Toast.LENGTH_SHORT).show();
            }
        });

        messageContainer.addView(view);
        scrollMessages.post(() -> scrollMessages.fullScroll(View.FOCUS_DOWN));
    }

    private void stopActiveBubblePlayer() {
        if (bubblePlaybackRunnable != null) {
            handler.removeCallbacks(bubblePlaybackRunnable);
        }
        if (activeBubblePlayer != null) {
            try {
                if (activeBubblePlayer.isPlaying()) activeBubblePlayer.stop();
                activeBubblePlayer.release();
            } catch (Exception ignored) {}
            activeBubblePlayer = null;
        }
        if (activeBubblePlayIcon != null) {
            activeBubblePlayIcon.setImageResource(android.R.drawable.ic_media_play);
            activeBubblePlayIcon = null;
        }
        if (activeBubbleWaveform != null) {
            activeBubbleWaveform.resetPlayback();
            activeBubbleWaveform = null;
        }
    }

    // =========================================================================
    // BAGIAN 4: SINKRONISASI REAL-TIME DUA ARAH VIA FIREBASE (BloodDonorSSS)
    // =========================================================================

    private DatabaseReference getChatDatabaseRef() {
        return FirebaseDatabase.getInstance(DB_URL).getReference("chats").child(roomId);
    }

    private String encodeFileToBase64(String filePath) {
        if (filePath == null || filePath.isEmpty()) return "";
        File file = new File(filePath);
        if (!file.exists() || file.length() == 0 || file.length() > 3_500_000) {
            return "";
        }
        try (FileInputStream fis = new FileInputStream(file);
             java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = fis.read(buf)) != -1) {
                baos.write(buf, 0, n);
            }
            return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);
        } catch (Exception ignored) {}
        return "";
    }

    private String decodeBase64ToLocalFile(String base64, String uniqueKey, String ext) {
        if (base64 == null || base64.isEmpty()) return "";
        File dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if (dir != null && !dir.exists()) dir.mkdirs();
        File outFile = new File(dir, "RX_" + uniqueKey + ext);
        if (outFile.exists() && outFile.length() > 0) {
            return outFile.getAbsolutePath();
        }
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            byte[] data = Base64.decode(base64, Base64.NO_WRAP);
            fos.write(data);
            return outFile.getAbsolutePath();
        } catch (Exception e) {
            return "";
        }
    }

    private void saveChatHistory() {
        if (chatHistory.isEmpty()) return;
        ChatItem lastItem = chatHistory.get(chatHistory.size() - 1);
        if (!lastItem.isMine) return;

        String msgKey = String.valueOf(lastItem.timestamp);
        Map<String, Object> msgMap = new HashMap<>();
        msgMap.put("senderId", currentUserId);
        msgMap.put("type", lastItem.type);
        msgMap.put("edited", false);

        String rawText = lastItem.text != null ? lastItem.text : "";
        msgMap.put("text", "text".equals(lastItem.type)
                ? ChatCrypto.encrypt(rawText, roomId)
                : rawText);

        msgMap.put("durationSec", lastItem.durationSec);
        msgMap.put("timestamp", lastItem.timestamp);
        msgMap.put("read", false);

        if (!"text".equals(lastItem.type) && lastItem.filePath != null) {
            msgMap.put("mediaBase64", encodeFileToBase64(lastItem.filePath));
            String ext = ".dat";
            if ("audio".equals(lastItem.type)) ext = ".m4a";
            else if ("video".equals(lastItem.type)) ext = ".mp4";
            else if ("image".equals(lastItem.type)) ext = ".jpg";
            else if ("document".equals(lastItem.type) && lastItem.filePath.contains(".")) {
                ext = lastItem.filePath.substring(lastItem.filePath.lastIndexOf('.'));
            }
            msgMap.put("fileExt", ext);
        }

        getChatDatabaseRef().child("messages").child(msgKey).setValue(msgMap);

        String previewText;
        switch (lastItem.type) {
            case "audio":    previewText = "🎤 Pesan suara (" + lastItem.durationSec + " dtk)"; break;
            case "video":    previewText = "🎥 Pesan video (" + lastItem.durationSec + " dtk)"; break;
            case "image":    previewText = "📷 Foto"; break;
            case "document": previewText = "📄 Dokumen"; break;
            default:         previewText = rawText; break;
        }
        Map<String, Object> metaMap = new HashMap<>();
        metaMap.put("lastMessage", ChatCrypto.encrypt(previewText, roomId));
        metaMap.put("lastTimestamp", lastItem.timestamp);
        getChatDatabaseRef().child("meta").updateChildren(metaMap);
    }

    private void resolveCurrentUserRoleAndSetupAdminActions() {
        if (currentUserId == null || currentUserId.trim().isEmpty() || "anonymous".equals(currentUserId)) {
            if (btnEndChatSession != null) btnEndChatSession.setVisibility(View.GONE);
            return;
        }

        FirebaseDatabase.getInstance(DB_URL).getReference("Users").child(currentUserId)
                .child("role").addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        String role = snapshot.getValue(String.class);
                        currentUserIsAdmin = "ADMIN".equalsIgnoreCase(role);
                        if (btnEndChatSession != null) {
                            btnEndChatSession.setVisibility(currentUserIsAdmin ? View.VISIBLE : View.GONE);
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        if (btnEndChatSession != null) btnEndChatSession.setVisibility(View.GONE);
                    }
                });
    }

    private void confirmEndChatSession() {
        if (!currentUserIsAdmin) return;
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Akhiri & Hapus Sesi Chat")
                .setMessage("Sesi chat ini akan diakhiri dan seluruh pesan di dalamnya dihapus permanen untuk kedua pihak.")
                .setPositiveButton("Akhiri & Hapus", (dialog, which) -> deleteCurrentChatSession())
                .setNegativeButton("Batal", null)
                .show();
    }

    private void deleteCurrentChatSession() {
        isClosingSession = true;
        FirebaseDatabase.getInstance(DB_URL).getReference("chats").child(roomId).removeValue()
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(this, "Sesi chat berhasil diakhiri.", Toast.LENGTH_SHORT).show();
                    finish();
                    overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
                })
                .addOnFailureListener(e -> {
                    isClosingSession = false;
                    Toast.makeText(this,
                            "Gagal mengakhiri sesi: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }

    /**
     * Pesan pembuka otomatis dari Admin saat room CS dibuka tanpa pesan sama sekali
     * (pertama kali atau setelah sesi sebelumnya dihapus Admin).
     */
    private void insertCustomerServiceGreeting(String adminUid) {
        long now = System.currentTimeMillis();
        String msgKey = String.valueOf(now);
        String encryptedText = ChatCrypto.encrypt(CustomerServiceHelper.CS_GREETING, roomId);

        Map<String, Object> msgMap = new HashMap<>();
        msgMap.put("senderId", adminUid);
        msgMap.put("type", "text");
        msgMap.put("text", encryptedText);
        msgMap.put("timestamp", now);
        msgMap.put("read", false);
        msgMap.put("edited", false);
        getChatDatabaseRef().child("messages").child(msgKey).setValue(msgMap);

        Map<String, Object> metaMap = new HashMap<>();
        metaMap.put("lastMessage", encryptedText);
        metaMap.put("lastTimestamp", now);
        getChatDatabaseRef().child("meta").updateChildren(metaMap);
    }

    private void loadChatHistory() {
        chatRealtimeListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (isFinishing() || isDestroyed()) return;
                chatHistory.clear();
                messageContainer.removeAllViews();

                if (!snapshot.exists() || snapshot.getChildrenCount() == 0) {
                    if (isClosingSession) return;

                    if (isCustomerServiceChat && !csGreetingInserted
                            && customerServiceAdminUid != null
                            && !customerServiceAdminUid.trim().isEmpty()) {
                        csGreetingInserted = true;
                        insertCustomerServiceGreeting(customerServiceAdminUid);
                        return;
                    }

                    // Sesi yang sebelumnya ada lalu dihapus Admin: tutup layar chat counterpart.
                    if (hasSeenMessages) {
                        Toast.makeText(ChatRoomActivity.this,
                                "Sesi chat telah diakhiri oleh Admin.", Toast.LENGTH_LONG).show();
                        finish();
                        overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
                        return;
                    }

                    renderTextMessage("Mulai percakapan dengan " + hospitalName, false, "", false);
                    return;
                }

                hasSeenMessages = true;

                Map<String, Object> readUpdates = new HashMap<>();

                for (DataSnapshot child : snapshot.getChildren()) {
                    String msgKey  = child.getKey();
                    String senderId = child.child("senderId").getValue(String.class);
                    boolean isMine = currentUserId.equals(senderId);
                    if (!isMine && !Boolean.TRUE.equals(child.child("read").getValue(Boolean.class))
                            && msgKey != null) {
                        readUpdates.put(msgKey + "/read", true);
                    }

                    String type = child.child("type").getValue(String.class);
                    if (type == null) type = "text";
                    String rawText = child.child("text").getValue(String.class);
                    Integer dur = child.child("durationSec").getValue(Integer.class);
                    int durationSec = (dur != null) ? dur : 1;
                    Long ts = child.child("timestamp").getValue(Long.class);
                    long timestamp = (ts != null) ? ts : System.currentTimeMillis();
                    String mediaBase64 = child.child("mediaBase64").getValue(String.class);
                    String fileExt = child.child("fileExt").getValue(String.class);
                    if (fileExt == null) fileExt = ".dat";
                    Boolean editedFlag = child.child("edited").getValue(Boolean.class);
                    boolean isEdited = Boolean.TRUE.equals(editedFlag);

                    String displayText = "text".equals(type)
                            ? ChatCrypto.decrypt(rawText != null ? rawText : "", roomId)
                            : (rawText != null ? rawText : "");

                    ChatItem item = new ChatItem();
                    item.type = type;
                    item.text = displayText;
                    item.isMine = isMine;
                    item.durationSec = durationSec;
                    item.timestamp = timestamp;

                    if (!"text".equals(type) && mediaBase64 != null && !mediaBase64.isEmpty()) {
                        item.filePath = decodeBase64ToLocalFile(mediaBase64, String.valueOf(timestamp), fileExt);
                    }

                    chatHistory.add(item);

                    final String finalMsgKey = msgKey != null ? msgKey : String.valueOf(timestamp);

                    if ("audio".equals(type) && item.filePath != null && !item.filePath.isEmpty()) {
                        addAudioMessage(item.filePath, durationSec, timestamp, null, isMine, false);
                    } else if ("video".equals(type) && item.filePath != null && !item.filePath.isEmpty()) {
                        addVideoMessage(item.filePath, durationSec, timestamp, isMine, false);
                    } else if ("image".equals(type) && item.filePath != null && !item.filePath.isEmpty()) {
                        addGalleryImageMessage(item.filePath, timestamp, isMine, false);
                    } else if ("document".equals(type) && item.filePath != null && !item.filePath.isEmpty()) {
                        String[] parts = (displayText).split("\\|\\|", 2);
                        addDocumentMessage(item.filePath, parts[0], parts.length > 1 ? parts[1] : "FILE", timestamp, isMine, false);
                    } else if ("text".equals(type)) {
                        renderTextMessage(displayText, isMine, finalMsgKey, isEdited);
                    } else {
                        renderTextMessage("[Lampiran tidak tersedia]", isMine, finalMsgKey, false);
                    }
                }

                if (!readUpdates.isEmpty()) {
                    getChatDatabaseRef().child("messages").updateChildren(readUpdates);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(ChatRoomActivity.this, "Koneksi chat terputus: " + error.getMessage(), Toast.LENGTH_SHORT).show();
            }
        };
        getChatDatabaseRef().child("messages").addValueEventListener(chatRealtimeListener);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        AppNotificationManager.setActiveChatRoomId(null);
        if (chatRealtimeListener != null) {
            getChatDatabaseRef().child("messages").removeEventListener(chatRealtimeListener);
        }
        handler.removeCallbacks(longPressAudioRunnable);
        handler.removeCallbacks(longPressVideoRunnable);
        stopMediaRecorderSafely(false);
        stopActiveBubblePlayer();
        stopActiveVideoBubblePlayer();
        resetVideoUI();
    }
}