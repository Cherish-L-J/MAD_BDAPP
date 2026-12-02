package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ChatListActivity extends AppCompatActivity {

    private LinearLayout chatContainer;
    private DatabaseReference dbRef;
    private FirebaseAuth mAuth;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat_list);

        mAuth  = FirebaseAuth.getInstance();
        dbRef  = FirebaseDatabase.getInstance(
                "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app")
                .getReference();

        chatContainer = findViewById(R.id.chat_list_container);

        loadChats();

        // Bottom Navigation
        BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation_chat);
        bottomNav.setSelectedItemId(R.id.nav_chat);
        bottomNav.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_home) {
                startActivity(new Intent(this, MainActivity.class));
                finish();
                overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
                return true;
            } else if (itemId == R.id.nav_map) {
                startActivity(new Intent(this, DonorMapActivity.class));
                finish();
                overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
                return true;
            } else if (itemId == R.id.nav_chat) {
                return true;
            } else if (itemId == R.id.nav_profile) {
                startActivity(new Intent(this, ProfileActivity.class));
                finish();
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                return true;
            }
            return false;
        });

        getOnBackPressedDispatcher().addCallback(this,
                new androidx.activity.OnBackPressedCallback(true) {
                    @Override
                    public void handleOnBackPressed() {
                        finish();
                        overridePendingTransition(
                                R.anim.slide_in_left, R.anim.slide_out_right);
                    }
                });
    }

    private void loadChats() {
        chatContainer.removeAllViews();

        // ── Demo mode → tampilkan data dummy ──
        if (DemoSessionManager.isDemoMode()) {
            addChatItem("demo_chat_1", "RS Siloam Cikarang",
                    "Halo, kapan Anda bisa datang untuk donor?", "10:30",
                    "DONOR", DemoSessionManager.getCurrentUid(),
                    DemoSessionManager.DEMO_DONOR_NAME);
            addChatItem("demo_chat_2", "PMI Bekasi",
                    "Terima kasih sudah mendonor minggu lalu!", "Kemarin",
                    "DONOR", DemoSessionManager.getCurrentUid(),
                    DemoSessionManager.DEMO_DONOR_NAME);
            return;
        }

        if (mAuth.getCurrentUser() == null) return;

        String uid = mAuth.getCurrentUser().getUid();

        // Cek role dulu, lalu filter chat yang sesuai
        dbRef.child("Users").child(uid).child("role")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        String role = snapshot.getValue(String.class);
                        boolean isHospital = "HOSPITAL".equals(role);
                        fetchChatList(uid, isHospital);
                    }
                    @Override public void onCancelled(@NonNull DatabaseError e) {}
                });
    }

    /**
     * Baca semua node di /chats lalu filter:
     *   - Pendonor  → tampilkan chat dimana donorId == uid
     *   - RS        → tampilkan chat dimana hospitalId == uid
     */
    private void fetchChatList(String uid, boolean isHospital) {
        dbRef.child("chats").addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                chatContainer.removeAllViews();
                boolean hasChat = false;

                for (DataSnapshot chat : snapshot.getChildren()) {
                    String hospitalId   = chat.child("hospitalId").getValue(String.class);
                    String donorId      = chat.child("donorId").getValue(String.class);
                    String hospitalName = chat.child("hospitalName").getValue(String.class);
                    String donorName    = chat.child("donorName").getValue(String.class);
                    String lastMsg      = chat.child("lastMessage").getValue(String.class);
                    Long   lastTime     = chat.child("lastTime").getValue(Long.class);
                    String chatId       = chat.getKey();

                    // Filter: hanya tampilkan chat yang melibatkan user ini
                    boolean belongs = isHospital
                            ? uid.equals(hospitalId)
                            : uid.equals(donorId);
                    if (!belongs) continue;

                    // Nama yang ditampilkan = nama lawan bicara
                    String otherName = isHospital ? donorName : hospitalName;
                    if (otherName == null) otherName = isHospital ? "Pendonor" : "Rumah Sakit";

                    String timeStr = lastTime != null
                            ? new SimpleDateFormat("HH:mm", Locale.getDefault())
                                .format(new Date(lastTime))
                            : "";

                    String role     = isHospital ? "HOSPITAL" : "DONOR";
                    String donorNameFinal = donorName != null ? donorName : "";

                    addChatItem(chatId, otherName,
                            lastMsg != null ? lastMsg : "Belum ada pesan",
                            timeStr, role, uid, donorNameFinal);
                    hasChat = true;
                }

                if (!hasChat) {
                    TextView empty = new TextView(ChatListActivity.this);
                    empty.setText("Belum ada pesan.");
                    empty.setTextColor(getResources()
                            .getColor(R.color.ink_soft, getTheme()));
                    empty.setPadding(0, 32, 0, 0);
                    chatContainer.addView(empty);
                }
            }

            @Override public void onCancelled(@NonNull DatabaseError e) {}
        });
    }

    private void addChatItem(String chatId, String name, String lastMessage,
                             String time, String senderRole, String senderId,
                             String donorName) {
        View view = LayoutInflater.from(this)
                .inflate(R.layout.item_chat, chatContainer, false);

        TextView tvName    = view.findViewById(R.id.tv_chat_name);
        TextView tvMsg     = view.findViewById(R.id.tv_chat_message);
        TextView tvTime    = view.findViewById(R.id.tv_chat_time);

        tvName.setText(name);
        tvMsg.setText(lastMessage);
        tvTime.setText(time);

        view.setOnClickListener(v -> {
            Intent intent = new Intent(ChatListActivity.this, ChatRoomActivity.class);
            intent.putExtra("CHAT_ID",       chatId);
            intent.putExtra("OTHER_NAME",    name);
            intent.putExtra("SENDER_ROLE",   senderRole);
            intent.putExtra("SENDER_ID",     senderId);
            intent.putExtra("HOSPITAL_NAME", name);
            startActivity(intent);
            overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
        });

        chatContainer.addView(view);
    }
}
