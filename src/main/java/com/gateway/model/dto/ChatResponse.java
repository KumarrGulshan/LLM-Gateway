package com.gateway.model.dto;

public record ChatResponse(
    String id,
    String provider,
    String model,
    String content,
    long promptTokens,
    long completionTokens,
    long totalTokens
) {}
