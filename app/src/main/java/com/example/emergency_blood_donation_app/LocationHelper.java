package com.example.emergency_blood_donation_app;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.tasks.CancellationTokenSource;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * LocationHelper — satu pintu untuk mendapatkan lokasi GPS yang benar-benar bekerja.
 *
 * Kenapa class ini ada:
 *  - getLastLocation() saja sering mengembalikan null (layanan lokasi baru dinyalakan,
 *    belum ada fix GPS, atau di emulator tanpa "set location"), sehingga UI stuck di
 *    "Lokasi tidak diketahui".
 *  - Kalau Google Play Services tidak ada / error, FusedLocationProviderClient tidak
 *    pernah menjawab → aplikasi seperti kehilangan GPS.
 *  - Geocoder sinkron diblok/di-deprecate sejak Android 13 sehingga nama kota gagal dimuat.
 *
 * Alur resolve():
 *  1. getCurrentLocation(HIGH_ACCURACY)  → minta fix GPS baru (dengan timeout).
 *  2. getLastLocation()                  → pakai fix terakhir yang masih ada.
 *  3. LocationManager (GPS / NETWORK / PASSIVE) → last known + satu kali update.
 *  4. Kalau semua gagal → callback onUnavailable(reason) yang bisa ditampilkan ke user.
 */
public final class LocationHelper {

    private static final String TAG = "LocationHelper";

    /** Batas waktu menunggu fix baru dari Play Services. */
    private static final long FUSED_TIMEOUT_MS = 8_000L;
    /** Batas waktu menunggu fix dari LocationManager (GPS butuh waktu lebih lama). */
    private static final long PROVIDER_TIMEOUT_MS = 20_000L;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService GEO_EXECUTOR = Executors.newSingleThreadExecutor();

    /** Provider yang dimintai update lokasi (passive tidak diminta, hanya dibaca last-known). */
    private static final String[] REQUEST_PROVIDERS = {
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER
    };

    /** Semua provider yang dibaca untuk last-known location. */
    private static final String[] ALL_PROVIDERS = {
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
    };

    /** Kode alasan dari {@link Callback#onUnavailable(String)}. */
    public static final String REASON_PERMISSION_DENIED = "PERMISSION_DENIED";
    public static final String REASON_GPS_DISABLED     = "GPS_DISABLED";
    public static final String REASON_NO_SERVICE       = "NO_LOCATION_SERVICE";
    public static final String REASON_NO_FIX           = "NO_FIX";

    /**
     * Umur maksimum sebuah last-known fix supaya masih boleh dipakai sebagai "posisi sekarang".
     * Lebih tua dari ini dianggap basi (mis. HP baru dinyalakan di kota lain) dan ditolak,
     * supaya aplikasi tidak menampilkan lokasi lama seolah-olah lokasi real-time.
     */
    public static final long MAX_FIX_AGE_MS = 120_000L; // 2 menit

    /** True kalau fix masih cukup baru untuk dianggap posisi saat ini. */
    public static boolean isFresh(@Nullable Location location) {
        if (location == null) return false;
        final long age = System.currentTimeMillis() - location.getTime();
        return age >= -30_000L && age <= MAX_FIX_AGE_MS; // toleransi clock -30s
    }

    /** Callback untuk pelacakan lokasi berkelanjutan (real-time). */
    public interface LiveListener {
        /**
         * @param lat        lintang
         * @param lng        bujur
         * @param label      nama daerah (bisa null kalau geocoder belum selesai)
         * @param timeMs     waktu fix (epoch ms)
         * @param accuracyM  akurasi dalam meter (0 kalau tidak dilaporkan)
         */
        void onLocation(double lat, double lng, @Nullable String label, long timeMs, float accuracyM);

        /** @param reason salah satu konstanta REASON_* */
        void onUnavailable(String reason);
    }

    /** Pegangan untuk menghentikan pelacakan real-time. */
    public interface LiveTracker {
        void stop();
        boolean isRunning();
    }

    public interface Callback {
        /**
         * @param lat   lintang
         * @param lng   bujur
         * @param label nama kota/daerah, atau null kalau geocoder tidak tersedia
         */
        void onLocation(double lat, double lng, @Nullable String label);

        /** @param reason salah satu konstanta REASON_* di class ini */
        void onUnavailable(String reason);
    }

    public interface LabelCallback {
        void onLabel(@Nullable String label);
    }

    private LocationHelper() { }

    // =====================================================================
    // Pemeriksaan izin & status
    // =====================================================================

    /** True kalau FINE atau COARSE location sudah diberikan (cukup salah satu). */
    public static boolean hasPermission(@NonNull Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                    == PackageManager.PERMISSION_GRANTED
            || ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
                    == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * True kalau lokasi PRESISI (FINE) diberikan.
     * Kalau hanya COARSE, posisi bisa meleset 1–3 km (berbasis BTS/WiFi) — di kota besar
     * itu bisa tampak seperti "kecamatan yang salah", jadi UI perlu meminta upgrade.
     */
    public static boolean hasFinePermission(@NonNull Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Penanda bahwa dialog izin pernah diminta (untuk membedakan "belum pernah" vs "ditolak permanen"). */
    private static final String PREF = "location_permission";
    private static final String KEY_ASKED = "asked";

    public static void markPermissionAsked(@NonNull Context context) {
        context.getApplicationContext()
               .getSharedPreferences(PREF, Context.MODE_PRIVATE)
               .edit().putBoolean(KEY_ASKED, true).apply();
    }

    public static boolean wasPermissionAsked(@NonNull Context context) {
        return context.getApplicationContext()
                      .getSharedPreferences(PREF, Context.MODE_PRIVATE)
                      .getBoolean(KEY_ASKED, false);
    }

    /**
     * True kalau izin DITOLAK PERMANEN: dialog sistem tidak akan muncul lagi,
     * jadi satu-satunya jalan adalah membuka pengaturan aplikasi.
     */
    public static boolean isPermanentlyDenied(@NonNull android.app.Activity activity) {
        if (hasPermission(activity)) return false;
        if (!wasPermissionAsked(activity)) return false; // belum pernah minta → masih bisa dialog
        return !androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(
                activity, Manifest.permission.ACCESS_FINE_LOCATION);
    }

    /** Intent ke halaman izin aplikasi ini di pengaturan sistem. */
    @NonNull
    public static Intent appSettingsIntent(@NonNull Context context) {
        return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.fromParts("package", context.getPackageName(), null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    /** True kalau saklar "Lokasi" di sistem sedang aktif. */
    public static boolean isLocationEnabled(@NonNull Context context) {
        LocationManager lm = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) return false;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                return lm.isLocationEnabled();
            }
            return lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
                || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        } catch (Exception e) {
            return false;
        }
    }

    /** Intent ke pengaturan lokasi sistem, supaya user bisa menyalakan GPS. */
    @NonNull
    public static Intent locationSettingsIntent(@NonNull Context context) {
        return new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS);
    }

    // =====================================================================
    // Entry point
    // =====================================================================

    /** Ambil lokasi sekali. Callback selalu dipanggil tepat satu kali di main thread. */
    public static void resolve(@NonNull Context context, @NonNull Callback callback) {
        Context app = context.getApplicationContext();
        if (!hasPermission(app)) {
            MAIN.post(() -> callback.onUnavailable(REASON_PERMISSION_DENIED));
            return;
        }
        new Resolver(app, callback).start();
    }

    /**
     * Lacak lokasi secara REAL-TIME: callback dipanggil setiap ada fix baru
     * (kira-kira tiap 2 detik saat bergerak) sampai {@link LiveTracker#stop()} dipanggil.
     *
     * Berbeda dengan {@link #resolve}, method ini tidak berhenti setelah satu fix,
     * sehingga titik "Lokasi Saya" di peta ikut bergerak bersama pengguna.
     */
    @NonNull
    public static LiveTracker watch(@NonNull Context context, @NonNull LiveListener listener) {
        Context app = context.getApplicationContext();
        if (!hasPermission(app)) {
            MAIN.post(() -> listener.onUnavailable(REASON_PERMISSION_DENIED));
            return NoopTracker.INSTANCE;
        }
        Watcher watcher = new Watcher(app, listener);
        watcher.start();
        return watcher;
    }

    private enum NoopTracker implements LiveTracker {
        INSTANCE;
        @Override public void stop() { }
        @Override public boolean isRunning() { return false; }
    }

    // =====================================================================
    // Implementasi
    // =====================================================================

    private static final class Resolver {

        private final Context ctx;
        private final Callback cb;

        private boolean finished;
        private boolean fusedTimedOut;

        private LocationManager lm;
        private LocationListener providerListener;
        private CancellationTokenSource cts;
        private final List<String> registeredProviders = new ArrayList<>();

        private final Runnable fusedTimeout    = this::onFusedTimeout;
        private final Runnable providerTimeout = this::onProviderTimeout;

        Resolver(Context ctx, Callback cb) {
            this.ctx = ctx;
            this.cb  = cb;
        }

        void start() {
            if (!isLocationEnabled(ctx)) {
                // GPS dimatikan: tetap coba last-known dulu, kalau kosong laporkan GPS_DISABLED.
                Log.w(TAG, "Lokasi sistem nonaktif, mencoba last-known location");
            }

            FusedLocationProviderClient client;
            try {
                client = LocationServices.getFusedLocationProviderClient(ctx);
            } catch (Throwable t) {
                Log.w(TAG, "Play Services tidak tersedia: " + t.getMessage());
                usePlatformProviders();
                return;
            }

            cts = new CancellationTokenSource();
            MAIN.postDelayed(fusedTimeout, FUSED_TIMEOUT_MS);

            try {
                client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.getToken())
                      .addOnSuccessListener(location -> {
                          if (finished) return;
                          if (location != null) deliver(location);
                          else readLastKnown(client);
                      })
                      .addOnFailureListener(e -> {
                          if (finished) return;
                          Log.w(TAG, "getCurrentLocation gagal: " + e.getMessage());
                          readLastKnown(client);
                      });
            } catch (SecurityException se) {
                fail(REASON_PERMISSION_DENIED);
            } catch (Throwable t) {
                Log.w(TAG, "getCurrentLocation error: " + t.getMessage());
                readLastKnown(client);
            }
        }

        private void readLastKnown(FusedLocationProviderClient client) {
            if (finished) return;
            try {
                client.getLastLocation()
                      .addOnSuccessListener(location -> {
                          if (finished) return;
                          if (location != null && isFresh(location)) deliver(location);
                          else usePlatformProviders();
                      })
                      .addOnFailureListener(e -> {
                          if (finished) return;
                          usePlatformProviders();
                      });
            } catch (SecurityException se) {
                fail(REASON_PERMISSION_DENIED);
            } catch (Throwable t) {
                usePlatformProviders();
            }
        }

        /** Jalan terakhir: LocationManager bawaan Android (tanpa Play Services). */
        private void usePlatformProviders() {
            if (finished) return;

            lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
            if (lm == null) {
                fail(REASON_NO_SERVICE);
                return;
            }

            Location known = bestLastKnown();
            if (known != null) {
                deliver(known);
                return;
            }

            if (!isLocationEnabled(ctx)) {
                fail(REASON_GPS_DISABLED);
                return;
            }

            // Minta update ke SEMUA provider yang aktif (GPS + NETWORK), ambil yang datang lebih dulu.
            // GPS bisa butuh lama/di dalam gedung; network provider biasanya cepat.
            providerListener = new LocationListener() {
                @Override public void onLocationChanged(@NonNull Location location) { deliver(location); }
                @Override public void onStatusChanged(String provider, int status, Bundle extras) { }
                @Override public void onProviderEnabled(@NonNull String provider) { }

                @Override
                public void onProviderDisabled(@NonNull String provider) {
                    // Satu provider mati belum tentu semuanya mati
                    if (!anyProviderEnabled()) fail(REASON_GPS_DISABLED);
                }
            };

            boolean registeredAny = false;
            for (String provider : REQUEST_PROVIDERS) {
                try {
                    if (!lm.isProviderEnabled(provider)) continue;
                    lm.requestLocationUpdates(provider, 0L, 0f, providerListener, Looper.getMainLooper());
                    registeredProviders.add(provider);
                    registeredAny = true;
                } catch (SecurityException se) {
                    fail(REASON_PERMISSION_DENIED);
                    return;
                } catch (Exception ignored) {
                }
            }

            if (!registeredAny) {
                fail(REASON_GPS_DISABLED);
                return;
            }

            MAIN.postDelayed(providerTimeout, PROVIDER_TIMEOUT_MS);
        }

        private boolean anyProviderEnabled() {
            if (lm == null) return false;
            for (String provider : REQUEST_PROVIDERS) {
                try {
                    if (lm.isProviderEnabled(provider)) return true;
                } catch (Exception ignored) {
                }
            }
            return false;
        }

        @Nullable
        private Location bestLastKnown() {
            if (lm == null) return null;
            Location best = null;
            for (String provider : ALL_PROVIDERS) {
                try {
                    if (!lm.isProviderEnabled(provider)) continue;
                    Location l = lm.getLastKnownLocation(provider);
                    if (l == null) continue;
                    if (!isFresh(l)) continue; // fix basi jangan dipakai sebagai posisi sekarang
                    if (best == null || l.getTime() > best.getTime()) best = l;
                } catch (SecurityException ignored) {
                } catch (Exception ignored) {
                }
            }
            return best;
        }

        private void onFusedTimeout() {
            if (finished || fusedTimedOut) return;
            fusedTimedOut = true;
            Log.w(TAG, "Play Services tidak menjawab dalam " + FUSED_TIMEOUT_MS + "ms, pakai provider platform");
            cancelFused();
            usePlatformProviders();
        }

        private void onProviderTimeout() {
            if (finished) return;
            Location known = bestLastKnown();
            if (known != null) deliver(known);
            else fail(REASON_NO_FIX);
        }

        private void deliver(@NonNull Location location) {
            if (finished) return;
            finished = true;
            cleanup();

            final double lat = location.getLatitude();
            final double lng = location.getLongitude();
            geocodeLabel(ctx, lat, lng, label -> cb.onLocation(lat, lng, label));
        }

        private void fail(String reason) {
            if (finished) return;
            finished = true;
            cleanup();
            cb.onUnavailable(reason);
        }

        private void cancelFused() {
            if (cts != null) {
                try { cts.cancel(); } catch (Exception ignored) { }
                cts = null;
            }
        }

        private void cleanup() {
            MAIN.removeCallbacks(fusedTimeout);
            MAIN.removeCallbacks(providerTimeout);
            cancelFused();
            if (lm != null && providerListener != null) {
                // removeUpdates(listener) melepas listener dari semua provider sekaligus
                try { lm.removeUpdates(providerListener); } catch (Exception ignored) { }
            }
            registeredProviders.clear();
            providerListener = null;
        }
    }

    // =====================================================================
    // Pelacakan real-time (posisi ikut bergerak)
    // =====================================================================

    private static final class Watcher implements LiveTracker {

        /** Target interval update. */
        private static final long UPDATE_INTERVAL_MS = 2_000L;
        /** Interval tercepat yang masih diterima. */
        private static final long MIN_INTERVAL_MS = 1_000L;
        /** Geser lebih dari ini → nama daerah dicari ulang. */
        private static final double REGEOCODE_DISTANCE_M = 150.0;
        /** Fix dengan akurasi lebih buruk dari ini diabaikan (bukan posisi yang bisa dipakai). */
        private static final float MAX_ACCURACY_M = 2_000f;

        private final Context ctx;
        private final LiveListener listener;

        private FusedLocationProviderClient fused;
        private LocationCallback fusedCallback;
        private LocationManager lm;
        private LocationListener platformListener;

        private boolean stopped;
        private boolean geocoding;

        private long lastTimeMs = 0L;
        private String label;
        private double labelLat = Double.NaN;
        private double labelLng = Double.NaN;

        Watcher(Context ctx, LiveListener listener) {
            this.ctx = ctx;
            this.listener = listener;
        }

        void start() {
            if (!isLocationEnabled(ctx)) {
                MAIN.post(() -> listener.onUnavailable(REASON_GPS_DISABLED));
                return;
            }

            try {
                fused = LocationServices.getFusedLocationProviderClient(ctx);
            } catch (Throwable t) {
                Log.w(TAG, "Fused provider tidak tersedia, pakai LocationManager: " + t.getMessage());
                fused = null;
            }

            if (fused != null) {
                try {
                    LocationRequest request = new LocationRequest.Builder(
                            Priority.PRIORITY_HIGH_ACCURACY, UPDATE_INTERVAL_MS)
                            .setMinUpdateIntervalMillis(MIN_INTERVAL_MS)
                            .setMinUpdateDistanceMeters(0f)
                            .setWaitForAccurateLocation(false)
                            .build();

                    fusedCallback = new LocationCallback() {
                        @Override
                        public void onLocationResult(@NonNull LocationResult result) {
                            if (stopped) return;
                            Location last = result.getLastLocation();
                            if (last != null) publish(last, false);
                        }
                    };

                    fused.requestLocationUpdates(request, fusedCallback, Looper.getMainLooper())
                         .addOnFailureListener(e -> Log.w(TAG, "requestLocationUpdates gagal: " + e.getMessage()));
                } catch (SecurityException se) {
                    MAIN.post(() -> listener.onUnavailable(REASON_PERMISSION_DENIED));
                    return;
                } catch (Throwable t) {
                    Log.w(TAG, "requestLocationUpdates error: " + t.getMessage());
                }
            }

            registerPlatformProviders();
            seedLastKnown();
        }

        /** Cadangan kalau Play Services tidak ada / tidak jalan: pakai LocationManager sistem. */
        private void registerPlatformProviders() {
            lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
            if (lm == null) return;

            platformListener = new LocationListener() {
                @Override public void onLocationChanged(@NonNull Location location) {
                    if (!stopped) publish(location, false);
                }
                @Override public void onStatusChanged(String provider, int status, Bundle extras) { }
                @Override public void onProviderEnabled(@NonNull String provider) { }
                @Override public void onProviderDisabled(@NonNull String provider) { }
            };

            for (String provider : REQUEST_PROVIDERS) {
                try {
                    if (!lm.isProviderEnabled(provider)) continue;
                    lm.requestLocationUpdates(provider, UPDATE_INTERVAL_MS, 0f,
                            platformListener, Looper.getMainLooper());
                } catch (Exception ignored) {
                }
            }
        }

        /** Tampilkan fix terakhir yang MASIH SEGAR segera, supaya layar tidak kosong menunggu fix baru. */
        private void seedLastKnown() {
            if (lm == null) return;
            Location best = null;
            for (String provider : ALL_PROVIDERS) {
                try {
                    if (!lm.isProviderEnabled(provider)) continue;
                    Location l = lm.getLastKnownLocation(provider);
                    if (l == null || !isFresh(l)) continue;
                    if (best == null || l.getTime() > best.getTime()) best = l;
                } catch (Exception ignored) {
                }
            }
            if (best != null) publish(best, true);
        }

        private void publish(@NonNull Location location, boolean seed) {
            if (stopped) return;

            final long time = location.getTime();
            if (!seed && time <= lastTimeMs) return; // fix lama / duplikat
            if (time > lastTimeMs) lastTimeMs = time;

            final float accuracy = location.hasAccuracy() ? location.getAccuracy() : 0f;
            if (accuracy > MAX_ACCURACY_M) return; // terlalu kasar untuk disebut posisi sekarang

            final double lat = location.getLatitude();
            final double lng = location.getLongitude();

            boolean needLabel = label == null
                    || Double.isNaN(labelLat)
                    || distanceMeters(labelLat, labelLng, lat, lng) > REGEOCODE_DISTANCE_M;

            listener.onLocation(lat, lng, label, time, accuracy);

            if (needLabel && !geocoding) {
                geocoding = true;
                final double reqLat = lat;
                final double reqLng = lng;
                final float reqAcc = accuracy;
                geocodeLabel(ctx, lat, lng, hasil -> MAIN.post(() -> {
                    geocoding = false;
                    if (stopped || hasil == null) return;
                    label = hasil;
                    labelLat = reqLat;
                    labelLng = reqLng;
                    // kirim ulang supaya kartu langsung menampilkan nama daerah
                    listener.onLocation(reqLat, reqLng, hasil, System.currentTimeMillis(), reqAcc);
                }));
            }
        }

        @Override
        public void stop() {
            stopped = true;
            if (fused != null && fusedCallback != null) {
                try { fused.removeLocationUpdates(fusedCallback); } catch (Exception ignored) { }
            }
            fusedCallback = null;
            if (lm != null && platformListener != null) {
                try { lm.removeUpdates(platformListener); } catch (Exception ignored) { }
            }
            platformListener = null;
        }

        @Override
        public boolean isRunning() {
            return !stopped;
        }
    }

    private static double distanceMeters(double lat1, double lng1, double lat2, double lng2) {
        float[] out = new float[1];
        Location.distanceBetween(lat1, lng1, lat2, lng2, out);
        return out[0];
    }

    // =====================================================================
    // Reverse geocoding (koordinat → nama kota)
    // =====================================================================

    /**
     * Ubah koordinat jadi nama kota. Selalu memanggil callback sekali (label boleh null).
     * Android 13+ memakai API asinkron karena versi sinkron sudah di-deprecate/diblok.
     */
    public static void geocodeLabel(@NonNull Context context, double lat, double lng,
                                    @NonNull LabelCallback callback) {
        final Context app = context.getApplicationContext();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                Geocoder geocoder = new Geocoder(app, Locale.getDefault());
                geocoder.getFromLocation(lat, lng, 1, new Geocoder.GeocodeListener() {
                    @Override
                    public void onGeocode(@NonNull List<Address> addresses) {
                        final String label = pickLabel(addresses);
                        MAIN.post(() -> callback.onLabel(label));
                    }

                    @Override
                    public void onError(@Nullable String errorMessage) {
                        Log.w(TAG, "Geocoder async error: " + errorMessage);
                        MAIN.post(() -> callback.onLabel(null));
                    }
                });
                return;
            } catch (IllegalArgumentException e) {
                Log.w(TAG, "Geocoder async gagal: " + e.getMessage());
            } catch (Throwable t) {
                Log.w(TAG, "Geocoder tidak tersedia: " + t.getMessage());
            }
            MAIN.post(() -> callback.onLabel(null));
            return;
        }

        GEO_EXECUTOR.execute(() -> {
            String label = null;
            try {
                if (Geocoder.isPresent()) {
                    Geocoder geocoder = new Geocoder(app, Locale.getDefault());
                    label = pickLabel(geocoder.getFromLocation(lat, lng, 1));
                }
            } catch (IOException | IllegalArgumentException e) {
                Log.w(TAG, "Geocoder gagal: " + e.getMessage());
            } catch (Throwable t) {
                Log.w(TAG, "Geocoder error: " + t.getMessage());
            }
            final String result = label;
            MAIN.post(() -> callback.onLabel(result));
        });
    }

    /** Ambil nama tempat paling manusiawi dari hasil Geocoder. */
    @Nullable
    public static String pickLabel(@Nullable List<Address> addresses) {
        if (addresses == null || addresses.isEmpty()) return null;
        Address a = addresses.get(0);
        String[] candidates = {
                a.getLocality(),
                a.getSubAdminArea(),
                a.getAdminArea(),
                a.getSubLocality(),
                a.getAddressLine(0)
        };
        for (String candidate : candidates) {
            if (candidate != null && !candidate.trim().isEmpty()) return candidate.trim();
        }
        return null;
    }

    /** Format cadangan kalau nama kota tidak didapat: "-6.2000, 106.8166". */
    @NonNull
    public static String formatCoordinates(double lat, double lng) {
        return String.format(Locale.getDefault(), "%.4f, %.4f", lat, lng);
    }
}
