package com.example.agent.technical.model;

public record DailyPriceBar(
        String date,
        double open,
        double high,
        double low,
        double close,
        long volume
) {
}
