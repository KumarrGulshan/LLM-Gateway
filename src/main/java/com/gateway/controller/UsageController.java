package com.gateway.controller;

import com.gateway.model.dto.UsageSummaryResponse;
import com.gateway.model.entity.UsageRecord;
import com.gateway.repository.UsageRecordRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/usage")
public class UsageController {

    private final UsageRecordRepository usageRecordRepository;

    public UsageController(UsageRecordRepository usageRecordRepository) {
        this.usageRecordRepository = usageRecordRepository;
    }

    @GetMapping("/summary")
    public ResponseEntity<UsageSummaryResponse> getSummary() {
        List<UsageRecord> records = usageRecordRepository.findAll();
        long totalRequests = records.size();
        if (totalRequests == 0) {
            return ResponseEntity.ok(new UsageSummaryResponse(0, 0.0, 0, 0.0, 0, 0.0, 0.0));
        }

        long cacheHits = records.stream().filter(UsageRecord::isCacheHit).count();
        double cacheHitRate = (double) cacheHits / totalRequests;
        long totalTokens = records.stream().filter(r -> !r.isCacheHit()).mapToLong(UsageRecord::getTotalTokens).sum();
        long tokensSaved = records.stream().filter(UsageRecord::isCacheHit).mapToLong(UsageRecord::getTotalTokens).sum();
        double totalCost = records.stream().mapToDouble(UsageRecord::getEstimatedCost).sum();
        double avgLatencyMissMs = records.stream().filter(r -> !r.isCacheHit()).mapToLong(UsageRecord::getLatencyMs).average().orElse(0.0);
        double avgLatencyHitMs = records.stream().filter(UsageRecord::isCacheHit).mapToLong(UsageRecord::getLatencyMs).average().orElse(0.0);

        UsageSummaryResponse response = new UsageSummaryResponse(
                totalRequests,
                cacheHitRate,
                totalTokens,
                totalCost,
                tokensSaved,
                avgLatencyMissMs,
                avgLatencyHitMs
        );

        return ResponseEntity.ok(response);
    }
}
