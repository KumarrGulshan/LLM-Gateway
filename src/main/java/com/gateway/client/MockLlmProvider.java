package com.gateway.client;

import com.gateway.model.dto.ChatRequest;
import com.gateway.model.dto.ChatResponse;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(2)
public class MockLlmProvider implements LlmProvider {

    @Override
    public ChatResponse call(ChatRequest request) {
        String prompt = request != null && request.prompt() != null ? request.prompt() : "";
        String reply = "Mock LLM response to: " + prompt;
        return new ChatResponse(
            "mock-id-123",
            getProviderName(),
            request != null && request.model() != null ? request.model() : "mock-model",
            reply,
            10,
            15,
            25
        );
    }

    @Override
    public String getProviderName() {
        return "mock";
    }
}
