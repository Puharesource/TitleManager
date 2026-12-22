# Runtime isolation in the standalone Bukkit plugin

[#810](https://github.com/Puharesource/TitleManager/issues/810) replaced global Koin registrations with explicit construction per plugin instance. These measurements compare the immediate parent `f39152a7` with `1a234d20` before subsequent tooling changes. Both checkouts were clean. Timed runs were sequential on AC power with other project builds paused and normal desktop and security services active. The machine was an Apple M5 Pro with 18 logical CPUs, 48 GiB RAM and macOS 27.2.1 arm64, running Temurin 25.0.5.1+2.

## Download and installation

The [distribution comparison](../tooling-review.md#compare-the-bukkit-distribution) measured 23,961,574 → 23,433,771 bytes, a reduction of 527,803 bytes (2.20%). Removing `io.insert-koin:koin-core-jvm:4.2.2` saved 409,029 compressed class bytes. The rest came from 52,283 fewer TitleManager bytes, 577 fewer resource bytes and 65,914 fewer ZIP overhead bytes. No shipped dependencies were added. SQLite natives stayed at 12,135,006 compressed bytes.

`./gradlew --offline :apps:bukkit-plugin:check` passed including the packaged SQLite smoke test and 460 plugin tests. `python3 scripts/contracts/check.py` passed including the external installed and embedded consumers. Two providers on one Bukkit scheduler could start the same owner's Countdown with the same ID. Stopping one left the other able to reload and complete the Countdown. A startup failure after opening storage withdrew only the failed host's services.

For the separate discovery check, load the release JAR with MockBukkit's file loader. Exclude project outputs, standalone SQLite and both optional API JARs from the host classpath. Repeat with the optional API JARs, mock plugins named PlaceholderAPI, Vault and CombatLogX and a Vault economy provider. Both runs discovered all 15 adapter factories, exposed the API, passed `tm diagnostics` with the expected integration states and opened `playerinfo.sqlite` through the packaged driver. This verifies discovery with simulated providers.

## Startup and reload

The [lifecycle probe](../../scripts/contracts/runtime/README.md) measured first enable with fresh defaults and SQLite, followed by five warmup reloads and 30 measured reloads with no players. Each revision ran in six fresh JVMs using G1 and a 256 MiB initial and 1 GiB maximum heap. The order was AB, BA, AB, BA, AB, BA with A as the parent. Each row gives the median of the six JVM results. Reload results use the median within each JVM.

| Metric | Parent | Candidate | Change |
| --- | ---: | ---: | ---: |
| First enable | 475.724 ms | 442.843 ms | −6.9% |
| First enable allocation | 56,932,416 B | 53,683,168 B | −5.7% |
| Reload | 4.190 ms | 4.044 ms | −3.5% |
| Reload allocation | 2,532,298 B | 2,342,596 B | −7.5% |
| Heap after first enable | 33,330,212 B | 33,072,408 B | −0.8% |
| Heap after warmup | 38,832,992 B | 33,222,328 B | −14.4% |
| Heap after reloads | 37,864,304 B | 33,238,052 B | −12.2% |
| Heap after disable | 37,848,948 B | 33,305,900 B | −12.0% |

Startup and reload times overlap. The first target enable took 1,493 ms. All other enables took 422–533 ms. Reload medians ranged from 4.097–4.544 ms on the parent and 3.961–4.370 ms on the candidate. Treat timing differences as inconclusive. The allocation and heap values cover the entire JVM including MockBukkit. Heap was sampled after requesting a collection. Both revisions held 20 listeners, zero pending tasks, three services and one TitleManager thread after enable, warmup and 35 reloads. All four counts fell to zero after disable.

## HUD work

`./gradlew --offline :apps:hud-simulation:test checkArchitecture checkKotlinAbi` passed all 673 simulator tests, including the six [tournament reload Scenarios](../../testing/hud-simulation/src/test/kotlin/TournamentReloadTest.kt). After a rejected edit and six accepted Welcome edits, Alice received no additional HUD work over ticks 9–24 and saw the expected finish Title at tick 25. Bob saw the last accepted Welcome after joining. In the late viewer Scenario, the shared animation prepared two frames over ticks 0–39, then two replacement frames over ticks 40–43. Ticks 45–80 had zero HUD work after the final disconnect.

Use the [performance procedure](../agents/performance.md) in both clean checkouts. The simulator used G1 with a 2 GiB maximum heap. The shuffled order was as follows.

```sh
reports=$(mktemp -d)
for run in target-2 target-6 candidate-1 candidate-6 target-4 candidate-4 candidate-2 target-3 candidate-5 candidate-3 target-1 target-5; do
  tree=${run%-*}
  (cd "$tree" && ./gradlew hudBenchmark -PbenchmarkPlayers=100 -PbenchmarkWarmups=3 -PbenchmarkSamples=3)
  cp "$tree/apps/hud-simulation/build/reports/hud-benchmark.json" "$reports/$run.json"
done
(cd candidate && python3 .github/scripts/compare-hud.py "$reports" .github/hud-limits.json --require-shipped)
```

### Simulator results

The simulator used the Bukkit API adapter on 1.20.4 git-Paper-499. The comparator passed the unchanged budgets for every workload. The only inconclusive result was idle retained memory. The median rose 8,760 bytes, but the per-JVM medians overlapped (4,568–44,816 bytes on the parent and 576–34,152 bytes on the candidate). The large percentage reflects the small baseline.

100 players, 60 ticks per sample. Medians of six JVM medians.

| Workload | Metric | Target | Candidate | Change | Result |
|---|---|---:|---:|---:|---|
| idle | mainThreadCpuNanos | 87000 | 67000 | -23.0% | PASS |
| idle | totalCpuNanos | 175000 | 146500 | -16.3% | PASS |
| idle | allocatedBytes | 12536 | 12536 | +0.0% | PASS |
| idle | retainedBytes | 4568 | 13328 | +191.8% | INCONCLUSIVE |
| static | mainThreadCpuNanos | 169000 | 161000 | -4.7% | PASS |
| static | totalCpuNanos | 226000 | 214500 | -5.1% | PASS |
| static | allocatedBytes | 113336 | 113336 | +0.0% | PASS |
| static | retainedBytes | 725384 | 726164 | +0.1% | PASS |
| default | mainThreadCpuNanos | 83148000 | 81898500 | -1.5% | PASS |
| default | totalCpuNanos | 153187000 | 147966500 | -3.4% | PASS |
| default | allocatedBytes | 329284280 | 330201064 | +0.3% | PASS |
| default | retainedBytes | 8652316 | 8651944 | -0.0% | PASS |
| heavy | mainThreadCpuNanos | 54692000 | 54964500 | +0.5% | PASS |
| heavy | totalCpuNanos | 192967500 | 191141500 | -0.9% | PASS |
| heavy | allocatedBytes | 322377192 | 319972392 | -0.7% | PASS |
| heavy | retainedBytes | 8769208 | 8769372 | +0.0% | PASS |
| placeholders | mainThreadCpuNanos | 1550000 | 1489500 | -3.9% | PASS |
| placeholders | totalCpuNanos | 5337000 | 5235500 | -1.9% | PASS |
| placeholders | allocatedBytes | 7172248 | 7143760 | -0.4% | PASS |
| placeholders | retainedBytes | 5183536 | 5183784 | +0.0% | PASS |
| shipped | mainThreadCpuNanos | 158999000 | 159356500 | +0.2% | PASS |
| shipped | totalCpuNanos | 162214500 | 162511500 | +0.2% | PASS |
| shipped | allocatedBytes | 389367228 | 391649764 | +0.6% | PASS |
| shipped | retainedBytes | 15886232 | 15860320 | -0.2% | PASS |

## Live Paper ticks

Follow the [Paper prerequisites and EULA setup](../../testing/load-test/README.md) before running Standard. Use `./gradlew loadTest -PloadTestProfile=standard` in order target, candidate, target, candidate. Keep the report, server console and tick CSV from each run. Run `python3 apps/load-test/compare_standard.py /path/to/target.json /path/to/candidate.json` for each pair in the candidate checkout.

Paper 1.21.11 build 133 ran with JFR off and a 1–2 GiB G1 heap. Both pairs matched configuration and workload hash `7933087d4ccaf2132b4f60a63f1c9f35dd5d7272cb3ec413db883be412cc5b7c`. All 100 clients verified every applicable phase in each run, including recipient selection, and Paper returned to zero players after disconnect.

The table reports TitleManager main-thread mean/p99 and Paper's overall p99, in milliseconds per tick. The two pairs have separate columns. Keep reloads and other bursts separate from continuous display updates.

| Phase, plugin mean/p99 and Paper p99 | 1 Parent | 1 Candidate | 2 Parent | 2 Candidate |
| --- | ---: | ---: | ---: | ---: |
| idle | 0.000/0.000 · 1.655 | 0.000/0.000 · 1.369 | 0.000/0.000 · 1.256 | 0.000/0.000 · 1.175 |
| join | 5.102/66.287 · 183.350 | 4.949/77.244 · 224.952 | 5.001/78.798 · 250.124 | 5.000/42.200 · 147.726 |
| steady | 2.575/7.992 · 13.369 | 2.289/6.814 · 13.642 | 2.578/8.534 · 14.841 | 2.511/7.488 · 15.558 |
| reload-static | 12.508/83.785 · 86.568 | 13.123/84.438 · 86.659 | 12.814/86.078 · 88.489 | 17.130/81.341 · 83.559 |
| static | 0.000/0.000 · 7.147 | 0.000/0.000 · 8.478 | 0.000/0.000 · 6.997 | 0.000/0.000 · 7.452 |
| reload-animated | 9.586/21.857 · 24.196 | 10.146/23.771 · 26.240 | 14.066/23.818 · 25.911 | 9.473/20.756 · 23.000 |
| animated | 5.494/14.463 · 17.629 | 5.492/13.823 · 17.006 | 5.242/14.226 · 17.547 | 5.540/14.515 · 18.015 |
| broadcast | 5.266/14.403 · 17.661 | 5.746/14.790 · 18.119 | 5.760/15.784 · 19.349 | 5.706/14.349 · 16.810 |
| world-change | 6.016/21.968 · 137.307 | 4.621/14.748 · 144.780 | 5.701/25.198 · 148.205 | 5.971/21.998 · 136.573 |
| world-broadcast | 4.710/11.681 · 85.759 | 4.310/11.661 · 26.049 | 4.503/10.025 · 19.662 | 4.627/10.612 · 66.808 |
| disconnect | 1.086/17.796 · 281.000 | 0.664/18.430 · 289.815 | 1.003/22.653 · 317.024 | 0.713/19.801 · 305.862 |

Paper CPU in milliseconds and allocations in MiB are per phase. Retained MiB follows a full collection where available. Phase durations vary with workload completion.

| Phase, Paper CPU / allocation / retained | 1 Parent | 1 Candidate | 2 Parent | 2 Candidate |
| --- | ---: | ---: | ---: | ---: |
| idle | 403.7 / 1.6 / 217.4 | 433.5 / 1.6 / 217.5 | 426.6 / 1.6 / 217.4 | 413.4 / 1.6 / 217.2 |
| join | 13843.1 / 1328.7 / — | 12799.5 / 1338.8 / — | 13785.3 / 1334.8 / — | 13036.4 / 1385.3 / — |
| steady | 4525.9 / 885.5 / 356.0 | 4305.8 / 861.2 / 355.7 | 6599.1 / 861.2 / 355.7 | 4991.1 / 875.3 / 355.5 |
| reload-static | 1022.1 / 75.9 / — | 1110.3 / 77.5 / — | 1039.6 / 76.2 / — | 975.6 / 62.9 / — |
| static | 2007.4 / 90.5 / 347.2 | 2537.9 / 147.9 / 353.7 | 2015.9 / 86.1 / 347.1 | 2951.7 / 87.8 / 346.9 |
| reload-animated | 550.7 / 72.0 / — | 456.2 / 72.4 / — | 491.4 / 43.3 / — | 489.2 / 71.2 / — |
| animated | 3359.7 / 1895.1 / 353.5 | 3402.6 / 2075.6 / 359.6 | 3436.8 / 1785.6 / 352.9 | 3545.7 / 2002.8 / 353.1 |
| broadcast | 1350.8 / 662.0 / — | 1305.9 / 712.6 / — | 1418.5 / 745.8 / — | 1279.9 / 651.3 / — |
| world-change | 1192.7 / 294.2 / — | 1311.3 / 275.5 / — | 1581.4 / 406.8 / — | 2191.6 / 355.1 / — |
| world-broadcast | 9378.0 / 2439.0 / — | 9016.8 / 2322.9 / — | 5964.5 / 2266.9 / — | 7834.1 / 2451.4 / — |
| disconnect | 1140.8 / 112.5 / 303.1 | 1349.5 / 45.9 / 302.2 | 1385.2 / 83.6 / 302.1 | 1251.5 / 65.1 / 302.4 |

The client JVM reports separate whole-run totals. HUD counts cover received packets and their uncompressed bytes.

| Run | CPU ms | Allocated MiB | Heap MiB | HUD packets | HUD bytes |
| --- | ---: | ---: | ---: | ---: | ---: |
| 1 Target | 6,714.8 | 7,349.8 | 426.3 | 300,627 | 55,371,048 |
| 1 Candidate | 6,529.8 | 7,449.4 | 69.0 | 305,753 | 56,334,935 |
| 2 Target | 6,513.5 | 7,245.4 | 321.4 | 296,726 | 54,587,722 |
| 2 Candidate | 6,513.4 | 7,455.0 | 73.2 | 305,824 | 56,491,229 |

### Interpretation

Both pairs showed slightly lower plugin time under shipped defaults and slightly higher Paper p99. Both revisions still exceed the [provisional 100-player targets](../agents/performance.md#evaluate-measurements). Static display time recorded zero plugin calls and zero main-thread plugin allocation in all four runs. Paper still did work in that phase. The second static reload took five ticks on the candidate and seven on the parent. Its higher mean per tick coincided with lower plugin CPU for the whole reload (80.078 vs 84.128 ms).

The animated phase merits further measurement. TitleManager recorded 200 main-thread calls per tick on both revisions. Main-thread allocation per call rose from 26,628 to 28,538 bytes in the first pair and 25,319 to 28,096 bytes in the second. Whole-server allocation during this phase also rose in both pairs, and the clients received more HUD packets across both complete runs. The simulator's fixed heavy workload showed a 0.7% allocation decrease. The workloads and measurement boundaries differ. Two live pairs cannot establish a reliable change in CPU, allocation, retained memory or packet volume.
