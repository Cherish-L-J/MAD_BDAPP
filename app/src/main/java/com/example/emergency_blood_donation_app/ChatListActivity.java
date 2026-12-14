package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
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
    private Button btnAdminNewChat;
    private View btnCustomerService;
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

    private static class UserDirectoryItem {
        String uid;
        String displayLabel;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat_list);

        chatContainer = findViewById(R.id.chat_list_container);
        btnAdminNewChat = findViewById(R.id.btn_admin_new_chat);
        btnCustomerService = findViewById(R.id.btn_customer_service);
        dbRef = FirebaseDatabase.getInstance(DB_URL).getReference();

        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            if (GuestModeManager.isGuestMode(this)) {
                GuestModeManager.requireAuthOrWarn(this, "membuka menu obrolan");
            } else {
                startActivity(new Intent(this, LoginActivity.class));
            }
            finish();
            return;
        }
        currentUserId = currentUser.getUid();

        BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation_chat);
        bottomNav.setSelectedItemId(R.id.nav_chat);

        btnAdminNewChat.setOnClickListener(v -> openAllUsersPickerDialog());

        dbRef.child("Users").child(currentUserId).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                String role = snapshot.child("role").getValue(String.class);
                currentUserRole = (role != null) ? role : "DONOR";
                currentUserName = extractUserName(snapshot, currentUserRole);

                if ("ADMIN".equalsIgnoreCase(currentUserRole)) {
                    btnAdminNewChat.setVisibility(View.VISIBLE);
                }

                CustomerServiceHelper.bind(btnCustomerService, ChatListActivity.this,
                        currentUserRole, currentUserId, currentUserName);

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

    private void openAllUsersPickerDialog() {
        dbRef.child("Users").addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (isFinishing() || isDestroyed()) return;

                List<UserDirectoryItem> allUsers = new ArrayList<>();
                for (DataSnapshot uSnap : snapshot.getChildren()) {
                    String uid = uSnap.getKey();
                    if (uid == null || uid.equals(currentUserId)) continue;
                    String role = uSnap.child("role").getValue(String.class);
                    if ("ADMIN".equalsIgnoreCase(role)) continue;

                    String baseName = extractUserName(uSnap, role);
                    String blood = uSnap.child("bloodType").getValue(String.class);
                    String city = uSnap.child("addressCity").getValue(String.class);

                    UserDirectoryItem item = new UserDirectoryItem();
                    item.uid = uid;
                    if ("HOSPITAL".equalsIgnoreCase(role)) {
                        item.displayLabel = "[RS] " + baseName + (city != null && !city.isEmpty() ? " • " + city : "");
                    } else {
                        item.displayLabel = "[Pendonor] " + baseName + (blood != null && !blood.isEmpty() ? " (" + blood + ")" : "");
                    }
                    allUsers.add(item);
                }

                if (allUsers.isEmpty()) {
                    Toast.makeText(ChatListActivity.this, "Belum ada user terdaftar.", Toast.LENGTH_SHORT).show();
                    return;
                }

                LinearLayout dialogRoot = new LinearLayout(ChatListActivity.this);
                dialogRoot.setOrientation(LinearLayout.VERTICAL);
                dialogRoot.setPadding(36, 24, 36, 16);

                EditText etSearch = new EditText(ChatListActivity.this);
                etSearch.setHint("Cari nama RS atau Pendonor...");
                dialogRoot.addView(etSearch);

                ListView listView = new ListView(ChatListActivity.this);
                List<UserDirectoryItem> filtered = new ArrayList<>(allUsers);
                List<String> labels = new ArrayList<>();
                for (UserDirectoryItem u : filtered) labels.add(u.displayLabel);

                ArrayAdapter<String> adapter = new ArrayAdapter<>(
                        ChatListActivity.this, android.R.layout.simple_list_item_1, labels);
                listView.setAdapter(adapter);
                dialogRoot.addView(listView);

                AlertDialog dialog = new AlertDialog.Builder(ChatListActivity.this)
                        .setTitle("Pilih Pengguna untuk Chat")
                        .setView(dialogRoot)
                        .setNegativeButton("Tutup", null)
                        .create();

                etSearch.addTextChangedListener(new TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                    @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                        String q = s.toString().toLowerCase().trim();
                        filtered.clear();
                        labels.clear();
                        for (UserDirectoryItem u : allUsers) {
                            if (u.displayLabel.toLowerCase().contains(q)) {
                                filtered.add(u);
                                labels.add(u.displayLabel);
                            }
                        }
                        adapter.notifyDataSetChanged();
                    }
                    @Override public void afterTextChanged(Editable s) {}
                });

                listView.setOnItemClickListener((parent, view, position, id) -> {
                    UserDirectoryItem chosen = filtered.get(position);
                    dialog.dismiss();

                    String roomId = (currentUserId.compareTo(chosen.uid) < 0)
                            ? (currentUserId + "_" + chosen.uid)
                            : (chosen.uid + "_" + currentUserId);

                    Intent intent = new Intent(ChatListActivity.this, ChatRoomActivity.class);
                    intent.putExtra("ROOM_ID", roomId);
                    intent.putExtra("HOSPITAL_NAME", chosen.displayLabel);
                    intent.putExtra("PARTNER_UID", chosen.uid);
                    intent.putExtra("CURRENT_USER_ID", currentUserId);
                    intent.putExtra("CURRENT_USER_NAME", currentUserName);
                    startActivity(intent);
                    overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                });

                dialog.show();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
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
                name = "HOSPITAL".equals(role) ? "Rumah Sakit" : ("ADMIN".equals(role) ? "Admin" : "Pendonor");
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
                            String title = (!isHospital && !"ADMIN".equals(role) && bloodType != null && !bloodType.isEmpty())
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
                            emptyView.setText("ADMIN".equalsIgnoreCase(currentUserRole)
                                    ? "Belum ada percakapan.\nTekan tombol '+ Mulai Chat' di kanan atas untuk menghubungi RS atau Pendonor."
                                    : "Belum ada percakapan.\nMulai chat dari halaman detail rumah sakit atau daftar pendonor.");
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

        // Hanya ADMIN yang boleh mengakhiri & menghapus sesi chat.
        if ("ADMIN".equalsIgnoreCase(currentUserRole)) {
            view.setOnLongClickListener(v -> {
                showEndChatDialog(room);
                return true;
            });
        }

        chatContainer.addView(view);
    }

    private void showEndChatDialog(ActiveChatRoom room) {
        new AlertDialog.Builder(this)
                .setTitle("Akhiri & Hapus Sesi Chat")
                .setMessage("Sesi chat dengan " + room.partnerName
                        + " akan diakhiri dan seluruh pesan di dalamnya dihapus permanen untuk kedua pihak.")
                .setPositiveButton("Akhiri & Hapus", (dialog, which) -> deleteChatRoom(room))
                .setNegativeButton("Batal", null)
                .show();
    }

    private void deleteChatRoom(ActiveChatRoom room) {
        dbRef.child("chats").child(room.roomId).removeValue()
                .addOnSuccessListener(aVoid -> Toast.makeText(ChatListActivity.this,
                        "Sesi chat dengan " + room.partnerName + " berhasil diakhiri.",
                        Toast.LENGTH_SHORT).show())
                .addOnFailureListener(e -> Toast.makeText(ChatListActivity.this,
                        "Gagal mengakhiri sesi: " + e.getMessage(), Toast.LENGTH_SHORT).show());
    }

    private void setupBottomNavigation(BottomNavigationView bottomNav, String role) {
        bottomNav.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.nav_home) {
                Class<?> homeCls = "ADMIN".equalsIgnoreCase(role)
                        ? AdminHomeActivity.class
                        : ("HOSPITAL".equalsIgnoreCase(role) ? HospitalHomeActivity.class : MainActivity.class);
                Intent intent = new Intent(ChatListActivity.this, homeCls);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(intent);
                finish();
                overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
                return true;
            } else if (itemId == R.id.nav_map) {
                Class<?> mapCls = "ADMIN".equalsIgnoreCase(role)
                        ? AdminMapActivity.class
                        : ("HOSPITAL".equalsIgnoreCase(role) ? HospitalActivity.class : DonorMapActivity.class);
                startActivity(new Intent(ChatListActivity.this, mapCls));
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