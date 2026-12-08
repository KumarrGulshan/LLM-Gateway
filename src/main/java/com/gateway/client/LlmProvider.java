package com.gateway.client;

import com.gateway.model.dto.ChatRequest;
import com.gateway.model.dto.ChatResponse;

public interface LlmProvider {
    ChatResponse call(ChatRequest request);
    String getProviderName();
}
