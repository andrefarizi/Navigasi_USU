package com.mycompany.peta_usu.services;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.jxmapviewer.viewer.GeoPosition;

/**
 * CampusArea - Garis batas kampus USU yang sebenarnya.
 *
 * Sumber: data/batas_usu.geojson (© OpenStreetMap contributors, ODbL).
 *
 * @author PETA_USU Team
 */
public class CampusArea {

    private static class Holder {
        static final CampusArea INSTANCE = new CampusArea();
    }

    private final List<GeoPosition> boundary = new ArrayList<>();
    private double north = -90;
    private double south = 90;
    private double east = -180;
    private double west = 180;

    private CampusArea() {
        try (InputStream in = CampusArea.class.getResourceAsStream("/data/batas_usu.geojson")) {
            if (in == null) {
                throw new IllegalStateException("data/batas_usu.geojson tidak ditemukan");
            }
            JSONArray ring = new JSONObject(new String(in.readAllBytes(), StandardCharsets.UTF_8))
                .getJSONObject("geometry").getJSONArray("coordinates").getJSONArray(0);
            for (int i = 0; i < ring.length(); i++) {
                // GeoJSON menyimpan [longitude, latitude]
                double lng = ring.getJSONArray(i).getDouble(0);
                double lat = ring.getJSONArray(i).getDouble(1);
                boundary.add(new GeoPosition(lat, lng));
                north = Math.max(north, lat);
                south = Math.min(south, lat);
                east = Math.max(east, lng);
                west = Math.min(west, lng);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static CampusArea getInstance() {
        return Holder.INSTANCE;
    }

    public List<GeoPosition> getBoundary() { return boundary; }
    public double getNorth() { return north; }
    public double getSouth() { return south; }
    public double getEast() { return east; }
    public double getWest() { return west; }

    public GeoPosition getCenter() {
        return new GeoPosition((north + south) / 2, (east + west) / 2);
    }

    /** Apakah titik berada di dalam batas kampus? */
    public boolean contains(double lat, double lng) {
        boolean inside = false;
        for (int i = 1; i < boundary.size(); i++) {
            GeoPosition a = boundary.get(i - 1);
            GeoPosition b = boundary.get(i);
            if ((a.getLatitude() > lat) != (b.getLatitude() > lat)
                    && lng < (b.getLongitude() - a.getLongitude()) * (lat - a.getLatitude())
                        / (b.getLatitude() - a.getLatitude()) + a.getLongitude()) {
                inside = !inside;
            }
        }
        return inside;
    }
}
