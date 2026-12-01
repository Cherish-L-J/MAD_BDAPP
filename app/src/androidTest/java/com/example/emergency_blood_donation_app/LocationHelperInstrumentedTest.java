package com.example.emergency_blood_donation_app;

import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Uji lokasi nyata di perangkat/emulator.
 *
 * Jalankan dengan:
 *   adb shell pm grant com.example.emergency_blood_donation_app android.permission.ACCESS_FINE_LOCATION
 *   adb emu geo fix <lng> <lat>
 *   gradlew :app:connectedDebugAndroidTest
 *
 * Log hasil: adb logcat -s GPS-TEST
 */
@RunWith(AndroidJUnit4.class)
public class LocationHelperInstrumentedTest {

    private static final String TAG = "GPS-TEST";

    @Test
    public void diagnostikProvider() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        android.location.LocationManager lm =
                (android.location.LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        assertTrue(lm != null);
        Log.d(TAG, "providers=" + lm.getAllProviders());
        for (String p : lm.getAllProviders()) {
            String info;
            try {
                info = "enabled=" + lm.isProviderEnabled(p) + " last=" + lm.getLastKnownLocation(p);
            } catch (Exception e) {
                info = "error=" + e;
            }
            Log.d(TAG, "provider " + p + ": " + info);
        }
        Log.d(TAG, "lokasiSistemAktif=" + LocationHelper.isLocationEnabled(context)
                + " appOpsMockDiizinkan=" + LocationHelper.hasPermission(context));
    }

    @Test
    public void resolve_kembalikanKoordinatDalamBatasWaktu() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();

        assertTrue("Izin lokasi belum diberikan", LocationHelper.hasPermission(context));
        Log.d(TAG, "lokasiSistemAktif=" + LocationHelper.isLocationEnabled(context));

        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicReference<String> hasil = new AtomicReference<>("belum ada callback");

        InstrumentationRegistry.getInstrumentation().runOnMainSync(() ->
                LocationHelper.resolve(context, new LocationHelper.Callback() {
                    @Override
                    public void onLocation(double lat, double lng, String label) {
                        hasil.set("LAT=" + lat + " LNG=" + lng + " LABEL=" + label);
                        Log.d(TAG, hasil.get());
                        latch.countDown();
                    }

                    @Override
                    public void onUnavailable(String reason) {
                        hasil.set("UNAVAILABLE=" + reason);
                        Log.d(TAG, hasil.get());
                        latch.countDown();
                    }
                }));

        boolean selesai = latch.await(30, TimeUnit.SECONDS);
        assertTrue("Callback lokasi tidak pernah dipanggil dalam 30s (" + hasil.get() + ")", selesai);

        // Emulator/perangkat tanpa fix GPS aktif: lewati tes (bukan kegagalan kode).
        // Cek manual: adb emu geo fix <lng> <lat> lalu jalankan ulang.
        final String outcome = hasil.get();
        org.junit.Assume.assumeFalse(
                "Tidak ada fix GPS di perangkat ini (" + outcome + ") — tes dilewati",
                outcome.contains("NO_FIX") || outcome.contains("GPS_DISABLED"));

        assertTrue("Lokasi gagal: " + outcome, outcome.startsWith("LAT="));
    }
}
