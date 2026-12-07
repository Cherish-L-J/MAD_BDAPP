package com.example.emergency_blood_donation_app;

import android.graphics.Color;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public class BloodCompatibilityHelper {

    /**
     * Mengecek apakah pendonor dengan golongan [donorBlood] BOLEH mendonor ke pasien [recipientBlood].
     * Aturan medis transfusi sel darah merah (ABO & Rhesus):
     * - O-  -> dapat mendonor ke semua (A+, A-, B+, B-, AB+, AB-, O+, O-)
     * - O+  -> dapat mendonor ke semua Rhesus positif (A+, B+, AB+, O+)
     * - A-  -> dapat mendonor ke A-, A+, AB-, AB+
     * - A+  -> dapat mendonor ke A+, AB+
     * - B-  -> dapat mendonor ke B-, B+, AB-, AB+
     * - B+  -> dapat mendonor ke B+, AB+
     * - AB- -> dapat mendonor ke AB-, AB+
     * - AB+ -> hanya dapat mendonor ke AB+ (penerima universal)
     */
    public static boolean canDonateTo(String donorBlood, String recipientBlood) {
        if (donorBlood == null || recipientBlood == null) return false;
        String d = donorBlood.trim().toUpperCase();
        String r = recipientBlood.trim().toUpperCase();

        switch (r) {
            case "O-":
                return d.equals("O-");
            case "O+":
                return d.equals("O+") || d.equals("O-");
            case "A-":
                return d.equals("A-") || d.equals("O-");
            case "A+":
                return d.equals("A+") || d.equals("A-") || d.equals("O+") || d.equals("O-");
            case "B-":
                return d.equals("B-") || d.equals("O-");
            case "B+":
                return d.equals("B+") || d.equals("B-") || d.equals("O+") || d.equals("O-");
            case "AB-":
                return d.equals("AB-") || d.equals("A-") || d.equals("B-") || d.equals("O-");
            case "AB+":
                return d.equals("AB+") || d.equals("AB-") || d.equals("A+") || d.equals("A-")
                        || d.equals("B+") || d.equals("B-") || d.equals("O+") || d.equals("O-");
            default:
                return false;
        }
    }

    /** Mengecek apakah Rumah Sakit (yang butuh daftar [neededBloods]) membutuhkan darah dari [donorBlood] */
    public static boolean hospitalNeedsDonor(String donorBlood, Collection<String> neededBloods) {
        if (neededBloods == null || neededBloods.isEmpty()) return false;
        for (String needed : neededBloods) {
            if (canDonateTo(donorBlood, needed)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Membuat teks pop-up RS: "Butuh darah: A+ dan A-"
     * Golongan darah yang cocok dengan pendonor dicetak TEBAL (Bold) & merah terang,
     * sedangkan yang tidak cocok tetap normal.
     */
    public static SpannableStringBuilder formatHospitalNeededBloodText(String donorBlood, Collection<String> neededBloods) {
        SpannableStringBuilder ssb = new SpannableStringBuilder();
        ssb.append("Butuh darah: ");

        if (neededBloods == null || neededBloods.isEmpty()) {
            ssb.append("Semua Golongan");
            return ssb;
        }

        List<String> list = new ArrayList<>(neededBloods);
        for (int i = 0; i < list.size(); i++) {
            String bt = list.get(i);
            int start = ssb.length();
            ssb.append(bt);
            int end = ssb.length();

            if (canDonateTo(donorBlood, bt)) {
                // Cocok untuk didonorkan -> BOLD + merah tegas
                ssb.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ssb.setSpan(new ForegroundColorSpan(Color.parseColor("#C62828")), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else {
                // Tidak cocok -> huruf biasa (normal)
                ssb.setSpan(new StyleSpan(Typeface.NORMAL), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ssb.setSpan(new ForegroundColorSpan(Color.parseColor("#54656F")), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }

            if (i < list.size() - 2) {
                ssb.append(", ");
            } else if (i == list.size() - 2) {
                ssb.append(" dan ");
            }
        }
        return ssb;
    }
}