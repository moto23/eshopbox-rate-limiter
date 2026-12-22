# EshopBox Rate Limiter

[![CI](https://github.com/moto23/eshopbox-rate-limiter/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/moto23/eshopbox-rate-limiter/actions/workflows/ci.yml)

A lightweight, thread-safe rate limiter built with Java 17.

It allows a maximum of `N` requests within a fixed one-second window, even when multiple threads try to make requests at the same time.

Each call to `allowRequest()` returns `true` if a permit is available and `false` if the limit has been reached. The quota resets when the next window begins. Zero or negative limits are rejected with an `IllegalArgumentException`.

## Build and Run

Prerequisites: Git, JDK 17 and Apache Maven.

```sh
git clone https://github.com/moto23/eshopbox-rate-limiter.git
cd eshopbox-rate-limiter
mvn clean verify
```

Check `mvn -version` to confirm Maven is using Java 17.

## Usage

Create one limiter for each request budget and share it across all relevant request handlers.

```java
import com.eshopbox.ratelimiter.RateLimiter;

public final class Example {
    private static final RateLimiter LIMITER = new RateLimiter(100);

    public static boolean admitRequest() {
        return LIMITER.allowRequest();
    }
}
```

## How It Works

```mermaid
flowchart TD
    callers["Concurrent callers"] --> clock
    subgraph limiter["Shared RateLimiter · synchronized allowRequest()"]
        clock["Read monotonic time and compute window"] --> changed{"New window?"}
        changed -->|Yes| reset["Reset request count"]
        reset --> quota{"Count equals N?"}
        changed -->|No| quota
        quota -->|Yes| reject["Return false"]
        quota -->|No| approve["Increment and return true"]
    end
```

The limiter keeps track of the current window and the number of requests accepted within it.

I used `synchronized` to keep the clock read, window reset, quota check and counter increment inside a single critical section. This prevents multiple threads from observing the same available permit and exceeding the configured limit.

An atomic counter alone would not protect the window reset and quota check as one operation.

I chose `System.nanoTime()` instead of wall-clock time so that system clock adjustments do not affect the window calculation.

## Testing and Verification

| Test scenario | Observed result |
| --- | --- |
| Maven verification | All 10 test cases passed |
| 1,000 concurrent requests, limit 100 | 100 accepted, 900 rejected |
| 1,000 concurrent requests, limit 1 | 1 accepted, 999 rejected |
| Five consecutive windows | Exactly 5 approvals per batch of 64 requests |
| Window boundaries | Verified 1 ns before, at and after rollover, including signed clock wraparound |

I also tested two intentionally broken implementations to check whether the test suite could detect incorrect behavior:

- Allowing one extra request caused 7 of the original 9 tests to fail.
- Resetting only exhausted counters passed the original tests but failed the additional partial-window reset test.

This helped identify and close a genuine gap in the test coverage.

## Performance Benchmarks

A separate OpenJDK JMH project measures throughput and latency under different workloads and thread counts.

The benchmark project remains independent of the core implementation and normal CI builds.

See the [benchmark report](benchmarks/README.md) for measured results, reproduction commands, system configuration and measurement limitations.

## Assumptions and Trade-offs

- Fixed one-second windows begin from the creation of each limiter instance. This is my interpretation of the assessment requirements.
- Up to `2N` requests can be accepted across adjacent window boundaries. A strict rolling-window requirement would need a different approach.
- Each limiter maintains its own quota within a single application process.
- Computational work and memory usage are both O(1) per instance.
- Synchronization may introduce waiting under contention and does not guarantee FIFO fairness.

## Security and Automation

The [GitHub Actions workflow](.github/workflows/ci.yml) automatically builds and tests the project on pushes and pull requests.

The workflow uses:

- Commit-pinned GitHub Actions.
- Read-only repository permissions.
- Disabled checkout credential persistence.
- A 10-minute execution timeout.
- Cancellation of superseded workflow runs.
- Maven caching scoped to the root `pom.xml`.

Maven Central may still rate-limit dependency downloads when the cache is unavailable.

[Dependabot](.github/dependabot.yml) checks for Maven and GitHub Actions dependency updates weekly.

During the earlier local security review, no credential-pattern matches were found in the four reachable commits and working tree inspected. An OSV lookup also returned no advisories for the 15 Maven coordinates checked.

These were point-in-time checks, not a guarantee that the repository is vulnerability-free. CI independently automates build and test verification.

## Repository Structure

- [RateLimiter.java](src/main/java/com/eshopbox/ratelimiter/RateLimiter.java) — Core implementation.
- [RateLimiterTest.java](src/test/java/com/eshopbox/ratelimiter/RateLimiterTest.java) — Functional and boundary tests.
- [RateLimiterConcurrencyTest.java](src/test/java/com/eshopbox/ratelimiter/RateLimiterConcurrencyTest.java) — Concurrent request verification.
- [CI workflow](.github/workflows/ci.yml) — Automated build and testing.
- [Benchmark report](benchmarks/README.md) — JMH performance measurements and reproduction instructions.
