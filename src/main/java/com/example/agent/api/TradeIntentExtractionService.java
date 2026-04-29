package com.example.agent.api;

import com.example.agent.config.EnvLoader;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class TradeIntentExtractionService {

    private static final String DEFAULT_GEMINI_MODEL = "gemini-2.5-flash";
    private static final String DEFAULT_OPENAI_MODEL = "gpt-5-mini";
    private static final String GEMINI_ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent?key=%s";
    private static final String OPENAI_RESPONSES_ENDPOINT = "https://api.openai.com/v1/responses";

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public Map<String, Object> extract(String message) {
        String prompt = buildPrompt(message);
        String geminiApiKey = firstPresent(EnvLoader.get("GOOGLE_API_KEY"), EnvLoader.get("GEMINI_API_KEY"));
        String geminiModel = firstPresent(EnvLoader.get("GEMINI_MODEL"), DEFAULT_GEMINI_MODEL);
        if (!geminiApiKey.isBlank()) {
            try {
                Map<String, Object> parsed = parseJsonObject(callGemini(geminiModel, geminiApiKey, prompt));
                parsed.put("provider", "gemini");
                parsed.put("model", geminiModel);
                parsed.put("generatedAt", Instant.now().toString());
                return sanitize(parsed);
            } catch (RuntimeException ignored) {
                // Fall through to OpenAI when Gemini is unavailable or rate-limited.
            }
        }

        String openAiApiKey = EnvLoader.get("OPENAI_API_KEY");
        String openAiModel = firstPresent(EnvLoader.get("OPENAI_MODEL"), DEFAULT_OPENAI_MODEL);
        if (!openAiApiKey.isBlank()) {
            try {
                Map<String, Object> parsed = parseJsonObject(callOpenAi(openAiModel, openAiApiKey, prompt));
                parsed.put("provider", "openai");
                parsed.put("model", openAiModel);
                parsed.put("generatedAt", Instant.now().toString());
                return sanitize(parsed);
            } catch (RuntimeException ignored) {
                // Return no action rather than guessing a trade from brittle text parsing.
            }
        }

        return Map.of(
                "isTradeIntent", false,
                "actions", List.of(),
                "generatedAt", Instant.now().toString(),
                "provider", "unavailable",
                "model", ""
        );
    }

    private String buildPrompt(String message) {
        return """
                You are a strict trade-intent extraction engine for a brokerage UI.

                Return JSON only. Do not include markdown or commentary.

                Task:
                Read the user's plain-English message and identify whether they are asking or planning to create
                brokerage order tickets. Extract only explicit trade actions. The UI will require confirmation
                before execution, so you are only preparing order tickets.

                Supported tools/actions:
                - buy_stock: buy shares through Alpaca after user confirmation
                - sell_stock: sell shares through Alpaca after user confirmation
                - no_trade: no order ticket should be created

                Rules:
                - Extract multiple actions when the user mentions multiple stocks in one sentence.
                - Resolve common company names to US ticker symbols when obvious, for example Netflix to NFLX and Nvidia to NVDA.
                - Use the user's explicit quantity for each stock.
                - If the user explicitly says to sell all/everything/the entire/full position in a stock, extract a sell_stock action with quantityMode "all" and qty 0. The brokerage backend will resolve the exact share quantity from the user's account after this extraction step.
                - If quantity is missing for a stock and the user did not say all/everything/entire/full position, omit that action and add a clarification question.
                - Use decimal risk percentages as fractions: 5 percent stop loss becomes 0.05.
                - If one risk setting is stated for a multi-stock request, apply it to every extracted action.
                - Default stop_loss_pct to 0.05 only when the user is clearly creating a buy ticket but did not state a stop loss.
                - Default trailing_trail_pct to 0.01 only when the user is clearly creating a buy ticket but did not state a trailing stop.
                - Default trailing_activation_pct to 0.0001 unless the user states an activation threshold.
                - Do not invent limit prices, target prices, or quantities.
                - Do not provide investment advice.

                Required JSON schema:
                {
                  "isTradeIntent": true,
                  "actions": [
                    {
                      "tool": "buy_stock | sell_stock",
                      "side": "buy | sell",
                      "symbol": "TICKER",
                      "companyName": "Company name or ticker",
                      "qty": 0,
                      "quantityMode": "shares | all",
                      "stopLossPct": 0.05,
                      "trailingActivationPct": 0.0001,
                      "trailingTrailPct": 0.01,
                      "confidence": 0.0,
                      "rationale": "short extraction reason"
                    }
                  ],
                  "clarification": ""
                }

                User message:
                %s
                """.formatted(message == null ? "" : message);
    }

    private Map<String, Object> sanitize(Map<String, Object> payload) {
        Object rawActions = payload.get("actions");
        List<?> actions = rawActions instanceof List<?> list ? list : List.of();
        List<Map<String, Object>> cleanActions = actions.stream()
                .filter(Map.class::isInstance)
                .map(item -> sanitizeAction((Map<?, ?>) item))
                .filter(action -> !String.valueOf(action.get("symbol")).isBlank())
                .filter(action -> toDouble(action.get("qty")) > 0 || "all".equals(String.valueOf(action.get("quantityMode"))))
                .filter(action -> List.of("buy", "sell").contains(String.valueOf(action.get("side"))))
                .collect(
                        java.util.stream.Collectors.collectingAndThen(
                                java.util.stream.Collectors.toMap(
                                        this::actionKey,
                                        action -> action,
                                        (first, ignored) -> first,
                                        LinkedHashMap::new
                                ),
                                map -> List.copyOf(map.values())
                        )
                );

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("isTradeIntent", !cleanActions.isEmpty());
        out.put("actions", cleanActions);
        out.put("clarification", String.valueOf(payload.getOrDefault("clarification", "")));
        return out;
    }

    private String actionKey(Map<String, Object> action) {
        return String.valueOf(action.get("side")) + "|"
                + String.valueOf(action.get("symbol")) + "|"
                + toDouble(action.get("qty"));
    }

    private Map<String, Object> sanitizeAction(Map<?, ?> action) {
        String side = normalizeSide(String.valueOf(valueOrDefault(action, "side", "")), String.valueOf(valueOrDefault(action, "tool", "")));
        String symbol = String.valueOf(valueOrDefault(action, "symbol", "")).trim().toUpperCase();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("tool", "sell".equals(side) ? "sell_stock" : "buy_stock");
        out.put("side", side);
        out.put("symbol", symbol);
        out.put("companyName", String.valueOf(valueOrDefault(action, "companyName", symbol)).trim());
        out.put("qty", toDouble(action.get("qty")));
        out.put("quantityMode", normalizeQuantityMode(String.valueOf(valueOrDefault(action, "quantityMode", ""))));
        out.put("stopLossPct", clampPct(toDoubleOrDefault(action.get("stopLossPct"), 0.05)));
        out.put("trailingActivationPct", clampPct(toDoubleOrDefault(action.get("trailingActivationPct"), 0.0001)));
        out.put("trailingTrailPct", clampPct(toDoubleOrDefault(action.get("trailingTrailPct"), 0.01)));
        out.put("confidence", Math.max(0.0, Math.min(toDoubleOrDefault(action.get("confidence"), 0.0), 1.0)));
        out.put("rationale", String.valueOf(valueOrDefault(action, "rationale", "")).trim());
        return out;
    }

    private Object valueOrDefault(Map<?, ?> map, String key, Object fallback) {
        Object value = map.get(key);
        return value == null ? fallback : value;
    }

    private String normalizeSide(String side, String tool) {
        String raw = (side + " " + tool).toLowerCase();
        if (raw.contains("sell") || raw.contains("close") || raw.contains("liquidate")) {
            return "sell";
        }
        if (raw.contains("buy") || raw.contains("purchase")) {
            return "buy";
        }
        return "";
    }

    private String normalizeQuantityMode(String quantityMode) {
        String raw = quantityMode == null ? "" : quantityMode.trim().toLowerCase();
        if (raw.contains("all") || raw.contains("entire") || raw.contains("full") || raw.contains("everything")) {
            return "all";
        }
        return "shares";
    }

    private String callGemini(String model, String apiKey, String prompt) {
        Map<String, Object> body = Map.of(
                "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", prompt)))),
                "generationConfig", Map.of("temperature", 0.0, "responseMimeType", "application/json")
        );
        String url = GEMINI_ENDPOINT.formatted(encode(model), encode(apiKey));
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(toJson(body)))
                .build();
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 400) {
                throw new IllegalStateException("Gemini request failed with status " + response.statusCode());
            }
            JsonNode root = objectMapper.readTree(response.body());
            return root.path("candidates").path(0).path("content").path("parts").path(0).path("text").asText("");
        } catch (IOException | InterruptedException ex) {
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new IllegalStateException("Unable to call Gemini", ex);
        }
    }

    private String callOpenAi(String model, String apiKey, String prompt) {
        Map<String, Object> body = Map.of(
                "model", model,
                "input", prompt,
                "text", Map.of("format", Map.of("type", "json_object"))
        );
        HttpRequest request = HttpRequest.newBuilder(URI.create(OPENAI_RESPONSES_ENDPOINT))
                .timeout(Duration.ofSeconds(45))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(toJson(body)))
                .build();
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 400) {
                throw new IllegalStateException("OpenAI request failed with status " + response.statusCode());
            }
            JsonNode root = objectMapper.readTree(response.body());
            String direct = root.path("output_text").asText("");
            if (!direct.isBlank()) {
                return direct;
            }
            for (JsonNode outputItem : root.path("output")) {
                for (JsonNode contentItem : outputItem.path("content")) {
                    String text = contentItem.path("text").asText("");
                    if (!text.isBlank()) {
                        return text;
                    }
                }
            }
            return "";
        } catch (IOException | InterruptedException ex) {
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new IllegalStateException("Unable to call OpenAI", ex);
        }
    }

    private Map<String, Object> parseJsonObject(String responseText) {
        String cleaned = responseText == null ? "" : responseText.trim();
        if (cleaned.startsWith("```")) {
            cleaned = cleaned.replaceFirst("^```(?:json)?", "").replaceFirst("```$", "").trim();
        }
        try {
            return objectMapper.readValue(cleaned, new TypeReference<>() {
            });
        } catch (JsonProcessingException ex) {
            return Map.of("isTradeIntent", false, "actions", List.of(), "clarification", "");
        }
    }

    private String toJson(Object body) {
        try {
            return objectMapper.writeValueAsString(body);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize request", ex);
        }
    }

    private static double toDouble(Object value) {
        return toDoubleOrDefault(value, 0.0);
    }

    private static double toDoubleOrDefault(Object value, double fallback) {
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        if (value == null) {
            return fallback;
        }
        try {
            return Double.parseDouble(String.valueOf(value));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static double clampPct(double value) {
        if (!Double.isFinite(value) || value < 0) {
            return 0.0;
        }
        return Math.min(value, 1.0);
    }

    private static String firstPresent(String first, String fallback) {
        return first == null || first.isBlank() ? fallback : first;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
