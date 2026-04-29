package com.example.agent.snapshot;

import com.example.agent.snapshot.model.SectorRotationResult;
import com.example.agent.snapshot.model.SectorSnapshotBatch;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class SectorRotationService {

    private final SectorSnapshotService snapshotService = new SectorSnapshotService();
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Path stateFile = Path.of(".cache", "sector-rotation-state.json");

    public SectorRotationResult buildNextSnapshot(List<String> configuredSectors, int perSectorLimit) {
        List<String> sectors = configuredSectors == null ? List.of() : configuredSectors.stream()
                .filter(sector -> sector != null && !sector.isBlank())
                .map(String::trim)
                .distinct()
                .toList();

        if (sectors.isEmpty()) {
            throw new IllegalArgumentException("At least one sector is required for rotation.");
        }

        RotationState currentState = readState();
        int currentIndex = Math.floorMod(currentState.nextIndex(), sectors.size());
        String selectedSector = sectors.get(currentIndex);
        SectorSnapshotBatch batch = snapshotService.buildSnapshot(List.of(selectedSector), perSectorLimit);
        int nextIndex = (currentIndex + 1) % sectors.size();

        writeState(new RotationState(nextIndex));

        return new SectorRotationResult(
                "daily-sector-rotation",
                Instant.now().toString(),
                selectedSector,
                Math.max(1, Math.min(perSectorLimit, 10)),
                nextIndex,
                sectors,
                batch
        );
    }

    public String buildNextSnapshotJson(List<String> configuredSectors, int perSectorLimit) {
        try {
            return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(buildNextSnapshot(configuredSectors, perSectorLimit));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize sector rotation JSON", ex);
        }
    }

    public Map<String, Object> buildNextSnapshotMap(List<String> configuredSectors, int perSectorLimit) {
        SectorRotationResult result = buildNextSnapshot(configuredSectors, perSectorLimit);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("rotationId", result.rotationId());
        payload.put("generatedAt", result.generatedAt());
        payload.put("selectedSector", result.selectedSector());
        payload.put("perSectorLimit", result.perSectorLimit());
        payload.put("nextIndex", result.nextIndex());
        payload.put("configuredSectors", result.configuredSectors());
        payload.put("snapshot", result.snapshot());
        return payload;
    }

    private RotationState readState() {
        try {
            if (!Files.exists(stateFile)) {
                return new RotationState(0);
            }
            return objectMapper.readValue(Files.readString(stateFile), RotationState.class);
        } catch (Exception ignored) {
            return new RotationState(0);
        }
    }

    private void writeState(RotationState state) {
        try {
            Files.createDirectories(stateFile.getParent());
            Files.writeString(stateFile, objectMapper.writeValueAsString(state));
        } catch (Exception ignored) {
            // Best effort only.
        }
    }

    private record RotationState(int nextIndex) {
    }
}
