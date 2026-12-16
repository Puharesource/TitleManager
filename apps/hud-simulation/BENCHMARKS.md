# Compare HUD CPU and memory

Run the following command at the root of each checkout on the same machine. The defaults shown below exercise 100 players. Choose 1–1,000 players for the four populated workloads. The idle workload always runs with zero players.

```sh
./gradlew hudBenchmark -PbenchmarkPlayers=100 -PbenchmarkWarmups=3 -PbenchmarkSamples=7
```

Gradle launches a separate JDK 25 process with a 2 GiB maximum heap and G1. The task runs offline after the initial dependency downloads. You can add `--offline`. No Aspire process, live server or game client is needed.

Keep a copy of `apps/hud-simulation/build/reports/hud-benchmark.json` before rerunning. The console gives the median and range across samples. The JSON retains each sample and identifies the commit (`-dirty` for local edits), machine, JVM, simulated server build, adapter and run settings. Each workload includes a SHA-256 digest of the sorted configuration and animation files used for activation. Compare matching configurations and settings on a quiet machine. Repeat each revision to estimate run-to-run noise, especially for small CPU times. See [the performance requirements](../../docs/agents/performance.md) for interpreting a regression.

## What runs

A separate [Scenario](SCENARIOS.md) checks serialized output with the shared client before each workload. The benchmark fails if the intended players or displays are missing. The [workload definitions](src/main/kotlin/BenchmarkWorkloads.kt) use the automatic adapter for 1.20.4.

| Workload | Expected HUD |
| --- | --- |
| idle | No online players or packets |
| static | Welcome header and heading, Lobby footer and two fixed rows |
| default | Shipped animated Player list and Sidebar with the recipient's name |
| heavy | Two alternating frames on the header, footer, heading and all 15 rows |
| placeholders | Player name, simulated PlaceholderAPI rank, online count and server time |

Every warmup and sample starts a fresh Scenario. Players join with automatic displays disabled. After five ticks, a configuration reload activates the HUD for existing players, excluding join messages. The first 20 ticks after activation allow initial delivery. The next 60 ticks supply one CPU and allocation sample. At least one warmup is discarded and at least two samples are required.

## Measurement boundaries

The simulator serializes Bukkit and asynchronous coroutine work on one platform thread. The JVM thread counters measure real CPU and allocations. The simulated clock only decides when work becomes due.

| JSON field | Scope per sample |
| --- | --- |
| `mainThreadCpuNanos` | Sum of CPU time inside Bukkit scheduler ticks, including synchronous plugin callbacks |
| `totalCpuNanos` | CPU for the full tick loop, including the main-thread portion and coroutine dispatch before and after each Bukkit tick |
| `allocatedBytes` | Cumulative bytes allocated on that thread during the same loop |
| `retainedBytes` | Change in post-GC live heap from the joined, HUD-disabled baseline to the end of the sample with the HUD active |

CPU and allocation exclude process startup, server and player creation, configuration loading, initial delivery, explicit collections, validation and reporting. Packet conversion and serialization still run. Measurement runs discard packets on arrival. The heap comparison includes active displays, scheduler state and changes in shared JVM and simulator state. Small deltas may be negative. Treat this as an estimate of incremental HUD retention.

The measurements include simulated server and scheduler overhead. They omit CPU spent on JVM service threads, real network I/O and contention between workers. Use exact Scenario counters for zero-work assertions and the [real-server profile](../../docs/agents/performance.md#real-server-profiles) for live tick cost.

## Repeatability check

At `04abf80` on an Apple M5 Pro, macOS 27.2.1, Temurin 25.0.5.1 and git-Paper-499, four invocations used `-PbenchmarkPlayers=10` with the default warmups and sample count. Each invocation started its own JVM. In the third run only, each call to `MainThreadMeter.startTick` assigned a new 256 KiB byte array to a volatile field on the meter. Only the last array stayed reachable.

| Run | Idle allocated bytes | Idle retained bytes | Default total CPU (ms) | Default allocated bytes |
| --- | ---: | ---: | ---: | ---: |
| Original | 12,536 | 4,544 | 26.279 | 37,509,552 |
| Repeat | 12,536 | 4,544 | 27.496 | 37,711,656 |
| Added allocation | 15,742,136 | 266,704 | 27.248 | 52,922,992 |
| Restored | 12,536 | 4,360 | 25.897 | 37,533,528 |

These are medians per 60 ticks. The idle allocation increased by exactly 60 × 262,160 bytes including array headers, while retained heap grew by one array. The default CPU result stayed inside the range of the unchanged runs. Treat that CPU difference as inconclusive. The measurements illustrate the method and set no budgets.
