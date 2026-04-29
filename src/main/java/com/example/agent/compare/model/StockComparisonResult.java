package com.example.agent.compare.model;

import com.example.agent.live.model.CompanyOverview;
import com.example.agent.live.model.NewsHeadline;
import com.example.agent.technical.model.TechnicalIndicators;

import java.util.List;

public record StockComparisonResult(
        int rank,
        String symbol,
        String companyName,
        String sector,
        List<String> themes,
        String aiExposure,
        double comparisonScore,
        String buyabilityLabel,
        TechnicalIndicators technicalIndicators,
        CompanyOverview fundamentals,
        List<NewsHeadline> recentNews,
        List<String> strengths,
        List<String> risks
) {
}
