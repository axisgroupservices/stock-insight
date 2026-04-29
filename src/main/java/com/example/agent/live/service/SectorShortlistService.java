package com.example.agent.live.service;

import com.example.agent.live.YahooFinanceClient;
import com.example.agent.live.model.StockUniverseEntry;
import com.example.agent.sector.SectorBrief;
import com.example.agent.sector.SectorFrameworkService;
import com.example.agent.technical.TechnicalIndicatorService;
import com.example.agent.technical.model.TechnicalIndicators;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Produces a ranked shortlist of stocks within a sector, scored by how strongly
 * the latest close sits above its 20-day and 50-day moving averages.
 *
 * <p>Used by the chat router so a question like "buy 10 energy stocks which
 * moving averages are high" can be answered with a concrete ranked list of
 * candidates that the user picks one from.
 */
public final class SectorShortlistService {

    public static final String DEFAULT_CRITERION = "sma_strength";

    private static final int PRICE_HISTORY_DAYS = 252;
    private static final int MIN_LIMIT = 1;
    private static final int MAX_LIMIT = 25;

    private final SectorFrameworkService frameworkService = new SectorFrameworkService();
    private final SectorUniverseService universeService = new SectorUniverseService();
    private final YahooFinanceClient marketDataClient = new YahooFinanceClient();
    private final TechnicalIndicatorService technicalIndicatorService = new TechnicalIndicatorService();

    public Map<String, Object> shortlist(String sectorRequest, String criterion, int requestedLimit) {
        if (sectorRequest == null || sectorRequest.isBlank()) {
            throw new IllegalArgumentException("Field 'sector' is required.");
        }
        String resolvedCriterion = normalizeCriterion(criterion);
        int limit = Math.max(MIN_LIMIT, Math.min(requestedLimit, MAX_LIMIT));

        SectorBrief brief = frameworkService.getSectorBrief(sectorRequest);
        String matchedSector = brief.matchedSector();
        List<StockUniverseEntry> candidates = universeService.findCandidates(matchedSector.toLowerCase(Locale.US));
        if (candidates.isEmpty()) {
            return baseResponse(sectorRequest, matchedSector, resolvedCriterion, limit, List.of(),
                    "No live stock universe is configured yet for " + matchedSector + ".");
        }

        List<Map<String, Object>> ranked = new ArrayList<>();
        for (StockUniverseEntry candidate : candidates) {
            TechnicalIndicators indicators = tryGetTechnicalIndicators(candidate.symbol());
            if (indicators == null || "insufficient-data".equals(indicators.trendLabel())) {
                continue;
            }
            ranked.add(scoreCandidate(candidate, indicators));
        }

        Comparator<Map<String, Object>> bySmaStrength = Comparator
                .comparingDouble(row -> ((Number) row.getOrDefault("smaStrengthScore", 0.0)).doubleValue());
        Comparator<Map<String, Object>> byTechnicalScore = Comparator
                .comparingDouble(row -> ((Number) row.getOrDefault("technicalScore", 0.0)).doubleValue());
        ranked.sort(bySmaStrength.reversed().thenComparing(byTechnicalScore.reversed()));

        List<Map<String, Object>> top = new ArrayList<>(ranked.subList(0, Math.min(limit, ranked.size())));
        for (int index = 0; index < top.size(); index++) {
            top.get(index).put("rank", index + 1);
        }

        String note = top.isEmpty()
                ? "Live technical indicators were not available for any " + matchedSector + " candidates."
                : null;
        return baseResponse(sectorRequest, matchedSector, resolvedCriterion, limit, top, note);
    }

    private Map<String, Object> scoreCandidate(StockUniverseEntry entry, TechnicalIndicators indicators) {
        double price = indicators.latestClose();
        double sma20 = indicators.sma20();
        double sma50 = indicators.sma50();
        double sma20Premium = sma20 > 0 ? (price - sma20) / sma20 : 0.0;
        double sma50Premium = sma50 > 0 ? (price - sma50) / sma50 : 0.0;
        // Reward stocks that sit comfortably above BOTH moving averages.
        double smaStrengthScore = sma20Premium + sma50Premium;

        Map<String, Object> row = new LinkedHashMap<>();
        row.put("symbol", entry.symbol());
        row.put("companyName", entry.companyName());
        row.put("price", round(price, 2));
        row.put("sma20", round(sma20, 2));
        row.put("sma50", round(sma50, 2));
        row.put("sma20PremiumPct", round(sma20Premium * 100.0, 2));
        row.put("sma50PremiumPct", round(sma50Premium * 100.0, 2));
        row.put("smaStrengthScore", round(smaStrengthScore, 4));
        row.put("technicalScore", round(indicators.technicalScore(), 1));
        row.put("trendLabel", indicators.trendLabel());
        row.put("summary", buildSummary(price, sma20, sma50, sma20Premium, sma50Premium, indicators.trendLabel()));
        return row;
    }

    private static String buildSummary(double price, double sma20, double sma50,
                                       double sma20Premium, double sma50Premium, String trend) {
        String trendCopy = trend == null || trend.isBlank() ? "trend mixed" : trend;
        if (sma20 <= 0 && sma50 <= 0) {
            return "Trend " + trendCopy + ", insufficient SMA history.";
        }
        StringBuilder sb = new StringBuilder("Trend ").append(trendCopy).append(", ");
        if (sma20 > 0) {
            sb.append(sma20Premium >= 0 ? "above " : "below ")
              .append("SMA20 by ")
              .append(formatPct(Math.abs(sma20Premium)));
        }
        if (sma50 > 0) {
            if (sma20 > 0) {
                sb.append(" and ");
            }
            sb.append(sma50Premium >= 0 ? "above " : "below ")
              .append("SMA50 by ")
              .append(formatPct(Math.abs(sma50Premium)));
        }
        sb.append(".");
        return sb.toString();
    }

    private TechnicalIndicators tryGetTechnicalIndicators(String symbol) {
        try {
            return technicalIndicatorService.calculate(symbol, marketDataClient.getDailyPriceHistory(symbol, PRICE_HISTORY_DAYS));
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static String normalizeCriterion(String criterion) {
        if (criterion == null || criterion.isBlank()) {
            return DEFAULT_CRITERION;
        }
        String normalized = criterion.toLowerCase(Locale.US).trim().replace('-', '_').replace(' ', '_');
        return switch (normalized) {
            case "sma", "moving_average", "moving_averages", "sma_strength", "sma20", "sma50" -> "sma_strength";
            case "trend", "technical", "technical_score" -> "technical_score";
            default -> normalized;
        };
    }

    private static Map<String, Object> baseResponse(String requestedSector, String matchedSector, String criterion,
                                                    int limit, List<Map<String, Object>> candidates, String note) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("sector", requestedSector);
        response.put("matchedSector", matchedSector);
        response.put("criterion", criterion);
        response.put("limit", limit);
        response.put("candidates", candidates);
        response.put("generatedAt", Instant.now().toString());
        if (note != null) {
            response.put("note", note);
        }
        return response;
    }

    private static double round(double value, int decimals) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return 0.0;
        }
        double factor = Math.pow(10, decimals);
        return Math.round(value * factor) / factor;
    }

    private static String formatPct(double decimal) {
        return String.format(Locale.US, "%.1f%%", decimal * 100.0);
    }
}
