package com.eshopbox.ratelimiter;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RateLimiterConcurrencyTest {
    private static final int WORKERS = 16;
    private static final int TIMEOUT_SECONDS = 10;
    private final ExecutorService pool = Executors.newFixedThreadPool(WORKERS);

    @AfterEach
    void stopWorkers() throws InterruptedException {
        pool.shutdownNow();
        assertTrue(pool.awaitTermination(TIMEOUT_SECONDS, TimeUnit.SECONDS), "Workers did not stop");
    }

    @ParameterizedTest
    @ValueSource(ints = {100, 1})
    void enforcesQuotaUnderContentionInAFrozenWindow(int limit) throws Exception {
        RateLimiter limiter = new RateLimiter(limit, () -> 0L);
        assertConcurrentQuota(limiter, 1_000, limit);
    }

    @Test
    void restoresOneQuotaPerWindowUnderContention() throws Exception {
        AtomicLong now = new AtomicLong(123L);
        int limit = 5;
        RateLimiter limiter = new RateLimiter(limit, now::get);

        for (int window = 0; window < 5; window++) {
            assertConcurrentQuota(limiter, 64, limit);
            assertFalse(limiter.allowRequest(), "Window " + window + " should be exhausted");
            now.addAndGet(TimeUnit.SECONDS.toNanos(1));
        }
    }

    private void assertConcurrentQuota(RateLimiter limiter, int attempts, int limit) throws Exception {
        CountDownLatch ready = new CountDownLatch(Math.min(WORKERS, attempts));
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>(attempts);
        for (int i = 0; i < attempts; i++) {
            results.add(pool.submit(() -> {
                ready.countDown();
                start.await();
                return limiter.allowRequest();
            }));
        }

        assertTrue(ready.await(TIMEOUT_SECONDS, TimeUnit.SECONDS), "Workers did not reach start gate");
        start.countDown();
        int approvals = 0;
        int rejections = 0;
        for (Future<Boolean> result : results) {
            if (result.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                approvals++;
            } else {
                rejections++;
            }
        }
        assertEquals(limit, approvals, "Approvals");
        assertEquals(attempts - limit, rejections, "Rejections");
    }
}
