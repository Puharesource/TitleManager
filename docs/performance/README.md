# HUD performance

Start with the [3.0.0 scope measurements](scope-837.md) for the placeholder fix, matched Skyhaven runs and remaining tick-time goals. The [earlier validation after review](reviewed.md) covers the original client checks and scaling comparisons. The [pre-review report](combined.md) records the first combined build, including the blocked placeholder regression and its correction.

## Original HUD baseline

[Issue #557](https://github.com/Puharesource/TitleManager/issues/557) measures the plugin before the [#548](https://github.com/Puharesource/TitleManager/issues/548) optimizations. Use the [archived reports](original) for historical context. For regression decisions, rerun the original and the candidate on the same machine.

## Reproduce the measurements

Use a clean checkout of `3d1506f3b08c20a11064ecfacdd8ff677a75909e`. The first Standard, Stress and Soak reports came from `7903a3c6e99a7e8bcf6318e4a64be04553e5087b`. Both commits have Git tree `864bc2d838a284205a29e412ebf989cb66017572`. All Paper reports have the same plugin SHA-256. The JSON retains each run's revision, JVM, hardware, workload and configuration fingerprints. Only the local tick CSV path was removed from Paper reports.

On 16 December 2026 the host was an Apple M5 Pro with 18 logical CPUs, 48 GiB and macOS 27.2.1 arm64. Both suites used Temurin 25.0.5.1+2 and G1. The [simulator](../../testing/hud-simulation/BENCHMARKS.md) used 1.20.4 git-Paper-499, Bukkit API and a 2 GiB maximum heap. [Paper](../../testing/load-test/MEASUREMENTS.md) used 1.21.11 build 133 with the measurement agent on, JFR off, 2 GiB maximum heap (5 GiB for Stress) and a separate 1 GiB client JVM on loopback. Stress changes tracking, view distance and spawn spread as described in [Stress and Soak](../../testing/load-test/SCALE.md). All profiles start with shipped defaults. Standard and Soak also reload fixtures.

Run serially with an otherwise quiet host. The successful runs followed this order across two checkouts of the same tree. The [cleanup results](#cleanup) explain the excluded Soak attempt. Background load and power state were uncontrolled. Follow the [Paper prerequisites](../../testing/load-test/README.md), including Aspire CLI 17.0.2 and sufficient file descriptors for 1,000 players. **Only run the Paper commands after accepting the [Minecraft EULA](https://aka.ms/MinecraftEULA).**

```sh
set -e
reports=$(mktemp -d)
echo "$reports"
run_baseline_paper() { ./gradlew loadTest -PacceptMinecraftEula=true "$@"; }
run_baseline_paper -PloadTestProfile=stress
run_baseline_paper -PloadTestProfile=soak -PloadTestCycles=2
run_baseline_paper -PloadTestProfile=standard
for i in 1 2 3 4 5 6
do
  ./gradlew hudBenchmark -PbenchmarkPlayers=100 -PbenchmarkWarmups=3 -PbenchmarkSamples=3
  cp apps/hud-simulation/build/reports/hud-benchmark.json "$reports/target-$i.json"
done
run_baseline_paper -PloadTestPlayers=1
run_baseline_paper -PloadTestPlayers=10
run_baseline_paper -PloadTestProfile=standard
run_baseline_paper -PloadTestPlayers=10
run_baseline_paper -PloadTestPlayers=1
run_baseline_paper -PloadTestProfile=stress
run_baseline_paper -PloadTestProfile=soak -PloadTestCycles=5
```

Keep each printed Paper JSON, matching CSV and logs. Store new runs separately from the archive. Archive filenames give the profile, players and repetition. Each idle phase measures zero players. The two measured Quick tiers verify the welcome HUD and population. [Standard](../../testing/load-test/STANDARD.md), Stress and Soak also verify the displays during steady operation. The archived reports keep session traffic separate from server costs. Only Stress and Soak give phase traffic for checked intervals.

## Simulator

Values are medians of six JVM medians with their minimum and maximum. Each measured sample covers 60 ticks after three discarded warmups, with three samples per JVM. Idle uses zero players and the others 100. Separate Scenario checks passed before measurement, including all 15 animated rows and the per-player rank placeholder. Idle and static allocations include the simulator tick loop. [Exact Scenario assertions](../../testing/hud-simulation/src/test/kotlin/WorkScenarioTest.kt) independently require zero idle and recurring static HUD work.

| Workload | Main CPU ms | Total CPU ms | Allocated bytes | Retained bytes |
| --- | ---: | ---: | ---: | ---: |
| idle | 0.0675 (0.057–0.082) | 0.1345 (0.107–0.18) | 12,536 (12,536–12,536) | 3,408 (3,072–3,832) |
| static | 0.248 (0.224–0.383) | 0.3035 (0.279–0.481) | 300,536 (300,536–300,536) | 3,074,516 (3,072,768–3,075,624) |
| default | 94.162 (89.818–118.732) | 212.36 (201.336–281.829) | 374,464,860 (372,303,992–387,216,392) | 29,483,884 (29,468,168–29,498,824) |
| heavy | 114.9605 (111.107–125.158) | 808.3245 (775.997–919.869) | 972,690,504 (968,146,504–977,271,776) | 45,692,600 (45,662,648–45,733,096) |
| placeholders | 1.8835 (1.716–2.92) | 9.1045 (7.998–14.38) | 12,374,184 (12,326,672–12,408,304) | 5,230,820 (5,230,616–5,231,504) |

### Blocking limits

The [checked-in limits](../../.github/hud-limits.json) cap the CI workload's allocation for each row and retained bytes for the four populated workloads at 110% of the original median, rounded down to whole bytes. The spread (range divided by median) was below 4% and 0.16% respectively. Both are within the 5% warning threshold. The 10% margin follows the [blocking policy](../agents/performance.md#evaluate-measurements) and limits cumulative drift even when individual changes are small. CPU spread was 12.2–70.1% and idle retention spread was 22%. Keep those relative comparisons. These measurements cover one machine and JDK. Investigate platform differences with matched controls before any explicit budget revision. Never regenerate the limits from candidate results.

Run `python3 .github/scripts/test_compare_hud.py` to replay the control and a known violation. Adding 1,024 bytes per tick to both copies of the recorded static samples moves the median from 300,536 to 361,976 bytes. Relative growth remains zero. Without the calibrated limit the comparator returned 0. It now exits 1 above 330,589 bytes and returns 0 on the unmodified samples.

## Paper

### Shipped defaults

Each row spans two separate runs. Use Standard idle for zero and Standard steady for 100. The other steady rows come from measured Quick (1, 10) and Stress (500, 1,000). Times are elapsed milliseconds per tick. Each range gives the observed minimum and maximum.

| Players | Goal mean / p99 | Ticks | Plugin mean | Plugin p99 | Paper p99 |
| --- | ---: | ---: | ---: | ---: | ---: |
| 0 | Near zero | 120 | 0.0 | 0.0 | 1.292–1.342 |
| 1 | 0.02 / 0.1 | 120–121 | 0.173–0.23 | 0.594–0.884 | 3.639–4.512 |
| 10 | 0.05 / 0.25 | 120 | 0.345–0.426 | 1.165–1.413 | 7.582–11.744 |
| 100 | 0.5 / 1 | 121–122 | 1.82–1.952 | 3.135–3.229 | 8.654–13.031 |
| 500 | 2.5 / 5 | 123–125 | 7.806–8.14 | 13.909–15.205 | 28.417–29.954 |
| 1,000 | 5 / 10 | 88–95 | 26.305–28.038 | 107.034–128.744 | 162.463–176.996 |

All populated runs missed both [provisional targets](../agents/performance.md#evaluate-measurements). Keep those goals advisory. Six seconds leaves p99 at the worst or second-worst tick. Too few observations, overload at 1,000 and a single host preclude stable absolute time limits. Repeat on other hardware with longer windows before enforcing them.

Read the following as phase totals. Main CPU and allocation cover instrumented TitleManager callbacks on the main thread. Paper CPU and allocation include the whole server JVM. GC sums logged pauses. CPU and GC are milliseconds. Memory is MiB, with retained heap sampled after a separate full GC. Pending counts sample plugin-owned Bukkit tasks at tick end and can miss short-lived and asynchronous queues.

| Players | Main CPU | Main alloc | Paper CPU | Paper alloc | GC | Retained | Peak pending |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 0 | 0.0 | 0.0 | 340–393 | 1.6 | 0 | 216.7 | 0 |
| 1 | 21.4–28.2 | 0.76 | 998–1,278 | 26.7–26.8 | 0 | 251.6 | 2–4 |
| 10 | 43.1–53.3 | 7.35–7.44 | 2,537–2,915 | 128.6–129.2 | 0–9.86 | 262.7–263.8 | 19–21 |
| 100 | 232.9–248.2 | 70.62–70.68 | 12,166–13,051 | 1,153.9–1,154.6 | 16.34–18.84 | 352.3–352.4 | 71–144 |
| 500 | 995.2–1,007.8 | 349.42–358.56 | 30,848–31,729 | 5,825.3–5,913.0 | 52.56–53.58 | 792.4–793.8 | 274–281 |
| 1,000 | 2,295.0–2,297.7 | 634.41–651.09 | 51,960–52,023 | 11,105.3–11,562.7 | 61.92–110.02 | 1,358.3–1,361.3 | 2,495–2,896 |

### Other Standard phases

Both 100-player groups passed join, per-player HUD, animation, placeholder, broadcast, world, reload and disconnect checks. After static reload and delivery both windows recorded zero plugin callbacks, main-thread allocations and pending tasks. The animated fixture exercises all 15 Sidebar rows. Times are milliseconds per tick. Treat short burst p99s as observed maxima.

| Phase | Ticks | Plugin mean | Plugin p99 | Paper p99 | Peak pending |
| --- | ---: | ---: | ---: | ---: | ---: |
| join | 52 | 2.847–3.103 | 28.032–28.768 | 195.436–237.896 | 39–40 |
| reload-static | 7 | 18.058–19.848 | 115.027–130.281 | 117.341–133.577 | 648–731 |
| static | 122–123 | 0.0 | 0.0 | 6.405–6.47 | 0 |
| reload-animated | 5–7 | 11.885–15.125 | 55.399–55.931 | 57.423–58.395 | 1,700 |
| animated | 122 | 5.958–6.279 | 20.999–31.095 | 26.26–40.314 | 273–625 |
| broadcast | 44 | 5.841–5.943 | 20.622–22.186 | 25.173–27.239 | 26–759 |
| world-change | 7–9 | 7.806–10.186 | 28.383–49.222 | 179.036–200.223 | 1,715–2,464 |
| world-broadcast | 71–73 | 4.898–5.59 | 21.075–24.451 | 101.922–104.111 | 1,135–1,323 |
| disconnect | 26–27 | 1.281–1.484 | 24.05–29.962 | 366.446–375.263 | 1,415–1,451 |

### Traffic and client cost

Full-session totals include verification and joins. CPU is milliseconds and allocation is MiB in the client JVM. The bytes include uncompressed HUD packet IDs and payloads. Standard exercises additional workloads and Stress staggers joins. Compare each row with its own profile.

| Players | HUD packets | HUD bytes | Client CPU | Client alloc |
| --- | ---: | ---: | ---: | ---: |
| 1 | 352–353 | 83,790–85,410 | 295–313 | 17.0–17.1 |
| 10 | 3,483–3,572 | 845,114–861,701 | 1,077–1,089 | 102.0–103.8 |
| 100 | 218,778–224,767 | 38,572,168–39,471,199 | 5,578–5,907 | 4,944.8–5,060.9 |
| 500 | 266,702–267,801 | 69,058,392–69,141,136 | 17,681–17,933 | 7,090.1–7,107.3 |
| 1,000 | 690,591–693,269 | 182,376,149–182,802,693 | 49,160–52,035 | 18,453.5–18,552.2 |

Stress verified every session with at most 7 ms of observed generator lag. During the steady checks 500 players received 86,919–88,210 HUD packets (24,522,195–24,718,970 bytes), and 1,000 received 157,685–160,621 (45,457,692–46,087,322 bytes). At 1,000 the server completed only 88–95 steady ticks in roughly six seconds. Compare delivered volume with achieved tick rate.

At 1,000, join p99 reached 94.7–104.6 ms for the plugin. Disconnect took only one or two sampled ticks but Paper p99 was 3.58–3.73 seconds and plugin p99 was 238–251 ms. With players gone, 5,655–5,738 plugin tasks were still pending at the last disconnect sample. These short windows cannot establish whether the queues drained.

### Cleanup

Two successful Soak runs verified 200 and 500 sessions with a maximum generator lag of 5 ms. Each cycle used 100 new identities, two reloads, a world change and a disconnect. Every steady sample found 100 player contexts and 100 SQLite cache entries. Every cleanup after three empty seconds found zero of each, zero pending tasks and just the two root jobs. One disconnected player object remained reachable at each collection, with a different name every time. The probe cannot determine ownership.

| Cycles | Active jobs | Cleanup platform threads | Active heap MiB in order | Cleanup heap MiB in order |
| --- | ---: | ---: | --- | --- |
| 2 | 12,918–12,925 | 245–247 | 352.42, 353.96 | 276.65, 279.42 |
| 5 | 12,863–12,952 | 246–249 | 352.50, 354.15, 354.41, 358.28, 358.08 | 280.24, 263.14, 262.52, 265.31, 266.43 |

These short runs leave long-term retention inconclusive. The five-cycle run gained 5.58 MiB of active heap and lost 13.80 MiB of cleanup heap. Both heap and platform threads cover Paper as a whole. Use the longer [Soak profile](../../testing/load-test/SCALE.md#soak) to investigate growth.

One additional five-cycle attempt was rejected before the repeat. Its client log verified 500 sessions and reported 5 ms maximum lag. All 100 clients checked the first restored HUD. The first five ticks of `1-reload-steady` ended with 100 players but the sixth ended with zero, so the run failed with `Incomplete workload: 1-reload-steady`. No figures from that attempt enter the tables.

The [probe](../../testing/load-test/probe/Probe.java) reads the phase at tick start and population at tick end. The [clients](../../testing/load-test/src/main/kotlin/Standard.kt) can close when the driver requests disconnect in `phase.txt`, before Paper acknowledges it in `active-phase.txt`. A disconnect can therefore fall inside a tick still labeled reload. Preserve the rejection and rerun. A future harness could wait for that acknowledgement before closing connections. Changing the harness affects the workload fingerprint.

## Compare later changes

Use [matched, alternating runs](../agents/performance.md) for before-and-after evidence. The archived `target-*.json` files use the benchmark comparator's native format. From the repository root, compare the two original Standard runs using this command.

```sh
python3 apps/load-test/compare_standard.py docs/performance/original/standard-100-1.json docs/performance/original/standard-100-2.json
```

Keep the original fingerprints intact. If shipped settings change, report the changed defaults separately. For a matched comparison, run both plugins with identical inputs under the same harness in clean commits, recording the exact fixture and any compatibility warnings. Verify the resulting hashes. An old configuration with both retired keys can exercise upgrades, while fresh defaults exercise new installations. Do not waive a configuration mismatch or combine these populations.
