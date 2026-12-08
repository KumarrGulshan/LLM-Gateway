package com.gateway.client;

import com.gateway.model.dto.ChatRequest;
import com.gateway.model.dto.ChatResponse;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MockLlmProviderTest {

    @Test
    void testCallReturnsHardcodedReply() {
        MockLlmProvider provider = new MockLlmProvider();
        ChatRequest request = new ChatRequest("Hello LLM", "gpt-4", 0.7, 100);

        ChatResponse response = provider.call(request);

        assertNotNull(response);
        assertEquals("mock", response.provider());
        assertEquals("gpt-4", response.model());
        assertTrue(response.content().contains("Hello LLM"));
        assertEquals("mock", provider.getProviderName());
    }
}
