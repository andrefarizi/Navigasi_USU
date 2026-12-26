package com.mycompany.peta_usu.services;

import com.mycompany.peta_usu.config.AppConfig;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.jxmapviewer.viewer.GeoPosition;

/**
 * GoogleRoutesService - Klien Google Routes API (pengganti Directions API lama).
 *
 * Untuk kendaraan, API ini mengembalikan durasi sesuai lalu lintas saat ini dan
 * tingkat kemacetan tiap ruas (speedReadingIntervals).
 *
 * @author PETA_USU Team
 */
public class GoogleRoutesService {

    private static final URI ENDPOINT =
        URI.create("https://routes.googleapis.com/directions/v2:computeRoutes");
    private static final String FIELD_MASK = String.join(",",
        "routes.distanceMeters", "routes.duration", "routes.staticDuration",
        "routes.description", "routes.polyline.encodedPolyline",
        "routes.travelAdvisory.speedReadingIntervals",
        "routes.legs.steps.navigationInstruction.instructions");

    private static final int CONNECT_TIMEOUT_MS = 8000;
    private static final int READ_TIMEOUT_MS = 12000;

    /** Google tidak bisa dipakai; pesannya aman ditampilkan ke pengguna. */
    public static class RoutesException extends Exception {
        public RoutesException(String message) { super(message); }
    }

    /** Satu rute hasil Google. */
    public static class GoogleRoute {
        public List<GeoPosition> points = new ArrayList<>();
        /** Kondisi tiap ruas; ukuran = points.size() - 1 */
        public List<TrafficLevel> traffic = new ArrayList<>();
        public String encodedPolyline = "";
        public double meters;
        public double seconds;
        public double secondsWithoutTraffic;
        public String description = "";
        public List<String> instructions = new ArrayList<>();
    }

    /**
     * @param via titik yang harus dilewati (boleh kosong). Tanpa via, Google juga
     *            diminta memberi rute alternatif.
     */
    public List<GoogleRoute> computeRoutes(GeoPosition start, GeoPosition end,
            TravelMode mode, List<GeoPosition> via) throws RoutesException {
        String key = AppConfig.getMapsApiKey();
        if (key.isEmpty()) {
            throw new RoutesException("MAPS_API_KEY belum diatur");
        }

        String body = buildBody(start, end, mode, via).toString();
        try {
            return parse(post(body, key));
        } catch (IOException e) {
            throw new RoutesException("Tidak dapat terhubung ke Google Maps");
        } catch (JSONException e) {
            throw new RoutesException("Jawaban Google Maps tidak dapat dibaca");
        }
    }

    /**
     * Sengaja memakai HttpURLConnection: java.net.http.HttpClient gagal dibuat di
     * Windows bila path folder Temp berbentuk pendek (mis. C:/Users/NAMA~1/...).
     */
    private static String post(String body, String key) throws IOException, RoutesException {
        HttpURLConnection connection = (HttpURLConnection) ENDPOINT.toURL().openConnection();
        try {
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("X-Goog-Api-Key", key);
            connection.setRequestProperty("X-Goog-FieldMask", FIELD_MASK);
            try (OutputStream out = connection.getOutputStream()) {
                out.write(body.getBytes(StandardCharsets.UTF_8));
            }
            int status = connection.getResponseCode();
            if (status != 200) {
                throw new RoutesException(explainError(status));
            }
            try (InputStream in = connection.getInputStream()) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        } finally {
            connection.disconnect();
        }
    }

    static JSONObject buildBody(GeoPosition start, GeoPosition end,
            TravelMode mode, List<GeoPosition> via) {
        JSONObject body = new JSONObject()
            .put("origin", waypoint(start))
            .put("destination", waypoint(end))
            .put("travelMode", mode.getGoogleValue())
            .put("polylineQuality", "HIGH_QUALITY")
            .put("languageCode", "id")
            .put("regionCode", "ID")
            .put("units", "METRIC");
        if (via.isEmpty()) {
            body.put("computeAlternativeRoutes", true);
        } else {
            JSONArray intermediates = new JSONArray();
            for (GeoPosition point : via) {
                intermediates.put(waypoint(point).put("via", true));
            }
            body.put("intermediates", intermediates);
        }
        if (mode == TravelMode.DRIVING) {
            // Titik "via" tidak didukung mode OPTIMAL; TRAFFIC_AWARE tetap memakai data macet
            body.put("routingPreference",
                via.isEmpty() ? "TRAFFIC_AWARE_OPTIMAL" : "TRAFFIC_AWARE");
            body.put("extraComputations", new JSONArray().put("TRAFFIC_ON_POLYLINE"));
        }
        return body;
    }

    private static JSONObject waypoint(GeoPosition p) {
        return new JSONObject().put("location", new JSONObject().put("latLng", new JSONObject()
            .put("latitude", p.getLatitude())
            .put("longitude", p.getLongitude())));
    }

    private static String explainError(int status) {
        return switch (status) {
            case 401, 403 -> "Routes API belum aktif untuk API key ini";
            case 429 -> "Kuota Google Maps habis";
            case 400 -> "API key atau permintaan ditolak Google Maps";
            default -> "Google Maps sedang bermasalah (HTTP " + status + ")";
        };
    }

    static List<GoogleRoute> parse(String json) {
        List<GoogleRoute> result = new ArrayList<>();
        JSONArray routes = new JSONObject(json).optJSONArray("routes");
        if (routes == null) {
            return result;
        }
        for (int i = 0; i < routes.length(); i++) {
            JSONObject source = routes.getJSONObject(i);
            GoogleRoute route = new GoogleRoute();
            route.encodedPolyline = source.getJSONObject("polyline").getString("encodedPolyline");
            route.points = GeoUtils.decodePolyline(route.encodedPolyline);
            if (route.points.size() < 2) {
                continue;
            }
            route.meters = source.optDouble("distanceMeters", 0);
            route.seconds = seconds(source.optString("duration", "0s"));
            route.secondsWithoutTraffic = seconds(
                source.optString("staticDuration", source.optString("duration", "0s")));
            route.description = source.optString("description", "");
            route.traffic = parseTraffic(source, route.points.size() - 1);
            readInstructions(source, route.instructions);
            result.add(route);
        }
        return result;
    }

    private static List<TrafficLevel> parseTraffic(JSONObject route, int segments) {
        List<TrafficLevel> levels =
            new ArrayList<>(Collections.nCopies(segments, TrafficLevel.UNKNOWN));
        JSONObject advisory = route.optJSONObject("travelAdvisory");
        JSONArray intervals = advisory == null ? null : advisory.optJSONArray("speedReadingIntervals");
        if (intervals != null) {
            for (int i = 0; i < intervals.length(); i++) {
                JSONObject interval = intervals.getJSONObject(i);
                // startPolylinePointIndex tidak dikirim Google bila nilainya 0
                int from = interval.optInt("startPolylinePointIndex", 0);
                int to = Math.min(interval.optInt("endPolylinePointIndex", segments), segments);
                TrafficLevel level = TrafficLevel.fromGoogle(interval.optString("speed"));
                for (int s = from; s < to; s++) {
                    levels.set(s, level);
                }
            }
        }
        return levels;
    }

    private static void readInstructions(JSONObject route, List<String> target) {
        JSONArray legs = route.optJSONArray("legs");
        for (int l = 0; legs != null && l < legs.length(); l++) {
            JSONArray steps = legs.getJSONObject(l).optJSONArray("steps");
            for (int s = 0; steps != null && s < steps.length(); s++) {
                JSONObject nav = steps.getJSONObject(s).optJSONObject("navigationInstruction");
                if (nav != null && nav.has("instructions")) {
                    target.add(nav.getString("instructions"));
                }
            }
        }
    }

    private static double seconds(String duration) {
        return Double.parseDouble(duration.replace("s", ""));
    }
}
