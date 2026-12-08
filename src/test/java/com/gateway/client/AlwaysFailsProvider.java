package com.gateway.client;

import com.gateway.model.dto.ChatRequest;
import com.gateway.model.dto.ChatResponse;

public class AlwaysFailsProvider implements LlmProvider {

    @Override
    public ChatResponse call(ChatRequest request) {
        throw new RuntimeException(getProviderName() + " failed");
    }

    @Override
    public String getProviderName() {
        return "always-fails";
    }
}
