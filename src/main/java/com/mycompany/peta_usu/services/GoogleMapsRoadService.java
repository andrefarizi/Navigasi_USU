package com.mycompany.peta_usu.services;

import org.jxmapviewer.viewer.GeoPosition;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

/**
 * GoogleMapsRoadService - Service untuk mendapatkan informasi jalan dari Google Maps API
 * 
 * Features:
 * - Fetch road names (e.g., "Jl. Alumni", "Jl. Perpustakaan")
 * - Get polyline yang mengikuti jalan sebenarnya (bukan garis lurus)
 * - Snap coordinates to nearest roads
 * 
 * === 4 PILAR OOP ===
 * 1. ENCAPSULATION: Field API_KEY PRIVATE STATIC FINAL (secret)
 * 2. INHERITANCE: None (service class, tidak butuh inheritance)
 * 3. POLYMORPHISM: None (service class, tidak butuh polymorphism)
 * 4. ABSTRACTION: Method getRoadInfo() sembunyikan HTTP request + JSON parsing
 * 
 * INNER CLASS: RoadInfo class untuk encapsulate road data
 * 
 * @author PETA_USU Team
 */
public class GoogleMapsRoadService {
    
    // ========== ENCAPSULATION: Constants PRIVATE STATIC FINAL ==========
    private static final Logger logger = Logger.getLogger(GoogleMapsRoadService.class.getName());  // ← PRIVATE
    
    /**
     * Road information dari Google Maps
     */
    public static class RoadInfo {
        public String roadName;           // e.g., "Jl. Alumni"
        public String fullName;           // e.g., "Jalan Alumni, Medan"
        public List<GeoPosition> polyline; // Detailed polyline mengikuti jalan
        public double distanceKm;
        public boolean isOneWay;
        public String encodedPolyline;    // Encoded polyline untuk disimpan di database
        
        public String source = "";        // Asal data: Google Maps / OpenStreetMap
        
        public RoadInfo() {
            this.polyline = new ArrayList<>();
            this.distanceKm = 0;
            this.isOneWay = false;
            this.roadName = "";
            this.fullName = "";
            this.encodedPolyline = "";
        }
    }
    
    /**
     * Ambil bentuk dan nama jalan antara dua koordinat.
     * Sumber utama Google Routes API; bila tidak tersedia dipakai peta jalan
     * kampus (OpenStreetMap). Lihat RoadInfo.source.
     */
    public RoadInfo getRoadInfo(double startLat, double startLng, double endLat, double endLng) {
        RoadInfo roadInfo = new RoadInfo();
        GeoPosition start = new GeoPosition(startLat, startLng);
        GeoPosition end = new GeoPosition(endLat, endLng);
        List<String> roadNames = new ArrayList<>();
        
        try {
            List<GoogleRoutesService.GoogleRoute> routes = new GoogleRoutesService()
                .computeRoutes(start, end, TravelMode.WALKING, List.of());
            if (!routes.isEmpty()) {
                GoogleRoutesService.GoogleRoute route = routes.get(0);
                roadInfo.source = "Google Maps";
                roadInfo.polyline = route.points;
                roadInfo.distanceKm = route.meters / 1000.0;
                roadNames = DirectionsService.extractRoadNames(route.instructions);
            }
        } catch (GoogleRoutesService.RoutesException e) {
            logger.warning("Google Routes tidak dipakai: " + e.getMessage());
        }
        
        if (roadInfo.polyline.isEmpty()) {
            PathfindingService.Path path = new PathfindingService()
                .findPath(start, end, TravelMode.WALKING, List.of(), Map.of());
            if (path == null || path.points.size() < 2) {
                return roadInfo;
            }
            roadInfo.source = "OpenStreetMap";
            roadInfo.polyline = path.points;
            roadInfo.distanceKm = path.meters / 1000.0;
            roadNames = path.roadNames;
        }
        
        roadInfo.encodedPolyline = encodePolyline(roadInfo.polyline);
        roadInfo.roadName = roadNames.isEmpty() ? "Jalan Kampus USU" : roadNames.get(0);
        roadInfo.fullName = roadNames.isEmpty() ? "Jalan Kampus USU" : String.join(" → ", roadNames);
        return roadInfo;
    }
    
    /**
     * Encode polyline (reverse of decode)
     * Untuk menyimpan ke database
     */
    public static String encodePolyline(List<GeoPosition> path) {
        StringBuilder encodedString = new StringBuilder();
        
        int prevLat = 0;
        int prevLng = 0;
        
        for (GeoPosition point : path) {
            int lat = (int) Math.round(point.getLatitude() * 1E5);
            int lng = (int) Math.round(point.getLongitude() * 1E5);
            
            encodedString.append(encodeValue(lat - prevLat));
            encodedString.append(encodeValue(lng - prevLng));
            
            prevLat = lat;
            prevLng = lng;
        }
        
        return encodedString.toString();
    }
    
    private static String encodeValue(int value) {
        value = value < 0 ? ~(value << 1) : (value << 1);
        
        StringBuilder encoded = new StringBuilder();
        while (value >= 0x20) {
            encoded.append(Character.toChars((0x20 | (value & 0x1f)) + 63));
            value >>= 5;
        }
        encoded.append(Character.toChars(value + 63));
        
        return encoded.toString();
    }
}
