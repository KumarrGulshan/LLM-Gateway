package com.gateway.client;

import com.gateway.model.dto.ChatRequest;
import com.gateway.model.dto.ChatResponse;

public class AlwaysSucceedsProvider implements LlmProvider {

    @Override
    public ChatResponse call(ChatRequest request) {
        String prompt = request != null && request.prompt() != null ? request.prompt() : "";
        String model = request != null && request.model() != null ? request.model() : "test-model";
        return new ChatResponse(
            "test-id-123",
            getProviderName(),
            model,
            "Success response from " + getProviderName() + " for: " + prompt,
            10,
            15,
            25
        );
    }

    @Override
    public String getProviderName() {
        return "always-succeeds";
    }
}
