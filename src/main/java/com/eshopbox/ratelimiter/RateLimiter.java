package com.eshopbox.ratelimiter;

import java.util.Objects;
import java.util.function.LongSupplier;

public final class RateLimiter {
    private static final long WINDOW_NANOS = 1_000_000_000L;

    private final int maxRequestsPerSecond;
    private final LongSupplier nanoTime;
    private final long startNanos;
    private long currentWindow;
    private int acceptedRequests;

    public RateLimiter(int maxRequestsPerSecond) {
        this(maxRequestsPerSecond, System::nanoTime);
    }

    // The injected clock follows the monotonic semantics of System.nanoTime().
    RateLimiter(int maxRequestsPerSecond, LongSupplier nanoTime) {
        if (maxRequestsPerSecond <= 0) {
            throw new IllegalArgumentException("maxRequestsPerSecond must be positive");
        }
        this.maxRequestsPerSecond = maxRequestsPerSecond;
        this.nanoTime = Objects.requireNonNull(nanoTime);
        this.startNanos = nanoTime.getAsLong();
    }

    public synchronized boolean allowRequest() {
        long window = (nanoTime.getAsLong() - startNanos) / WINDOW_NANOS;
        if (window != currentWindow) {
            currentWindow = window;
            acceptedRequests = 0;
        }
        if (acceptedRequests == maxRequestsPerSecond) {
            return false;
        }
        acceptedRequests++;
        return true;
    }
}
