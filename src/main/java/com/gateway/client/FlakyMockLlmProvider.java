package com.gateway.client;

import com.gateway.model.dto.ChatRequest;
import com.gateway.model.dto.ChatResponse;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.function.BooleanSupplier;

@Component
@Profile("demo")
@Order(2)
public class FlakyMockLlmProvider implements LlmProvider {

    private final BooleanSupplier failureCondition;

    public FlakyMockLlmProvider() {
        this.failureCondition = () -> Math.random() < 0.5;
    }

    public FlakyMockLlmProvider(BooleanSupplier failureCondition) {
        this.failureCondition = failureCondition;
    }

    @Override
    public ChatResponse call(ChatRequest request) {
        if (failureCondition.getAsBoolean()) {
            throw new RuntimeException("FlakyMockLlmProvider failed");
        }
        String prompt = request != null && request.prompt() != null ? request.prompt() : "";
        String reply = "Flaky Mock LLM response to: " + prompt;
        return new ChatResponse(
            "flaky-id-456",
            getProviderName(),
            request != null && request.model() != null ? request.model() : "flaky-model",
            reply,
            10,
            15,
            25
        );
    }

    @Override
    public String getProviderName() {
        return "flaky-mock";
    }
}
