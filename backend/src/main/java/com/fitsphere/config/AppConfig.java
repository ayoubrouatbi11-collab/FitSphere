package com.fitsphere.config;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * Application-wide constants and optional settings.
 *
 * <p>Only the three database variables (see {@link DatabaseConfig}) are
 * required. Everything here has a default that suits local development.</p>
 */
public final class AppConfig {

    /** Session attribute holding the authenticated user's id (Long). */
    public static final String SESSION_USER_ID = "userId";
    /** Session attribute holding the authenticated user's role (String). */
    public static final String SESSION_ROLE = "role";
    /** Request attribute set by AuthFilter: the authenticated {@code User}, or absent. */
    public static final String REQUEST_USER = "authUser";

    public static final String ROLE_ADMIN = "ADMIN";
    public static final String ROLE_MEMBER = "MEMBER";
    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_INACTIVE = "INACTIVE";

    private static final String DEFAULT_TIMEZONE = "Africa/Tunis";
    private static final String DEFAULT_ORIGINS = "http://localhost:3000";
    private static final String DEFAULT_SCRIPTS_DIR = "/opt/fitsphere/database";

    private AppConfig() {
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return (value == null || value.isBlank()) ? fallback : value.trim();
    }

    /**
     * Time zone of the gym (APP_TIMEZONE, default Africa/Tunis). Every database
     * session is switched to this zone so that CURRENT_DATE and CURRENT_TIME in
     * SQL mean "today" and "now" at the gym, wherever the servers are hosted.
     */
    public static ZoneId gymZone() {
        String id = env("APP_TIMEZONE", DEFAULT_TIMEZONE);
        try {
            return ZoneId.of(id);
        } catch (RuntimeException e) {
            return ZoneId.of(DEFAULT_TIMEZONE);
        }
    }

    /** Today's date at the gym. */
    public static LocalDate today() {
        return LocalDate.now(gymZone());
    }

    /**
     * Origins allowed by CorsFilter (CORS_ALLOWED_ORIGINS, comma separated,
     * default http://localhost:3000).
     */
    public static List<String> allowedOrigins() {
        List<String> origins = new ArrayList<>();
        for (String part : env("CORS_ALLOWED_ORIGINS", DEFAULT_ORIGINS).split(",")) {
            String origin = part.trim();
            while (origin.endsWith("/")) {
                origin = origin.substring(0, origin.length() - 1);
            }
            if (!origin.isEmpty()) {
                origins.add(origin);
            }
        }
        return origins;
    }

    /** True when the backend should run schema.sql / seed.sql at startup (DB_AUTO_INIT=true). */
    public static boolean databaseAutoInit() {
        return "true".equalsIgnoreCase(env("DB_AUTO_INIT", "false"));
    }

    /** Directory containing schema.sql and seed.sql for DB_AUTO_INIT (DB_SCRIPTS_DIR). */
    public static String databaseScriptsDir() {
        return env("DB_SCRIPTS_DIR", DEFAULT_SCRIPTS_DIR);
    }
}
