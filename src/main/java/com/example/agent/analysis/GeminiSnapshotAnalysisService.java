package com.example.agent.analysis;

import com.example.agent.config.EnvLoader;
import com.example.agent.live.model.SectorOpportunityReport;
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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class GeminiSnapshotAnalysisService {

    private static final String DEFAULT_MODEL = "gemini-2.5-flash";
    private static final String GEMINI_ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent?key=%s";
    private static final String DEFAULT_OPENAI_MODEL = "gpt-5-mini";
    private static final String OPENAI_RESPONSES_ENDPOINT = "https://api.openai.com/v1/responses";

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    public Map<String, Object> analyzeSector(SectorOpportunityReport report) {
        List<String> failureReasons = new ArrayList<>();
        String geminiApiKey = firstPresent(EnvLoader.get("GOOGLE_API_KEY"), EnvLoader.get("GEMINI_API_KEY"));

        if (geminiApiKey.isBlank()) {
            failureReasons.add("GOOGLE_API_KEY or GEMINI_API_KEY is not configured.");
        } else {
            String model = firstPresent(EnvLoader.get("GEMINI_MODEL"), DEFAULT_MODEL);
            try {
                return analyzeWithGeminiModel(report, geminiApiKey, model, false);
            } catch (RuntimeException ex) {
                failureReasons.add("Gemini " + model + " unavailable: " + ex.getMessage());
                if (!DEFAULT_MODEL.equals(model)) {
                    try {
                        return analyzeWithGeminiModel(report, geminiApiKey, DEFAULT_MODEL, true);
                    } catch (RuntimeException fallbackEx) {
                        failureReasons.add("Gemini " + DEFAULT_MODEL + " unavailable: " + fallbackEx.getMessage());
                    }
                }
            }
        }

        String openAiApiKey = EnvLoader.get("OPENAI_API_KEY");
        if (openAiApiKey.isBlank()) {
            failureReasons.add("OPENAI_API_KEY is not configured.");
        } else {
            String openAiModel = firstPresent(EnvLoader.get("OPENAI_MODEL"), DEFAULT_OPENAI_MODEL);
            try {
                return analyzeWithOpenAiModel(report, openAiApiKey, openAiModel, String.join(" | ", failureReasons));
            } catch (RuntimeException ex) {
                failureReasons.add("OpenAI " + openAiModel + " unavailable: " + ex.getMessage());
                if (!DEFAULT_OPENAI_MODEL.equals(openAiModel)) {
                    try {
                        return analyzeWithOpenAiModel(report, openAiApiKey, DEFAULT_OPENAI_MODEL, String.join(" | ", failureReasons));
                    } catch (RuntimeException fallbackEx) {
                        failureReasons.add("OpenAI " + DEFAULT_OPENAI_MODEL + " unavailable: " + fallbackEx.getMessage());
                    }
                }
            }
        }

        return fallbackAnalysis(report, "LLM analysis unavailable: " + String.join(" | ", failureReasons));
    }

    private Map<String, Object> analyzeWithGeminiModel(SectorOpportunityReport report, String apiKey, String model, boolean fallbackModel) {
        String prompt = buildPrompt(report, "gemini", model);
        String responseText = callGemini(model, apiKey, prompt);
        Map<String, Object> parsed = parseJsonObject(responseText);
        parsed.put("provider", "gemini");
        parsed.put("model", model);
        parsed.put("generatedAt", Instant.now().toString());
        if (fallbackModel) {
            parsed.put("modelFallbackReason", "Configured Gemini model was unavailable or rate-limited, so the API retried with " + model + ".");
        }
        return parsed;
    }

    private Map<String, Object> analyzeWithOpenAiModel(SectorOpportunityReport report, String apiKey, String model, String providerFallbackReason) {
        String prompt = buildPrompt(report, "openai", model);
        String responseText = callOpenAi(model, apiKey, prompt);
        Map<String, Object> parsed = parseJsonObject(responseText);
        parsed.put("provider", "openai");
        parsed.put("model", model);
        parsed.put("generatedAt", Instant.now().toString());
        if (!providerFallbackReason.isBlank()) {
            parsed.put("providerFallbackReason", "Gemini was unavailable, so the API used OpenAI. Details: " + providerFallbackReason);
        }
        return parsed;
    }

    private String buildPrompt(SectorOpportunityReport report, String provider, String model) {
        String reportJson;
        try {
            Map<String, Object> promptPayload = new LinkedHashMap<>();
            promptPayload.put("requestedSector", report.requestedSector());
            promptPayload.put("matchedSector", report.matchedSector());
            promptPayload.put("generatedAt", report.generatedAt());
            promptPayload.put("analysisMethod", report.rankingMethod());
            promptPayload.put("analyzedCompanies", report.rankedCompanies());
            promptPayload.put("limitations", report.limitations());
            reportJson = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(promptPayload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize sector report for LLM analysis", ex);
        }

        return """
                You are an investment research assistant. Analyze the sector snapshot JSON below.

                Important rules:
                - Return JSON only. No markdown.
                - You are responsible for ranking the analyzedCompanies. Their input order is not the final ranking.
                - Do not invent missing fundamentals. If quarterly income, cash flow, or earnings are null, say they are missing.
                - Treat technical indicators as deterministic inputs already calculated by the system.
                - Treat deterministicSignalScore as one input signal, not as the final rank.
                - Combine technical setup, price action, news headlines, growth/profitability fields when available, and risk.
                - Rank every company in analyzedCompanies exactly once using the symbol from the input.
                - This is educational decision support, not personalized financial advice.

                Required JSON schema:
                {
                  "provider": "%s",
                  "model": "%s",
                  "generatedAt": "ISO-8601 timestamp",
                  "sectorVerdict": "short sector-level verdict",
                  "rankingFeedback": [
                    {
                      "rank": 1,
                      "symbol": "TICKER",
                      "actionLabel": "Strong opportunity | Accumulate slowly | Watch closely | Hold only | Avoid for now",
                      "convictionScore": 0,
                      "riskScore": 0,
                      "whyRankedHere": "brief explanation",
                      "technicalRead": "brief explanation using RSI/MACD/moving averages/volatility",
                      "newsRead": "brief explanation using provided headlines only",
                      "fundamentalRead": "brief explanation; mention missing data if unavailable",
                      "suggestedPosition": "watch only | starter 1%% to 2%% | moderate 2%% to 4%% | high conviction 4%% to 6%%",
                      "biggestRisk": "brief risk",
                      "monitorNext": ["specific monitor item"]
                    }
                  ],
                  "topSuggestion": "single best next action for a disciplined long-term investor",
                  "riskControls": ["risk control"],
                  "dataGaps": ["missing or weak data point"]
                }

                Sector snapshot JSON:
                %s
                """.formatted(provider, model, reportJson);
    }

    private String callOpenAi(String model, String apiKey, String prompt) {
        Map<String, Object> body = Map.of(
                "model", model,
                "input", prompt,
                "text", Map.of("format", Map.of("type", "json_object"))
        );

        String requestBody;
        try {
            requestBody = objectMapper.writeValueAsString(body);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize OpenAI request", ex);
        }

        HttpRequest request = HttpRequest.newBuilder(URI.create(OPENAI_RESPONSES_ENDPOINT))
                .timeout(Duration.ofSeconds(60))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                .build();

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 400) {
                throw new IllegalStateException("OpenAI request failed with status " + response.statusCode());
            }
            JsonNode root = objectMapper.readTree(response.body());
            String outputText = extractOpenAiOutputText(root);
            if (outputText.isBlank()) {
                throw new IllegalStateException("OpenAI returned an empty response");
            }
            return outputText;
        } catch (IOException | InterruptedException ex) {
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new IllegalStateException("Unable to call OpenAI", ex);
        }
    }

    private String extractOpenAiOutputText(JsonNode root) {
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
    }

    private String callGemini(String model, String apiKey, String prompt) {
        Map<String, Object> body = Map.of(
                "contents", List.of(Map.of(
                        "role", "user",
                        "parts", List.of(Map.of("text", prompt))
                )),
                "generationConfig", Map.of(
                        "temperature", 0.2,
                        "responseMimeType", "application/json"
                )
        );

        String requestBody;
        try {
            requestBody = objectMapper.writeValueAsString(body);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize Gemini request", ex);
        }

        String url = GEMINI_ENDPOINT.formatted(encode(model), encode(apiKey));
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(45))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                .build();

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 400) {
                throw new IllegalStateException("Gemini request failed with status " + response.statusCode());
            }
            JsonNode root = objectMapper.readTree(response.body());
            JsonNode text = root.path("candidates").path(0).path("content").path("parts").path(0).path("text");
            if (text.isMissingNode() || text.asText().isBlank()) {
                throw new IllegalStateException("Gemini returned an empty response");
            }
            return text.asText();
        } catch (IOException | InterruptedException ex) {
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new IllegalStateException("Unable to call Gemini", ex);
        }
    }

    /*
     * Kept below this point: JSON parsing and deterministic fallback helpers.
     */

    private Map<String, Object> parseJsonObject(String responseText) {
        String cleaned = responseText.trim();
        if (cleaned.startsWith("```")) {
            cleaned = cleaned.replaceFirst("^```(?:json)?", "").replaceFirst("```$", "").trim();
        }
        try {
            return objectMapper.readValue(cleaned, new TypeReference<>() {
            });
        } catch (JsonProcessingException ex) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("provider", "llm");
            payload.put("generatedAt", Instant.now().toString());
            payload.put("parseWarning", "LLM returned non-JSON text.");
            payload.put("rawText", responseText);
            return payload;
        }
    }

    private Map<String, Object> fallbackAnalysis(SectorOpportunityReport report, String reason) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("provider", "fallback");
        payload.put("generatedAt", Instant.now().toString());
        payload.put("sectorVerdict", "Ranking is based on deterministic market data because LLM analysis was not available.");
        payload.put("rankingFeedback", report.rankedCompanies().stream().map(company -> {
            Map<String, Object> item = new LinkedHashMap<>();
            int rank = report.rankedCompanies().indexOf(company) + 1;
            item.put("rank", rank);
            item.put("symbol", company.symbol());
            item.put("actionLabel", fallbackActionLabel(company.score()));
            item.put("whyRankedHere", company.scoreRationale());
            item.put("suggestedPosition", fallbackPosition(company.score()));
            item.put("biggestRisk", "LLM risk synthesis unavailable; review news, fundamentals, and volatility before acting.");
            return item;
        }).toList());
        payload.put("topSuggestion", "Use this as a watchlist snapshot, then confirm fundamentals and latest filings before making an investment decision.");
        payload.put("riskControls", List.of("Avoid oversized positions when quarterly fundamentals are missing.", "Treat overbought RSI readings as position-sizing risk, not an automatic sell signal."));
        payload.put("dataGaps", List.of(reason));
        return payload;
    }

    private static String fallbackActionLabel(double score) {
        if (score >= 20.0) {
            return "Strong opportunity";
        }
        if (score >= 10.0) {
            return "Accumulate slowly";
        }
        if (score >= 0.0) {
            return "Watch closely";
        }
        return "Avoid for now";
    }

    private static String fallbackPosition(double score) {
        if (score >= 20.0) {
            return "moderate 2% to 4%";
        }
        if (score >= 10.0) {
            return "starter 1% to 2%";
        }
        return "watch only";
    }

    private static String firstPresent(String first, String second) {
        return first == null || first.isBlank() ? second == null ? "" : second : first;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
