package com.example.emergency_blood_donation_app;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import androidx.appcompat.app.AlertDialog;

public class GuestModeManager {
    private static final String PREF_NAME = "GuestPrefs";
    private static final String KEY_IS_GUEST = "is_guest";
    private static Boolean guestMode = null;

    public static void setGuestMode(Context context, boolean isGuest) {
        guestMode = isGuest;
        if (context != null) {
            SharedPreferences sp = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
            sp.edit().putBoolean(KEY_IS_GUEST, isGuest).apply();
        }
    }

    public static void setGuestMode(boolean isGuest) {
        guestMode = isGuest;
    }

    public static boolean isGuestMode(Context context) {
        if (guestMode != null) {
            return guestMode;
        }
        if (context != null) {
            SharedPreferences sp = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
            guestMode = sp.getBoolean(KEY_IS_GUEST, false);
            return guestMode;
        }
        return false;
    }

    public static boolean isGuestMode() {
        return guestMode != null && guestMode;
    }

    public static void clearGuestMode(Context context) {
        setGuestMode(context, false);
    }

    public static boolean requireAuthOrWarn(Context context, String actionDescription) {
        if (!isGuestMode(context)) return true;

        new AlertDialog.Builder(context)
                .setTitle("Akses Terbatas (Mode Tamu)")
                .setMessage("Anda berada dalam Mode Tamu (Lihat Saja) untuk " + actionDescription + ".\n\nSilakan Login atau Registrasi untuk melanjutkan.")
                .setPositiveButton("Login / Daftar", (d, w) -> {
                    clearGuestMode(context);
                    Intent intent = new Intent(context, LoginActivity.class);
                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    context.startActivity(intent);
                })
                .setNegativeButton("Tutup", null)
                .show();
        return false;
    }
}
