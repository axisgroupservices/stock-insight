package com.example.agent.technical.model;

public record TechnicalIndicators(
        String symbol,
        double latestClose,
        double rsi14,
        double macd,
        double macdSignal,
        double macdHistogram,
        double sma20,
        double sma50,
        double ema20,
        double averageVolume20d,
        double volumeRatio,
        double drawdownFromHighPct,
        double volatility20dAnnualized,
        double maxGap20dPct,
        String trendLabel,
        double technicalScore
) {
}
