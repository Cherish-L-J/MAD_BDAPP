package com.example.emergency_blood_donation_app;

import android.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * AES-128 CBC encryption helper untuk pesan chat.
 *
 * Key dan IV di-derive dari roomId agar setiap room punya enkripsi yang berbeda,
 * tanpa menyimpan secret di Firebase.
 *
 * Skema:
 *   - Algorithm : AES/CBC/PKCS5Padding
 *   - Key       : 16 byte pertama dari SHA-256(roomId + APP_SECRET)
 *   - IV        : 16 byte berikutnya (byte 16–31) dari hash yang sama
 */
public final class ChatCrypto {

    // Rahasia statis yang dicampur ke key derivation.
    // Ganti nilai ini jika ingin rotasi key di masa mendatang.
    private static final String APP_SECRET = "BDApp_S3cur3_K3y!";

    private ChatCrypto() {}

    // -------------------------------------------------------------------------
    // Public API
    // -------------------------------------------------------------------------

    /**
     * Enkripsi plain-text, hasilkan Base64 string untuk disimpan ke Firebase.
     * Kembalikan teks asli jika enkripsi gagal (graceful degradation).
     */
    public static String encrypt(String plainText, String roomId) {
        if (plainText == null || plainText.isEmpty()) return plainText;
        try {
            byte[] keyAndIv = deriveKeyAndIv(roomId);
            SecretKeySpec keySpec = new SecretKeySpec(keyAndIv, 0, 16, "AES");
            IvParameterSpec ivSpec = new IvParameterSpec(keyAndIv, 16, 16);

            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, ivSpec);
            byte[] encrypted = cipher.doFinal(plainText.getBytes("UTF-8"));
            return Base64.encodeToString(encrypted, Base64.NO_WRAP);
        } catch (Exception e) {
            return plainText; // graceful fallback
        }
    }

    /**
     * Dekripsi Base64 cipher-text. Kembalikan teks asli (atau nilai apa adanya)
     * jika dekripsi gagal — agar pesan lama yang belum terenkripsi tetap terbaca.
     */
    public static String decrypt(String cipherText, String roomId) {
        if (cipherText == null || cipherText.isEmpty()) return cipherText;
        try {
            byte[] keyAndIv = deriveKeyAndIv(roomId);
            SecretKeySpec keySpec = new SecretKeySpec(keyAndIv, 0, 16, "AES");
            IvParameterSpec ivSpec = new IvParameterSpec(keyAndIv, 16, 16);

            Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            cipher.init(Cipher.DECRYPT_MODE, keySpec, ivSpec);
            byte[] decoded = Base64.decode(cipherText, Base64.NO_WRAP);
            byte[] decrypted = cipher.doFinal(decoded);
            return new String(decrypted, "UTF-8");
        } catch (Exception e) {
            // Pesan mungkin belum terenkripsi (data lama) — tampilkan apa adanya
            return cipherText;
        }
    }

    // -------------------------------------------------------------------------
    // Internal
    // -------------------------------------------------------------------------

    /** SHA-256(roomId + APP_SECRET) → 32 byte; byte 0–15 = key, byte 16–31 = IV. */
    private static byte[] deriveKeyAndIv(String roomId) throws Exception {
        String seed = (roomId != null ? roomId : "") + APP_SECRET;
        java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
        return md.digest(seed.getBytes("UTF-8")); // selalu 32 byte
    }
}
