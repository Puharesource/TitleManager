# Placeholder refresh and 100-player performance

[Issue #837](https://github.com/Puharesource/TitleManager/issues/837) follows the [original blocked comparison](https://github.com/Puharesource/TitleManager/issues/837#issuecomment-8269487247). The fixed placeholder workload passed after separating the per-tick provider cache from snapshots of built-in player attributes. The comparison used the existing budgets.

## Why the cost increased

Sharing raw and explicit provider requests in [fef9ccb4](https://github.com/Puharesource/TitleManager/commit/fef9ccb4) put an external sample behind `playerSnapshot()`. A rank refresh then constructed the lazy delegates for 23 player attributes, including health, location and experience. Those readers cost memory and main-thread CPU even when their values were never read. [cfa0f87d](https://github.com/Puharesource/TitleManager/commit/cfa0f87d48444a6c38a707858c83a4cf03107701) scopes the provider cache independently to one player and tick, with the same 64-key bound. It still expires on an explicit replacement or rendering reload. Providers still run on the server thread.

The [two-player regression test](../../testing/hud-simulation/src/test/kotlin/WorkScenarioTest.kt) uses the fixed benchmark inputs. Across ticks 26–85 the six rank requests created six unnecessary snapshots before the fix and zero after. Both versions recorded 12 renders, 66 total input lookups, 12 conversions, 60 scheduled runs, three formats, 12 packets and 900 bytes. The [health check](../../testing/hud-simulation/src/test/kotlin/IntegrationScenarioTest.kt) confirms that three health expressions still share one snapshot.

## Comparison design

All measurements used clean checkouts on the same Apple M5 Pro, 18 logical CPUs, 48 GiB, macOS 27.2.1 arm64, Temurin 25.0.5.1+2 and G1. The host ran on battery. Background activity can affect timings. The three revisions were `f1930c97` (M, main), `c19b55c1` (T, pre-fix) and `cfa0f87d` (C, fixed). The [archived reports](scope-837/) include the full revisions and input digests.

### Simulated HUD

Run the [benchmark](../../testing/hud-simulation/BENCHMARKS.md) with 100 players, three warmups and three samples of 60 ticks. Each revision ran in six separate JVMs. The shuffled order was MCT, CTM, TCM, MTC, TMC, CMT. Each build occupied each position twice. Compare medians of JVM medians. CPU measures a simulated interval, not a live server tick.

| Placeholder workload | Main | Pre-fix | Fixed | Change from pre-fix |
| --- | ---: | ---: | ---: | ---: |
| Main thread CPU, ms | 1.5525 | 2.072 | 1.622 | −21.7% |
| Total CPU, ms | 5.474 | 5.824 | 5.259 | −9.7% |
| Allocated bytes | 7,162,648 | 7,540,984 | 7,223,848 | −4.2% |
| Retained bytes | 5,182,236 | 5,303,008 | 5,195,992 | −2.0% |

Every fixed JVM median for main-thread CPU (1.591–1.675 ms) was below every pre-fix median (2.016–2.154 ms). The fixed median was 4.5% above main and the ranges overlapped. Idle total CPU was inconclusive against both controls, as was idle main-thread CPU against main. No workload blocked. The five fixed input digests matched across all revisions. Only the pre-fix and fixed builds shared the Skyhaven defaults. Shipped main CPU changed by +1.7% and total CPU by +1.9% between them. Absolute limits passed.

[Shipped HUD checks](../../testing/hud-simulation/src/test/kotlin/ShippedHudTest.kt) recorded four packets and 852 bytes for the viewer whose visibility changed and three packets and 800 bytes for the other viewer over ticks 120–124. A stalled greeting resumed at the current frame with one Player list packet. The [work checks](../../testing/hud-simulation/src/test/kotlin/WorkScenarioTest.kt) cover static idle periods and disconnects.

### Standard Paper

All eight [Standard](../../testing/load-test/STANDARD.md) runs verified 100 clients on Paper 1.21.11 build 133 with the measurement agent enabled and JFR off. Each pair used matching Skyhaven defaults, a 2 GiB maximum server heap and separate loopback clients. Main predates this workload and its defaults, so the matched control was the integration branch immediately before the cache fix.

| Run order | Pre-fix plugin mean / p99 ms | Fixed plugin mean / p99 ms | Paper p99 ms, pre-fix → fixed |
| --- | ---: | ---: | ---: |
| 1 · T then C | 0.399 / 1.314 | 0.465 / 2.551 | 7.083 → 16.185 |
| 2 · T then C | 0.439 / 2.482 | 0.435 / 4.658 | 10.356 → 9.341 |
| 3 · C then T | 0.546 / 3.855 | 0.391 / 1.115 | 13.099 → 8.216 |
| 4 · C then T | 0.510 / 4.007 | 0.356 / 1.546 | 10.945 → 22.466 |

**The 100-player average met the provisional 0.5 ms goal on every fixed run. The 1 ms p99 goal remains unmet.** The higher average reported in [#828](https://github.com/Puharesource/TitleManager/pull/828) did not recur with this workload. Skyhaven does not request the external rank used by the simulator. Every pair had a higher plugin p99 on the second run, whichever build ran second. With only about 120 steady ticks per run, these results cannot attribute a live timing change to the fix or explain the historical average. Keep the p99 gap visible at release review.

These are medians of four per-run statistics for each build. The p99 columns give the median of the four p99s, not a pooled percentile. Short burst windows can contain as few as five ticks.

| Phase | Pre-fix plugin mean / p99 ms | Paper p99 ms | Fixed plugin mean / p99 ms | Paper p99 ms |
| --- | ---: | ---: | ---: | ---: |
| idle | 0.000 / 0.000 | 1.112 | 0.000 / 0.000 | 1.002 |
| join | 2.958 / 57.881 | 208.722 | 2.887 / 45.699 | 190.006 |
| steady | 0.475 / 3.168 | 10.651 | 0.413 / 2.049 | 12.763 |
| reload-static | 17.557 / 98.749 | 100.934 | 18.650 / 103.706 | 105.910 |
| static | 0.000 / 0.000 | 6.963 | 0.000 / 0.000 | 6.968 |
| reload-animated | 11.036 / 25.803 | 28.441 | 11.801 / 28.291 | 30.649 |
| animated | 4.543 / 12.009 | 15.297 | 4.515 / 13.132 | 16.546 |
| broadcast | 3.999 / 11.570 | 14.513 | 4.008 / 11.826 | 14.495 |
| world-change | 4.984 / 18.001 | 141.092 | 5.941 / 20.358 | 133.364 |
| world-broadcast | 3.304 / 8.741 | 71.196 | 3.373 / 8.832 | 48.214 |
| disconnect | 0.714 / 15.177 | 339.330 | 0.772 / 15.107 | 313.748 |

- All steady observations are included. Each run's largest steady plugin callback total occurred within the first 13 ticks of the window as pending tasks settled to 201. Idle had zero plugin calls. Static had zero HUD packets and no plugin main-thread calls. Four runs recorded 300 asynchronous completions in the first static tick following reload. None recurred, and pending tasks reached zero after disconnect.
- Over the steady window, median main-thread CPU attributed to TitleManager was 73.5 → 64.6 ms and allocation was 28.4 → 28.6 MB. Paper process CPU was 4.88 → 5.39 s, allocation 406.1 → 412.5 MB and retained heap 363.2 → 363.2 MB. Over the complete client workload, median client CPU was 6.90 → 6.70 s and allocation 7.17 → 7.09 GB. The clients received 51.7 → 51.0 MB of HUD traffic. These numbers include run-to-run variation.
- A separate fixed-build JFR profile between pairs two and three sampled Player list delivery in 16.7 MB of the 29.3 MB of weighted steady main-thread allocations with a TitleManager stack. Only two main-thread execution samples included plugin frames. This suggests where to examine allocation next but cannot establish a CPU bottleneck. Phase boundaries used probe CSV uptime and the JFR JVM start timestamp.

### Reconnect and storage

The [storage probe](../../minecraft/storage/README.md#compare-a-100-player-burst) used the same candidate probe source on main and the fixed build, in order MC, CM, MC, CM. Every fresh JVM ran ten rounds of 100 players. Each round changed Sidebar visibility, recorded a Welcome, unloaded everyone and verified both values on reconnect. After three warmups per JVM the 28 measured rounds per build gave these medians.

| Per 100 players | Main | Fixed |
| --- | ---: | ---: |
| Submission wall time | 0.094 ms | 0.096 ms |
| Submission caller CPU | 0.098 ms | 0.100 ms |
| Wall time through verified reconnect | 108.034 ms | 111.389 ms |
| Process CPU | 70.874 ms | 75.547 ms |
| JVM allocation | 818,984 B | 848,064 B |

One storage worker remained idle with zero measured CPU and allocation over 500 ms. No worker remained after shutdown in any run. The comparison includes all intervening storage changes. JVM compilation and disk flushes contribute to the totals. These short measurements cannot isolate a single change or establish a live tick cost.

## Reproduce

Use the [performance requirements](../agents/performance.md), separate clean worktrees, Java 25 and the [Paper prerequisites](../../testing/load-test/README.md), including Minecraft EULA acceptance before running Paper. Build from the repository root in each checkout. Run one command at a time. JFR is a separate diagnostic run.

```sh
./gradlew --offline --max-workers=2 hudBenchmark -PbenchmarkPlayers=100 -PbenchmarkWarmups=3 -PbenchmarkSamples=3
./gradlew --offline --max-workers=2 loadTest -PloadTestProfile=standard
./gradlew --offline --max-workers=2 loadTest -PloadTestProfile=standard -PloadTestJfr=true
```

Replay the comparison tables from the repository root. The archived Paper JSON omits only the local tick CSV path. Keep the matching tick CSVs, logs and JFR recording locally.

```sh
reports=docs/performance/scope-837
python3 .github/scripts/compare-hud.py "$reports" .github/hud-limits.json --require-shipped
main_reports=$(mktemp -d)
for i in 1 2 3 4 5 6
do
  cp "$reports/main-$i.json" "$main_reports/target-$i.json"
  cp "$reports/candidate-$i.json" "$main_reports/candidate-$i.json"
done
python3 .github/scripts/compare-hud.py "$main_reports" .github/hud-limits.json --require-shipped
for i in 1 2 3 4
do
  python3 testing/load-test/compare_standard.py "$reports/standard-target-$i.json" "$reports/standard-candidate-$i.json"
done
```
