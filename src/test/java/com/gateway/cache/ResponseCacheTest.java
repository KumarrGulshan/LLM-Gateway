package com.gateway.cache;

import com.gateway.model.dto.ChatResponse;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class ResponseCacheTest {

    @Test
    void testMockProviderNotCached() {
        ResponseCache cache = new ResponseCache(1000, 10);
        ChatResponse mockResponse = new ChatResponse("id", "mock", "model", "content", 1, 1, 2);

        cache.put("key", mockResponse);
        Optional<ChatResponse> retrieved = cache.get("key");

        assertTrue(retrieved.isEmpty(), "Mock provider responses should not be cached");
    }

    @Test
    void testNormalProviderCached() {
        ResponseCache cache = new ResponseCache(1000, 10);
        ChatResponse normalResponse = new ChatResponse("id", "ollama", "model", "content", 1, 1, 2);

        cache.put("key", normalResponse);
        Optional<ChatResponse> retrieved = cache.get("key");

        assertTrue(retrieved.isPresent(), "Non-mock provider responses should be cached");
    }
}
