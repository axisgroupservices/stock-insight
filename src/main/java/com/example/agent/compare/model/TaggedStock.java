package com.example.agent.compare.model;

import java.util.List;

public record TaggedStock(
        String symbol,
        String companyName,
        String sector,
        List<String> themes,
        String aiExposure
) {
}
