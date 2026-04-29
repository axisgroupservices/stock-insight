package com.example.agent.live.model;

public record QuarterlyIncomeSnapshot(
        String fiscalDateEnding,
        String reportedCurrency,
        double totalRevenue,
        double operatingIncome,
        double netIncome
) {
}
