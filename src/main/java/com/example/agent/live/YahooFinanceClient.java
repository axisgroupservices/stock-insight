package com.example.agent.live;

import com.example.agent.config.EnvLoader;
import com.example.agent.live.model.CompanyOverview;
import com.example.agent.live.model.CompanyQuote;
import com.example.agent.live.model.LatestEarningsSnapshot;
import com.example.agent.live.model.NewsHeadline;
import com.example.agent.live.model.QuarterlyCashFlowSnapshot;
import com.example.agent.live.model.QuarterlyIncomeSnapshot;
import com.example.agent.technical.model.DailyPriceBar;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

public final class YahooFinanceClient {

    private static final String YAHOO_CHART_URL = "https://query1.finance.yahoo.com/v8/finance/chart/";
    private static final String YAHOO_SUMMARY_URL = "https://query1.finance.yahoo.com/v10/finance/quoteSummary/";
    private static final String YAHOO_SEARCH_URL = "https://query1.finance.yahoo.com/v1/finance/search";
    private static final String FINNHUB_BASE_URL = "https://finnhub.io/api/v1";
    private static final String NEWS_API_URL = "https://newsapi.org/v2/everything";

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Path diskCacheDir = Path.of(".cache", "market-data");

    public CompanyQuote getQuote(String symbol) {
        JsonNode result = chartResult(symbol, "5d", "1d");
        JsonNode meta = result.path("meta");
        double price = parseDouble(meta.path("regularMarketPrice").asText());
        double previousClose = parseDouble(meta.path("chartPreviousClose").asText());
        double changePercent = previousClose > 0 ? ((price - previousClose) / previousClose) * 100.0 : 0.0;
        JsonNode timestamps = result.path("timestamp");
        String latestTradingDay = timestamps.size() > 0 ? Instant.ofEpochSecond(timestamps.get(timestamps.size() - 1).asLong()).toString() : "";

        long volume = 0L;
        JsonNode volumes = result.path("indicators").path("quote").path(0).path("volume");
        if (volumes.size() > 0 && !volumes.get(volumes.size() - 1).isNull()) {
            volume = volumes.get(volumes.size() - 1).asLong();
        }

        return new CompanyQuote(symbol, price, changePercent, volume, latestTradingDay);
    }

    public CompanyOverview getOverview(String symbol) {
        try {
            JsonNode root = fetchJson(
                    YAHOO_SUMMARY_URL + encode(symbol) + "?modules=summaryProfile,price,financialData,defaultKeyStatistics",
                    "yahoo-summary-" + symbol,
                    Duration.ofDays(3)
            );
            JsonNode result = root.path("quoteSummary").path("result").path(0);
            if (result.isMissingNode() || result.isNull()) {
                return fallbackOverview(symbol);
            }
            JsonNode price = result.path("price");
            JsonNode profile = result.path("summaryProfile");
            JsonNode financialData = result.path("financialData");
            JsonNode stats = result.path("defaultKeyStatistics");

            double currentPrice = raw(financialData.path("currentPrice"));
            double targetPrice = raw(financialData.path("targetMeanPrice"));
            double forwardPe = raw(stats.path("forwardPE"));
            double pegRatio = raw(stats.path("pegRatio"));

            return new CompanyOverview(
                    symbol,
                    price.path("longName").asText(price.path("shortName").asText(symbol)),
                    profile.path("longBusinessSummary").asText(""),
                    price.path("exchangeName").asText(""),
                    profile.path("sector").asText(""),
                    profile.path("industry").asText(""),
                    longRaw(price.path("marketCap")),
                    forwardPe,
                    pegRatio,
                    raw(financialData.path("profitMargins")),
                    raw(financialData.path("operatingMargins")),
                    raw(financialData.path("revenueGrowth")),
                    raw(financialData.path("earningsGrowth")),
                    targetPrice > 0 ? targetPrice : currentPrice,
                    raw(stats.path("beta"))
            );
        } catch (RuntimeException ex) {
            return fallbackOverview(symbol);
        }
    }

    public List<DailyPriceBar> getDailyPriceHistory(String symbol, int limit) {
        JsonNode result = chartResult(symbol, "1y", "1d");
        JsonNode timestamps = result.path("timestamp");
        JsonNode quotes = result.path("indicators").path("quote").path(0);
        JsonNode opens = quotes.path("open");
        JsonNode highs = quotes.path("high");
        JsonNode lows = quotes.path("low");
        JsonNode closes = quotes.path("close");
        JsonNode volumes = quotes.path("volume");

        List<DailyPriceBar> bars = new ArrayList<>();
        for (int i = 0; i < timestamps.size(); i++) {
            if (isMissing(closes, i)) {
                continue;
            }
            bars.add(new DailyPriceBar(
                    Instant.ofEpochSecond(timestamps.get(i).asLong()).toString(),
                    doubleAt(opens, i),
                    doubleAt(highs, i),
                    doubleAt(lows, i),
                    doubleAt(closes, i),
                    longAt(volumes, i)
            ));
        }

        bars.sort(Comparator.comparing(DailyPriceBar::date));
        int fromIndex = Math.max(0, bars.size() - Math.max(limit, 60));
        return bars.subList(fromIndex, bars.size());
    }

    public List<NewsHeadline> getRecentNews(String symbol, int limit) {
        List<NewsHeadline> finnhubNews = getFinnhubNews(symbol, limit);
        if (!finnhubNews.isEmpty()) {
            return finnhubNews;
        }

        List<NewsHeadline> newsApiNews = getNewsApiNews(symbol, limit);
        if (!newsApiNews.isEmpty()) {
            return newsApiNews;
        }

        return getYahooNews(symbol, limit);
    }

    public QuarterlyIncomeSnapshot getLatestQuarterIncome(String symbol) {
        return null;
    }

    public QuarterlyCashFlowSnapshot getLatestQuarterCashFlow(String symbol) {
        return null;
    }

    public LatestEarningsSnapshot getLatestEarnings(String symbol) {
        return null;
    }

    private JsonNode chartResult(String symbol, String range, String interval) {
        JsonNode root = fetchJson(
                YAHOO_CHART_URL + encode(symbol) + "?range=" + encode(range) + "&interval=" + encode(interval),
                "yahoo-chart-" + symbol + "-" + range + "-" + interval,
                Duration.ofHours(6)
        );
        JsonNode result = root.path("chart").path("result").path(0);
        if (result.isMissingNode() || result.isNull()) {
            throw new IllegalStateException("Yahoo Finance returned no chart data for " + symbol);
        }
        return result;
    }

    private List<NewsHeadline> getFinnhubNews(String symbol, int limit) {
        String apiKey = EnvLoader.get("FINNHUB_API_KEY");
        if (apiKey == null || apiKey.isBlank()) {
            return List.of();
        }

        String to = java.time.LocalDate.now().toString();
        String from = java.time.LocalDate.now().minusDays(14).toString();
        JsonNode root = fetchJson(FINNHUB_BASE_URL + "/company-news?" + encodeParams(Map.of(
                "symbol", symbol,
                "from", from,
                "to", to,
                "token", apiKey
        )), "finnhub-news-" + symbol, Duration.ofHours(6));

        List<NewsHeadline> headlines = new ArrayList<>();
        for (JsonNode item : root) {
            headlines.add(new NewsHeadline(
                    item.path("headline").asText(""),
                    item.path("source").asText("Finnhub"),
                    item.path("datetime").isNumber() ? Instant.ofEpochSecond(item.path("datetime").asLong()).toString() : "",
                    item.path("url").asText(""),
                    item.path("summary").asText(""),
                    "",
                    0.0
            ));
        }
        return headlines.stream().limit(limit).toList();
    }

    private List<NewsHeadline> getNewsApiNews(String symbol, int limit) {
        String apiKey = EnvLoader.get("NEWS_API_KEY");
        if (apiKey == null || apiKey.isBlank()) {
            return List.of();
        }

        JsonNode root = fetchJson(NEWS_API_URL + "?" + encodeParams(Map.of(
                "q", symbol + " stock",
                "language", "en",
                "sortBy", "publishedAt",
                "pageSize", String.valueOf(Math.max(limit, 3)),
                "apiKey", apiKey
        )), "newsapi-" + symbol, Duration.ofHours(6));

        List<NewsHeadline> headlines = new ArrayList<>();
        for (JsonNode item : root.path("articles")) {
            headlines.add(new NewsHeadline(
                    item.path("title").asText(""),
                    item.path("source").path("name").asText("NewsAPI"),
                    item.path("publishedAt").asText(""),
                    item.path("url").asText(""),
                    item.path("description").asText(""),
                    "",
                    0.0
            ));
        }
        return headlines.stream().limit(limit).toList();
    }

    private List<NewsHeadline> getYahooNews(String symbol, int limit) {
        JsonNode root = fetchJson(
                YAHOO_SEARCH_URL + "?q=" + encode(symbol) + "&quotesCount=1&newsCount=" + Math.max(limit, 3),
                "yahoo-news-" + symbol,
                Duration.ofHours(6)
        );
        List<NewsHeadline> headlines = new ArrayList<>();
        for (JsonNode item : root.path("news")) {
            headlines.add(new NewsHeadline(
                    item.path("title").asText(""),
                    item.path("publisher").asText("Yahoo Finance"),
                    item.path("providerPublishTime").isNumber() ? Instant.ofEpochSecond(item.path("providerPublishTime").asLong()).toString() : "",
                    item.path("link").asText(""),
                    "",
                    "",
                    0.0
            ));
        }
        return headlines.stream().limit(limit).toList();
    }

    private CompanyOverview fallbackOverview(String symbol) {
        JsonNode quote = fetchJson(
                YAHOO_SEARCH_URL + "?q=" + encode(symbol) + "&quotesCount=1&newsCount=0",
                "yahoo-search-overview-" + symbol,
                Duration.ofDays(3)
        ).path("quotes").path(0);
        String companyName = quote.path("longname").asText(quote.path("shortname").asText(symbol));
        String exchange = quote.path("exchDisp").asText(quote.path("exchange").asText(""));
        String sector = quote.path("sectorDisp").asText(quote.path("sector").asText(""));
        String industry = quote.path("industryDisp").asText(quote.path("industry").asText(""));

        return new CompanyOverview(
                symbol,
                companyName.isBlank() ? symbol : companyName,
                "",
                exchange,
                sector,
                industry,
                0L,
                0.0,
                0.0,
                0.0,
                0.0,
                0.0,
                0.0,
                0.0,
                0.0
        );
    }

    private JsonNode fetchJson(String url, String cacheKey, Duration ttl) {
        JsonNode cached = readDiskCache(cacheKey, ttl);
        if (cached != null) {
            return cached;
        }

        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .header("User-Agent", "Mozilla/5.0")
                .GET()
                .build();
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 400) {
                throw new IllegalStateException("Market data request failed with status " + response.statusCode());
            }
            JsonNode payload = objectMapper.readTree(response.body());
            writeDiskCache(cacheKey, payload);
            return payload;
        } catch (IOException | InterruptedException ex) {
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new IllegalStateException("Unable to fetch market data", ex);
        }
    }

    private JsonNode readDiskCache(String cacheKey, Duration ttl) {
        try {
            Path file = cacheFile(cacheKey);
            if (!Files.exists(file)) {
                return null;
            }
            CachedFilePayload payload = objectMapper.readValue(Files.readString(file), CachedFilePayload.class);
            Instant fetchedAt = Instant.parse(payload.fetchedAt());
            if (Duration.between(fetchedAt, Instant.now()).compareTo(ttl) > 0) {
                return null;
            }
            return objectMapper.readTree(payload.payload());
        } catch (Exception ignored) {
            return null;
        }
    }

    private void writeDiskCache(String cacheKey, JsonNode payload) {
        try {
            Files.createDirectories(diskCacheDir);
            CachedFilePayload wrapper = new CachedFilePayload(Instant.now().toString(), objectMapper.writeValueAsString(payload));
            Files.writeString(cacheFile(cacheKey), objectMapper.writeValueAsString(wrapper));
        } catch (Exception ignored) {
            // Best effort cache.
        }
    }

    private Path cacheFile(String cacheKey) {
        return diskCacheDir.resolve(Integer.toHexString(cacheKey.hashCode()) + ".json");
    }

    private static String encodeParams(Map<String, String> params) {
        StringJoiner joiner = new StringJoiner("&");
        params.forEach((key, value) -> joiner.add(encode(key) + "=" + encode(value)));
        return joiner.toString();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static double raw(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return 0.0;
        }
        if (node.has("raw")) {
            return node.path("raw").asDouble(0.0);
        }
        return node.asDouble(0.0);
    }

    private static double parseDouble(String value) {
        if (value == null || value.isBlank()) {
            return 0.0;
        }
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException ex) {
            return 0.0;
        }
    }

    private static double doubleAt(JsonNode array, int index) {
        return isMissing(array, index) ? 0.0 : array.get(index).asDouble(0.0);
    }

    private static long longAt(JsonNode array, int index) {
        return isMissing(array, index) ? 0L : array.get(index).asLong(0L);
    }

    private static long longRaw(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return 0L;
        }
        if (node.has("raw")) {
            return node.path("raw").asLong(0L);
        }
        return node.asLong(0L);
    }

    private static boolean isMissing(JsonNode array, int index) {
        return array == null || index >= array.size() || array.get(index).isNull();
    }

    private record CachedFilePayload(String fetchedAt, String payload) {
    }
}
