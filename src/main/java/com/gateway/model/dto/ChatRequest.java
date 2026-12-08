package com.gateway.model.dto;

import jakarta.validation.constraints.NotBlank;

public record ChatRequest(
    @NotBlank(message = "prompt is required")
    String prompt,
    String model,
    Double temperature,
    Integer maxTokens
) {}
