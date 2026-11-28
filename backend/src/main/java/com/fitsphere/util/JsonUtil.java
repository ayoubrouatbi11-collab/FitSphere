package com.fitsphere.util;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.io.Reader;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * JSON input/output helpers built on Gson, following docs/API_CONTRACT.md:
 * UTF-8 JSON bodies, camelCase keys, and the standard error envelope
 * {@code { "error": "CODE", "message": "..." }}.
 */
public final class JsonUtil {

    private static final Gson GSON = new GsonBuilder().serializeNulls().disableHtmlEscaping().create();
    private static final int MAX_BODY_CHARS = 64 * 1024;

    private JsonUtil() {
    }

    /** Writes {@code body} as JSON with the given HTTP status. */
    public static void write(HttpServletResponse response, int status, Object body) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json; charset=UTF-8");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Cache-Control", "no-store");
        response.getWriter().write(GSON.toJson(body));
    }

    /** Writes the standard error envelope. */
    public static void writeError(HttpServletResponse response, int status, String code, String message)
            throws IOException {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", code);
        body.put("message", message);
        write(response, status, body);
    }

    /** Sends 204 No Content. */
    public static void noContent(HttpServletResponse response) {
        response.setStatus(HttpServletResponse.SC_NO_CONTENT);
        response.setHeader("Cache-Control", "no-store");
    }

    /**
     * Reads the request body as a JSON object. An empty body is treated as an
     * empty object.
     *
     * @throws ApiException 400 VALIDATION_ERROR when the body is not a JSON object
     */
    public static JsonObject readObject(HttpServletRequest request) throws IOException {
        StringBuilder text = new StringBuilder();
        Reader reader = request.getReader();
        char[] buffer = new char[2048];
        int read;
        while ((read = reader.read(buffer)) != -1) {
            text.append(buffer, 0, read);
            if (text.length() > MAX_BODY_CHARS) {
                throw ApiException.validation("Request body is too large.");
            }
        }
        if (text.toString().isBlank()) {
            return new JsonObject();
        }
        try {
            JsonElement element = JsonParser.parseString(text.toString());
            if (!element.isJsonObject()) {
                throw ApiException.validation("Request body must be a JSON object.");
            }
            return element.getAsJsonObject();
        } catch (JsonParseException e) {
            throw ApiException.validation("Request body must be valid JSON.");
        }
    }
}
