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

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.database.ChildEventListener;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class ChatRoomActivity extends AppCompatActivity {

    private LinearLayout messageContainer;
    private EditText etInput;
    private ScrollView scrollMessages;
    private Button btnSend;
    private ImageButton btnMic;

    private DatabaseReference dbRef;
    private DatabaseReference messagesRef;
    private ChildEventListener messagesListener;

    // Data sesi
    private String chatId;
    private String senderId;
    private String senderRole;   // "HOSPITAL" | "DONOR"
    private String otherName;    // nama lawan bicara untuk judul

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat_room);

        dbRef = FirebaseDatabase.getInstance(
                "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app")
                .getReference();

        // ── Ambil data dari Intent ──
        chatId     = getIntent().getStringExtra("CHAT_ID");
        senderId   = getIntent().getStringExtra("SENDER_ID");
        senderRole = getIntent().getStringExtra("SENDER_ROLE");   // "HOSPITAL" / "DONOR"
        otherName  = getIntent().getStringExtra("OTHER_NAME");    // nama yang ditampilkan di judul

        // Fallback untuk kompatibilitas dengan pemanggil lama (ChatListActivity tanpa CHAT_ID)
        if (chatId == null || chatId.isEmpty()) {
            String hospitalName = getIntent().getStringExtra("HOSPITAL_NAME");
            chatId     = "demo_chat";
            otherName  = hospitalName != null ? hospitalName : "Rumah Sakit";
            senderRole = "DONOR";
            senderId   = "demo-donor";
        }
        if (otherName == null) otherName = "Pesan";

        // ── View ──
        messageContainer = findViewById(R.id.message_container);
        etInput          = findViewById(R.id.et_chat_input);
        scrollMessages   = findViewById(R.id.scroll_messages);
        btnSend          = findViewById(R.id.btn_send_chat);
        btnMic           = findViewById(R.id.btn_mic);
        ImageButton btnAttach = findViewById(R.id.btn_attach);
        ImageButton btnCamera = findViewById(R.id.btn_camera);
        TextView tvTitle  = findViewById(R.id.tv_chat_room_title);
        View btnBack      = findViewById(R.id.btn_back_chat);

        tvTitle.setText(otherName);

        // ── Tombol back ──
        btnBack.setOnClickListener(v -> {
            finish();
            overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
        });

        // ── TextWatcher: tampilkan tombol Kirim saat ada teks ──
        etInput.addTextChangedListener(new TextWatcher() {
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
            @Override public void afterTextChanged(Editable s) {}
        });

        // ── Kirim pesan ──
        btnSend.setOnClickListener(v -> {
            String text = etInput.getText().toString().trim();
            if (!text.isEmpty()) {
                sendMessage(text);
                etInput.setText("");
                android.view.inputmethod.InputMethodManager imm =
                        (android.view.inputmethod.InputMethodManager)
                                getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.hideSoftInputFromWindow(etInput.getWindowToken(), 0);
            }
        });

        // ── Tombol kamera ──
        btnCamera.setOnClickListener(v -> {
            if (androidx.core.content.ContextCompat.checkSelfPermission(this,
                    android.Manifest.permission.CAMERA)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                androidx.core.app.ActivityCompat.requestPermissions(this,
                        new String[]{android.Manifest.permission.CAMERA}, 200);
            } else {
                android.content.Intent takePicture = new android.content.Intent(
                        android.provider.MediaStore.ACTION_IMAGE_CAPTURE);
                startActivityForResult(takePicture, 100);
            }
        });

        // ── Tombol lampiran ──
        btnAttach.setOnClickListener(v ->
                Toast.makeText(this, getString(R.string.chat_attach_toast),
                        Toast.LENGTH_SHORT).show());

        // ── Tombol mic ──
        btnMic.setOnClickListener(v ->
                Toast.makeText(this, getString(R.string.chat_mic_toast),
                        Toast.LENGTH_SHORT).show());

        // ── Listen pesan realtime ──
        listenMessages();
    }

    // ─────────────────────────────────────────────
    // FIREBASE: kirim pesan
    // ─────────────────────────────────────────────
    private void sendMessage(String text) {
        if (chatId == null || chatId.equals("demo_chat")) {
            // Demo / fallback — tampilkan lokal saja
            addMessageToView(text, true, nowHHMM());
            return;
        }

        String time = nowHHMM();

        Map<String, Object> msg = new HashMap<>();
        msg.put("senderId",  senderId);
        msg.put("senderRole", senderRole);
        msg.put("text",      text);
        msg.put("timestamp", System.currentTimeMillis());
        msg.put("timeStr",   time);

        dbRef.child("chats").child(chatId).child("messages").push().setValue(msg);

        // Update metadata chat (lastMessage, lastTime)
        Map<String, Object> meta = new HashMap<>();
        meta.put("lastMessage", text);
        meta.put("lastTime",    System.currentTimeMillis());
        dbRef.child("chats").child(chatId).updateChildren(meta);
    }

    // ─────────────────────────────────────────────
    // FIREBASE: dengarkan pesan baru
    // ─────────────────────────────────────────────
    private void listenMessages() {
        if (chatId == null || chatId.equals("demo_chat")) {
            // Demo — tampilkan pesan selamat datang lokal
            addMessageToView("Halo, ada yang bisa kami bantu terkait donor darah?",
                    false, nowHHMM());
            return;
        }

        messagesRef = dbRef.child("chats").child(chatId).child("messages");

        messagesListener = new ChildEventListener() {
            @Override
            public void onChildAdded(@NonNull DataSnapshot snapshot, String prev) {
                String text      = snapshot.child("text").getValue(String.class);
                String sid       = snapshot.child("senderId").getValue(String.class);
                String timeStr   = snapshot.child("timeStr").getValue(String.class);

                if (text == null) return;

                boolean isMine = senderId != null && senderId.equals(sid);
                addMessageToView(text, isMine, timeStr != null ? timeStr : "");
            }

            @Override public void onChildChanged(@NonNull DataSnapshot s, String prev) {}
            @Override public void onChildRemoved(@NonNull DataSnapshot s) {}
            @Override public void onChildMoved(@NonNull DataSnapshot s, String prev) {}
            @Override public void onCancelled(@NonNull DatabaseError e) {}
        };

        messagesRef.addChildEventListener(messagesListener);
    }

    // ─────────────────────────────────────────────
    // UI: tambah bubble pesan ke layar
    // ─────────────────────────────────────────────
    private void addMessageToView(String text, boolean isMine, String timeStr) {
        View view = LayoutInflater.from(this)
                .inflate(R.layout.item_message, messageContainer, false);
        TextView tvMessage   = view.findViewById(R.id.tv_message_text);
        LinearLayout root    = view.findViewById(R.id.message_root);
        LinearLayout bubble  = view.findViewById(R.id.message_bubble);

        tvMessage.setText(text);

        if (isMine) {
            root.setGravity(Gravity.END);
            bubble.setBackgroundResource(R.drawable.bubble_me);
            tvMessage.setTextColor(
                    androidx.core.content.ContextCompat.getColor(this, R.color.white));
        } else {
            root.setGravity(Gravity.START);
            bubble.setBackgroundResource(R.drawable.bubble_other);
            tvMessage.setTextColor(
                    androidx.core.content.ContextCompat.getColor(this, R.color.ink));
        }

        messageContainer.addView(view);
        scrollMessages.post(() -> scrollMessages.fullScroll(View.FOCUS_DOWN));
    }

    private void addImageMessage(android.graphics.Bitmap bitmap, boolean isMine) {
        View view = LayoutInflater.from(this)
                .inflate(R.layout.item_message, messageContainer, false);
        TextView tvMessage = view.findViewById(R.id.tv_message_text);
        android.widget.ImageView ivImage = view.findViewById(R.id.iv_message_image);
        LinearLayout root   = view.findViewById(R.id.message_root);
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

    private String nowHHMM() {
        return new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, android.content.Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 100 && resultCode == RESULT_OK && data != null) {
            android.graphics.Bitmap photo =
                    (android.graphics.Bitmap) data.getExtras().get("data");
            if (photo != null) addImageMessage(photo, true);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (messagesRef != null && messagesListener != null) {
            messagesRef.removeEventListener(messagesListener);
        }
    }
}
