package com.example.agent.compare.model;

public record InvestmentQuery(
        String rawQuestion,
        String sector,
        String theme,
        int limit
) {
}
