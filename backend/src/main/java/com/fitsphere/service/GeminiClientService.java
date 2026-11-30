package com.fitsphere.service;

import com.fitsphere.config.GeminiConfig;
import com.fitsphere.util.ApiException;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Dedicated HTTP client for Google Gemini API communication.
 *
 * <p>Kept strictly separate from FitSphere DAOs and servlet business logic.
 * Reads {@code GEMINI_API_KEY} via {@link GeminiConfig} and never leaks API keys
 * or raw upstream errors in exceptions returned to clients.</p>
 */
public class GeminiClientService {

    private static final Logger LOG = Logger.getLogger(GeminiClientService.class.getName());
    private static final String BASE_ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/models/";
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private final HttpClient httpClient;

    public GeminiClientService() {
        this(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build());
    }

    GeminiClientService(HttpClient httpClient) {
        this.httpClient = httpClient;
    }

    /** Represents a single validated turn in the member's chat session. */
    public static final class ChatTurn {
        private final String role;
        private final String text;

        public ChatTurn(String role, String text) {
            this.role = role;
            this.text = text;
        }

        public String getRole() {
            return role;
        }

        public String getText() {
            return text;
        }
    }

    /**
     * Sends the system prompt, recent conversation history, and new user message
     * to Gemini and returns the assistant's reply text.
     */
    public String generateReply(String systemPrompt, List<ChatTurn> history, String userMessage) {
        String apiKey = GeminiConfig.requireApiKey();
        String model = GeminiConfig.model();
        Duration timeout = GeminiConfig.requestTimeout();

        JsonObject payload = buildRequestPayload(systemPrompt, history, userMessage);
        String endpoint = BASE_ENDPOINT + model + ":generateContent";

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(endpoint))
                .timeout(timeout)
                .header("Content-Type", "application/json; charset=UTF-8")
                .header("Accept", "application/json")
                .header("x-goog-api-key", apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(payload), StandardCharsets.UTF_8))
                .build();

        HttpResponse<String> response;
        try {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (HttpTimeoutException e) {
            LOG.log(Level.WARNING, "Gemini API request timed out after " + timeout.toSeconds() + "s");
            throw ApiException.aiTimeout("The AI assistant took too long to respond. Please try again.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            LOG.log(Level.WARNING, "Gemini API request interrupted", e);
            throw ApiException.aiServiceUnavailable(
                    "The AI assistant request was interrupted. Please try again.");
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Network error calling Gemini API: " + e.getMessage());
            throw ApiException.aiServiceUnavailable(
                    "Unable to reach the AI assistant right now. Please try again later.");
        }

        return parseResponse(response.statusCode(), response.body());
    }

    private static JsonObject buildRequestPayload(String systemPrompt, List<ChatTurn> history, String userMessage) {
        JsonObject root = new JsonObject();

        JsonObject systemInstruction = new JsonObject();
        systemInstruction.add("parts", singleTextPart(systemPrompt));
        root.add("system_instruction", systemInstruction);

        JsonArray contents = new JsonArray();
        if (history != null) {
            for (ChatTurn turn : history) {
                JsonObject item = new JsonObject();
                item.addProperty("role", "assistant".equalsIgnoreCase(turn.getRole()) ? "model" : "user");
                item.add("parts", singleTextPart(turn.getText()));
                contents.add(item);
            }
        }
        JsonObject currentTurn = new JsonObject();
        currentTurn.addProperty("role", "user");
        currentTurn.add("parts", singleTextPart(userMessage));
        contents.add(currentTurn);
        root.add("contents", contents);

        JsonObject generationConfig = new JsonObject();
        generationConfig.addProperty("temperature", 0.6);
        generationConfig.addProperty("maxOutputTokens", 800);
        root.add("generationConfig", generationConfig);

        return root;
    }

    private static JsonArray singleTextPart(String text) {
        JsonObject part = new JsonObject();
        part.addProperty("text", text);
        JsonArray parts = new JsonArray();
        parts.add(part);
        return parts;
    }

    private static String parseResponse(int statusCode, String rawBody) {
        if (statusCode == 429) {
            LOG.warning("Gemini API rate limit / quota exceeded (HTTP 429).");
            throw ApiException.rateLimitExceeded(
                    "The AI assistant is busy right now. Please wait a moment and try again.");
        }
        if (statusCode < 200 || statusCode >= 300) {
            LOG.warning("Gemini API returned HTTP " + statusCode + " (" + extractErrorStatus(rawBody) + ")");
            throw ApiException.aiServiceUnavailable(
                    "The AI assistant could not process your request right now. Please try again later.");
        }

        if (rawBody == null || rawBody.isBlank()) {
            throw ApiException.aiServiceUnavailable(
                    "The AI assistant returned an empty response. Please try again.");
        }

        try {
            JsonObject root = JsonParser.parseString(rawBody).getAsJsonObject();
            JsonArray candidates = root.getAsJsonArray("candidates");
            if (candidates == null || candidates.isEmpty()) {
                LOG.warning("Gemini API returned no candidates.");
                throw ApiException.aiServiceUnavailable(
                        "I couldn't generate a response for that question. Please try rephrasing it.");
            }

            JsonObject candidate = candidates.get(0).getAsJsonObject();
            String finishReason = candidate.has("finishReason") && !candidate.get("finishReason").isJsonNull()
                    ? candidate.get("finishReason").getAsString()
                    : "";

            JsonObject content = candidate.getAsJsonObject("content");
            StringBuilder reply = new StringBuilder();
            if (content != null && content.has("parts") && content.get("parts").isJsonArray()) {
                for (JsonElement partEl : content.getAsJsonArray("parts")) {
                    if (partEl.isJsonObject()) {
                        JsonObject part = partEl.getAsJsonObject();
                        if (part.has("text") && !part.get("text").isJsonNull()) {
                            reply.append(part.get("text").getAsString());
                        }
                    }
                }
            }

            String text = reply.toString().trim();
            if (text.isEmpty()) {
                if ("SAFETY".equalsIgnoreCase(finishReason) || "RECITATION".equalsIgnoreCase(finishReason)) {
                    return "I can't answer that request directly, but I'm happy to help with general fitness, nutrition basics, FitSphere classes, or your membership.";
                }
                throw ApiException.aiServiceUnavailable(
                        "The AI assistant returned an empty response. Please try again.");
            }
            return text;
        } catch (JsonParseException | IllegalStateException e) {
            LOG.log(Level.WARNING, "Failed to parse Gemini API response", e);
            throw ApiException.aiServiceUnavailable(
                    "The AI assistant response could not be read. Please try again later.");
        }
    }

    /** Extracts only the high-level error status/code for server logs, never exposing keys. */
    private static String extractErrorStatus(String rawBody) {
        if (rawBody == null || rawBody.isBlank()) {
            return "empty body";
        }
        try {
            JsonObject root = JsonParser.parseString(rawBody).getAsJsonObject();
            if (root.has("error") && root.get("error").isJsonObject()) {
                JsonObject err = root.getAsJsonObject("error");
                if (err.has("status") && !err.get("status").isJsonNull()) {
                    return err.get("status").getAsString();
                }
                if (err.has("code") && !err.get("code").isJsonNull()) {
                    return String.valueOf(err.get("code").getAsInt());
                }
            }
        } catch (RuntimeException ignored) {
            // fall through
        }
        return "unparsed error";
    }
}
