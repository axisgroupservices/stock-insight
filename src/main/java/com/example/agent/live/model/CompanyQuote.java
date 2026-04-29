package com.example.agent.live.model;

public record CompanyQuote(
        String symbol,
        double price,
        double changePercent,
        long volume,
        String latestTradingDay
) {
}
