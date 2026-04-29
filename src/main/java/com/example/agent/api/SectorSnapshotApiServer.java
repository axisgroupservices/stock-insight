package com.example.agent.api;

import com.example.agent.live.service.SectorShortlistService;
import com.example.agent.persistence.DynamoDbSnapshotStore;
import com.example.agent.snapshot.AnalyzedSectorSnapshotService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

public final class SectorSnapshotApiServer {

    private static final int DEFAULT_PORT = 8080;

    private final AnalyzedSectorSnapshotService snapshotService = new AnalyzedSectorSnapshotService();
    private final DynamoDbSnapshotStore dynamoDbSnapshotStore = new DynamoDbSnapshotStore();
    private final StockInsightChatService chatService = new StockInsightChatService();
    private final TradeIntentExtractionService tradeIntentExtractionService = new TradeIntentExtractionService();
    private final SectorShortlistService sectorShortlistService = new SectorShortlistService();
    private final ObjectMapper objectMapper = new ObjectMapper();

    private SectorSnapshotApiServer() {
    }

    public static void main(String[] args) throws IOException {
        int port = parsePort(args);
        SectorSnapshotApiServer api = new SectorSnapshotApiServer();
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/health", api::handleHealth);
        server.createContext("/stock-insight/health", api::handleHealth);
        server.createContext("/api/chat", api::handleChat);
        server.createContext("/stock-insight/api/chat", api::handleChat);
        server.createContext("/api/trade-intent", api::handleTradeIntent);
        server.createContext("/stock-insight/api/trade-intent", api::handleTradeIntent);
        server.createContext("/api/sector-snapshot", api::handleSectorSnapshot);
        server.createContext("/stock-insight/api/sector-snapshot", api::handleSectorSnapshot);
        server.createContext("/api/sector-shortlist", api::handleSectorShortlist);
        server.createContext("/stock-insight/api/sector-shortlist", api::handleSectorShortlist);
        server.setExecutor(Executors.newFixedThreadPool(6));
        server.start();
        System.out.println("Sector Snapshot API running at http://localhost:" + port);
        System.out.println("Chat: http://localhost:" + port + "/api/chat");
        System.out.println("Example: http://localhost:" + port + "/api/sector-snapshot?sectors=artificial%20intelligence,semiconductors&limit=5");
    }

    private void handleHealth(HttpExchange exchange) throws IOException {
        if (handleCors(exchange)) {
            return;
        }
        writeJson(exchange, 200, Map.of("status", "ok"));
    }

    private void handleChat(HttpExchange exchange) throws IOException {
        if (handleCors(exchange)) {
            return;
        }
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            writeJson(exchange, 405, Map.of("error", "Only POST is supported."));
            return;
        }

        Map<String, Object> request;
        try {
            request = objectMapper.readValue(exchange.getRequestBody(), Map.class);
        } catch (RuntimeException ex) {
            writeJson(exchange, 400, Map.of("error", "Request body must be valid JSON."));
            return;
        }

        String message = stringValue(request.get("message"));
        if (message.isBlank()) {
            writeJson(exchange, 400, Map.of("error", "Field 'message' is required."));
            return;
        }

        try {
            writeJson(exchange, 200, chatService.ask(stringValue(request.get("sessionId")), message));
        } catch (RuntimeException ex) {
            writeJson(exchange, 500, Map.of(
                    "error", "Unable to run stock insight chat.",
                    "message", ex.getMessage()
            ));
        }
    }

    private void handleTradeIntent(HttpExchange exchange) throws IOException {
        if (handleCors(exchange)) {
            return;
        }
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            writeJson(exchange, 405, Map.of("error", "Only POST is supported."));
            return;
        }

        Map<String, Object> request;
        try {
            request = objectMapper.readValue(exchange.getRequestBody(), Map.class);
        } catch (RuntimeException ex) {
            writeJson(exchange, 400, Map.of("error", "Request body must be valid JSON."));
            return;
        }

        String message = stringValue(request.get("message"));
        if (message.isBlank()) {
            writeJson(exchange, 400, Map.of("error", "Field 'message' is required."));
            return;
        }

        try {
            writeJson(exchange, 200, tradeIntentExtractionService.extract(message));
        } catch (RuntimeException ex) {
            writeJson(exchange, 500, Map.of(
                    "error", "Unable to extract trade intent.",
                    "message", ex.getMessage()
            ));
        }
    }

    private void handleSectorSnapshot(HttpExchange exchange) throws IOException {
        if (handleCors(exchange)) {
            return;
        }
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            writeJson(exchange, 405, Map.of("error", "Only GET is supported."));
            return;
        }

        Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
        List<String> sectors = parseSectors(query.getOrDefault("sectors", ""));
        if (sectors.isEmpty()) {
            writeJson(exchange, 400, Map.of(
                    "error", "Query parameter 'sectors' is required.",
                    "example", "/api/sector-snapshot?sectors=artificial%20intelligence,semiconductors&limit=5"
            ));
            return;
        }

        int limit = parseLimit(query.get("limit"));
        boolean includeGemini = !"false".equalsIgnoreCase(query.getOrDefault("llm", "true"));
        boolean persist = "true".equalsIgnoreCase(query.getOrDefault("persist", "false"));
        boolean refresh = "true".equalsIgnoreCase(query.getOrDefault("refresh", "false"));

        try {
            if (!refresh) {
                java.util.Optional<Map<String, Object>> latest = dynamoDbSnapshotStore.loadLatest(sectors, limit);
                if (latest.isPresent()) {
                    writeJson(exchange, 200, latest.get());
                    return;
                }
            }

            Map<String, Object> payload = snapshotService.buildAnalyzedSnapshotMap(sectors, limit, includeGemini);
            if (persist || refresh) {
                payload.put("dynamoDbWrite", dynamoDbSnapshotStore.saveLatest(payload, "on-demand-api", sectors, limit));
            }
            writeJson(exchange, 200, payload);
        } catch (RuntimeException ex) {
            writeJson(exchange, 500, Map.of(
                    "error", "Unable to build sector snapshot.",
                    "message", ex.getMessage()
            ));
        }
    }

    private void handleSectorShortlist(HttpExchange exchange) throws IOException {
        if (handleCors(exchange)) {
            return;
        }
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            writeJson(exchange, 405, Map.of("error", "Only GET is supported."));
            return;
        }

        Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
        String sector = query.getOrDefault("sector", "").trim();
        if (sector.isBlank()) {
            writeJson(exchange, 400, Map.of(
                    "error", "Query parameter 'sector' is required.",
                    "example", "/api/sector-shortlist?sector=energy&criterion=sma_strength&limit=10"
            ));
            return;
        }
        String criterion = query.getOrDefault("criterion", SectorShortlistService.DEFAULT_CRITERION);
        int limit = parseLimit(query.get("limit"));

        try {
            writeJson(exchange, 200, sectorShortlistService.shortlist(sector, criterion, limit));
        } catch (IllegalArgumentException ex) {
            writeJson(exchange, 400, Map.of("error", ex.getMessage()));
        } catch (RuntimeException ex) {
            writeJson(exchange, 500, Map.of(
                    "error", "Unable to build sector shortlist.",
                    "message", ex.getMessage()
            ));
        }
    }

    private boolean handleCors(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().add("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        exchange.getResponseHeaders().add("Access-Control-Allow-Headers", "Content-Type");
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(204, -1);
            return true;
        }
        return false;
    }

    private void writeJson(HttpExchange exchange, int status, Object payload) throws IOException {
        byte[] body = objectMapper.writerWithDefaultPrettyPrinter()
                .writeValueAsString(payload)
                .getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(status, body.length);
        try (OutputStream outputStream = exchange.getResponseBody()) {
            outputStream.write(body);
        }
    }

    private static Map<String, String> parseQuery(String rawQuery) {
        Map<String, String> query = new LinkedHashMap<>();
        if (rawQuery == null || rawQuery.isBlank()) {
            return query;
        }
        for (String pair : rawQuery.split("&")) {
            int separator = pair.indexOf('=');
            if (separator < 0) {
                query.put(decode(pair), "");
            } else {
                query.put(decode(pair.substring(0, separator)), decode(pair.substring(separator + 1)));
            }
        }
        return query;
    }

    private static List<String> parseSectors(String rawSectors) {
        return Arrays.stream(rawSectors.split(","))
                .map(String::trim)
                .filter(value -> !value.isBlank())
                .distinct()
                .toList();
    }

    private static int parseLimit(String rawLimit) {
        if (rawLimit == null || rawLimit.isBlank()) {
            return 5;
        }
        try {
            return Math.max(1, Math.min(Integer.parseInt(rawLimit), 10));
        } catch (NumberFormatException ignored) {
            return 5;
        }
    }

    private static int parsePositiveInt(String value, int fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Math.max(0, Integer.parseInt(value.trim()));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static int parsePort(String[] args) {
        if (args.length == 0 || args[0].isBlank()) {
            return parsePositiveInt(System.getenv("PORT"), DEFAULT_PORT);
        }
        try {
            return Integer.parseInt(args[0]);
        } catch (NumberFormatException ignored) {
            return DEFAULT_PORT;
        }
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    private static String stringValue(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }
}
