package com.example.agent.snapshot;

import com.example.agent.live.model.SectorOpportunityReport;
import com.example.agent.live.service.SectorOpportunityService;
import com.example.agent.snapshot.model.SectorSnapshotBatch;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class SectorSnapshotService {

    private final SectorOpportunityService opportunityService = new SectorOpportunityService();
    private final ObjectMapper objectMapper = new ObjectMapper();

    public SectorSnapshotBatch buildSnapshot(List<String> requestedSectors, int perSectorLimit) {
        int limit = Math.max(1, Math.min(perSectorLimit, 10));
        List<String> sectors = requestedSectors == null ? List.of() : requestedSectors.stream()
                .filter(sector -> sector != null && !sector.isBlank())
                .map(String::trim)
                .distinct()
                .toList();

        if (sectors.isEmpty()) {
            throw new IllegalArgumentException("At least one sector is required to build a snapshot.");
        }

        List<SectorOpportunityReport> reports = new ArrayList<>();
        List<String> limitations = new ArrayList<>();

        for (String sector : sectors) {
            try {
                reports.add(opportunityService.analyzeSector(sector, limit));
            } catch (RuntimeException ex) {
                limitations.add("Unable to analyze " + sector + ": " + ex.getMessage());
            }
        }

        limitations.add("This JSON is suitable for storing as a DynamoDB document, but table design and write operations are not included yet.");
        limitations.add("Snapshot contents depend on the freshness and availability of Yahoo Finance, Finnhub, and NewsAPI data where configured.");
        limitations.add("Yahoo Finance is unofficial; production snapshots should add paid market data and SEC EDGAR confirmation for fundamentals and filings.");

        return new SectorSnapshotBatch(
                "sector-opportunity-batch",
                Instant.now().toString(),
                reports.size(),
                limit,
                reports,
                limitations
        );
    }

    public String buildSnapshotJson(List<String> requestedSectors, int perSectorLimit) {
        try {
            return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(buildSnapshot(requestedSectors, perSectorLimit));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize sector snapshot JSON", ex);
        }
    }

    public Map<String, Object> buildSnapshotMap(List<String> requestedSectors, int perSectorLimit) {
        SectorSnapshotBatch batch = buildSnapshot(requestedSectors, perSectorLimit);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("snapshotType", batch.snapshotType());
        payload.put("generatedAt", batch.generatedAt());
        payload.put("sectorCount", batch.sectorCount());
        payload.put("perSectorLimit", batch.perSectorLimit());
        payload.put("sectors", batch.sectors());
        payload.put("limitations", batch.limitations());
        return payload;
    }
}
