package com.gateway.client;

import com.gateway.model.dto.ChatRequest;
import com.gateway.model.dto.ChatResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.AnnotationAwareOrderComparator;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class ProviderRouter implements LlmProvider {

    private static final Logger logger = LoggerFactory.getLogger(ProviderRouter.class);

    private final List<LlmProvider> providers;

    public ProviderRouter(List<LlmProvider> providers) {
        this.providers = new ArrayList<>(providers != null ? providers : List.of());
        AnnotationAwareOrderComparator.sort(this.providers);
    }

    @Override
    public ChatResponse call(ChatRequest request) {
        if (providers.isEmpty()) {
            throw new RuntimeException("No LLM providers configured");
        }

        Exception lastException = null;
        for (LlmProvider provider : providers) {
            try {
                ChatResponse response = provider.call(request);
                logger.info("Provider [{}] answered successfully", provider.getProviderName());
                return response;
            } catch (Exception e) {
                lastException = e;
                logger.warn("Provider [{}] failed: {}. Trying next provider.", provider.getProviderName(), e.getMessage());
            }
        }

        throw new RuntimeException("All LLM providers failed", lastException);
    }

    @Override
    public String getProviderName() {
        return "router";
    }
}
