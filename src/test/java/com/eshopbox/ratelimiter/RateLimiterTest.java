package com.eshopbox.ratelimiter;

import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
        now.incrementAndGet();
        assertFalse(limiter.allowRequest());
    }

    @Test
    void eachWindowStartsWithFullQuotaRegardlessOfPreviousUsage() {
        int limit = 3;
        int[] attemptsPerWindow = {1, 4, 2, 0, 5};
        AtomicLong now = new AtomicLong();
        RateLimiter limiter = new RateLimiter(limit, now::get);

        for (int window = 0; window < attemptsPerWindow.length; window++) {
            for (int attempt = 1; attempt <= attemptsPerWindow[window]; attempt++) {
                now.set(window * SECOND_NANOS + attempt);
                assertEquals(attempt <= limit, limiter.allowRequest(),
                        "Window " + window + ", attempt " + attempt);
            }
        }
    }

    @Test
    void keepsWindowsAnchoredToCreationAfterSkippingWindows() {
        AtomicLong now = new AtomicLong(Long.MAX_VALUE - 100);
        RateLimiter limiter = new RateLimiter(1, now::get);

        assertTrue(limiter.allowRequest());
        // Cross the signed clock wrap and skip more windows than an int can count.
        long skippedWindows = (long) Integer.MAX_VALUE + 2;
        now.addAndGet(skippedWindows * SECOND_NANOS - 1);
        assertTrue(limiter.allowRequest());
        assertFalse(limiter.allowRequest());

        now.incrementAndGet();
        assertTrue(limiter.allowRequest());
    }

    @Test
    void instancesUsingTheSameClockHaveIndependentQuotas() {
        AtomicLong now = new AtomicLong();
        RateLimiter first = new RateLimiter(1, now::get);
        RateLimiter second = new RateLimiter(1, now::get);

        assertTrue(first.allowRequest());
        assertFalse(first.allowRequest());
        assertTrue(second.allowRequest());
        assertFalse(second.allowRequest());
        assertFalse(first.allowRequest());
    }
}
