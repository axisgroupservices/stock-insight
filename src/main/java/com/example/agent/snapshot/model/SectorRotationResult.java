package com.example.agent.snapshot.model;

import java.util.List;

public record SectorRotationResult(
        String rotationId,
        String generatedAt,
        String selectedSector,
        int perSectorLimit,
        int nextIndex,
        List<String> configuredSectors,
        SectorSnapshotBatch snapshot
) {
}
