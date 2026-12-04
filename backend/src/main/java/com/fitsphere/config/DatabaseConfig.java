package com.fitsphere.config;

/**
 * Database settings loaded from environment variables.
 *
 * <p>Required: DB_URL, DB_USERNAME, DB_PASSWORD. They can be set as workstation
 * environment variables, in Tomcat's bin/setenv.bat / bin/setenv.sh, or in the
 * hosting provider's dashboard. Nothing is hardcoded and there are no defaults.</p>
 */
public final class DatabaseConfig {

    private final String url;
    private final String username;
    private final String password;

    private DatabaseConfig(String url, String username, String password) {
        this.url = url;
        this.username = username;
        this.password = password;
    }

    /**
     * Reads the configuration.
     *
     * @throws IllegalStateException if a required variable (DB_URL, DB_USERNAME) is missing or blank
     */
    public static DatabaseConfig load() {
        return new DatabaseConfig(require("DB_URL"), require("DB_USERNAME"), optional("DB_PASSWORD"));
    }

    private static String require(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing required database environment variable: " + name);
        }
        return value.trim();
    }

    private static String optional(String name) {
        String value = System.getenv(name);
        return (value == null) ? "" : value.trim();
    }

    public String getUrl() {
        return url;
    }

    public String getUsername() {
        return username;
    }

    public String getPassword() {
        return password;
    }
}
