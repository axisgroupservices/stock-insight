package com.example.agent.live.service;

import com.example.agent.live.YahooFinanceClient;
import com.example.agent.live.model.CompanyOverview;
import com.example.agent.live.model.CompanyQuote;
import com.example.agent.live.model.CompanySnapshot;
import com.example.agent.live.model.LatestEarningsSnapshot;
import com.example.agent.live.model.NewsHeadline;
import com.example.agent.live.model.QuarterlyCashFlowSnapshot;
import com.example.agent.live.model.QuarterlyIncomeSnapshot;
import com.example.agent.live.model.SectorOpportunityReport;
import com.example.agent.live.model.StockUniverseEntry;
import com.example.agent.sector.SectorBrief;
import com.example.agent.sector.SectorFrameworkService;
import com.example.agent.technical.TechnicalIndicatorService;
import com.example.agent.technical.model.TechnicalIndicators;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public final class SectorOpportunityService {

    private final SectorFrameworkService frameworkService = new SectorFrameworkService();
    private final SectorUniverseService universeService = new SectorUniverseService();
    private final YahooFinanceClient marketDataClient = new YahooFinanceClient();
    private final TechnicalIndicatorService technicalIndicatorService = new TechnicalIndicatorService();

    public SectorOpportunityReport analyzeSector(String sector, int requestedLimit) {
        int limit = Math.max(1, Math.min(requestedLimit, 10));
        SectorBrief brief = frameworkService.getSectorBrief(sector);
        List<StockUniverseEntry> candidates = universeService.findCandidates(brief.matchedSector().toLowerCase());
        if (candidates.isEmpty()) {
            throw new IllegalStateException("No live stock universe is configured yet for " + brief.matchedSector());
        }

        List<CompanySnapshot> prelimSnapshots = new ArrayList<>();
        int candidatePoolSize = Math.min(candidates.size(), limit);
        for (StockUniverseEntry candidate : candidates.subList(0, candidatePoolSize)) {
            CompanyOverview overview = tryGetOverview(candidate.symbol());
            if (overview == null) {
                continue;
            }
            CompanyQuote quote = tryGetQuote(candidate.symbol());
            TechnicalIndicators technicalIndicators = tryGetTechnicalIndicators(candidate.symbol());
            List<NewsHeadline> headlines = tryGetRecentNews(candidate.symbol(), 2);
            double score = score(quote, overview, headlines, technicalIndicators);
            prelimSnapshots.add(new CompanySnapshot(
                    candidate.symbol(),
                    overview.companyName().isBlank() ? candidate.companyName() : overview.companyName(),
                    quote,
                    overview,
                    technicalIndicators,
                    null,
                    null,
                    null,
                    headlines,
                    score,
                    buildRationale(overview, headlines, technicalIndicators, null, null)
            ));
        }

        if (prelimSnapshots.isEmpty()) {
            throw new IllegalStateException("No sector candidates could be analyzed from the configured market data providers.");
        }

        List<CompanySnapshot> analyzedCompanies = prelimSnapshots.stream()
                .map(this::enrichSnapshot)
                .toList();

        return new SectorOpportunityReport(
                sector,
                brief.matchedSector(),
                Instant.now().toString(),
                "Java computes deterministic company metrics only; Gemini ranks and explains the companies using those numbers plus headlines.",
                analyzedCompanies,
                List.of(
                        "Live ranking quality depends on the freshness and coverage of Yahoo Finance, Finnhub, and NewsAPI data where configured.",
                        "Yahoo Finance is unofficial, so production use should add paid market data and official SEC filings as confirmation sources.",
                        "The analyzed company order is the curated universe order, not a Java buy ranking.",
                        "This tool uses current public data, but the final explanation is still a model synthesis rather than personalized investment advice."
                )
        );
    }

    private CompanySnapshot enrichSnapshot(CompanySnapshot preliminary) {
        QuarterlyIncomeSnapshot income = tryGetLatestQuarterIncome(preliminary.symbol());
        QuarterlyCashFlowSnapshot cashFlow = tryGetLatestQuarterCashFlow(preliminary.symbol());
        LatestEarningsSnapshot earnings = tryGetLatestEarnings(preliminary.symbol());

        return new CompanySnapshot(
                preliminary.symbol(),
                preliminary.companyName(),
                preliminary.quote(),
                preliminary.overview(),
                preliminary.technicalIndicators(),
                income,
                cashFlow,
                earnings,
                preliminary.newsHeadlines(),
                preliminary.score(),
                buildRationale(preliminary.overview(), preliminary.newsHeadlines(), preliminary.technicalIndicators(), income, earnings)
        );
    }

    private CompanyOverview tryGetOverview(String symbol) {
        try {
            return marketDataClient.getOverview(symbol);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private CompanyQuote tryGetQuote(String symbol) {
        try {
            return marketDataClient.getQuote(symbol);
        } catch (RuntimeException ignored) {
            return new CompanyQuote(symbol, 0.0, 0.0, 0L, "");
        }
    }

    private List<NewsHeadline> tryGetRecentNews(String symbol, int limit) {
        try {
            return marketDataClient.getRecentNews(symbol, limit);
        } catch (RuntimeException ignored) {
            return List.of();
        }
    }

    private TechnicalIndicators tryGetTechnicalIndicators(String symbol) {
        try {
            return technicalIndicatorService.calculate(symbol, marketDataClient.getDailyPriceHistory(symbol, 252));
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private QuarterlyIncomeSnapshot tryGetLatestQuarterIncome(String symbol) {
        try {
            return marketDataClient.getLatestQuarterIncome(symbol);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private QuarterlyCashFlowSnapshot tryGetLatestQuarterCashFlow(String symbol) {
        try {
            return marketDataClient.getLatestQuarterCashFlow(symbol);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private LatestEarningsSnapshot tryGetLatestEarnings(String symbol) {
        try {
            return marketDataClient.getLatestEarnings(symbol);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static double score(
            CompanyQuote quote,
            CompanyOverview overview,
            List<NewsHeadline> headlines,
            TechnicalIndicators technicalIndicators) {
        double growthScore = normalizePercent(overview.quarterlyRevenueGrowthYoy()) * 0.25
                + normalizePercent(overview.quarterlyEarningsGrowthYoy()) * 0.20;
        double qualityScore = clamp(overview.profitMargin() * 100.0, -25.0, 35.0) * 0.20
                + clamp(overview.operatingMarginTtm() * 100.0, -25.0, 35.0) * 0.10;
        double upsideScore = computeUpsideScore(quote.price(), overview.analystTargetPrice()) * 0.15;
        double newsScore = computeNewsScore(headlines) * 0.10;
        double technicalScore = technicalIndicators == null
                ? 0.0
                : (technicalIndicators.technicalScore() - 50.0) * 0.25;

        return growthScore + qualityScore + upsideScore + newsScore + technicalScore;
    }

    private static String buildRationale(
            CompanyOverview overview,
            List<NewsHeadline> headlines,
            TechnicalIndicators technicalIndicators,
            QuarterlyIncomeSnapshot income,
            LatestEarningsSnapshot earnings) {
        List<String> parts = new ArrayList<>();

        if (overview.quarterlyRevenueGrowthYoy() > 0) {
            parts.add("Revenue growth remains positive at " + formatPct(overview.quarterlyRevenueGrowthYoy()) + " year over year.");
        }
        if (overview.quarterlyEarningsGrowthYoy() > 0) {
            parts.add("Earnings growth is positive at " + formatPct(overview.quarterlyEarningsGrowthYoy()) + " year over year.");
        }
        if (overview.profitMargin() > 0) {
            parts.add("Profit margin is currently " + formatPct(overview.profitMargin()) + ".");
        }
        if (income != null && (income.netIncome() != 0.0 || !income.fiscalDateEnding().isBlank())) {
            parts.add("Latest quarter net income was " + formatCurrency(income.netIncome(), income.reportedCurrency()) + ".");
        }
        if (earnings != null && earnings.surprisePercentage() != 0) {
            parts.add("Latest earnings surprise was " + formatPct(earnings.surprisePercentage() / 100.0) + ".");
        }
        if (!headlines.isEmpty() && !headlines.get(0).sentimentLabel().isBlank()) {
            NewsHeadline headline = headlines.get(0);
            parts.add("Recent news tone is " + headline.sentimentLabel().toLowerCase() + " based on the latest headline flow.");
        }
        if (technicalIndicators != null && !"insufficient-data".equals(technicalIndicators.trendLabel())) {
            parts.add(buildTechnicalRationale(technicalIndicators));
        }

        if (parts.isEmpty()) {
            return "The current ranking is mostly driven by available news flow and baseline profitability metrics because richer financial context is limited.";
        }

        return String.join(" ", parts);
    }

    private static double computeUpsideScore(double price, double targetPrice) {
        if (price <= 0 || targetPrice <= 0) {
            return 0.0;
        }
        double upside = ((targetPrice - price) / price) * 100.0;
        return clamp(upside, -30.0, 40.0);
    }

    private static double computeNewsScore(List<NewsHeadline> headlines) {
        if (headlines.isEmpty()) {
            return 0.0;
        }
        double total = 0.0;
        for (NewsHeadline headline : headlines) {
            total += clamp(headline.sentimentScore() * 100.0, -35.0, 35.0);
        }
        return total / headlines.size();
    }

    private static String buildTechnicalRationale(TechnicalIndicators technicalIndicators) {
        String trendRead;
        if ("bullish".equals(technicalIndicators.trendLabel())) {
            trendRead = "the stock is in a strong upward trend";
        } else if ("bearish".equals(technicalIndicators.trendLabel())) {
            trendRead = "the stock is in a weak downward trend";
        } else {
            trendRead = "the trend is mixed";
        }

        String rsiRead;
        if (technicalIndicators.rsi14() >= 75.0) {
            rsiRead = "it may be stretched after a fast move";
        } else if (technicalIndicators.rsi14() <= 30.0) {
            rsiRead = "it may be oversold in the short term";
        } else if (technicalIndicators.rsi14() >= 45.0 && technicalIndicators.rsi14() <= 70.0) {
            rsiRead = "momentum looks healthy rather than overheated";
        } else {
            rsiRead = "momentum is not giving a clear signal";
        }

        String macdRead = technicalIndicators.macdHistogram() > 0
                ? "buyers still have momentum"
                : "buying momentum is fading";

        String volatilityRead = technicalIndicators.volatility20dAnnualized() > 0.60
                ? " Volatility is elevated, so position sizing should be conservative."
                : "";

        return "Technical view: " + trendRead + ", " + rsiRead + ", and " + macdRead
                + ". Overall technical strength is " + String.format("%.0f", technicalIndicators.technicalScore())
                + "/100." + volatilityRead;
    }

    private static double normalizePercent(double value) {
        return clamp(value * 100.0, -25.0, 40.0);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static String formatPct(double decimal) {
        return String.format("%.1f%%", decimal * 100.0);
    }

    private static String formatCurrency(double value, String currency) {
        String symbol = currency == null || currency.isBlank() ? "USD" : currency;
        return String.format("%s %.2f", symbol, value);
    }
}
