package com.example.agent.compare.model;

import java.util.List;

public record StockComparisonReport(
        String generatedAt,
        InvestmentQuery parsedQuery,
        String rankingMethod,
        List<StockComparisonResult> rankedStocks,
        List<String> limitations
) {
}
