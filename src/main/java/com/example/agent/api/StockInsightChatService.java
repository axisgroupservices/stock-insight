package com.example.agent.api;

import com.example.agent.SectorAnalysisAgent;
import com.example.agent.live.service.SingleStockInsightService;
import com.google.adk.agents.RunConfig;
import com.google.adk.events.Event;
import com.google.adk.runner.InMemoryRunner;
import com.google.adk.sessions.Session;
import com.google.genai.types.Content;
import com.google.genai.types.Part;
import io.reactivex.rxjava3.core.Flowable;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class StockInsightChatService {

    private final RunConfig runConfig = RunConfig.builder().build();
    private final InMemoryRunner runner = new InMemoryRunner(SectorAnalysisAgent.ROOT_AGENT);
    private final SingleStockInsightService singleStockInsightService = new SingleStockInsightService();
    private final Map<String, Session> sessionsByClientId = new ConcurrentHashMap<>();
    private static final String PLAIN_TEXT_INSTRUCTION = """
            Answer in plain, easy-to-read conversational text.
            Do not use Markdown, asterisks, hashtags, code blocks, or markdown tables.
            Use short paragraphs and simple numbered lines only when ranking stocks.
            If the user asks to buy, purchase, sell, close, or liquidate a stock, do not say you cannot execute trades.
            Say that the trading UI should create an Alpaca order ticket for explicit confirmation, and keep the rest concise.
            User question:
            """;

    public Map<String, Object> ask(String sessionId, String message) {
        String clientSessionId = normalizeSessionId(sessionId);
        Session session = sessionsByClientId.computeIfAbsent(clientSessionId, this::createSession);

        Content userMessage = Content.fromParts(Part.fromText(buildPrompt(message)));
        Flowable<Event> events = runner.runAsync(session.userId(), session.id(), userMessage, runConfig);

        StringBuilder answer = new StringBuilder();
        events.blockingForEach(event -> {
            if (event.finalResponse()) {
                answer.append(event.stringifyContent());
            }
        });

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sessionId", clientSessionId);
        payload.put("answer", answer.toString().trim());
        payload.put("generatedAt", Instant.now().toString());
        payload.put("source", "stock-insight-adk");
        return payload;
    }

    private String buildPrompt(String message) {
        String resolvedSymbol = resolveLikelySingleStock(message);
        if (resolvedSymbol.isBlank()) {
            return PLAIN_TEXT_INSTRUCTION + message;
        }

        try {
            Map<String, Object> stockData = singleStockInsightService.analyzeStock(resolvedSymbol);
            return PLAIN_TEXT_INSTRUCTION + """
                    
                    Current single-stock data is already fetched below. Use these exact values and headlines
                    as the evidence for the answer. Lead with what changed this week, then explain the setup,
                    news read, risks, and what to watch next.
                    
                    Current stock data:
                    """ + stockData + """
                    
                    User question:
                    """ + message;
        } catch (RuntimeException ignored) {
            return PLAIN_TEXT_INSTRUCTION + message;
        }
    }

    private String resolveLikelySingleStock(String message) {
        String text = message == null ? "" : message.toLowerCase();
        if (text.contains("netflix")) {
            return "NFLX";
        }
        if (text.contains("nvidia")) {
            return "NVDA";
        }
        if (text.contains("apple")) {
            return "AAPL";
        }
        if (text.contains("microsoft")) {
            return "MSFT";
        }
        if (text.contains("tesla")) {
            return "TSLA";
        }
        if (text.contains("amazon")) {
            return "AMZN";
        }
        if (text.contains("meta")) {
            return "META";
        }
        if (text.contains("google") || text.contains("alphabet")) {
            return "GOOGL";
        }

        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("\\b[A-Z]{1,5}\\b")
                .matcher(message == null ? "" : message);
        while (matcher.find()) {
            String candidate = matcher.group();
            if (!java.util.Set.of("I", "A", "AI", "ETF", "USA", "US").contains(candidate)) {
                return candidate;
            }
        }
        return "";
    }

    private Session createSession(String clientSessionId) {
        return runner
                .sessionService()
                .createSession(runner.appName(), "ui-" + clientSessionId)
                .blockingGet();
    }

    private static String normalizeSessionId(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return UUID.randomUUID().toString();
        }
        return sessionId.trim();
    }
}
