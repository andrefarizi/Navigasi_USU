package com.mycompany.peta_usu.config;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * AppConfig - Satu-satunya tempat membaca konfigurasi rahasia (API key).
 *
 * Urutan pencarian MAPS_API_KEY:
 * 1. Environment variable MAPS_API_KEY
 * 2. File config.properties di folder projek (tidak ikut di-commit)
 *
 * @author PETA_USU Team
 */
public final class AppConfig {

    private static final Logger logger = Logger.getLogger(AppConfig.class.getName());
    private static final String KEY_NAME = "MAPS_API_KEY";
    private static final Path CONFIG_FILE = Path.of("config.properties");
    private static final String MAPS_API_KEY = loadMapsApiKey();

    private AppConfig() {
    }

    /** @return API key Google Maps, atau string kosong jika belum diatur */
    public static String getMapsApiKey() {
        return MAPS_API_KEY;
    }

    private static String loadMapsApiKey() {
        String fromEnv = System.getenv(KEY_NAME);
        if (fromEnv != null && !fromEnv.isBlank()) {
            return fromEnv.trim();
        }
        if (Files.isRegularFile(CONFIG_FILE)) {
            Properties props = new Properties();
            try (Reader reader = Files.newBufferedReader(CONFIG_FILE, StandardCharsets.UTF_8)) {
                props.load(reader);
            } catch (IOException e) {
                logger.log(Level.WARNING, "Gagal membaca config.properties", e);
            }
            return props.getProperty(KEY_NAME, "").trim();
        }
        logger.warning("MAPS_API_KEY belum diatur (lihat config.properties.example)");
        return "";
    }
}
