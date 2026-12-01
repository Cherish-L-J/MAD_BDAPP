package com.example.emergency_blood_donation_app;

import android.app.Application;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;

/**
 * Application class — membaca preferensi dark mode saat app pertama kali dibuka
 * sehingga mode langsung diterapkan sebelum Activity manapun ditampilkan.
 */
public class App extends Application {

    public static final String PREFS_NAME = "app_prefs";
    public static final String KEY_DARK_MODE = "dark_mode";

    /**
     * User-Agent untuk tile OpenStreetMap.
     * Server OSM memblokir (HTTP 403 "Access blocked") aplikasi yang memakai UA default
     * osmdroid / Dalvik atau UA tanpa identitas. Format yang benar: nama-app/versi (kontak).
     */
    public static final String OSM_USER_AGENT =
            "MAD_BDAPP/1.0 (Emergency Blood Donation App; Android)";

    @Override
    public void onCreate() {
        super.onCreate();

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        boolean isDark = prefs.getBoolean(KEY_DARK_MODE, false);

        AppCompatDelegate.setDefaultNightMode(
            isDark
                ? AppCompatDelegate.MODE_NIGHT_YES
                : AppCompatDelegate.MODE_NIGHT_NO
        );
    }
}
