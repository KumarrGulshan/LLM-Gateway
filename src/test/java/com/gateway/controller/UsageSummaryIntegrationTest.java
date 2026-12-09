package com.gateway.controller;

import com.gateway.cache.ResponseCache;
import com.gateway.client.LlmProvider;
import com.gateway.client.ProviderRouter;
import com.gateway.model.dto.ChatRequest;
import com.gateway.model.dto.ChatResponse;
import com.gateway.model.entity.UsageRecord;
import com.gateway.repository.UsageRecordRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class UsageSummaryIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UsageRecordRepository usageRecordRepository;

    @Autowired
    private IntegrationStubProvider integrationStubProvider;

    @BeforeEach
    void setUp() {
        usageRecordRepository.deleteAll();
        integrationStubProvider.reset();
    }

    @TestConfiguration
    static class TestConfig {
        @Bean
        public IntegrationStubProvider integrationStubProvider() {
            return new IntegrationStubProvider();
        }

        @Bean
        public ProviderRouter providerRouter(IntegrationStubProvider integrationStubProvider) {
            return new ProviderRouter(List.of(integrationStubProvider));
        }

        @Bean
        public ResponseCache responseCache() {
            return new ResponseCache(1000, 10);
        }
    }

    public static class IntegrationStubProvider implements LlmProvider {
        private final AtomicInteger callCount = new AtomicInteger(0);

        @Override
        public ChatResponse call(ChatRequest request) {
            callCount.incrementAndGet();
            return new ChatResponse(
                "id-" + callCount.get(),
                "stub-provider",
                request.model() != null ? request.model() : "gpt-4",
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
    void testCacheMissAndHitCreateTwoRecordsAndSummaryReturnsCorrectNumbers() throws Exception {
        String requestJson = "{\"prompt\":\"Hello Usage\",\"model\":\"gpt-4\"}";

        // 1. Cache Miss (Request 1)
        mockMvc.perform(post("/chat")
                .header("X-User-Id", "alice")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestJson))
                .andExpect(status().isOk());

        // 2. Cache Hit (Request 2 - identical prompt)
        mockMvc.perform(post("/chat")
                .header("X-User-Id", "alice")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestJson))
                .andExpect(status().isOk());

        // Verify records in DB
        List<UsageRecord> records = usageRecordRepository.findAll();
        assertEquals(2, records.size(), "Should create exactly two usage records");

        // First record should be cache miss (cacheHit = false)
        assertEquals(false, records.get(0).isCacheHit());
        assertEquals("alice", records.get(0).getUserId());

        // Second record should be cache hit (cacheHit = true, cost = 0.0)
        assertEquals(true, records.get(1).isCacheHit());
        assertEquals("alice", records.get(1).getUserId());
        assertEquals(0.0, records.get(1).getEstimatedCost());

        // Verify GET /usage/summary
        mockMvc.perform(get("/usage/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRequests").value(2))
                .andExpect(jsonPath("$.cacheHitRate").value(0.5))
                .andExpect(jsonPath("$.totalTokens").value(25))
                .andExpect(jsonPath("$.tokensSaved").value(25))
                .andExpect(jsonPath("$.totalCost").exists())
                .andExpect(jsonPath("$.avgLatencyMissMs").exists())
                .andExpect(jsonPath("$.avgLatencyHitMs").exists());
    }

    @Test
    void testCacheSavingsAccurateWithSpecificMissAndHit() throws Exception {
        UsageRecord missRecord = new UsageRecord(
            LocalDateTime.now(),
            "alice",
            "stub-provider",
            "gpt-4",
            20,
            20,
            40,
            13000,
            false,
            0.05
        );
        UsageRecord hitRecord = new UsageRecord(
            LocalDateTime.now(),
            "alice",
            "stub-provider",
            "gpt-4",
            20,
            20,
            40,
            1,
            true,
            0.0
        );
        usageRecordRepository.saveAll(List.of(missRecord, hitRecord));

        mockMvc.perform(get("/usage/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRequests").value(2))
                .andExpect(jsonPath("$.cacheHitRate").value(0.5))
                .andExpect(jsonPath("$.totalTokens").value(40))
                .andExpect(jsonPath("$.tokensSaved").value(40))
                .andExpect(jsonPath("$.avgLatencyMissMs").value(13000.0))
                .andExpect(jsonPath("$.avgLatencyHitMs").value(1.0));
    }
}
