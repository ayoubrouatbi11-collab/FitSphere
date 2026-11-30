package com.fitsphere.servlet;

import com.fitsphere.config.AppConfig;
import com.fitsphere.config.GeminiConfig;
import com.fitsphere.model.User;
import com.fitsphere.service.AssistantContextService;
import com.fitsphere.service.GeminiClientService;
import com.fitsphere.service.GeminiClientService.ChatTurn;
import com.fitsphere.service.GeminiPromptBuilder;
import com.fitsphere.util.ApiException;
import com.fitsphere.util.BaseServlet;
import com.fitsphere.util.JsonUtil;
import com.fitsphere.util.RateLimiter;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Member AI assistant endpoints, mapped on /api/assistant/*:
 * POST /api/assistant/chat (authenticated MEMBER only).
 */
public class AssistantServlet extends BaseServlet {

    private static final long serialVersionUID = 1L;
    private static final int MAX_MESSAGE_LENGTH = 2000;
    private static final int MAX_RAW_HISTORY_LENGTH = 30000;
    private static final int MAX_HISTORY_ITEM_LENGTH = 8000;
    private static final int MAX_HISTORY_ITEMS_ACCEPTED = 40;
    private static final int MAX_HISTORY_TURNS_SENT = 10;
    private static final String DISCLAIMER =
            "General fitness and nutrition information is educational and not a substitute for professional medical advice.";

    private final transient AssistantContextService contextService = new AssistantContextService();
    private final transient GeminiClientService geminiClient = new GeminiClientService();
    private final transient RateLimiter rateLimiter = new RateLimiter(
            GeminiConfig.rateLimitMaxRequests(),
            GeminiConfig.rateLimitWindowSeconds());

    @Override
    protected void handlePost(HttpServletRequest request, HttpServletResponse response, String[] path)
            throws IOException, SQLException {
        if (path.length != 1 || !"chat".equals(path[0])) {
            throw endpointNotFound();
        }

        User member = currentUser(request);
        if (!AppConfig.ROLE_MEMBER.equals(member.getRole())) {
            throw ApiException.accessDenied("This resource is available to members only.");
        }

        JsonObject body = JsonUtil.readObject(request);
        String message = requireString(body, "message", "Message", MAX_MESSAGE_LENGTH);
        List<ChatTurn> history = parseHistory(body);

        rateLimiter.checkAndRecord(member.getId());
        GeminiConfig.requireApiKey();

        String verifiedContext = contextService.buildVerifiedContext(member);
        String systemPrompt = GeminiPromptBuilder.buildSystemPrompt(verifiedContext);
        String reply = geminiClient.generateReply(systemPrompt, history, message);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("reply", reply);
        result.put("disclaimer", DISCLAIMER);
        JsonUtil.write(response, 200, result);
    }

    private static List<ChatTurn> parseHistory(JsonObject body) {
        JsonElement rawHistory = body.get("history");
        if (rawHistory == null || rawHistory.isJsonNull()) {
            return List.of();
        }
        if (!rawHistory.isJsonArray()) {
            throw ApiException.validation("History must be a list of messages.");
        }

        JsonArray array = rawHistory.getAsJsonArray();
        if (array.size() > MAX_HISTORY_ITEMS_ACCEPTED) {
            throw ApiException.validation("History contains too many messages.");
        }

        List<ChatTurn> parsed = new ArrayList<>(array.size());
        for (int i = 0; i < array.size(); i++) {
            JsonElement itemEl = array.get(i);
            if (!itemEl.isJsonObject()) {
                throw ApiException.validation("Each history entry must be an object.");
            }
            JsonObject item = itemEl.getAsJsonObject();
            String role = requireOneOf(item, "role", "History role", "USER", "ASSISTANT", "MODEL");
            String normalizedRole = "USER".equals(role) ? "user" : "assistant";
            String rawText = requireString(item, "text", "History message", MAX_RAW_HISTORY_LENGTH);
            String text = rawText.length() > MAX_HISTORY_ITEM_LENGTH
                    ? rawText.substring(0, MAX_HISTORY_ITEM_LENGTH)
                    : rawText;
            parsed.add(new ChatTurn(normalizedRole, text));
        }

        if (parsed.size() <= MAX_HISTORY_TURNS_SENT) {
            return parsed;
        }
        return parsed.subList(parsed.size() - MAX_HISTORY_TURNS_SENT, parsed.size());
    }
}
