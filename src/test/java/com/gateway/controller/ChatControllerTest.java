package com.gateway.controller;

import com.gateway.cache.ResponseCache;
import com.gateway.client.ProviderRouter;
import com.gateway.model.dto.ChatRequest;
import com.gateway.model.dto.ChatResponse;
import com.gateway.ratelimit.RateLimitResult;
import com.gateway.ratelimit.RateLimiter;
import com.gateway.repository.UsageRecordRepository;
import com.gateway.service.PricingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ChatController.class)
class ChatControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ProviderRouter providerRouter;

    @MockBean
    private ResponseCache responseCache;

    @MockBean
    private UsageRecordRepository usageRecordRepository;

    @MockBean
    private PricingService pricingService;

    @MockBean
    private RateLimiter rateLimiter;

    @BeforeEach
    void setUp() {
        when(rateLimiter.check(any())).thenReturn(new RateLimitResult(true, 0));
    }

    @Test
    void testMissingPromptReturns400() throws Exception {
        mockMvc.perform(post("/chat")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"hello\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("prompt is required"));
    }

    @Test
    void testBlankPromptReturns400() throws Exception {
        mockMvc.perform(post("/chat")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"prompt\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("prompt is required"));
    }

    @Test
    void testValidPromptReturns200() throws Exception {
        when(responseCache.get(any())).thenReturn(Optional.empty());
        when(providerRouter.call(any(ChatRequest.class)))
                .thenReturn(new ChatResponse("id", "mock", "gpt-4", "reply", 1, 1, 2));

        mockMvc.perform(post("/chat")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"prompt\":\"hello\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("reply"));
    }

    @Test
    void testRateLimitExceededReturns429() throws Exception {
        when(rateLimiter.check(any())).thenReturn(new RateLimitResult(false, 30));

        mockMvc.perform(post("/chat")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"prompt\":\"hello\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "30"))
                .andExpect(jsonPath("$.error").value("rate limit exceeded"));
    }
}
