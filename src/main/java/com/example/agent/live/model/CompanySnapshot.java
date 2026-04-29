package com.example.agent.live.model;

import java.util.List;
import com.example.agent.technical.model.TechnicalIndicators;

public record CompanySnapshot(
        String symbol,
        String companyName,
        CompanyQuote quote,
        CompanyOverview overview,
        TechnicalIndicators technicalIndicators,
        QuarterlyIncomeSnapshot latestQuarterIncome,
        QuarterlyCashFlowSnapshot latestQuarterCashFlow,
        LatestEarningsSnapshot latestEarnings,
        List<NewsHeadline> newsHeadlines,
        double score,
        String scoreRationale
) {
}
