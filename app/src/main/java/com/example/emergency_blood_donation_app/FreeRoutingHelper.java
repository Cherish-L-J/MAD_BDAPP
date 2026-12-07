package com.example.emergency_blood_donation_app;

import android.graphics.Color;
import android.graphics.Paint;
import android.location.Location;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Polyline;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class FreeRoutingHelper {

    public interface RouteCallback {
        void onRouteReady(Polyline routeLine, double distanceKm, int durationMinutes);
    }

    public static void fetchRouteAndEta(MapView mapView, GeoPoint start, GeoPoint end, RouteCallback callback) {
        new Thread(() -> {
            List<GeoPoint> points = new ArrayList<>();
            double distanceKm = 0;
            int durationMin = 1;
            boolean success = false;

            // Dua endpoint OSRM publik gratis (utama + cadangan) tanpa API Key
            String[] endpoints = new String[]{
                    String.format(Locale.US,
                            "https://router.project-osrm.org/route/v1/driving/%f,%f;%f,%f?overview=full&geometries=geojson",
                            start.getLongitude(), start.getLatitude(),
                            end.getLongitude(), end.getLatitude()),
                    String.format(Locale.US,
                            "https://routing.openstreetmap.de/routed-car/route/v1/driving/%f,%f;%f,%f?overview=full&geometries=geojson",
                            start.getLongitude(), start.getLatitude(),
                            end.getLongitude(), end.getLatitude())
            };

            for (String urlStr : endpoints) {
                try {
                    HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
                    conn.setConnectTimeout(10000);
                    conn.setReadTimeout(10000);
                    conn.setRequestMethod("GET");
                    // User-Agent wajib agar tidak diblokir server OSM/OSRM
                    conn.setRequestProperty("User-Agent", "EmergencyBloodDonationApp/1.0 (Android)");
                    conn.setRequestProperty("Accept", "application/json");

                    if (conn.getResponseCode() == 200) {
                        BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                        StringBuilder sb = new StringBuilder();
                        String line;
                        while ((line = br.readLine()) != null) sb.append(line);
                        br.close();

                        JSONObject json = new JSONObject(sb.toString());
                        JSONArray routes = json.getJSONArray("routes");
                        if (routes.length() > 0) {
                            JSONObject route = routes.getJSONObject(0);
                            distanceKm = route.getDouble("distance") / 1000.0;
                            durationMin = Math.max(1, (int) Math.round(route.getDouble("duration") / 60.0));

                            JSONArray coords = route.getJSONObject("geometry").getJSONArray("coordinates");
                            points.clear();
                            for (int i = 0; i < coords.length(); i++) {
                                JSONArray pt = coords.getJSONArray(i);
                                points.add(new GeoPoint(pt.getDouble(1), pt.getDouble(0)));
                            }
                            if (points.size() >= 2) {
                                success = true;
                                break;
                            }
                        }
                    }
                } catch (Exception e) {
                    Log.w("OSRM-ROUTE", "Endpoint gagal (" + urlStr + "): " + e.getMessage());
                }
            }

            if (!success) {
                // Fallback jika perangkat benar-benar offline
                float[] res = new float[1];
                Location.distanceBetween(start.getLatitude(), start.getLongitude(), end.getLatitude(), end.getLongitude(), res);
                distanceKm = (res[0] / 1000.0) * 1.3;
                durationMin = Math.max(1, (int) Math.round((distanceKm / 30.0) * 60.0));
                points.clear();
                points.add(start);
                points.add(end);
            }

            final double finalDist = distanceKm;
            final int finalDur = durationMin;

            new Handler(Looper.getMainLooper()).post(() -> {
                Polyline polyline = new Polyline(mapView);
                polyline.setPoints(points);
                Paint paint = polyline.getOutlinePaint();
                paint.setColor(Color.parseColor("#1976D2"));
                paint.setStrokeWidth(11f);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeJoin(Paint.Join.ROUND);
                callback.onRouteReady(polyline, finalDist, finalDur);
            });
        }).start();
    }
}