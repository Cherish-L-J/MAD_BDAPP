package com.example.emergency_blood_donation_app;

import com.google.firebase.database.DataSnapshot;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class DonorEligibilityHelper {

    public static class EligibilityResult {
        public final boolean isEligible;
        public final String badgeText;
        public final String detailReason;

        public EligibilityResult(boolean isEligible, String badgeText, String detailReason) {
            this.isEligible = isEligible;
            this.badgeText = badgeText;
            this.detailReason = detailReason;
        }
    }

    /**
     * Mengevaluasi kelayakan donor berdasarkan 7 kriteria medis & operasional:
     * 1. Penangguhan 24 jam pasca-pemeriksaan offline RS (offlineDeferralUntil)
     * 2. Jeda minimal 2 bulan kalender sejak donor terakhir (lastDonationDate)
     * 3. Berat badan minimal 45 kg
     * 4. Tinggi badan minimal 145 cm & IMT minimal 17.0 kg/m²
     * 5. Rentang usia 17 - 60 tahun (jika tersedia di profil)
     * 6. Maksimal 5x donor dalam 365 hari terakhir (dari donorHistory)
     * 7. Status verifikasi akun (jika eksplisit false)
     */
    public static EligibilityResult evaluate(DataSnapshot rootSnap, String uid) {
        if (rootSnap == null || uid == null || uid.isEmpty()) {
            return new EligibilityResult(true, "Layak donor", "Memenuhi kriteria donor darah.");
        }

        DataSnapshot userSnap = rootSnap.child("Users").child(uid);

        // 1. Cek penangguhan dinamis akibat tidak lolos checkup RS (ineligibleUntil / offlineDeferralUntil)
        Long ineligibleUntil = userSnap.child("ineligibleUntil").getValue(Long.class);
        if (ineligibleUntil == null) {
            ineligibleUntil = userSnap.child("offlineDeferralUntil").getValue(Long.class);
        }
        if (ineligibleUntil != null && ineligibleUntil > System.currentTimeMillis()) {
            String untilStr = new SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
                    .format(new Date(ineligibleUntil));
            String rawReason = userSnap.child("ineligibleReason").getValue(String.class);
            if (rawReason == null || rawReason.isEmpty()) {
                rawReason = userSnap.child("offlineDeferralReason").getValue(String.class);
            }
            String durationText = userSnap.child("ineligibleDurationText").getValue(String.class);
            String durationInfo = (durationText != null && !durationText.isEmpty()) ? " (" + durationText + ")" : "";
            String reasonDetail = (rawReason != null && !rawReason.isEmpty())
                    ? rawReason + durationInfo + ". Otomatis kembali layak pada " + untilStr + "."
            : "Belum memenuhi syarat pemeriksaan fisik RS" + durationInfo + ". Otomatis kembali layak pada " + untilStr + ".";
            return new EligibilityResult(false, "Tidak Layak Donor", reasonDetail);
        }

        // 2. Cek jeda minimal 2 bulan kalender sejak donor terakhir
        String lastDonStr = userSnap.child("lastDonationDate").getValue(String.class);
        Date lastDonDate = parseFlexibleDate(lastDonStr);
        if (lastDonDate != null) {
            Calendar minNextCal = Calendar.getInstance();
            minNextCal.setTime(lastDonDate);
            minNextCal.add(Calendar.MONTH, 2);
            // Baru layak keesokan harinya setelah genap 2 bulan (misal 7 Des -> baru layak 8 Feb)
            minNextCal.add(Calendar.DAY_OF_MONTH, 1);
            resetToStartOfDay(minNextCal);

            Calendar todayCal = Calendar.getInstance();
            resetToStartOfDay(todayCal);

            if (todayCal.before(minNextCal)) {
                String nextDateStr = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
                        .format(minNextCal.getTime());
                return new EligibilityResult(
                        false,
                        "Tidak layak",
                        "Jeda minimal 2 bulan sejak donor terakhir (" + lastDonStr + ") belum terpenuhi. Baru layak donor mulai " + nextDateStr + "."
                );
            }
        }

        // 3. Cek Berat Badan minimal 45 kg
        double weightKg = parseNumeric(userSnap.child("weight").getValue());
        if (weightKg > 0 && weightKg < 45.0) {
            return new EligibilityResult(
                    false,
                    "Tidak layak",
                    "Berat badan Anda (" + formatNumber(weightKg) + " kg) di bawah batas minimal donor darah (45 kg)."
            );
        }

        // 4. Cek Tinggi Badan minimal 145 cm & IMT minimal 17.0
        double heightCm = parseNumeric(userSnap.child("height").getValue());
        if (heightCm > 0 && heightCm < 145.0) {
            return new EligibilityResult(
                    false,
                    "Tidak layak",
                    "Tinggi badan Anda (" + formatNumber(heightCm) + " cm) di bawah batas minimal donor darah (145 cm)."
            );
        }
        if (weightKg > 0 && heightCm >= 145.0) {
            double heightM = heightCm / 100.0;
            double bmi = weightKg / (heightM * heightM);
            if (bmi < 17.0) {
                return new EligibilityResult(
                        false,
                        "Tidak layak",
                        String.format(Locale.getDefault(),
                                "Indeks Massa Tubuh (IMT %.1f) terlalu rendah untuk keamanan volume pengambilan darah.", bmi)
                );
            }
        }

        // 5. Cek Usia Donor (17 - 60 tahun jika field age/birthDate tersedia)
        int age = extractAge(userSnap);
        if (age > 0 && (age < 17 || age > 60)) {
            return new EligibilityResult(
                    false,
                    "Tidak layak",
                    "Usia pendonor (" + age + " tahun) berada di luar rentang syarat medis (17–60 tahun)."
            );
        }

        // 6. Cek Maksimal 5x donor dalam 365 hari terakhir
        DataSnapshot historySnap = rootSnap.child("donorHistory").child(uid);
        if (historySnap.exists()) {
            long oneYearAgo = System.currentTimeMillis() - (365L * 24L * 60L * 60L * 1000L);
            int countLastYear = 0;
            for (DataSnapshot item : historySnap.getChildren()) {
                Long ts = item.child("timestamp").getValue(Long.class);
                if (ts != null && ts >= oneYearAgo) {
                    countLastYear++;
                }
            }
            if (countLastYear >= 5) {
                return new EligibilityResult(
                        false,
                        "Tidak layak",
                        "Anda telah mencapai batas maksimal 5 kali donor darah dalam 12 bulan terakhir."
                );
            }
        }

        // 7. Cek status verifikasi akun jika secara eksplisit ditolak/false
        String isVerified = userSnap.child("isVerified").getValue(String.class);
        if ("false".equalsIgnoreCase(isVerified)) {
            return new EligibilityResult(
                    false,
                    "Tidak layak",
                    "Akun pendonor Anda belum terverifikasi."
            );
        }

        return new EligibilityResult(true, "Layak donor", "Memenuhi seluruh kriteria donor darah.");
    }

    private static void resetToStartOfDay(Calendar cal) {
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
    }

    private static Date parseFlexibleDate(String raw) {
        if (raw == null) return null;
        String clean = raw.trim();
        if (clean.isEmpty() || "-".equals(clean) || clean.equalsIgnoreCase("Belum pernah donor")) {
            return null;
        }
        String[] patterns = {
                "dd MMM yyyy",
                "dd MMMM yyyy",
                "d MMM yyyy",
                "d MMMM yyyy",
                "yyyy-MM-dd",
                "dd/MM/yyyy",
                "dd-MM-yyyy"
        };
        Locale[] locales = {Locale.US, new Locale("id", "ID"), Locale.getDefault()};
        for (Locale loc : locales) {
            for (String pattern : patterns) {
                try {
                    SimpleDateFormat sdf = new SimpleDateFormat(pattern, loc);
                    sdf.setLenient(false);
                    return sdf.parse(clean);
                } catch (ParseException ignored) {}
            }
        }
        return null;
    }

    private static double parseNumeric(Object val) {
        if (val == null) return -1;
        if (val instanceof Number) return ((Number) val).doubleValue();
        try {
            String s = val.toString().replaceAll("[^0-9.,]", "").replace(",", ".");
            if (s.isEmpty()) return -1;
            return Double.parseDouble(s);
        } catch (Exception e) {
            return -1;
        }
    }

    private static int extractAge(DataSnapshot userSnap) {
        double rawAge = parseNumeric(userSnap.child("age").getValue());
        if (rawAge > 0) return (int) Math.round(rawAge);

        String dobStr = userSnap.child("birthDate").getValue(String.class);
        if (dobStr == null) dobStr = userSnap.child("dob").getValue(String.class);
        Date dob = parseFlexibleDate(dobStr);
        if (dob != null) {
            Calendar birthCal = Calendar.getInstance();
            birthCal.setTime(dob);
            Calendar nowCal = Calendar.getInstance();
            int age = nowCal.get(Calendar.YEAR) - birthCal.get(Calendar.YEAR);
            if (nowCal.get(Calendar.DAY_OF_YEAR) < birthCal.get(Calendar.DAY_OF_YEAR)) {
                age--;
            }
            return age;
        }
        return -1;
    }

    private static String formatNumber(double d) {
        return (d == Math.floor(d)) ? String.valueOf((long) d) : String.format(Locale.getDefault(), "%.1f", d);
    }
}