package com.eshopbox.ratelimiter;

import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RateLimiterTest {
    private static final long SECOND_NANOS = 1_000_000_000L;

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void rejectsNonPositiveLimits(int limit) {
        assertThrows(IllegalArgumentException.class, () -> new RateLimiter(limit));
    }

    @Test
    void acceptsExactlyTheLimitAndRejectsTheNextRequest() {
        RateLimiter limiter = new RateLimiter(3, () -> 0L);

        assertTrue(limiter.allowRequest());
        assertTrue(limiter.allowRequest());
        assertTrue(limiter.allowRequest());
        assertFalse(limiter.allowRequest());
    }

    @Test
    void resetsQuotaAtTheNextWindowBoundary() {
        long startNanos = 123L;
        AtomicLong now = new AtomicLong(startNanos);
        RateLimiter limiter = new RateLimiter(2, now::get);

        assertTrue(limiter.allowRequest());
        assertTrue(limiter.allowRequest());
        now.set(startNanos + SECOND_NANOS - 1);
        assertFalse(limiter.allowRequest());

        now.incrementAndGet();
        assertTrue(limiter.allowRequest());
        assertTrue(limiter.allowRequest());
        assertFalse(limiter.allowRequest());
    }

    @Test
    void keepsWindowsAnchoredToCreationAfterSkippingWindows() {
        AtomicLong now = new AtomicLong();
        RateLimiter limiter = new RateLimiter(1, now::get);

        now.set(3 * SECOND_NANOS - 1);
        assertTrue(limiter.allowRequest());
        assertFalse(limiter.allowRequest());

        now.incrementAndGet();
        assertTrue(limiter.allowRequest());
    }
}
