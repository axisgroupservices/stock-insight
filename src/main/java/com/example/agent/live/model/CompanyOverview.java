package com.example.agent.live.model;

public record CompanyOverview(
        String symbol,
        String companyName,
        String description,
        String exchange,
        String sector,
        String industry,
        double marketCapitalization,
        double peRatio,
        double pegRatio,
        double profitMargin,
        double operatingMarginTtm,
        double quarterlyRevenueGrowthYoy,
        double quarterlyEarningsGrowthYoy,
        double analystTargetPrice,
        double beta
) {
}
