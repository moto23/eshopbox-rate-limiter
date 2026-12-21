# Shared RateLimiter benchmarks

One invocation calls the production `allowRequest()` once and returns its boolean to JMH for consumption. Workers in a trial share one limiter for the measured workload (`Scope.Benchmark`). The benchmark links the locally installed core JAR. It uses the existing package-private clock constructor only for the two controlled paths.

| Workload | Limit | Clock and request outcome |
| --- | ---: | --- |
| Allowed | 10,000 | Synthetic time advances 100,000 ns on every clock read inside the decision. Each full simulated second contains 10,000 calls, so every call succeeds. |
| Rejected | 1 | The clock stays at zero. Setup consumes the only permit before timing, so every measured call rejects. |
| Mixed | 100 | The public constructor uses `System.nanoTime()`. The first 100 calls in each creation-aligned second succeed and subsequent calls reject. This sustained workload is rejection-heavy. |

## Local results

Measured on 2026-12-21 with an Intel Core i5-1135G7 (4 cores, 8 logical processors), Windows 11 Home build 26300, Eclipse Temurin OpenJDK 17.0.13+11 (64-bit Server VM), Maven 3.10.2 and OpenJDK JMH 1.37. Each workload, thread count and mode ran in two fresh JVM forks, each with three 1-second warmups and five 1-second measurements. JMH reported no extra JVM options and used compiler blackholes.

| Workload | Threads | Million decisions/s | p50 ns | p95 ns | p99 ns |
| --- | ---: | ---: | ---: | ---: | ---: |
| Allowed | 4 | 36.35 +/- 2.20 | 100 | 500 | 19,200 |
| Rejected | 4 | 37.26 +/- 1.87 | 100 | 300 | 10,000 |
| Mixed | 1 | 24.44 +/- 1.38 | 100 | 100 | 100 |
| Mixed | 4 | 14.30 +/- 1.10 | 100 | 800 | 50,496 |
| Mixed | 16 | 14.18 +/- 0.98 | 100 | 700 | 226,048 |

The `+/-` value is JMH’s 99.9% confidence interval half-width. With the real clock, four and sixteen callers had similar mean throughput in this run. Sampled p99 rose from 50.5 µs to 226 µs.

Throughput is the aggregate rate of completed admission decisions. For the allowed path it also counts approvals. For the rejected path the approval rate is zero. The mixed run did not instrument successful approvals per second. Its decision rate includes both outcomes.

The percentiles are sampled per-call latency from separate `SampleTime` runs and include monitor acquisition. They describe continuously calling workers on this machine. Timer resolution and sampling overhead matter at these durations. Synthetic clocks change the work done inside the monitor, so comparing rows across workloads combines clock cost, limit and branch behavior. The 16-thread run oversubscribes the eight logical processors. CPU affinity, power policy and background activity were uncontrolled.

## Reproduce

From the repository root in PowerShell with JDK 17 and Maven on the path, install the current core JAR and package the standalone harness.

```powershell
mvn clean install
mvn -f benchmarks/pom.xml clean package
java -jar benchmarks/target/benchmarks.jar -l
```

The [benchmark source](src/main/java/com/eshopbox/ratelimiter/RateLimiterBenchmark.java) sets the fork and iteration counts. The following commands reproduce the five configurations and write JMH JSON and logs under the ignored benchmark build directory.

```powershell
foreach ($threads in 1,4,16) {
    $pattern = if ($threads -eq 4) { 'RateLimiterBenchmark.*' } else { 'RateLimiterBenchmark.mixed' }
    foreach ($mode in 'thrpt','sample') {
        $unit = if ($mode -eq 'thrpt') { 's' } else { 'ns' }
        java -jar benchmarks/target/benchmarks.jar $pattern -t $threads -bm $mode -tu $unit -foe true -rf json -rff "benchmarks/target/$threads-$mode.json" -o "benchmarks/target/$threads-$mode.log"
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    }
}
```

The normal root build runs the correctness tests independently. CI has no benchmark timing threshold.
