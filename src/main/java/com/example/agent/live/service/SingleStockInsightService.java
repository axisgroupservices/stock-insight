package com.example.agent.live.service;

import com.example.agent.live.YahooFinanceClient;
import com.example.agent.live.model.CompanyOverview;
import com.example.agent.live.model.CompanyQuote;
import com.example.agent.live.model.NewsHeadline;
import com.example.agent.technical.TechnicalIndicatorService;
import com.example.agent.technical.model.DailyPriceBar;
import com.example.agent.technical.model.TechnicalIndicators;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class SingleStockInsightService {

    private final YahooFinanceClient marketDataClient = new YahooFinanceClient();
    private final TechnicalIndicatorService technicalIndicatorService = new TechnicalIndicatorService();

    public Map<String, Object> analyzeStock(String rawSymbolOrName) {
        String symbol = resolveSymbol(rawSymbolOrName);
        CompanyQuote quote = marketDataClient.getQuote(symbol);
        CompanyOverview overview = marketDataClient.getOverview(symbol);
        List<DailyPriceBar> bars = marketDataClient.getDailyPriceHistory(symbol, 252);
        TechnicalIndicators technicals = technicalIndicatorService.calculate(symbol, bars);
        List<NewsHeadline> headlines = marketDataClient.getRecentNews(symbol, 5);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("symbol", symbol);
        payload.put("generatedAt", Instant.now().toString());
        payload.put("quote", quote);
        payload.put("overview", overview);
        payload.put("priceAction", priceAction(bars));
        payload.put("technicalIndicators", technicals);
        payload.put("recentNews", headlines);
        payload.put("dataNotes", List.of(
                "Quote, chart, profile, and fallback news are sourced from Yahoo Finance public endpoints where available.",
                "News may use Finnhub or NewsAPI when keys are configured, otherwise Yahoo Finance search headlines are used.",
                "This is current market-data synthesis, not personalized financial advice."
        ));
        return payload;
    }

    public String resolveSymbol(String rawSymbolOrName) {
        String value = rawSymbolOrName == null ? "" : rawSymbolOrName.trim();
        if (value.isBlank()) {
            throw new IllegalArgumentException("A stock ticker or company name is required.");
        }

        String normalized = value.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9 .-]", " ")
                .replaceAll("\\s+", " ")
                .trim();

        Map<String, String> knownNames = Map.ofEntries(
                Map.entry("netflix", "NFLX"),
                Map.entry("netflix inc", "NFLX"),
                Map.entry("nvidia", "NVDA"),
                Map.entry("nvidia corporation", "NVDA"),
                Map.entry("apple", "AAPL"),
                Map.entry("apple inc", "AAPL"),
                Map.entry("microsoft", "MSFT"),
                Map.entry("microsoft corporation", "MSFT"),
                Map.entry("tesla", "TSLA"),
                Map.entry("tesla inc", "TSLA"),
                Map.entry("amazon", "AMZN"),
                Map.entry("amazon.com", "AMZN"),
                Map.entry("meta", "META"),
                Map.entry("meta platforms", "META"),
                Map.entry("google", "GOOGL"),
                Map.entry("alphabet", "GOOGL"),
                Map.entry("palantir", "PLTR"),
                Map.entry("broadcom", "AVGO")
        );
        if (knownNames.containsKey(normalized)) {
            return knownNames.get(normalized);
        }

        String tickerCandidate = normalized.toUpperCase(Locale.ROOT);
        if (tickerCandidate.matches("[A-Z][A-Z0-9.-]{0,9}")) {
            return tickerCandidate;
        }

        for (Map.Entry<String, String> entry : knownNames.entrySet()) {
            if (normalized.contains(entry.getKey())) {
                return entry.getValue();
            }
        }

        throw new IllegalArgumentException("Could not resolve a ticker from: " + rawSymbolOrName);
    }

    private static Map<String, Object> priceAction(List<DailyPriceBar> bars) {
        Map<String, Object> data = new LinkedHashMap<>();
        if (bars == null || bars.isEmpty()) {
            data.put("status", "unavailable");
            return data;
        }

        DailyPriceBar latest = bars.get(bars.size() - 1);
        data.put("latestClose", latest.close());
        data.put("latestVolume", latest.volume());
        data.put("latestDate", latest.date());
        data.put("oneWeekChangePercent", percentChangeFromLookback(bars, 5));
        data.put("oneMonthChangePercent", percentChangeFromLookback(bars, 21));
        data.put("threeMonthChangePercent", percentChangeFromLookback(bars, 63));
        data.put("yearToDateChangePercent", percentChangeFromStartOfYear(bars));
        return data;
    }

    private static double percentChangeFromLookback(List<DailyPriceBar> bars, int lookbackTradingDays) {
        int latestIndex = bars.size() - 1;
        int priorIndex = Math.max(0, latestIndex - lookbackTradingDays);
        return percentChange(bars.get(priorIndex).close(), bars.get(latestIndex).close());
    }

    private static double percentChangeFromStartOfYear(List<DailyPriceBar> bars) {
        String currentYear = Instant.now().toString().substring(0, 4);
        DailyPriceBar first = bars.stream()
                .filter(bar -> bar.date().startsWith(currentYear))
                .findFirst()
                .orElse(bars.get(0));
        return percentChange(first.close(), bars.get(bars.size() - 1).close());
    }

    private static double percentChange(double start, double end) {
        if (start <= 0.0) {
            return 0.0;
        }
        return ((end - start) / start) * 100.0;
    }
}
