package com.eshopbox.ratelimiter;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

@Fork(2)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@State(Scope.Benchmark)
public class RateLimiterBenchmark {
    private long syntheticNanos;
    private RateLimiter allowed;
    private RateLimiter rejected;
    private RateLimiter mixed;

    @Setup
    public void setUp() {
        // After construction this clock advances only under the shared limiter's monitor.
        allowed = new RateLimiter(10_000, () -> syntheticNanos += 100_000L);
        rejected = new RateLimiter(1, () -> 0L);
        rejected.allowRequest();
        mixed = new RateLimiter(100);
    }

    @Benchmark
    public boolean allowed() {
        return allowed.allowRequest();
    }

    @Benchmark
    public boolean rejected() {
        return rejected.allowRequest();
    }

    @Benchmark
    public boolean mixed() {
        return mixed.allowRequest();
    }
}
