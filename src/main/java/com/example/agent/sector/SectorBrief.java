package com.example.agent.sector;

import java.util.List;

public record SectorBrief(
        String requestedSector,
        String matchedSector,
        String marketStructure,
        String preferredExposure,
        String valueCaptureView,
        List<String> structuralTailwinds,
        List<String> nearTermCatalysts,
        List<String> keyRisks,
        List<String> metricsToTrack,
        List<String> representativeCompanies,
        List<String> bestPositionedCompanies,
        List<String> investorQuestions,
        String currentSetup,
        String whatWouldChangeMyView
) {
}
