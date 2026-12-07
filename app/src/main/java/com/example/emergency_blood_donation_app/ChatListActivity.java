package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ChatListActivity extends AppCompatActivity {

    private static final String DB_URL = "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app";

    private LinearLayout chatContainer;
    private DatabaseReference dbRef;
    private String currentUserId;
    private String currentUserRole = "DONOR";
    private String currentUserName = "Pengguna";
    private DatabaseReference chatsRef;
    private ValueEventListener chatsListener;

    private static class ActiveChatRoom {
        String roomId;
        String partnerUid;
        String partnerName;
        String lastMessage;
        long lastTimestamp;
        int unreadCount;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat_list);

        chatContainer = findViewById(R.id.chat_list_container);
        dbRef = FirebaseDatabase.getInstance(DB_URL).getReference();

        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        currentUserId = currentUser.getUid();

        BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation_chat);
        bottomNav.setSelectedItemId(R.id.nav_chat);

        dbRef.child("Users").child(currentUserId).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                String role = snapshot.child("role").getValue(String.class);
                currentUserRole = (role != null) ? role : "DONOR";
                currentUserName = extractUserName(snapshot, currentUserRole);

                setupBottomNavigation(bottomNav, currentUserRole);
                loadOnlyStartedChats();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(ChatListActivity.this, "Gagal memuat profil: " + error.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });

        getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                finish();
                overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
            }
        });
    }

    private String extractUserName(DataSnapshot userSnap, String role) {
        String name = userSnap.child("hospitalName").getValue(String.class);
        if (name == null || name.trim().isEmpty()) {
            name = userSnap.child("fullName").getValue(String.class);
        }
        if (name == null || name.trim().isEmpty()) {
            name = userSnap.child("name").getValue(String.class);
        }
        if (name == null || name.trim().isEmpty()) {
            String email = userSnap.child("email").getValue(String.class);
            if (email != null && email.contains("@")) {
                name = email.substring(0, email.indexOf('@'));
            } else {
                name = "HOSPITAL".equals(role) ? "Rumah Sakit" : "Pendonor";
            }
        }
        return name;
    }

    private void loadOnlyStartedChats() {
        if (chatsRef != null && chatsListener != null) {
            chatsRef.removeEventListener(chatsListener);
        }
        chatsRef = dbRef.child("chats");
        chatsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot chatsSnapshot) {
                if (isFinishing() || isDestroyed()) return;
                dbRef.child("Users").addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot usersSnapshot) {
                        if (isFinishing() || isDestroyed()) return;
                        Map<String, String> userDisplayNames = new HashMap<>();
                        for (DataSnapshot uSnap : usersSnapshot.getChildren()) {
                            String uid = uSnap.getKey();
                            if (uid == null) continue;
                            String role = uSnap.child("role").getValue(String.class);
                            boolean isHospital = "HOSPITAL".equals(role);
                            String baseName = extractUserName(uSnap, role);
                            String bloodType = uSnap.child("bloodType").getValue(String.class);
                            String title = (!isHospital && bloodType != null && !bloodType.isEmpty())
                                    ? baseName + " (" + bloodType + ")"
                                    : baseName;
                            userDisplayNames.put(uid, title);
                        }

                        List<ActiveChatRoom> activeRooms = new ArrayList<>();

                        for (DataSnapshot roomSnap : chatsSnapshot.getChildren()) {
                            String roomId = roomSnap.getKey();
                            if (roomId == null || !roomId.contains("_")) continue;

                            String[] uids = roomId.split("_", 2);
                            String partnerUid = null;
                            if (uids[0].equals(currentUserId)) {
                                partnerUid = uids[1];
                            } else if (uids[1].equals(currentUserId)) {
                                partnerUid = uids[0];
                            }
                            if (partnerUid == null) continue;

                            DataSnapshot metaSnap = roomSnap.child("meta");
                            DataSnapshot messagesSnap = roomSnap.child("messages");
                            if (!metaSnap.exists() && !messagesSnap.exists()) continue;

                            // Hitung pesan yang dikirim lawan bicara dan belum dibaca (read != true)
                            int unread = 0;
                            for (DataSnapshot msgSnap : messagesSnap.getChildren()) {
                                String senderId = msgSnap.child("senderId").getValue(String.class);
                                Boolean isRead = msgSnap.child("read").getValue(Boolean.class);
                                if (senderId != null && !senderId.equals(currentUserId) && !Boolean.TRUE.equals(isRead)) {
                                    unread++;
                                }
                            }

                            String lastMsg = metaSnap.child("lastMessage").getValue(String.class);
                            Long lastTs = metaSnap.child("lastTimestamp").getValue(Long.class);
                            if (lastMsg == null || lastMsg.trim().isEmpty()) {
                                lastMsg = "Pesan baru";
                            } else {
                                // Dekripsi preview — roomId = key room di Firebase
                                lastMsg = ChatCrypto.decrypt(lastMsg, roomId);
                            }

                            ActiveChatRoom room = new ActiveChatRoom();
                            room.roomId = roomId;
                            room.partnerUid = partnerUid;
                            room.partnerName = userDisplayNames.containsKey(partnerUid)
                                    ? userDisplayNames.get(partnerUid)
                                    : "Pengguna";
                            room.lastMessage = lastMsg;
                            room.lastTimestamp = (lastTs != null) ? lastTs : 0L;
                            room.unreadCount = unread;
                            activeRooms.add(room);
                        }

                        Collections.sort(activeRooms, (a, b) -> Long.compare(b.lastTimestamp, a.lastTimestamp));

                        chatContainer.removeAllViews();
                        if (activeRooms.isEmpty()) {
                            TextView emptyView = new TextView(ChatListActivity.this);
                            emptyView.setText("Belum ada percakapan.\nMulai chat dari halaman detail rumah sakit atau daftar pendonor.");
                            emptyView.setPadding(32, 64, 32, 64);
                            emptyView.setTextColor(0xFF888888);
                            emptyView.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
                            chatContainer.addView(emptyView);
                        } else {
                            for (ActiveChatRoom room : activeRooms) {
                                addChatItemView(room);
                            }
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {}
                });
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(ChatListActivity.this, "Gagal memuat obrolan", Toast.LENGTH_SHORT).show();
            }
        };
        chatsRef.addValueEventListener(chatsListener);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (chatsRef != null && chatsListener != null) {
            chatsRef.removeEventListener(chatsListener);
        }
    }

    private void addChatItemView(ActiveChatRoom room) {
        View view = LayoutInflater.from(this).inflate(R.layout.item_chat, chatContainer, false);

        TextView tvName = view.findViewById(R.id.tv_chat_name);
        TextView tvMessage = view.findViewById(R.id.tv_chat_message);
        TextView tvTime = view.findViewById(R.id.tv_chat_time);
        TextView tvUnreadBadge = view.findViewById(R.id.tv_unread_badge);

        tvName.setText(room.partnerName);
        tvMessage.setText(room.lastMessage);
        tvTime.setText(room.lastTimestamp > 0 ? DateFormat.format("HH:mm", room.lastTimestamp) : "");

        if (room.unreadCount > 0) {
            tvUnreadBadge.setVisibility(View.VISIBLE);
            tvUnreadBadge.setText(room.unreadCount > 99 ? "99+" : String.valueOf(room.unreadCount));
            tvTime.setTextColor(0xFF25D366);
            tvMessage.setTextColor(0xFF111B21);
        } else {
            tvUnreadBadge.setVisibility(View.GONE);
            tvTime.setTextColor(0xFF667781);
            tvMessage.setTextColor(0xFF667781);
        }

        view.setOnClickListener(v -> {
            Intent intent = new Intent(ChatListActivity.this, ChatRoomActivity.class);
            intent.putExtra("ROOM_ID", room.roomId);
            intent.putExtra("HOSPITAL_NAME", room.partnerName);
            intent.putExtra("PARTNER_UID", room.partnerUid);
            intent.putExtra("CURRENT_USER_ID", currentUserId);
            intent.putExtra("CURRENT_USER_NAME", currentUserName);
            startActivity(intent);
            overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
        });

        chatContainer.addView(view);
    }

    private void setupBottomNavigation(BottomNavigationView bottomNav, String role) {
        bottomNav.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_home) {
                Class<?> homeCls = "HOSPITAL".equals(role) ? HospitalHomeActivity.class : MainActivity.class;
                Intent intent = new Intent(ChatListActivity.this, homeCls);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(intent);
                finish();
                overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
                return true;
            } else if (itemId == R.id.nav_map) {
                if ("HOSPITAL".equals(role)) {
                    startActivity(new Intent(ChatListActivity.this, HospitalActivity.class));
                } else {
                    startActivity(new Intent(ChatListActivity.this, DonorMapActivity.class));
                }
                finish();
                overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
                return true;
            } else if (itemId == R.id.nav_chat) {
                return true;
            } else if (itemId == R.id.nav_profile) {
                startActivity(new Intent(ChatListActivity.this, ProfileActivity.class));
                finish();
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                return true;
            }
            return false;
        });
    }
}