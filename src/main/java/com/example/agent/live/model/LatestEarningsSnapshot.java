package com.example.agent.live.model;

public record LatestEarningsSnapshot(
        String fiscalDateEnding,
        String reportedDate,
        double reportedEps,
        double estimatedEps,
        double surprise,
        double surprisePercentage
) {
}
