package com.gateway.ratelimit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.*;

class RateLimiterTest {

    private TestableClock clock;
    private RateLimiter rateLimiter;

    @BeforeEach
    void setUp() {
        clock = new TestableClock(Instant.parse("2026-01-01T00:00:00Z"), ZoneId.of("UTC"));
        // N = 3, window = 60s for testing
        rateLimiter = new RateLimiter(clock, 3, 60);
    }

    @Test
    void testRequestNSuccessAndNPlus1Returns429() {
        assertTrue(rateLimiter.check("user1").isAllowed());
        assertTrue(rateLimiter.check("user1").isAllowed());
        assertTrue(rateLimiter.check("user1").isAllowed()); // 3rd request succeeds

        RateLimitResult result = rateLimiter.check("user1");
        assertFalse(result.isAllowed());
        assertTrue(result.getRetryAfterSeconds() > 0);
    }

    @Test
    void testDifferentUserNotAffected() {
        for (int i = 0; i < 3; i++) {
            rateLimiter.check("user1");
        }
        assertFalse(rateLimiter.check("user1").isAllowed());

        // user2 should not be affected
        assertTrue(rateLimiter.check("user2").isAllowed());
    }

    @Test
    void testLimitResetsAfterWindowPasses() {
        for (int i = 0; i < 3; i++) {
            rateLimiter.check("user1");
        }
        assertFalse(rateLimiter.check("user1").isAllowed());

        // Advance time past window (61 seconds)
        clock.advanceSeconds(61);

        assertTrue(rateLimiter.check("user1").isAllowed());
    }

    @Test
    void testAnonymousUserSharingLimit() {
        for (int i = 0; i < 3; i++) {
            assertTrue(rateLimiter.check("anonymous").isAllowed());
        }
        assertFalse(rateLimiter.check("anonymous").isAllowed());
    }

    private static class TestableClock extends Clock {
        private Instant instant;
        private final ZoneId zone;

        public TestableClock(Instant instant, ZoneId zone) {
            this.instant = instant;
            this.zone = zone;
        }

        public void advanceSeconds(long seconds) {
            this.instant = this.instant.plusSeconds(seconds);
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return new TestableClock(instant, zone);
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
