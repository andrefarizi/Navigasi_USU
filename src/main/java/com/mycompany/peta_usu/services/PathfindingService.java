package com.mycompany.peta_usu.services;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import org.jxmapviewer.viewer.GeoPosition;

/**
 * PathfindingService - Algoritma A* untuk mencari rute tercepat di jaringan
 * jalan kampus, dengan menghindari jalan yang ditutup admin.
 * 
 * === 4 PILAR OOP YANG DITERAPKAN ===
 * 
 * 1. ENCAPSULATION (Enkapsulasi):
 *    - Class Entry dan Snap PRIVATE, hanya dipakai di dalam PathfindingService
 *    - Method astar(), snap(), explore() semuanya PRIVATE
 *    - Tujuan: Sembunyikan detail algoritma A* yang kompleks
 * 
 * 2. INHERITANCE (Pewarisan):
 *    - Record Entry implements Comparable<Entry> (inherit interface)
 *    - Tujuan: Agar Entry bisa diurutkan di PriorityQueue
 * 
 * 3. POLYMORPHISM (Polimorfisme):
 *    - Entry.compareTo() override untuk sorting berdasarkan fCost (A* algorithm)
 *    - findPath() bekerja untuk kendaraan maupun jalan kaki lewat TravelMode
 * 
 * 4. ABSTRACTION (Abstraksi):
 *    - Pemanggil tidak perlu tahu: node, edge, gCost, fCost
 *    - Cukup panggil: findPath(awal, tujuan, mode, aturanJalan, macet)
 *    - Hasil: Path dengan titik-titik siap ditampilkan di peta
 * 
 * @author PETA_USU Team
 */
public class PathfindingService {

    private static final double WALKING_KMH = 5;
    /** Dipakai heuristik A*: tidak boleh lebih lambat dari jalan tercepat. */
    private static final double MAX_DRIVING_KMH = 35;
    /** Jalan pribadi tetap boleh, tetapi hanya bila memang lebih singkat. */
    private static final double PRIVATE_PENALTY = 1.5;

    private final RoadNetwork network = RoadNetwork.getInstance();

    /** Rute hasil pencarian di jaringan jalan. */
    public static class Path {
        public final List<GeoPosition> points = new ArrayList<>();
        /** ID ruas jaringan untuk tiap potongan garis; ukuran = points.size() - 1 */
        final List<Integer> edgeIds = new ArrayList<>();
        public final List<String> roadNames = new ArrayList<>();
        public double meters;
        /** Waktu tempuh, sudah memperhitungkan ruas yang diketahui macet */
        public double seconds;
        /** Jarak titik awal/tujuan ke jalan terdekat yang bisa dilewati */
        public double startGapMeters;
        public double endGapMeters;
    }

    /** Titik yang ditempelkan ke posisi t (0..1) pada sebuah ruas. */
    private record Snap(RoadNetwork.Edge edge, double t, GeoPosition point, double gap) { }

    // === POLYMORPHISM: Override compareTo() ===
    // PriorityQueue memakai ini untuk mengambil simpul dengan fCost terkecil
    private record Entry(int node, double gCost, double fCost) implements Comparable<Entry> {
        @Override
        public int compareTo(Entry other) {
            return Double.compare(fCost, other.fCost);
        }
    }

    /** Kondisi pencarian: ruas mana yang boleh dilewati dan berapa biayanya. */
    private final class Conditions {
        final TravelMode mode;
        final boolean[][] blocked;
        final Map<Integer, TrafficLevel> traffic;

        Conditions(TravelMode mode, List<RoadRestriction> restrictions,
                Map<Integer, TrafficLevel> traffic) {
            this.mode = mode;
            this.traffic = traffic;
            this.blocked = new boolean[network.edges().size()][2];
            for (RoadRestriction rule : restrictions) {
                boolean oneWay = rule.getType() == RoadRestriction.Type.ONE_WAY;
                if (oneWay && mode == TravelMode.WALKING) {
                    continue;
                }
                for (RoadNetwork.Edge edge : network.edges()) {
                    // Jalur kembar yang arahnya sudah pasti di peta tidak perlu diatur ulang
                    if (oneWay && edge.oneWay != 0) {
                        continue;
                    }
                    boolean[] blocks = rule.blocks(network.node(edge.from), network.node(edge.to));
                    blocked[edge.id][0] |= blocks[0];
                    blocked[edge.id][1] |= blocks[1];
                }
            }
        }

        boolean allows(RoadNetwork.Edge edge, boolean forward) {
            return edge.allows(mode, forward) && !blocked[edge.id][forward ? 0 : 1];
        }

        double seconds(RoadNetwork.Edge edge, double meters) {
            if (mode == TravelMode.WALKING) {
                return meters / (WALKING_KMH / 3.6);
            }
            return meters / (edge.speedKmh / 3.6)
                * traffic.getOrDefault(edge.id, TrafficLevel.UNKNOWN).getSlowdown();
        }

        double cost(RoadNetwork.Edge edge, double meters) {
            boolean penalized = mode == TravelMode.DRIVING && edge.privateAccess;
            return seconds(edge, meters) * (penalized ? PRIVATE_PENALTY : 1);
        }

        double maxMetersPerSecond() {
            return (mode == TravelMode.WALKING ? WALKING_KMH : MAX_DRIVING_KMH) / 3.6;
        }
    }

    /**
     * Cari rute tercepat dengan algoritma A*.
     *
     * @param restrictions jalan yang ditutup / satu arah menurut admin
     * @param traffic kondisi lalu lintas per ID ruas (boleh kosong)
     * @return rute, atau null jika tidak ada jalan yang bisa dilewati
     */
    public Path findPath(GeoPosition start, GeoPosition end, TravelMode mode,
            List<RoadRestriction> restrictions, Map<Integer, TrafficLevel> traffic) {
        Conditions conditions = new Conditions(mode, restrictions, traffic);

        // Mulai dari ruas yang punya jalan keluar, bukan potongan terisolasi atau
        // ruas satu arah yang buntu
        Snap from = snap(start, conditions, nodesWithExit(conditions), true);
        if (from == null) {
            return null;
        }
        // Tujuan ditempelkan ke jalan terdekat yang BENAR-BENAR bisa dicapai
        Snap to = snap(end, conditions, reachableFrom(from, conditions), false);
        return to == null ? null : astar(from, to, conditions);
    }

    private Path astar(Snap from, Snap to, Conditions c) {
        int size = network.nodeCount();
        double[] gCost = new double[size];
        int[] parentNode = new int[size];
        RoadNetwork.Edge[] parentEdge = new RoadNetwork.Edge[size];
        boolean[] closed = new boolean[size];
        Arrays.fill(gCost, Double.MAX_VALUE);
        Arrays.fill(parentNode, -1);
        PriorityQueue<Entry> open = new PriorityQueue<>();

        double best = Double.MAX_VALUE;
        int bestNode = -1;
        boolean direct = false;

        // Awal dan tujuan di ruas yang sama
        if (from.edge.id == to.edge.id && c.allows(from.edge, to.t >= from.t)) {
            best = c.cost(from.edge, Math.abs(to.t - from.t) * from.edge.meters);
            direct = true;
        }
        if (c.allows(from.edge, true)) {
            relax(from.edge.to, c.cost(from.edge, (1 - from.t) * from.edge.meters),
                gCost, open, to.point, c);
        }
        if (c.allows(from.edge, false)) {
            relax(from.edge.from, c.cost(from.edge, from.t * from.edge.meters),
                gCost, open, to.point, c);
        }

        while (!open.isEmpty()) {
            Entry current = open.poll();
            if (current.fCost >= best) {
                break; // Tidak ada lagi yang bisa lebih cepat
            }
            int node = current.node;
            if (closed[node]) {
                continue;
            }
            closed[node] = true;

            // Bisa langsung ke tujuan dari ujung ruas ini?
            double finish = Double.MAX_VALUE;
            if (node == to.edge.from && c.allows(to.edge, true)) {
                finish = gCost[node] + c.cost(to.edge, to.t * to.edge.meters);
            }
            if (node == to.edge.to && c.allows(to.edge, false)) {
                finish = Math.min(finish,
                    gCost[node] + c.cost(to.edge, (1 - to.t) * to.edge.meters));
            }
            if (finish < best) {
                best = finish;
                bestNode = node;
                direct = false;
            }

            for (RoadNetwork.Edge edge : network.edgesAt(node)) {
                int neighbor = edge.other(node);
                if (closed[neighbor] || !c.allows(edge, node == edge.from)) {
                    continue;
                }
                double cost = gCost[node] + c.cost(edge, edge.meters);
                if (relax(neighbor, cost, gCost, open, to.point, c)) {
                    parentNode[neighbor] = node;
                    parentEdge[neighbor] = edge;
                }
            }
        }

        if (bestNode < 0 && !direct) {
            return null;
        }
        return reconstructPath(from, to, direct ? -1 : bestNode, parentNode, parentEdge, c);
    }

    private boolean relax(int node, double cost, double[] gCost,
            PriorityQueue<Entry> open, GeoPosition goal, Conditions c) {
        if (cost >= gCost[node]) {
            return false;
        }
        gCost[node] = cost;
        double hCost = GeoUtils.distance(network.node(node), goal) / c.maxMetersPerSecond();
        open.add(new Entry(node, cost, cost + hCost));
        return true;
    }

    private Path reconstructPath(Snap from, Snap to, int lastNode,
            int[] parentNode, RoadNetwork.Edge[] parentEdge, Conditions c) {
        Path path = new Path();
        path.startGapMeters = from.gap;
        path.endGapMeters = to.gap;
        path.points.add(from.point);

        if (lastNode >= 0) {
            List<Integer> nodes = new ArrayList<>();
            for (int node = lastNode; node >= 0; node = parentNode[node]) {
                nodes.add(node);
            }
            Collections.reverse(nodes);
            append(path, from.edge, network.node(nodes.get(0)), c);
            for (int i = 1; i < nodes.size(); i++) {
                append(path, parentEdge[nodes.get(i)], network.node(nodes.get(i)), c);
            }
        }
        append(path, to.edge, to.point, c);
        return path;
    }

    private void append(Path path, RoadNetwork.Edge edge, GeoPosition point, Conditions c) {
        double meters = GeoUtils.distance(path.points.get(path.points.size() - 1), point);
        if (meters < 0.01) {
            return;
        }
        path.points.add(point);
        path.edgeIds.add(edge.id);
        path.meters += meters;
        path.seconds += c.seconds(edge, meters);
        if (!edge.name.isEmpty() && !path.roadNames.contains(edge.name)) {
            path.roadNames.add(edge.name);
        }
    }

    /**
     * Tempelkan posisi ke ruas terdekat di antara kandidat.
     *
     * @param departing true untuk titik awal (ujung ruas yang DITUJU harus kandidat),
     *                  false untuk tujuan (ujung ruas ASAL harus kandidat)
     */
    private Snap snap(GeoPosition position, Conditions c, Set<Integer> candidateNodes,
            boolean departing) {
        Snap best = null;
        for (RoadNetwork.Edge edge : network.edges()) {
            boolean forward = c.allows(edge, true)
                && candidateNodes.contains(departing ? edge.to : edge.from);
            boolean backward = c.allows(edge, false)
                && candidateNodes.contains(departing ? edge.from : edge.to);
            if (!forward && !backward) {
                continue;
            }
            GeoPosition a = network.node(edge.from);
            GeoPosition b = network.node(edge.to);
            double t = Math.max(0, Math.min(1, GeoUtils.project(position, a, b)));
            GeoPosition point = GeoUtils.interpolate(a, b, t);
            double gap = GeoUtils.distance(position, point);
            if (best == null || gap < best.gap) {
                best = new Snap(edge, t, point, gap);
            }
        }
        return best;
    }

    /**
     * Semua simpul yang punya jalan keluar ke jaringan utama, yaitu kelompok simpul
     * terbesar yang saling terhubung bolak-balik menurut arah jalan.
     */
    private Set<Integer> nodesWithExit(Conditions c) {
        boolean[] visited = new boolean[network.nodeCount()];
        int largest = 0;
        Set<Integer> result = Set.of();
        for (int seed = 0; seed < visited.length && largest <= visited.length / 2; seed++) {
            if (visited[seed]) {
                continue;
            }
            Set<Integer> exits = explore(List.of(seed), c, false);
            Set<Integer> group = explore(List.of(seed), c, true);
            group.retainAll(exits);
            for (int node : group) {
                visited[node] = true;
            }
            if (group.size() > largest) {
                largest = group.size();
                result = exits;
            }
        }
        return result;
    }

    /** Semua simpul yang bisa dicapai dari titik awal, mematuhi arah jalan. */
    private Set<Integer> reachableFrom(Snap from, Conditions c) {
        List<Integer> seeds = new ArrayList<>();
        if (c.allows(from.edge, true)) {
            seeds.add(from.edge.to);
        }
        if (c.allows(from.edge, false)) {
            seeds.add(from.edge.from);
        }
        return explore(seeds, c, true);
    }

    /**
     * Telusuri jaringan mematuhi arah jalan.
     *
     * @param outward true: simpul yang bisa DICAPAI dari seeds;
     *                false: simpul yang bisa MENCAPAI seeds
     */
    private Set<Integer> explore(List<Integer> seeds, Conditions c, boolean outward) {
        Set<Integer> reached = new HashSet<>(seeds);
        List<Integer> stack = new ArrayList<>(seeds);
        while (!stack.isEmpty()) {
            int node = stack.remove(stack.size() - 1);
            for (RoadNetwork.Edge edge : network.edgesAt(node)) {
                boolean forward = (node == edge.from) == outward;
                if (c.allows(edge, forward) && reached.add(edge.other(node))) {
                    stack.add(edge.other(node));
                }
            }
        }
        return reached;
    }

    /**
     * Terapkan kondisi lalu lintas dari rute Google ke ruas jaringan yang berimpit,
     * supaya A* bisa menghindari ruas yang macet.
     */
    void readTraffic(List<GeoPosition> points, List<TrafficLevel> levels,
            Map<Integer, TrafficLevel> target) {
        for (TrafficLevel level : new TrafficLevel[] {
                TrafficLevel.NORMAL, TrafficLevel.SLOW, TrafficLevel.JAM}) {
            int i = 0;
            while (i < levels.size()) {
                if (levels.get(i) != level) {
                    i++;
                    continue;
                }
                int from = i;
                while (i < levels.size() && levels.get(i) == level) {
                    i++;
                }
                RoadRestriction stretch = new RoadRestriction("",
                    RoadRestriction.Type.ONE_WAY, points.subList(from, i + 1));
                for (RoadNetwork.Edge edge : network.edges()) {
                    // blocks()[1] = ruas searah dengan rute Google
                    boolean[] match = stretch.blocks(network.node(edge.from), network.node(edge.to));
                    if (match[0] || match[1]) {
                        target.merge(edge.id, level, (a, b) -> a.compareTo(b) >= 0 ? a : b);
                    }
                }
            }
        }
    }
}
