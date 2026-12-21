# EshopBox Rate Limiter

[![CI](https://github.com/moto23/eshopbox-rate-limiter/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/moto23/eshopbox-rate-limiter/actions/workflows/ci.yml)

`RateLimiter` is a thread-safe Java 17 class for callers that share one request budget. Construct it with a positive integer limit `N`. Each call to `allowRequest()` returns `true` and consumes one permit while capacity remains. Once the window has admitted `N` requests, further calls return `false` until the next window. A zero or negative limit throws `IllegalArgumentException`.

## Build and use

Install Git, JDK 17 and Apache Maven. Check that `mvn -version` reports Java 17.

```sh
git clone https://github.com/moto23/eshopbox-rate-limiter.git
cd eshopbox-rate-limiter
mvn clean verify
```

Create one instance for each budget and reuse it across request handlers.

```java
import com.eshopbox.ratelimiter.RateLimiter;

public final class Example {
    private static final RateLimiter LIMITER = new RateLimiter(100);

    public static boolean admitRequest() {
        return LIMITER.allowRequest();
    }
}
```

## How it enforces the limit

```mermaid
flowchart TD
    callers["Concurrent callers"] --> clock
    subgraph limiter["Shared RateLimiter · synchronized allowRequest()"]
        clock["Read nanoTime and compute window"] --> changed{"Window changed?"}
        changed -->|Yes| reset["Record window and reset count"]
        reset --> quota{"Count equals N?"}
        changed -->|No| quota
        quota -->|Yes| reject["Return false"]
        quota -->|No| approve["Increment and return true"]
    end
```

The count records approvals in the most recently observed window. Under one instance monitor, the first call to observe a new window resets the count to zero. A caller increments only below `N`, so the count stays between zero and `N`. No other caller can interleave a reset or increment between the quota check and the decision.

`synchronized` keeps the clock read, window transition and quota update together. An atomic counter alone would leave the window transition uncoordinated. `System.nanoTime()` measures monotonic elapsed time, so wall-clock adjustments have no effect on the window calculation.

## Assumptions and limits

Fixed one-second windows are anchored to instance creation. They reflect an interpretation of the assessment wording, with no explicit confirmation that rolling-window semantics are excluded. Up to `2N` approvals can occur around a boundary, with `N` on each side.

State is process-local and each instance has its own quota. Calls do O(1) computational work and use O(1) space per instance. Monitor contention can delay callers and lock acquisition has no FIFO guarantee.

## Observed test results

| Check | Result |
| --- | --- |
| `mvn clean verify` | 10 cases passed |
| 1,000 attempts per frozen window | Limit 100 yielded 100 approvals and 900 rejections. Limit 1 yielded 1 approval and 999 rejections. |
| Five consecutive windows | Exactly 5 approvals in each batch of 64 attempts |
| Boundaries | Checked 1 ns before, at and 1 ns after rollover, plus a large jump across signed clock wrap |
| Targeted audit mutations | An extra approval failed 7 of the original 9 cases. Resetting only exhausted counters passed all 9, then failed the added partial-window test. |

## Security and Automation

GitHub Actions runs the core Maven verification on pushes and pull requests using commit-pinned actions, read-only repository permissions, and checkout with credential persistence disabled. A 10-minute timeout bounds each job, and newer runs cancel superseded runs for the same ref and event. The Maven cache key uses the root `pom.xml`. Maven Central can still rate-limit downloads on a cache miss. [CI workflow](.github/workflows/ci.yml)

Dependabot checks weekly for version updates to GitHub Actions and both Maven projects. [Dependabot configuration](.github/dependabot.yml)

The previous local audit found no credential-pattern matches in the four reachable commits and the working tree it inspected. An OSV lookup returned no advisories for the 15 Maven coordinates checked at that time. These point-in-time checks cover the patterns and coordinates queried. CI automates build and test verification.

## Repository structure

- [RateLimiter.java](src/main/java/com/eshopbox/ratelimiter/RateLimiter.java) implements the limiter.
- [RateLimiterTest.java](src/test/java/com/eshopbox/ratelimiter/RateLimiterTest.java) checks the contract and window boundaries.
- [RateLimiterConcurrencyTest.java](src/test/java/com/eshopbox/ratelimiter/RateLimiterConcurrencyTest.java) exercises shared quotas.
- [ci.yml](.github/workflows/ci.yml) runs Maven on pushes and pull requests.
- [Benchmark report](benchmarks/README.md) gives JMH throughput and latency measurements with reproduction commands.
