package com.gateway.controller;

import com.gateway.cache.ResponseCache;
import com.gateway.client.LlmProvider;
import com.gateway.client.ProviderRouter;
import com.gateway.model.dto.ChatRequest;
import com.gateway.model.dto.ChatResponse;
import com.gateway.ratelimit.RateLimiter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ChatController.class)
class ChatControllerCacheTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CountingStubProvider countingStubProvider;

    @TestConfiguration
    static class TestConfig {
        @Bean
        public CountingStubProvider countingStubProvider() {
            return new CountingStubProvider();
        }

        @Bean
        public ProviderRouter providerRouter(CountingStubProvider countingStubProvider) {
            return new ProviderRouter(List.of(countingStubProvider));
        }

        @Bean
        public ResponseCache responseCache() {
            return new ResponseCache(1000, 10);
        }

        @Bean
        public RateLimiter rateLimiter() {
            return new RateLimiter(Clock.systemUTC(), 10, 60);
        }

        @Bean
        public com.gateway.repository.UsageRecordRepository usageRecordRepository() {
            return org.mockito.Mockito.mock(com.gateway.repository.UsageRecordRepository.class);
        }

        @Bean
        public com.gateway.service.PricingService pricingService() {
            return new com.gateway.service.PricingService();
        }
    }

    public static class CountingStubProvider implements LlmProvider {
        private final AtomicInteger callCount = new AtomicInteger(0);

        @Override
        public ChatResponse call(ChatRequest request) {
            callCount.incrementAndGet();
            return new ChatResponse(
                "id-" + callCount.get(),
                "stub-provider",
                request.model(),
                "Response to: " + request.prompt(),
                10,
                15,
                25
            );
        }

        @Override
        public String getProviderName() {
            return "stub-provider";
        }

        public int getCallCount() {
            return callCount.get();
        }

        public void reset() {
            callCount.set(0);
        }
    }

    @Test
    void testIdenticalRequestsCallProviderOnceAndDifferentTwice() throws Exception {
        countingStubProvider.reset();

        // Request 1
        mockMvc.perform(post("/chat")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"prompt\":\"Hello World\"}"))
                .andExpect(status().isOk());

        assertEquals(1, countingStubProvider.getCallCount(), "First request should call provider once");

        // Request 2 (Identical / normalized: trimmed & lowercase)
        mockMvc.perform(post("/chat")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"prompt\":\"   hello world   \"}"))
                .andExpect(status().isOk());

        assertEquals(1, countingStubProvider.getCallCount(), "Identical request (normalized) should hit cache and NOT call provider again");

        // Request 3 (Different prompt)
        mockMvc.perform(post("/chat")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"prompt\":\"Different prompt\"}"))
                .andExpect(status().isOk());

        assertEquals(2, countingStubProvider.getCallCount(), "Different prompt should result in cache miss and call provider a second time");
    }
}
