package com.mycompany.peta_usu.services;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jxmapviewer.viewer.GeoPosition;

/**
 * DirectionsService - Menentukan rute terbaik dari titik awal ke tujuan.
 *
 * Cara kerja:
 * 1. Minta beberapa rute dari Google (sudah memperhitungkan macet).
 * 2. Buang rute yang melewati jalan ditutup / melawan jalan satu arah.
 * 3. Dari yang tersisa, pilih yang paling cepat menurut lalu lintas saat ini.
 * 4. Jika semua rute Google terhalang, hitung pengalihan dengan A* di jaringan
 *    jalan kampus, lalu tanyakan kondisi macetnya ke Google.
 * 5. Jika Google tidak bisa dihubungi, A* tetap memberi rute yang menghindari
 *    jalan ditutup (tanpa data macet).
 * 
 * === 4 PILAR OOP YANG DITERAPKAN ===
 * 
 * 1. ENCAPSULATION (Enkapsulasi):
 *    - GoogleRoutesService dan PathfindingService PRIVATE
 *    - Method pemilihan rute PRIVATE (detail internal)
 * 
 * 2. INHERITANCE (Pewarisan):
 *    - Inner class DirectionsResult bisa di-extend untuk custom result
 * 
 * 3. POLYMORPHISM (Polimorfisme):
 *    - getDirections() dipakai untuk kendaraan maupun jalan kaki (TravelMode)
 * 
 * 4. ABSTRACTION (Abstraksi):
 *    - Pemanggil cukup: getDirections(awal, tujuan, mode, aturanJalan)
 *    - Tidak perlu tahu rute berasal dari Google atau dari A*
 * 
 * @author PETA_USU Team
 */
public class DirectionsService {
    
    private static final Logger logger = Logger.getLogger(DirectionsService.class.getName());
    private static final double VIA_SPACING_METERS = 150;
    private static final int MAX_VIA_POINTS = 20;
    /** Rute berhenti sejauh ini dari tujuan = tujuan tidak terjangkau penuh. */
    private static final double UNREACHABLE_GAP_METERS = 60;
    private static final Pattern ROAD_NAME = Pattern.compile("\\b(?:Jl\\.?|Jalan|Gg\\.?|Gang)\\s+[^,/\\n]+");

    private final GoogleRoutesService google;
    private final PathfindingService pathfinding;
    
    public DirectionsService() {
        this(new GoogleRoutesService());
    }

    DirectionsService(GoogleRoutesService google) {
        this.google = google;
        this.pathfinding = new PathfindingService();
    }
    
    /**
     * Hasil rute yang siap ditampilkan
     */
    public static class DirectionsResult {
        public List<GeoPosition> polyline = new ArrayList<>();
        /** Kondisi lalu lintas tiap ruas; ukuran = polyline.size() - 1 */
        public List<TrafficLevel> traffic = new ArrayList<>();
        public TravelMode mode = TravelMode.WALKING;
        public double distanceKm;
        public int durationMinutes;
        /** Tambahan waktu karena macet, dalam menit */
        public int trafficDelayMinutes;
        /** true jika kondisi lalu lintas saat ini berhasil didapat */
        public boolean trafficAvailable;
        /** true jika rute dari Google, false jika dihitung A* */
        public boolean fromGoogle;
        /** Alasan Google tidak dipakai, kosong jika tidak ada masalah */
        public String googleProblem = "";
        /** Jalan ditutup / satu arah yang berhasil dihindari */
        public List<String> avoidedRoads = new ArrayList<>();
        /** Jarak dari ujung rute ke tujuan jika tujuan tidak terjangkau penuh, atau 0 */
        public int unreachedMeters;
        public String summary = "";
        public List<String> roadNames = new ArrayList<>();

        /** Panjang (meter) bagian rute dengan kondisi tertentu */
        public double metersWith(TrafficLevel level) {
            double total = 0;
            for (int i = 0; i < traffic.size(); i++) {
                if (traffic.get(i) == level) {
                    total += GeoUtils.distance(polyline.get(i), polyline.get(i + 1));
                }
            }
            return total;
        }
    }
    
    /**
     * Cari rute tercepat yang tidak melanggar aturan jalan.
     *
     * @return rute; polyline kosong jika tidak ada jalan yang bisa dilewati
     */
    public DirectionsResult getDirections(GeoPosition start, GeoPosition end,
            TravelMode mode, List<RoadRestriction> restrictions) {
        List<GoogleRoutesService.GoogleRoute> candidates = List.of();
        String problem = "";
        try {
            candidates = google.computeRoutes(start, end, mode, List.of());
        } catch (GoogleRoutesService.RoutesException e) {
            problem = e.getMessage();
            logger.warning("Google Routes tidak dipakai: " + problem);
        }

        Set<String> avoided = new LinkedHashSet<>();
        GoogleRoutesService.GoogleRoute best = candidates.stream()
            .filter(route -> {
                List<String> broken = violations(route.points, mode, restrictions);
                avoided.addAll(broken);
                return broken.isEmpty();
            })
            .min(Comparator.comparingDouble(route -> route.seconds))
            .orElse(null);
        if (best != null) {
            return fromGoogle(best, mode, avoided);
        }
        return findDetour(start, end, mode, restrictions, candidates, avoided, problem);
    }

    /** Hitung pengalihan dengan A* karena tidak ada rute Google yang bisa dipakai. */
    private DirectionsResult findDetour(GeoPosition start, GeoPosition end, TravelMode mode,
            List<RoadRestriction> restrictions, List<GoogleRoutesService.GoogleRoute> candidates,
            Set<String> avoided, String problem) {
        Map<Integer, TrafficLevel> traffic = new HashMap<>();
        for (GoogleRoutesService.GoogleRoute route : candidates) {
            pathfinding.readTraffic(route.points, route.traffic, traffic);
        }

        PathfindingService.Path path =
            pathfinding.findPath(start, end, mode, restrictions, traffic);
        if (path == null || path.points.size() < 2) {
            DirectionsResult empty = new DirectionsResult();
            empty.mode = mode;
            empty.googleProblem = problem;
            empty.avoidedRoads.addAll(avoided);
            return empty;
        }

        // Jalan apa yang akan dilewati seandainya tidak ada penutupan?
        PathfindingService.Path normal = null;
        if (!restrictions.isEmpty()) {
            normal = pathfinding.findPath(start, end, mode, List.of(), traffic);
            if (normal != null) {
                avoided.addAll(violations(normal.points, mode, restrictions));
            }
        }

        DirectionsResult result = null;
        if (!candidates.isEmpty()) {
            result = confirmWithGoogle(path, mode, restrictions, avoided);
        }
        if (result == null) {
            result = fromPath(path, mode, traffic, avoided);
        }
        result.googleProblem = problem;
        double usualGap = normal == null ? 0 : normal.endGapMeters;
        if (path.endGapMeters > Math.max(UNREACHABLE_GAP_METERS, usualGap + 20) && normal != null) {
            result.unreachedMeters = (int) Math.round(path.endGapMeters);
        }
        return result;
    }

    /** Minta Google mengikuti pengalihan A*, supaya kondisi macetnya diketahui. */
    private DirectionsResult confirmWithGoogle(PathfindingService.Path path, TravelMode mode,
            List<RoadRestriction> restrictions, Set<String> avoided) {
        List<GeoPosition> via = new ArrayList<>();
        double spacing = Math.max(VIA_SPACING_METERS, path.meters / (MAX_VIA_POINTS + 1));
        double sinceLast = 0;
        for (int i = 1; i < path.points.size() - 1; i++) {
            sinceLast += GeoUtils.distance(path.points.get(i - 1), path.points.get(i));
            if (sinceLast >= spacing) {
                via.add(path.points.get(i));
                sinceLast = 0;
            }
        }
        if (via.isEmpty()) {
            via.add(path.points.get(path.points.size() / 2));
        }
        try {
            for (GoogleRoutesService.GoogleRoute route : google.computeRoutes(path.points.get(0),
                    path.points.get(path.points.size() - 1), mode, via)) {
                boolean sensible = route.meters <= path.meters * 1.5 + 100;
                if (sensible && violations(route.points, mode, restrictions).isEmpty()) {
                    return fromGoogle(route, mode, avoided);
                }
            }
        } catch (GoogleRoutesService.RoutesException e) {
            logger.warning("Pengalihan tidak bisa dikonfirmasi ke Google: " + e.getMessage());
        }
        return null;
    }

    private static List<String> violations(List<GeoPosition> points, TravelMode mode,
            List<RoadRestriction> restrictions) {
        List<String> names = new ArrayList<>();
        for (RoadRestriction rule : restrictions) {
            if (rule.isViolatedBy(points, mode)) {
                names.add(rule.getName()
                    + (rule.getType() == RoadRestriction.Type.ONE_WAY ? " (satu arah)" : " (ditutup)"));
            }
        }
        return names;
    }

    private static DirectionsResult fromGoogle(GoogleRoutesService.GoogleRoute route,
            TravelMode mode, Set<String> avoided) {
        DirectionsResult result = new DirectionsResult();
        result.fromGoogle = true;
        result.mode = mode;
        result.polyline = route.points;
        result.traffic = route.traffic;
        result.distanceKm = route.meters / 1000;
        result.durationMinutes = toMinutes(route.seconds);
        result.trafficDelayMinutes = (int) Math.max(0,
            Math.round((route.seconds - route.secondsWithoutTraffic) / 60));
        result.trafficAvailable = mode == TravelMode.DRIVING
            && route.traffic.stream().anyMatch(level -> level != TrafficLevel.UNKNOWN);
        result.summary = route.description;
        result.roadNames = extractRoadNames(route.instructions);
        result.avoidedRoads.addAll(avoided);
        return result;
    }

    private static DirectionsResult fromPath(PathfindingService.Path path, TravelMode mode,
            Map<Integer, TrafficLevel> traffic, Set<String> avoided) {
        DirectionsResult result = new DirectionsResult();
        result.mode = mode;
        result.polyline = path.points;
        result.traffic = new ArrayList<>(
            Collections.nCopies(path.points.size() - 1, TrafficLevel.UNKNOWN));
        if (mode == TravelMode.DRIVING) {
            for (int i = 0; i < path.edgeIds.size(); i++) {
                result.traffic.set(i,
                    traffic.getOrDefault(path.edgeIds.get(i), TrafficLevel.UNKNOWN));
            }
        }
        result.trafficAvailable =
            result.traffic.stream().anyMatch(level -> level != TrafficLevel.UNKNOWN);
        result.distanceKm = path.meters / 1000;
        result.durationMinutes = toMinutes(path.seconds);
        result.roadNames = path.roadNames;
        result.avoidedRoads.addAll(avoided);
        return result;
    }

    private static int toMinutes(double seconds) {
        return (int) Math.max(1, Math.round(seconds / 60));
    }

    /** Contoh: "Belok kiri ke Jl. Alumni" menghasilkan "Jl. Alumni" */
    static List<String> extractRoadNames(List<String> instructions) {
        List<String> names = new ArrayList<>();
        for (String instruction : instructions) {
            Matcher matcher = ROAD_NAME.matcher(instruction);
            while (matcher.find()) {
                String name = matcher.group()
                    .replaceAll("(?i)\\s+(menuju|toward|ke arah|lalu|dan)\\b.*", "").trim();
                if (!names.contains(name)) {
                    names.add(name);
                }
            }
        }
        return names;
    }
}
