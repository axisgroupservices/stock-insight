package com.example.agent.live.model;

public record NewsHeadline(
        String title,
        String source,
        String publishedAt,
        String url,
        String summary,
        String sentimentLabel,
        double sentimentScore
) {
}
