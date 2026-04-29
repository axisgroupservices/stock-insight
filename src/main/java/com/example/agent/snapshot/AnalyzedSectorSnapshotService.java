package com.example.agent.snapshot;

import com.example.agent.live.model.CompanySnapshot;
import com.example.agent.live.model.SectorOpportunityReport;
import com.example.agent.analysis.GeminiSnapshotAnalysisService;
import com.example.agent.snapshot.model.SectorSnapshotBatch;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class AnalyzedSectorSnapshotService {

    private final SectorSnapshotService snapshotService = new SectorSnapshotService();
    private final GeminiSnapshotAnalysisService geminiAnalysisService = new GeminiSnapshotAnalysisService();
    private final ObjectMapper objectMapper = new ObjectMapper();

    public Map<String, Object> buildAnalyzedSnapshotMap(List<String> requestedSectors, int perSectorLimit, boolean includeGeminiAnalysis) {
        SectorSnapshotBatch batch = snapshotService.buildSnapshot(requestedSectors, perSectorLimit);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("snapshotType", "analyzed-sector-opportunity-batch");
        payload.put("generatedAt", batch.generatedAt());
        payload.put("sectorCount", batch.sectorCount());
        payload.put("perSectorLimit", batch.perSectorLimit());
        payload.put("analysisMode", includeGeminiAnalysis ? "deterministic-data-plus-gemini" : "deterministic-data-only");

        List<Map<String, Object>> sectors = batch.sectors().stream().map(report -> {
            Map<String, Object> sectorPayload = sectorPayload(report);
            if (includeGeminiAnalysis) {
                Map<String, Object> llmAnalysis = geminiAnalysisService.analyzeSector(report);
                sectorPayload.put("llmAnalysis", llmAnalysis);
                sectorPayload.put("geminiRankedCompanies", buildGeminiRankedCompanies(report, llmAnalysis));
            }
            return sectorPayload;
        }).toList();

        payload.put("sectors", sectors);
        payload.put("limitations", batch.limitations());
        payload.put("disclaimer", "Educational research output only. Not personalized financial advice.");
        return payload;
    }

    public String buildAnalyzedSnapshotJson(List<String> requestedSectors, int perSectorLimit, boolean includeGeminiAnalysis) {
        try {
            return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(
                    buildAnalyzedSnapshotMap(requestedSectors, perSectorLimit, includeGeminiAnalysis)
            );
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize analyzed sector snapshot JSON", ex);
        }
    }

    private Map<String, Object> sectorPayload(SectorOpportunityReport report) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("requestedSector", report.requestedSector());
        payload.put("matchedSector", report.matchedSector());
        payload.put("generatedAt", report.generatedAt());
        payload.put("analysisMethod", report.rankingMethod());
        payload.put("analyzedCompanies", report.rankedCompanies().stream().map(this::companyData).toList());
        payload.put("limitations", report.limitations());
        return payload;
    }

    private List<Map<String, Object>> buildGeminiRankedCompanies(SectorOpportunityReport report, Map<String, Object> llmAnalysis) {
        Object rankingFeedback = llmAnalysis.get("rankingFeedback");
        if (!(rankingFeedback instanceof List<?> feedbackItems)) {
            return List.of();
        }

        Map<String, CompanySnapshot> companiesBySymbol = new LinkedHashMap<>();
        for (CompanySnapshot company : report.rankedCompanies()) {
            companiesBySymbol.put(company.symbol(), company);
        }

        List<Map<String, Object>> rankedCompanies = new ArrayList<>();
        for (Object feedbackItem : feedbackItems) {
            Map<String, Object> feedback = objectMapper.convertValue(feedbackItem, new TypeReference<>() {
            });
            String symbol = String.valueOf(feedback.getOrDefault("symbol", "")).trim().toUpperCase();
            CompanySnapshot company = companiesBySymbol.get(symbol);
            if (company == null) {
                continue;
            }

            Map<String, Object> combined = new LinkedHashMap<>();
            combined.put("rank", feedback.get("rank"));
            combined.putAll(companyData(company));
            combined.put("geminiFeedback", feedback);
            rankedCompanies.add(combined);
        }
        return rankedCompanies;
    }

    private Map<String, Object> companyData(CompanySnapshot company) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("symbol", company.symbol());
        data.put("companyName", company.companyName());
        data.put("quote", company.quote());
        data.put("overview", company.overview());
        data.put("technicalIndicators", company.technicalIndicators());
        data.put("latestQuarterIncome", company.latestQuarterIncome());
        data.put("latestQuarterCashFlow", company.latestQuarterCashFlow());
        data.put("latestEarnings", company.latestEarnings());
        data.put("newsHeadlines", company.newsHeadlines());
        data.put("deterministicSignalScore", company.score());
        data.put("deterministicRationale", company.scoreRationale());
        return data;
    }
}
