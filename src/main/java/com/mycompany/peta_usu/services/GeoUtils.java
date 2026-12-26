package com.mycompany.peta_usu.services;

import java.util.ArrayList;
import java.util.List;
import org.jxmapviewer.viewer.GeoPosition;

/**
 * GeoUtils - Perhitungan geometri peta yang dipakai bersama oleh layanan rute.
 *
 * Area kampus hanya ~1,5 km, jadi koordinat diproyeksikan ke bidang datar
 * (meter) supaya jarak titik-ke-garis dan arah jalan bisa dihitung akurat.
 *
 * @author PETA_USU Team
 */
public final class GeoUtils {

    private static final double METERS_PER_DEG_LAT = 110574.0;
    private static final double METERS_PER_DEG_LNG = 111320.0 * Math.cos(Math.toRadians(3.5617));

    private GeoUtils() {
    }

    static double x(GeoPosition p) {
        return p.getLongitude() * METERS_PER_DEG_LNG;
    }

    static double y(GeoPosition p) {
        return p.getLatitude() * METERS_PER_DEG_LAT;
    }

    /** Jarak dua titik dalam meter. */
    public static double distance(GeoPosition a, GeoPosition b) {
        return Math.hypot(x(a) - x(b), y(a) - y(b));
    }

    /** Panjang garis dalam meter. */
    public static double length(List<GeoPosition> line) {
        double total = 0;
        for (int i = 1; i < line.size(); i++) {
            total += distance(line.get(i - 1), line.get(i));
        }
        return total;
    }

    /** Titik di antara a dan b; t = 0 berarti a, t = 1 berarti b. */
    static GeoPosition interpolate(GeoPosition a, GeoPosition b, double t) {
        return new GeoPosition(
            a.getLatitude() + t * (b.getLatitude() - a.getLatitude()),
            a.getLongitude() + t * (b.getLongitude() - a.getLongitude()));
    }

    /** Posisi proyeksi p pada garis a-b, TANPA dibatasi ke rentang 0..1. */
    static double project(GeoPosition p, GeoPosition a, GeoPosition b) {
        double dx = x(b) - x(a);
        double dy = y(b) - y(a);
        double len2 = dx * dx + dy * dy;
        return len2 == 0 ? 0 : ((x(p) - x(a)) * dx + (y(p) - y(a)) * dy) / len2;
    }

    /** Jarak titik ke garis dalam meter. */
    public static double distanceToLine(GeoPosition point, List<GeoPosition> line) {
        double best = Double.MAX_VALUE;
        for (int i = 1; i < line.size(); i++) {
            GeoPosition a = line.get(i - 1);
            GeoPosition b = line.get(i);
            double t = Math.max(0, Math.min(1, project(point, a, b)));
            best = Math.min(best, distance(point, interpolate(a, b, t)));
        }
        return best;
    }

    /** Ekor yang lebih panjang dari ini dianggap memang bagian jalan. */
    private static final double MAX_HOOK_METERS = 60;
    private static final double MAX_HOOK_SHARE = 0.25;
    private static final double SHARP_TURN_COS = 0.5; // Belok lebih dari 60 derajat

    /**
     * Buang "ekor" di ujung bentuk jalan. Polyline hasil pencarian rute sering
     * dimulai/diakhiri dengan belokan pendek di jalan LAIN atau putar balik, yang
     * membuat jalan lain ikut dianggap ditutup.
     */
    public static List<GeoPosition> trimHooks(List<GeoPosition> line) {
        double limit = Math.min(MAX_HOOK_METERS, length(line) * MAX_HOOK_SHARE);
        int first = 0;
        int last = line.size() - 1;
        double before = 0;
        for (int i = 1; i < line.size() - 1; i++) {
            before += distance(line.get(i - 1), line.get(i));
            if (before > limit) {
                break;
            }
            if (isSharpTurn(line, i)) {
                first = i;
            }
        }
        double after = 0;
        for (int i = line.size() - 2; i > first; i--) {
            after += distance(line.get(i), line.get(i + 1));
            if (after > limit) {
                break;
            }
            if (isSharpTurn(line, i)) {
                last = i;
            }
        }
        return new ArrayList<>(line.subList(first, last + 1));
    }

    private static boolean isSharpTurn(List<GeoPosition> line, int i) {
        GeoPosition a = line.get(i - 1);
        GeoPosition b = line.get(i);
        GeoPosition c = line.get(i + 1);
        double product = distance(a, b) * distance(b, c);
        double dot = (x(b) - x(a)) * (x(c) - x(b)) + (y(b) - y(a)) * (y(c) - y(b));
        return product > 0 && dot / product < SHARP_TURN_COS;
    }

    /** Decode encoded polyline Google. */
    public static List<GeoPosition> decodePolyline(String encoded) {
        List<GeoPosition> points = new ArrayList<>();
        int[] index = {0};
        int lat = 0;
        int lng = 0;
        while (index[0] < encoded.length()) {
            lat += decodeValue(encoded, index);
            lng += decodeValue(encoded, index);
            points.add(new GeoPosition(lat / 1E5, lng / 1E5));
        }
        return points;
    }

    private static int decodeValue(String encoded, int[] index) {
        int result = 0;
        int shift = 0;
        int b;
        do {
            b = encoded.charAt(index[0]++) - 63;
            result |= (b & 0x1f) << shift;
            shift += 5;
        } while (b >= 0x20);
        return (result & 1) != 0 ? ~(result >> 1) : (result >> 1);
    }
}
