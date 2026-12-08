package com.gateway.model.dto;

public record ChatRequest(
    String prompt,
    String model,
    Double temperature,
    Integer maxTokens
) {}
