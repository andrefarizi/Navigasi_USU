package com.mycompany.peta_usu.services;

/**
 * TravelMode - Cara bepergian. Data macet hanya berlaku untuk kendaraan.
 *
 * @author PETA_USU Team
 */
public enum TravelMode {
    DRIVING("Kendaraan", "DRIVE"),
    WALKING("Jalan kaki", "WALK");

    private final String displayName;
    private final String googleValue;

    TravelMode(String displayName, String googleValue) {
        this.displayName = displayName;
        this.googleValue = googleValue;
    }

    String getGoogleValue() { return googleValue; }

    // === POLYMORPHISM: Override toString() untuk tampilan di combo box ===
    @Override
    public String toString() { return displayName; }
}
