package com.gateway.controller;

import com.gateway.cache.ResponseCache;
import com.gateway.client.ProviderRouter;
import com.gateway.model.dto.ChatRequest;
import com.gateway.model.dto.ChatResponse;
import com.gateway.model.entity.UsageRecord;
import com.gateway.ratelimit.RateLimitResult;
import com.gateway.ratelimit.RateLimiter;
import com.gateway.repository.UsageRecordRepository;
import com.gateway.service.PricingService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/chat")
public class ChatController {

    private static final Logger logger = LoggerFactory.getLogger(ChatController.class);

    private final ProviderRouter providerRouter;
    private final ResponseCache responseCache;
    private final UsageRecordRepository usageRecordRepository;
    private final PricingService pricingService;
    private final RateLimiter rateLimiter;

    public ChatController(ProviderRouter providerRouter,
                          ResponseCache responseCache,
                          UsageRecordRepository usageRecordRepository,
                          PricingService pricingService,
                          RateLimiter rateLimiter) {
        this.providerRouter = providerRouter;
        this.responseCache = responseCache;
        this.usageRecordRepository = usageRecordRepository;
        this.pricingService = pricingService;
        this.rateLimiter = rateLimiter;
    }

    @PostMapping
    public ResponseEntity<Object> handleChat(
            @RequestHeader(value = "X-User-Id", defaultValue = "anonymous") String userId,
            @Valid @RequestBody ChatRequest request
    ) {
        RateLimitResult rateLimitResult = rateLimiter.check(userId);
        if (!rateLimitResult.isAllowed()) {
            logger.warn("Rate limit exceeded for user: {}", userId);
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .header("Retry-After", String.valueOf(rateLimitResult.getRetryAfterSeconds()))
                    .body(Map.of("error", "rate limit exceeded"));
        }

        long startTime = System.currentTimeMillis();
        String cacheKey = request.prompt().trim().toLowerCase();
        Optional<ChatResponse> cachedResponse = responseCache.get(cacheKey);

        ChatResponse response;
        boolean cacheHit;
        if (cachedResponse.isPresent()) {
            logger.info("Cache HIT");
            cacheHit = true;
            response = cachedResponse.get();
        } else {
            logger.info("Cache MISS");
            cacheHit = false;
            response = providerRouter.call(request);
            responseCache.put(cacheKey, response);
        }

        long latencyMs = System.currentTimeMillis() - startTime;
        double cost = cacheHit ? 0.0 : pricingService.calculateCost(response.model(), response.promptTokens(), response.completionTokens());

        UsageRecord record = new UsageRecord(
                LocalDateTime.now(),
                userId,
                response.provider(),
                response.model(),
                response.promptTokens(),
                response.completionTokens(),
                response.totalTokens(),
                latencyMs,
                cacheHit,
                cost
        );
        usageRecordRepository.save(record);

        return ResponseEntity.ok(response);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidationExceptions(MethodArgumentNotValidException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("error", "prompt is required"));
    }
}
