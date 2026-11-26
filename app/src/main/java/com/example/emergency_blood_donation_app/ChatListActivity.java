package com.example.emergency_blood_donation_app;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.bottomnavigation.BottomNavigationView;

public class ChatListActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat_list);

        LinearLayout chatContainer = findViewById(R.id.chat_list_container);

        // Simulasi 2 data obrolan
        addChatItem(chatContainer, "RS Siloam Cikarang", "Halo, kapan Anda bisa datang untuk donor rutin?", "10:30");
        addChatItem(chatContainer, "PMI Bekasi", "Terima kasih sudah mendonor minggu lalu!", "Kemarin");

        // Setup Bottom Navigation
        BottomNavigationView bottomNav = findViewById(R.id.bottom_navigation_chat);
        bottomNav.setSelectedItemId(R.id.nav_chat); // Set indikator ke menu Pesan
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
                return true; // Sudah di halaman ini
            } else if (itemId == R.id.nav_profile) {
                startActivity(new Intent(ChatListActivity.this, ProfileActivity.class));
                finish(); // (Khusus di MainActivity, jangan pakai finish() jika tidak perlu)
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                return true;
            }
            return false;
        });

        // Animasi saat tombol back ditekan
        getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                finish();
                overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
            }
        });
    }

    private void addChatItem(LinearLayout container, String name, String message, String time) {
        View view = LayoutInflater.from(this).inflate(R.layout.item_chat, container, false);

        android.widget.TextView tvName = view.findViewById(R.id.tv_chat_name);
        android.widget.TextView tvMessage = view.findViewById(R.id.tv_chat_message);
        android.widget.TextView tvTime = view.findViewById(R.id.tv_chat_time);

        tvName.setText(name);
        tvMessage.setText(message);
        tvTime.setText(time);

        // Aksi saat item chat diklik (Nanti akan masuk ke ruang chat)
        // Aksi saat item chat diklik
        view.setOnClickListener(v -> {
            android.content.Intent intent = new android.content.Intent(ChatListActivity.this, ChatRoomActivity.class);
            intent.putExtra("HOSPITAL_NAME", name);
            startActivity(intent);
            overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
        });

        container.addView(view);
    }
}