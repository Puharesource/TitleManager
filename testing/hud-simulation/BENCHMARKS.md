# Compare HUD CPU and memory

Run the following command at the root of each checkout on the same machine. The defaults shown below exercise 100 players. Choose 1–1,000 players for the five populated workloads. The idle workload always runs with zero players.

```sh
./gradlew hudBenchmark -PbenchmarkPlayers=100 -PbenchmarkWarmups=3 -PbenchmarkSamples=7
```

Gradle launches a separate JDK 25 process with a 2 GiB maximum heap and G1. The task runs offline after the initial dependency downloads. You can add `--offline`. No Aspire process, live server or game client is needed.

Keep a copy of `testing/hud-simulation/build/reports/hud-benchmark.json` before rerunning. The console gives the median and range across samples. The JSON retains each sample and identifies the commit (`-dirty` for local edits), machine, JVM, simulated server build, adapter and run settings. Each workload includes a SHA-256 digest of the sorted configuration and animation files used for activation. Compare matching configurations and settings on a quiet machine. Repeat each revision to estimate run-to-run noise, especially for small CPU times. See [the performance requirements](../../docs/agents/performance.md) for interpreting a regression.

## What runs

A separate [Scenario](SCENARIOS.md) checks serialized output with the shared client before each workload. The benchmark fails if the intended players or displays are missing. The [workload definitions](src/main/kotlin/BenchmarkWorkloads.kt) use the automatic adapter for 1.20.4.

| Workload | Expected HUD |
| --- | --- |
| idle | No online players or packets |
| static | Welcome header and heading, Lobby footer and two fixed rows |
| default | Original animated Player list and Sidebar with visible scores and the recipient's name |
| heavy | Two alternating frames on the header, footer, heading and all 15 rows |
| placeholders | Player name, simulated PlaceholderAPI rank, online count and server time |
| shipped | Skyhaven gradient and Status Sidebar with aligned name, visible count and server time |

### Fixed inputs and shipped defaults

The five entries in `workloads` use the [original inputs](src/main/resources/benchmark-4c4dcaaa.json).
This map preserves the exact file contents from `modules/bukkit/defaults/src/main/resources`
at `4c4dcaaa`, with `DefaultConfigs/*.yml` at the root and `DefaultAnimations/*.txt`
under `animations/`. The simulator provides `advanced.yml` separately. It contains
only `usingConfig: false` at startup and `usingConfig: true` at activation. The
workload-specific overrides win. Reload replaces all editable files with the
activation map. The plugin can still generate new files while loading that map.
Those files are plugin outputs. The digest covers every file supplied to reload.
[HudBenchmarkTest](src/test/kotlin/HudBenchmarkTest.kt) checks all five digests
against the original target reports.

After those measurements, the same JVM records a separate `shipped` result
with its own input digest and raw samples. The production configuration loader
populates an empty directory before the simulator starts. This avoids selecting
legacy formatting by creating `advanced.yml` too early. The benchmark disables
automatic displays for joins in API-only mode, then restores the shipped `config.yml`
and activates all generated files including the shipped animations. In the shipped
workload even-numbered viewers cannot see Player1. Validation checks each
viewer's count in both displays before measurement.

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

### Isolate static HUD allocations

[WorkScenarioTest](src/test/kotlin/WorkScenarioTest.kt) requires zero recurring
scheduled work. To measure allocations separately, compare the static
workload to a control with the same population and completed scheduler tasks.
MockBukkit 4.134.1 copies its task list each tick, including completed tasks.
A control without those entries understates simulator overhead.

For [#563](https://github.com/Puharesource/TitleManager/issues/563), a local
test ran the static workload twice per pair with 100 players. In the first
run, set `usingConfig: false` on reload and submit 400 empty one-shot Bukkit
tasks, matching the initial Player list, heading and two row deliveries per
player. In the second, enable the static HUD normally. Disable trace recording
in both, advance to tick 25, then measure the thread's allocated bytes through
tick 85. After six warmup pairs, all three measured pairs on Temurin
25.0.5.1+2 arm64 allocated 299,096 bytes per run in both conditions.
The incremental cost was zero. Keep the raw simulator totals for CI.
A different adapter or delivery strategy can change how many initial
Bukkit tasks the control needs.

## Repeatability check

At `04abf80` on an Apple M5 Pro, macOS 27.2.1, Temurin 25.0.5.1 and git-Paper-499, four invocations used `-PbenchmarkPlayers=10` with the default warmups and sample count. Each invocation started its own JVM. In the third run only, each call to `MainThreadMeter.startTick` assigned a new 256 KiB byte array to a volatile field on the meter. Only the last array stayed reachable.

| Run | Idle allocated bytes | Idle retained bytes | Default total CPU (ms) | Default allocated bytes |
| --- | ---: | ---: | ---: | ---: |
| Original | 12,536 | 4,544 | 26.279 | 37,509,552 |
| Repeat | 12,536 | 4,544 | 27.496 | 37,711,656 |
| Added allocation | 15,742,136 | 266,704 | 27.248 | 52,922,992 |
| Restored | 12,536 | 4,360 | 25.897 | 37,533,528 |

These are medians per 60 ticks. The idle allocation increased by exactly 60 × 262,160 bytes including array headers, while retained heap grew by one array. The default CPU result stayed inside the range of the unchanged runs. Treat that CPU difference as inconclusive. The measurements illustrate the method and set no budgets.

## Pull request checks

Every pull request runs the [Scenario work and packet assertions](src/test/kotlin/WorkScenarioTest.kt) through Gradle verification. Exact counts include idle ticks and the quiet interval after a static display arrives. These checks block even a single extra operation.

For changes that could affect the runtime or measurement, [CI](../../.github/workflows/ci.yml) checks out the target commit and GitHub's candidate merge commit on one runner. It shuffles six runs per revision and launches them sequentially. Each run uses a fresh JVM with 100 players (zero for idle), three warmups and three samples of 60 ticks. The job summary shows results. Download the `hud-benchmark` artifact for raw JSON, run order and the comparison. Run the following commands to test the rules and repeat the comparison on the extracted reports.

```sh
python3 .github/scripts/test_compare_hud.py
python3 .github/scripts/compare-hud.py reports .github/hud-limits.json --require-shipped
```

Only a target whose history predates the benchmark and limit file bootstraps with `--bootstrap`. CI still runs the candidate and checks absolute limits. After introduction, missing reports or tasks fail the job. The comparator rejects mismatched hardware, JVM, server, workloads, player counts, configuration digests and sampling settings. Keep the fixture inputs identical across revisions. Live Paper runs and Aspire remain separate.

CI requires six candidate `shipped` results with the same digest, player count
and sampling settings across runs. They use the same population and sample count
as `default`. The comparator applies the `default` absolute limits independently
to both results. A target with matching shipped inputs also supplies a relative
baseline. If it predates the shipped measurement or shipped inputs changed, only
the shipped result lacks a relative baseline. The five fixed workloads must
still match across revisions. Omit `--require-shipped` when replaying archives
where neither revision measured shipped defaults.

### Reliability and budgets

For each workload and metric independently, take the median within each JVM, then report the median across the six JVMs. The percentage uses these two summary medians. To test a threshold, increase every target JVM median by that percentage. **All six candidate JVM medians must strictly exceed all six adjusted target medians** to call the regression reliable. A tie counts against separation.

At the threshold, assuming exchangeable observations after scaling, only one of the 924 equally likely ways to assign six candidate labels to twelve ranks puts every candidate above every target. This conservative one-sided rank test has probability at most 1/924 per test under that null. Across five fixed workloads, four metrics and two thresholds, the union bound is 40/924 (under 5%). With a matching shipped baseline it becomes 48/924 (about 5.2%). Systematic drift can violate exchangeability. Shuffling run order reduces that risk. Samples from a single JVM share process state and never count as independent runs.

| Result | Rule |
| --- | --- |
| BLOCK | Reliable increase above 10%, or a breached absolute limit |
| WARN | Reliable increase above 5% without evidence sufficient to block |
| INCONCLUSIVE | Summary increase above 5% without reliable separation, or no positive denominator |
| PASS | No threshold triggered |
| NO BASELINE | Target predates the benchmark or lacks matching shipped inputs |

If every target allocation sample is zero, any candidate allocation blocks. Elapsed CPU and retained heap can hit zero through measurement noise. A nonpositive baseline for those metrics yields no percentage. Use Scenario assertions for zero-work guarantees.

[Calibrated limits](../../.github/hud-limits.json) map `workload.metric` keys such as `static.allocatedBytes` to nonnegative integer maxima in the raw units per 60 ticks. A candidate summary median above its limit blocks regardless of relative noise. The [original baseline](../../docs/performance/README.md#blocking-limits) records the six JVM medians, their spread and the rationale for fixed limits at the CI population and sample length. Changes require an explicit edit. Do not copy provisional live tick targets into simulator limits.

### Intentional regression check

At `a767772` on the same M5 Pro, JDK and server build as the repeatability check, six fresh JVMs per stage used 10 players, three warmups and three samples. The stages ran sequentially to test the comparator. The temporary per-tick allocation described above caused a blocking result. Removing it restored the passing exit status. Both restored idle CPU comparisons remained inconclusive.

| Stage | Idle allocated bytes | Idle retained bytes | Comparison exit |
| --- | ---: | ---: | ---: |
| Original | 12,536 | 3,520 | Baseline |
| Added allocation | 15,742,136 | 265,400 | 1 |
| Restored | 12,536 | 3,432 | 0 |

### Visibility-sensitive counts

Run `./gradlew hudBenchmark -PbenchmarkVisibility=true -PbenchmarkPlayers=100 -PbenchmarkWarmups=3 -PbenchmarkSamples=3`
to measure the separate visibility workload. Half the viewers cannot see Player1.
Validation checks each viewer's count on both displays before measuring unchanged
rosters. Repeat with 1 and 10 players to compare scaling. Keep these reports
separate from the default comparison because they contain only this workload.
