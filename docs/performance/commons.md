# Removing Commons Imaging from the Bukkit download

[Issue #771](https://github.com/Puharesource/TitleManager/issues/771) changes the dependencies selected for the standalone plugin. The [archive review](../tooling-review.md#standalone-plugin-after-771) compares the packaged contents. The runtime comparison uses the immediate parent to isolate the change.

| Release | JAR bytes | Bytes saved by the candidate |
| --- | ---: | ---: |
| Original audit `4154eea5` | 25,240,841 | 1,600,719 (6.34%) |
| Parent `d930a4e2` | 25,244,925 | 1,604,803 (6.36%) |
| Candidate `ffa61de7` | 23,640,122 | — |

The parent includes 4,295 more compressed TitleManager bytes than the original release, five more resource bytes and 216 fewer bytes of ZIP overhead. Compared with that parent, removing Imaging and Lang saves 731,157 and 583,804 compressed class bytes respectively, 19,550 resource bytes and 270,292 bytes of ZIP overhead. No dependency was added to the distribution.

## Reproduce the checks

Use clean checkouts named `audit`, `target` and `candidate` at the revisions above. Run from their parent directory with Temurin 25.0.5.1+2 and Gradle wrapper 9.9.4. The offline commands require cached dependencies.

```sh
set -e
collector="$PWD/candidate/.github/scripts/distribution.init.gradle"
for tree in audit target candidate; do
  (cd "$tree" && ./gradlew --offline -I "$collector" :apps:bukkit-plugin:distributionInputs)
done
for tree in audit target; do
  python3 candidate/.github/scripts/distribution.py "$tree" candidate "reports/$tree"
done
(cd candidate && ./gradlew --offline :apps:bukkit-plugin:check)
(cd candidate && python3 scripts/contracts/check.py --offline)
(cd candidate && ./gradlew check)
```

All 435 plugin tests passed with no skips, including the plugin lifecycle and Vault diagnostics tests. The packaged SQLite check and external consumers passed. For the separate startup probe, load the release JAR through MockBukkit's file loader with server and testing libraries on the host classpath. Exclude project outputs, standalone SQLite and both optional API JARs. Repeat with the optional API JARs, mock plugins named PlaceholderAPI, Vault and CombatLogX and a registered Vault Economy service. Verify `tm diagnostics`, the installed service, adapter discovery and a read of `playerinfo` using the plugin class loader. This checks discovery without exercising third-party plugin implementations.

## HUD work

This distribution change introduces no render paths, schedules, player state or packets. The existing `WorkScenarioTest` suite passed all 14 cases on both revisions. For two viewers over ticks 26–85 the shipped Player list sent 72 packets and the Sidebar sent 270, with 48 Sidebar renders and no placeholder lookups for either display. Unchanged static rich aliases produced zero recurring work over ticks 5–49.

Use the [performance procedure](../agents/performance.md) on both clean checkouts. Follow the [Paper prerequisites and EULA setup](../../testing/load-test/README.md) before running Standard.

Measurements ran serially on AC power on an Apple M5 Pro, 18 logical CPUs, 48 GiB RAM and macOS 27.2.1 arm64. Other project builds paused. Normal desktop and security services remained active. Both revisions used Temurin 25.0.5.1+2 with G1 and a 2 GiB maximum heap for the simulator and Paper. The simulator used the Bukkit API adapter on 1.20.4 git-Paper-499.

The 12 simulator runs took place in this shuffled order. The comparator checks the five fixed workloads and the separately generated shipped defaults.

```sh
reports=$(mktemp -d)
for run in candidate-4 candidate-6 candidate-3 target-1 target-6 candidate-1 candidate-5 target-5 target-3 target-4 target-2 candidate-2; do
  tree=${run%-*}
  (cd "$tree" && ./gradlew hudBenchmark -PbenchmarkPlayers=100 -PbenchmarkWarmups=3 -PbenchmarkSamples=3)
  cp "$tree/apps/hud-simulation/build/reports/hud-benchmark.json" "$reports/$run.json"
done
(cd candidate && python3 .github/scripts/compare-hud.py "$reports" .github/hud-limits.json --require-shipped)
```

### Simulator results

Each cell shows the target and candidate medians across six JVM medians. Each JVM recorded three 60-tick samples after three warmups. CPU values are milliseconds per sample. Idle used zero players and all other workloads used 100.

| Workload | Main CPU ms | Total CPU ms | Allocated bytes | Retained bytes |
| --- | ---: | ---: | ---: | ---: |
| idle | 0.0615 → 0.0605 | 0.1215 → 0.1150 | 12,536 → 12,536 | 3,648 → 4,204 |
| static | 0.1645 → 0.1645 | 0.2185 → 0.2185 | 113,336 → 113,336 | 787,848 → 787,212 |
| default | 79.3100 → 76.1490 | 143.7060 → 138.2065 | 328,207,660 → 328,696,796 | 8,704,976 → 8,707,180 |
| heavy | 47.6770 → 50.2295 | 177.2720 → 188.5285 | 316,510,872 → 317,797,992 | 8,819,160 → 8,820,652 |
| placeholders | 1.4080 → 1.4405 | 5.1300 → 5.2040 | 7,068,904 → 7,074,940 | 5,238,760 → 5,239,484 |
| shipped | 148.6540 → 155.9755 | 151.6505 → 159.2660 | 390,204,752 → 392,330,976 | 15,603,456 → 15,607,780 |

No result triggered a warning or exceeded a budget. Four increases were inconclusive under the [separation rule](../../testing/hud-simulation/BENCHMARKS.md#reliability-and-budgets). Idle retained heap rose 556 bytes (15.2%), heavy main and total CPU rose 5.4% and 6.3%, and shipped total CPU rose 5.0%. The smaller download provides no evidence of improved tick performance.

### Standard Paper

Run [Standard](../../testing/load-test/STANDARD.md) in target, candidate, target, candidate order. For each pair, use the two printed JSON paths in target-first order and retain the tick CSVs and logs. Both comparisons verified matching server, JVM, workload, configuration and instrumentation. All 100 clients passed each run on Paper 1.21.11 build 133 with the measurement agent enabled, JFR disabled and Aspire CLI 17.0.2.

```sh
./gradlew loadTest -PloadTestProfile=standard
python3 apps/load-test/compare_standard.py /path/to/target.json /path/to/candidate.json
```

Each cell gives TitleManager main-thread mean / p99, then Paper tick p99, in milliseconds. Paper tick time includes other server activity. The reloads and player transitions are short bursts with few ticks and high variability.

| Phase | Target 1 | Candidate 1 | Target 2 | Candidate 2 |
| --- | ---: | ---: | ---: | ---: |
| idle | 0.000/0.000, 1.328 | 0.000/0.000, 1.031 | 0.000/0.000, 0.454 | 0.000/0.000, 1.297 |
| steady | 2.459/6.892, 11.543 | 2.396/7.306, 12.075 | 2.215/6.918, 10.200 | 2.415/8.024, 14.047 |
| static | 0.000/0.000, 6.695 | 0.000/0.000, 5.897 | 0.000/0.000, 6.195 | 0.000/0.000, 7.221 |
| animated | 5.010/12.614, 15.822 | 4.703/11.409, 14.699 | 5.766/15.921, 19.111 | 5.625/13.949, 17.656 |
| join | 4.462/71.616, 247.672 | 4.967/46.504, 123.073 | 5.312/48.301, 239.460 | 4.550/64.390, 212.904 |
| reload-static | 19.720/94.238, 96.568 | 16.668/112.055, 114.997 | 20.419/97.407, 100.157 | 31.898/92.828, 96.820 |
| reload-animated | 13.888/43.534, 45.586 | 14.097/45.286, 47.523 | 12.410/38.202, 39.832 | 10.530/41.867, 43.733 |
| broadcast | 5.269/11.845, 14.687 | 5.256/11.515, 14.445 | 4.003/7.663, 10.151 | 4.873/10.186, 13.393 |
| world-change | 5.364/22.087, 185.035 | 6.032/21.610, 145.698 | 6.054/24.024, 168.468 | 6.415/24.553, 167.762 |
| world-broadcast | 4.816/11.851, 74.179 | 4.607/14.558, 69.352 | 4.310/11.587, 71.736 | 4.618/9.344, 27.299 |
| disconnect | 0.979/16.277, 273.477 | 0.672/11.511, 306.591 | 0.587/10.715, 282.989 | 0.673/11.653, 299.714 |

For shipped defaults in steady state, server CPU and allocation cover the whole phase, while retained server heap follows a full collection. Client process totals cover the entire session on a separate JVM.

| Run | Steady ticks | Paper CPU ms | Allocated MiB | Retained MiB | Client CPU ms | Client allocation MiB | HUD packets | HUD bytes |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Target 1 | 124 | 5,666.1 | 905.9 | 355.0 | 6,459.6 | 7,627.5 | 313,379 | 57,811,170 |
| Candidate 1 | 121 | 3,834.5 | 852.9 | 355.4 | 6,506.0 | 7,674.5 | 315,554 | 58,254,831 |
| Target 2 | 123 | 4,617.2 | 883.5 | 355.2 | 6,320.8 | 7,651.1 | 312,669 | 57,694,509 |
| Candidate 2 | 122 | 4,438.5 | 877.3 | 355.3 | 6,579.7 | 7,927.3 | 326,288 | 60,300,995 |

The steady TitleManager mean moved in opposite directions between pairs. Both steady p99 readings rose for TitleManager and Paper, while both animated p99 readings fell. Both revisions remained above the [provisional steady-state targets](../agents/performance.md#evaluate-measurements). With only two pairs and varying phase lengths, the timing differences are inconclusive. The measured benefit is the smaller download.
