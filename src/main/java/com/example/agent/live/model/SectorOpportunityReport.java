package com.example.agent.live.model;

import java.util.List;

public record SectorOpportunityReport(
        String requestedSector,
        String matchedSector,
        String generatedAt,
        String rankingMethod,
        List<CompanySnapshot> rankedCompanies,
        List<String> limitations
) {
}
