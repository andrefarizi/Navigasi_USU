package com.mycompany.peta_usu.services;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;
import org.jxmapviewer.viewer.GeoPosition;

/**
 * RoadNetwork - Jaringan jalan kampus USU dan sekitarnya sebagai graph.
 *
 * Sumber: data/jalan_usu.json (© OpenStreetMap contributors, ODbL).
 * Google tidak bisa diminta menghindari jalan tertentu, jadi pengalihan
 * dari jalan yang ditutup admin dihitung di graph ini.
 *
 * @author PETA_USU Team
 */
public class RoadNetwork {

    /** Satu ruas lurus antara dua simpul. */
    static class Edge {
        final int id;
        final int from;
        final int to;
        final double meters;
        final String name;
        final double speedKmh;
        final boolean walkable;
        final boolean drivable;
        final boolean privateAccess;
        final int oneWay; // 1 = from->to, -1 = to->from, 0 = dua arah

        Edge(int id, int from, int to, double meters, JSONObject way) {
            this.id = id;
            this.from = from;
            this.to = to;
            this.meters = meters;
            this.name = way.optString("name", "");
            this.oneWay = way.optInt("oneway", 0);
            String highway = way.getString("highway");
            String access = way.optString("access", "yes");
            String motor = way.optString("motor_vehicle", access);
            this.walkable = !access.equals("no");
            this.drivable = !motor.equals("no") && switch (highway) {
                case "footway", "path", "pedestrian", "steps", "track", "cycleway" -> false;
                default -> true;
            };
            // Tanda "private" di dalam kampus berarti khusus warga kampus, yaitu pengguna aplikasi ini
            this.privateAccess = (motor.equals("private") || access.equals("private")) && !insideCampus(way);
            this.speedKmh = switch (highway) {
                case "primary", "primary_link" -> 35;
                case "secondary", "tertiary" -> 30;
                case "unclassified", "residential" -> 20;
                // Jalan kampus bernama (mis. Jl. Almamater) bertipe "service" di OSM,
                // padahal lajunya sama dengan jalan lain di kampus
                default -> name.isEmpty() ? 15 : 20;
            };
        }

        private static boolean insideCampus(JSONObject way) {
            JSONArray points = way.getJSONArray("points");
            JSONArray middle = points.getJSONArray(points.length() / 2);
            return CampusArea.getInstance().contains(middle.getDouble(0), middle.getDouble(1));
        }

        /** Boleh dilewati ke arah ini menurut rambu di peta? */
        boolean allows(TravelMode mode, boolean forward) {
            if (mode == TravelMode.WALKING) {
                return walkable;
            }
            return drivable && (oneWay == 0 || (oneWay > 0) == forward);
        }

        int other(int node) {
            return node == from ? to : from;
        }
    }

    private static class Holder {
        static final RoadNetwork INSTANCE = new RoadNetwork();
    }

    private final List<GeoPosition> nodes = new ArrayList<>();
    private final List<Edge> edges = new ArrayList<>();
    private final List<List<Edge>> adjacency = new ArrayList<>();

    private RoadNetwork() {
        JSONObject json;
        try (InputStream in = RoadNetwork.class.getResourceAsStream("/data/jalan_usu.json")) {
            if (in == null) {
                throw new IllegalStateException("data/jalan_usu.json tidak ditemukan");
            }
            json = new JSONObject(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }

        Map<String, Integer> nodeIds = new HashMap<>();
        JSONArray ways = json.getJSONArray("ways");
        for (int w = 0; w < ways.length(); w++) {
            JSONObject way = ways.getJSONObject(w);
            JSONArray points = way.getJSONArray("points");
            int previous = -1;
            for (int p = 0; p < points.length(); p++) {
                JSONArray point = points.getJSONArray(p);
                int node = nodeId(nodeIds, point.getDouble(0), point.getDouble(1));
                if (previous >= 0 && previous != node) {
                    Edge edge = new Edge(edges.size(), previous, node,
                        GeoUtils.distance(nodes.get(previous), nodes.get(node)), way);
                    edges.add(edge);
                    adjacency.get(previous).add(edge);
                    adjacency.get(node).add(edge);
                }
                previous = node;
            }
        }
    }

    private int nodeId(Map<String, Integer> ids, double lat, double lng) {
        return ids.computeIfAbsent(lat + "," + lng, key -> {
            nodes.add(new GeoPosition(lat, lng));
            adjacency.add(new ArrayList<>());
            return nodes.size() - 1;
        });
    }

    public static RoadNetwork getInstance() {
        return Holder.INSTANCE;
    }

    GeoPosition node(int id) { return nodes.get(id); }
    int nodeCount() { return nodes.size(); }
    List<Edge> edges() { return edges; }
    List<Edge> edgesAt(int node) { return adjacency.get(node); }

    /**
     * Bentuk jalan antara dua titik mengikuti jaringan jalan. Kembali ke garis
     * lurus bila jaringan memutar terlalu jauh (jalannya belum ada di data).
     */
    public List<GeoPosition> traceRoad(GeoPosition start, GeoPosition end) {
        PathfindingService.Path path = new PathfindingService()
            .findPath(start, end, TravelMode.WALKING, List.of(), Map.of());
        double direct = GeoUtils.distance(start, end);
        if (path != null && path.points.size() > 1 && path.meters <= direct * 1.5 + 20
                && path.startGapMeters < 40 && path.endGapMeters < 40) {
            return path.points;
        }
        return List.of(start, end);
    }
}
