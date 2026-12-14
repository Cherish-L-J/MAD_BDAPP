package com.example.emergency_blood_donation_app;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

/**
 * Helper untuk tombol Customer Service (CS) yang menghubungkan pendonor / rumah sakit
 * dengan akun Admin melalui ruang chat 1-on-1 yang sama seperti skema web app.
 */
public final class CustomerServiceHelper {

    public static final String DB_URL = "https://blooddonorsss-default-rtdb.asia-southeast1.firebasedatabase.app";
    public static final String ADMIN_EMAIL = "admin@blooddonor.id";

    /** Pesan pembuka otomatis dari Admin ketika sesi CS pertama kali dibuka. */
    public static final String CS_GREETING =
            "Terima kasih telah menghubungi Customer Service. Jika ada saran, masukan, atau kendala darurat, silakan sampaikan di sini.";

    public static final String EXTRA_IS_CS_CHAT = "IS_CS_CHAT";
    public static final String EXTRA_ADMIN_UID = "ADMIN_UID";

    private CustomerServiceHelper() {}

    /**
     * Atur visibilitas + aksi tombol CS. Hanya tampil untuk DONOR / HOSPITAL yang
     * benar-benar login (bukan admin, tamu, atau mode demo tanpa sesi Firebase).
     */
    public static void bind(View csButton, Activity activity, String role,
                            String currentUserId, String currentUserName) {
        if (csButton == null) return;

        boolean canUse = ("DONOR".equalsIgnoreCase(role) || "HOSPITAL".equalsIgnoreCase(role))
                && currentUserId != null && !currentUserId.trim().isEmpty()
                && !DemoSessionManager.isDemoMode()
                && FirebaseAuth.getInstance().getCurrentUser() != null;

        if (!canUse) {
            csButton.setVisibility(View.GONE);
            csButton.setOnClickListener(null);
            return;
        }

        csButton.setVisibility(View.VISIBLE);
        csButton.setOnClickListener(v -> openCustomerServiceChat(activity, currentUserId, currentUserName));
    }

    /** Sembunyikan tombol CS tanpa mengubah listener. */
    public static void hide(View csButton) {
        if (csButton != null) csButton.setVisibility(View.GONE);
    }

    /**
     * Cari akun Admin (role ADMIN atau email admin@blooddonor.id), buat / buka room
     * 1-on-1 yang deterministik (UID terurut), lalu buka layar percakapan.
     */
    public static void openCustomerServiceChat(Activity activity,
                                               String currentUserId,
                                               String currentUserName) {
        if (activity == null || currentUserId == null || currentUserId.trim().isEmpty()) return;

        DatabaseReference root = FirebaseDatabase.getInstance(DB_URL).getReference();
        root.child("Users").addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (activity.isFinishing() || activity.isDestroyed()) return;

                String foundAdminUid = null;
                String foundAdminName = null;

                for (DataSnapshot userSnap : snapshot.getChildren()) {
                    String uid = userSnap.getKey();
                    if (uid == null || uid.equals(currentUserId)) continue;

                    String role = userSnap.child("role").getValue(String.class);
                    String email = userSnap.child("email").getValue(String.class);

                    boolean isAdmin = "ADMIN".equalsIgnoreCase(role)
                            || (email != null && ADMIN_EMAIL.equalsIgnoreCase(email.trim()));

                    if (isAdmin) {
                        foundAdminUid = uid;
                        foundAdminName = extractDisplayName(userSnap);
                        break;
                    }
                }

                if (foundAdminUid == null) {
                    Toast.makeText(activity, "Akun Admin Customer Service tidak ditemukan.",
                            Toast.LENGTH_LONG).show();
                    return;
                }

                final String adminUid = foundAdminUid;
                final String adminName = (foundAdminName != null && !foundAdminName.trim().isEmpty())
                        ? foundAdminName : "Admin";

                // Room id selalu urut berdasarkan UID agar kedua pihak memakai room yang sama.
                String roomId = (currentUserId.compareTo(adminUid) < 0)
                        ? currentUserId + "_" + adminUid
                        : adminUid + "_" + currentUserId;

                Intent intent = new Intent(activity, ChatRoomActivity.class);
                intent.putExtra("ROOM_ID", roomId);
                intent.putExtra("HOSPITAL_NAME", "Customer Service");
                intent.putExtra("PARTNER_UID", adminUid);
                intent.putExtra("PARTNER_NAME", adminName);
                intent.putExtra("CURRENT_USER_ID", currentUserId);
                intent.putExtra("CURRENT_USER_NAME", currentUserName);
                intent.putExtra(EXTRA_IS_CS_CHAT, true);
                intent.putExtra(EXTRA_ADMIN_UID, adminUid);

                activity.startActivity(intent);
                activity.overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(activity, "Gagal menghubungi Customer Service: " + error.getMessage(),
                        Toast.LENGTH_SHORT).show();
            }
        });
    }

    private static String extractDisplayName(DataSnapshot userSnap) {
        String name = userSnap.child("name").getValue(String.class);
        if (name == null || name.trim().isEmpty()) {
            name = userSnap.child("fullName").getValue(String.class);
        }
        if (name == null || name.trim().isEmpty()) {
            name = userSnap.child("hospitalName").getValue(String.class);
        }
        if (name == null || name.trim().isEmpty()) {
            String email = userSnap.child("email").getValue(String.class);
            if (email != null && email.contains("@")) {
                name = email.substring(0, email.indexOf('@'));
            }
        }
        return (name != null && !name.trim().isEmpty()) ? name : "Admin";
    }
}
