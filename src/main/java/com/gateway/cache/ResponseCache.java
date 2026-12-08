package com.gateway.cache;

import com.gateway.model.dto.ChatResponse;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;

@Component
public class ResponseCache {

    private final Cache<String, ChatResponse> cache;

    public ResponseCache(
            @Value("${gateway.cache.max-size:1000}") long maxSize,
            @Value("${gateway.cache.expire-minutes:10}") long expireMinutes
    ) {
        this.cache = Caffeine.newBuilder()
                .maximumSize(maxSize)
                .expireAfterWrite(Duration.ofMinutes(expireMinutes))
                .build();
    }

    public Optional<ChatResponse> get(String key) {
        return Optional.ofNullable(cache.getIfPresent(key));
    }

    public void put(String key, ChatResponse response) {
        if (response != null && response.provider() != null && !response.provider().contains("mock")) {
            cache.put(key, response);
        }
    }
}
