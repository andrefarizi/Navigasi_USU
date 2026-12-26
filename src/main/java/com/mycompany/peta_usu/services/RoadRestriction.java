package com.mycompany.peta_usu.services;

import com.mycompany.peta_usu.models.Road;
import com.mycompany.peta_usu.models.RoadClosure;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jxmapviewer.viewer.GeoPosition;

/**
 * RoadRestriction - Aturan jalan dari admin: jalan ditutup atau satu arah.
 *
 * Mengubah data tabel roads + road_closures menjadi geometri yang bisa
 * dibandingkan dengan sebuah rute, dari sumber mana pun rute itu berasal.
 *
 * @author PETA_USU Team
 */
public class RoadRestriction {

    public enum Type { CLOSED, ONE_WAY }

    /** Jarak maksimum (meter) agar dua garis dianggap jalan yang sama. */
    private static final double SAME_ROAD_METERS = 12;
    /** Minimal |cos sudut|, supaya jalan yang hanya MEMOTONG tidak ikut tertutup. */
    private static final double PARALLEL_COS = 0.85;
    private static final double SAMPLE_METERS = 2;
    private static final double MIN_OVERLAP_METERS = 10;

    private final String name;
    private final Type type;
    private final List<GeoPosition> geometry;

    public RoadRestriction(String name, Type type, List<GeoPosition> geometry) {
        this.name = name;
        this.type = type;
        this.geometry = geometry;
    }

    public String getName() { return name; }
    public Type getType() { return type; }
    public List<GeoPosition> getGeometry() { return geometry; }

    /**
     * Bangun daftar aturan yang berlaku SAAT INI dari data admin.
     */
    public static List<RoadRestriction> from(List<Road> roads, List<RoadClosure> closures) {
        Map<Integer, Type> closureTypes = new HashMap<>();
        for (RoadClosure closure : closures) {
            if (!closure.isCurrentlyActive()) {
                continue;
            }
            Type type = closure.getClosureType() == RoadClosure.ClosureType.ONE_WAY
                ? Type.ONE_WAY : Type.CLOSED;
            // Jika satu jalan punya beberapa aturan, penutupan selalu menang
            closureTypes.merge(closure.getRoadId(), type,
                (a, b) -> a == Type.CLOSED ? a : b);
        }

        List<RoadRestriction> result = new ArrayList<>();
        for (Road road : roads) {
            Type type = closureTypes.get(road.getRoadId());
            if (road.getRoadType() == Road.RoadType.CLOSED) {
                type = Type.CLOSED;
            } else if (type == null
                    && (road.getRoadType() == Road.RoadType.ONE_WAY || road.isOneWay())) {
                type = Type.ONE_WAY;
            }
            if (type != null) {
                result.add(new RoadRestriction(road.getRoadName(), type, geometryOf(road)));
            }
        }
        return result;
    }

    private static List<GeoPosition> geometryOf(Road road) {
        GeoPosition start = new GeoPosition(road.getStartLat(), road.getStartLng());
        GeoPosition end = new GeoPosition(road.getEndLat(), road.getEndLng());
        String encoded = road.getPolylinePoints();
        if (encoded != null && !encoded.isEmpty()) {
            List<GeoPosition> decoded = GeoUtils.decodePolyline(encoded);
            if (decoded.size() > 1) {
                return GeoUtils.trimHooks(decoded);
            }
        }
        // Admin belum mengambil bentuk jalan: ikuti jaringan jalan, bukan garis lurus
        return RoadNetwork.getInstance().traceRoad(start, end);
    }

    /** Apakah lintasan ini melanggar aturan (lewat jalan tutup / melawan arah)? */
    public boolean isViolatedBy(List<GeoPosition> path, TravelMode mode) {
        if (type == Type.ONE_WAY && mode == TravelMode.WALKING) {
            return false; // Pejalan kaki boleh dua arah
        }
        double overlap = 0;
        for (int i = 1; i < path.size(); i++) {
            double[] byDirection = overlap(path.get(i - 1), path.get(i));
            overlap += type == Type.CLOSED ? byDirection[0] + byDirection[1] : byDirection[1];
        }
        return overlap >= Math.min(MIN_OVERLAP_METERS, GeoUtils.length(geometry) / 2);
    }

    /**
     * Panjang (meter) bagian garis a-b yang berimpit dengan jalan ini.
     * @return {searah, berlawanan arah}
     */
    double[] overlap(GeoPosition a, GeoPosition b) {
        double[] result = new double[2];
        double length = GeoUtils.distance(a, b);
        if (length == 0) {
            return result;
        }
        int samples = Math.max(1, (int) Math.ceil(length / SAMPLE_METERS));
        double dirX = (GeoUtils.x(b) - GeoUtils.x(a)) / length;
        double dirY = (GeoUtils.y(b) - GeoUtils.y(a)) / length;

        for (int s = 0; s < samples; s++) {
            GeoPosition point = GeoUtils.interpolate(a, b, (s + 0.5) / samples);
            double cos = directionAt(point, dirX, dirY);
            if (cos >= PARALLEL_COS) {
                result[0] += length / samples;
            } else if (cos <= -PARALLEL_COS) {
                result[1] += length / samples;
            }
        }
        return result;
    }

    /** cos sudut terhadap ruas terdekat, atau 0 jika titik tidak berada di jalan ini. */
    private double directionAt(GeoPosition point, double dirX, double dirY) {
        double best = SAME_ROAD_METERS;
        double cos = 0;
        int last = geometry.size() - 2;
        for (int i = 0; i <= last; i++) {
            GeoPosition a = geometry.get(i);
            GeoPosition b = geometry.get(i + 1);
            double length = GeoUtils.distance(a, b);
            if (length == 0) {
                continue;
            }
            double t = GeoUtils.project(point, a, b);
            // Lewat dari ujung jalan = sudah di jalan lain, jangan ikut ditutup
            if ((i == 0 && t < 0) || (i == last && t > 1)) {
                continue;
            }
            double distance = GeoUtils.distance(point,
                GeoUtils.interpolate(a, b, Math.max(0, Math.min(1, t))));
            if (distance < best) {
                best = distance;
                cos = (dirX * (GeoUtils.x(b) - GeoUtils.x(a))
                     + dirY * (GeoUtils.y(b) - GeoUtils.y(a))) / length;
            }
        }
        return cos;
    }

    /** Apakah sebuah ruas jaringan jalan terkena aturan ini, per arah: {a ke b, b ke a}. */
    boolean[] blocks(GeoPosition a, GeoPosition b) {
        double[] overlap = overlap(a, b);
        double needed = Math.min(MIN_OVERLAP_METERS, GeoUtils.distance(a, b) / 2);
        if (type == Type.CLOSED) {
            boolean closed = overlap[0] + overlap[1] > 0 && overlap[0] + overlap[1] >= needed;
            return new boolean[] {closed, closed};
        }
        return new boolean[] {
            overlap[1] > 0 && overlap[1] >= needed,
            overlap[0] > 0 && overlap[0] >= needed
        };
    }
}
