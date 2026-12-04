package com.fitsphere.config;

import com.fitsphere.util.ApiException;

import java.time.Duration;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Google Gemini API configuration loaded strictly from environment variables.
 *
 * <p>The API key is read from {@code GEMINI_API_KEY} and is never hardcoded,
 * logged, or exposed to the frontend.</p>
 */
public final class GeminiConfig {

    private static final Logger LOG = Logger.getLogger(GeminiConfig.class.getName());
    private static final Pattern SAFE_MODEL_NAME = Pattern.compile("^[a-zA-Z0-9._-]+$");

    private static final String DEFAULT_MODEL = "gemini-2.5-flash";
    private static final int DEFAULT_TIMEOUT_SECONDS = 20;
    private static final int DEFAULT_RATE_LIMIT_MAX_REQUESTS = 15;
    private static final int DEFAULT_RATE_LIMIT_WINDOW_SECONDS = 60;

    private GeminiConfig() {
    }

    private static String env(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            value = System.getProperty(name);
        }
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private static int envInt(String name, int fallback, int min, int max) {
        String raw = env(name);
        if (raw == null) {
            return fallback;
        }
        try {
            int parsed = Integer.parseInt(raw);
            return Math.max(min, Math.min(max, parsed));
        } catch (NumberFormatException e) {
            LOG.warning("Invalid integer for " + name + "; using default " + fallback);
            return fallback;
        }
    }

    /** Returns true when GEMINI_API_KEY is configured in the server environment. */
    public static boolean isConfigured() {
        return env("GEMINI_API_KEY") != null;
    }

    /**
     * Returns the configured Gemini API key, or throws a safe 503 error
     * without revealing internal configuration details.
     */
    public static String requireApiKey() {
        String key = env("GEMINI_API_KEY");
        if (key == null) {
            LOG.warning("GEMINI_API_KEY environment variable is not configured.");
            throw ApiException.aiServiceUnavailable(
                    "The AI assistant is currently unavailable. Please try again later.");
        }
        return key;
    }

    /** Model identifier for Gemini generateContent (GEMINI_MODEL). */
    public static String model() {
        String model = env("GEMINI_MODEL");
        if (model == null || !SAFE_MODEL_NAME.matcher(model).matches()) {
            if (model != null) {
                LOG.warning("Invalid GEMINI_MODEL value; falling back to " + DEFAULT_MODEL);
            }
            return DEFAULT_MODEL;
        }
        return model;
    }

    /** Timeout per Gemini API HTTP request (GEMINI_TIMEOUT_SECONDS). */
    public static Duration requestTimeout() {
        return Duration.ofSeconds(envInt("GEMINI_TIMEOUT_SECONDS", DEFAULT_TIMEOUT_SECONDS, 5, 60));
    }

    /** Maximum assistant requests allowed per member per rate-limit window. */
    public static int rateLimitMaxRequests() {
        return envInt("GEMINI_RATE_LIMIT_MAX_REQUESTS", DEFAULT_RATE_LIMIT_MAX_REQUESTS, 1, 120);
    }

    /** Rate-limit sliding window length in seconds. */
    public static int rateLimitWindowSeconds() {
        return envInt("GEMINI_RATE_LIMIT_WINDOW_SECONDS", DEFAULT_RATE_LIMIT_WINDOW_SECONDS, 10, 3600);
    }
}
