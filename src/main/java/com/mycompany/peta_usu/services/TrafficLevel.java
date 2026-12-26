package com.mycompany.peta_usu.services;

/**
 * TrafficLevel - Kondisi lalu lintas pada satu ruas rute.
 *
 * slowdown = perkiraan berapa kali lebih lambat dibanding jalan lancar,
 * dipakai algoritma A* supaya ruas macet dihindari bila ada jalan lain.
 *
 * @author PETA_USU Team
 */
public enum TrafficLevel {
    UNKNOWN("Tidak ada data", 1.0),
    NORMAL("Lancar", 1.0),
    SLOW("Padat", 2.0),
    JAM("Macet", 4.0);

    private final String displayName;
    private final double slowdown;

    TrafficLevel(String displayName, double slowdown) {
        this.displayName = displayName;
        this.slowdown = slowdown;
    }

    public String getDisplayName() { return displayName; }
    public double getSlowdown() { return slowdown; }

    static TrafficLevel fromGoogle(String speed) {
        return switch (speed) {
            case "NORMAL" -> NORMAL;
            case "SLOW" -> SLOW;
            case "TRAFFIC_JAM" -> JAM;
            default -> UNKNOWN;
        };
    }
}
