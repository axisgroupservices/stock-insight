package com.example.agent.snapshot.model;

import com.example.agent.live.model.SectorOpportunityReport;

import java.util.List;

public record SectorSnapshotBatch(
        String snapshotType,
        String generatedAt,
        int sectorCount,
        int perSectorLimit,
        List<SectorOpportunityReport> sectors,
        List<String> limitations
) {
}
