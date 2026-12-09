package com.gateway.ratelimit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class RateLimiter {

    private static final Logger logger = LoggerFactory.getLogger(RateLimiter.class);

    private final Clock clock;
    private final int maxRequests;
    private final long windowSeconds;

    private final Map<String, WindowState> userWindows = new ConcurrentHashMap<>();

    public RateLimiter(
            Clock clock,
            @Value("${gateway.ratelimit.max-requests:${gateway.rate-limit.max-requests:10}}") int maxRequests,
            @Value("${gateway.ratelimit.window-seconds:${gateway.rate-limit.window-seconds:60}}") long windowSeconds
    ) {
        this.clock = clock;
        this.maxRequests = maxRequests;
        this.windowSeconds = windowSeconds;
    }

    public RateLimitResult check(String userId) {
        Instant now = clock.instant();
        long currentEpochSecond = now.getEpochSecond();
        long currentWindowStart = (currentEpochSecond / windowSeconds) * windowSeconds;

        // Clean up old windows so memory doesn't grow forever
        userWindows.entrySet().removeIf(entry -> entry.getValue().windowStart < currentWindowStart);

        WindowState state = userWindows.compute(userId, (id, existingState) -> {
            if (existingState == null || existingState.windowStart < currentWindowStart) {
                return new WindowState(currentWindowStart, 1);
            } else {
                if (existingState.count.get() <= maxRequests) {
                    existingState.count.incrementAndGet();
                }
                return existingState;
            }
        });

        long windowEnd = currentWindowStart + windowSeconds;
        long retryAfter = Math.max(1, windowEnd - currentEpochSecond);

        if (state.count.get() > maxRequests) {
            return new RateLimitResult(false, retryAfter);
        }
        return new RateLimitResult(true, 0);
    }

    public static class WindowState {
        private final long windowStart;
        private final AtomicInteger count;

        public WindowState(long windowStart, int initialCount) {
            this.windowStart = windowStart;
            this.count = new AtomicInteger(initialCount);
        }

        public long getWindowStart() {
            return windowStart;
        }

        public AtomicInteger getCount() {
            return count;
        }
    }
}
