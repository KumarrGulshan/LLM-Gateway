package com.gateway.model.dto;

public record UsageSummaryResponse(
    long totalRequests,
    double cacheHitRate,
    long totalTokens,
    double totalCost,
    double averageLatency
) {}
