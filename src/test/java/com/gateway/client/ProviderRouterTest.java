package com.gateway.client;

import com.gateway.model.dto.ChatRequest;
import com.gateway.model.dto.ChatResponse;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ProviderRouterTest {

    @Test
    void testFirstProviderSucceeds() {
        LlmProvider first = new AlwaysSucceedsProvider();
        LlmProvider second = new AlwaysFailsProvider();

        ProviderRouter router = new ProviderRouter(List.of(first, second));
        ChatResponse response = router.call(new ChatRequest("Hello", "gpt-4", 0.7, 100));

        assertNotNull(response);
        assertEquals("always-succeeds", response.provider());
        assertTrue(response.content().contains("Success response"));
    }

    @Test
    void testFirstFailsAndSecondAnswers() {
        LlmProvider first = new AlwaysFailsProvider();
        LlmProvider second = new AlwaysSucceedsProvider();

        ProviderRouter router = new ProviderRouter(List.of(first, second));
        ChatResponse response = router.call(new ChatRequest("Hello", "gpt-4", 0.7, 100));

        assertNotNull(response);
        assertEquals("always-succeeds", response.provider());
        assertTrue(response.content().contains("Success response"));
    }

    @Test
    void testAllFailReturnsClearError() {
        LlmProvider first = new AlwaysFailsProvider();
        LlmProvider second = new AlwaysFailsProvider();

        ProviderRouter router = new ProviderRouter(List.of(first, second));
        RuntimeException exception = assertThrows(RuntimeException.class, () -> {
            router.call(new ChatRequest("Hello", "gpt-4", 0.7, 100));
        });

        assertNotNull(exception);
        assertNotNull(exception.getMessage());
        assertTrue(exception.getMessage().contains("All LLM providers failed"));
    }
}
