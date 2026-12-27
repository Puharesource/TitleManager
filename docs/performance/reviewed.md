# HUD validation after review

This is the current evidence for [#548](https://github.com/Puharesource/TitleManager/issues/548) and [#570](https://github.com/Puharesource/TitleManager/issues/570). The reviewed runtime at `5469805` passed the 20 simulator comparisons and nine calibrated memory limits. The later `28e11d7` changes only the load-test client validation and its test. At that revision `./gradlew check` passed with 664 tests, zero skips and no failures, including 146 simulation tests and three load-test client tests. The [earlier report](combined.md) preserves the initial regression, its correction and pre-review measurements. The reviewed animation checks changed the workload fingerprint. No earlier timing was substituted here.

**The live targets remain unmet.** With 100 players the reviewed plugin used 1.56–1.67 ms per tick on average in the matched runs, above the 0.5 ms goal. The unoptimized plugin failed the stricter Standard checks twice and failed the 1,000-player check. The valid Standard comparison therefore uses the pre-review runtime as its control. At 500 players the reviewed plugin reduced CPU and pending Bukkit tasks against the unoptimized plugin but sent more HUD bytes per tick.

## What changed after review

The plugin admits at most 2,048 HUD handoffs in one batch per Bukkit tick. [Saturation checks](../../testing/hud-simulation/src/test/kotlin/BukkitHandoffTest.kt) fill the batch with 128 Sidebars and replace another Player list 256 times. Two live requests remain after the first callback. Both arrive on the next tick, leaving no queued handoffs. In a separate stalled tick, 4,096 replacements leave two active handoffs. Paper counts an entire batch as one Bukkit task. The live samples cannot resolve its occupancy, suspended producers or the separate worker queue.

Other [Scenario checks](../../testing/hud-simulation/SCENARIOS.md) separate shared input reads from lazy formatting and cover context-free values that stay idle after expansion. A personalized animation that requested Gold at 200 ms [shows Pink when Bukkit resumes](../../testing/hud-simulation/src/test/kotlin/AnimationStallTest.kt) at 450 ms. The reviewed client verifies each formatted animation independently. Under the [animated fixture](../../testing/load-test/STANDARD.md), the header, footer, heading and 15 rows must each change within successive two-second windows. The default header and heading use three seconds to allow repeated 25-tick holds.

## Simulator

Six fresh JVMs per revision ran the [100-player benchmark](../../testing/hud-simulation/BENCHMARKS.md), each with three warmups and three 60-tick samples. These are medians of JVM medians. CPU measures simulated work in milliseconds per 60 ticks. Allocation and retention are MiB. All 20 comparisons and all nine [absolute limits](../../.github/hud-limits.json) passed without adjustment. The [JSON archive](reviewed) retains exact sample values and inputs.

| Workload | Main CPU | Total CPU | Allocated | Retained |
| --- | ---: | ---: | ---: | ---: |
| idle | 0.068 → 0.065 (-3.7%) | 0.139 → 0.130 (-6.1%) | 0.012 → 0.012 (+0.0%) | 0.003 → 0.003 (+0.0%) |
| static | 0.247 → 0.155 (-37.4%) | 0.304 → 0.212 (-30.3%) | 0.287 → 0.108 (-62.3%) | 2.932 → 0.748 (-74.5%) |
| default | 92.195 → 78.857 (-14.5%) | 205.079 → 149.751 (-27.0%) | 352.351 → 313.195 (-11.1%) | 28.103 → 8.265 (-70.6%) |
| heavy | 112.430 → 56.395 (-49.8%) | 781.873 → 200.277 (-74.4%) | 907.542 → 302.435 (-66.7%) | 43.596 → 8.408 (-80.7%) |
| placeholders | 1.704 → 1.597 (-6.3%) | 7.905 → 5.830 (-26.3%) | 11.607 → 6.751 (-41.8%) | 4.989 → 4.930 (-1.2%) |

For each of the four populated workloads, every candidate JVM median was below every original JVM median for total CPU, allocation and retention. This also held for their main CPU except placeholders, where the 1.501–1.646 and 1.623–1.743 ms ranges overlap. The idle ranges overlap. Use exact Scenario assertions for zero work. The simulator includes harness overhead and replaces production dispatchers. It cannot measure live tick health.

## What the stricter checks caught

Both Standard attempts with the unoptimized plugin (`3d1506f`, harness commit `4ed59cb`) failed. The clients checked the steady, static and animated phases, global broadcast and world change, then detected a frozen header and footer during the world-targeted broadcast. The first failing client in each run was in the Nether. No completed report exists for either attempt, so **there is no strict Standard timing comparison against the original**. The first errors in the client logs were

```text
Frozen animation in world-broadcast for TM0019: [header, footer]
Frozen animation in world-broadcast for TM0024: [header, footer]
```

The first reviewed Soak attempt failed a different check. During cycle 1 the client rejected TM0001's restored red Nether heading (`§4My Server`) because it expected the overworld color. Paper had completed the reload. [The fix](../../testing/load-test/src/test/kotlin/StandardTest.kt) checks the expected world-specific colors and keeps the original animation checks. The rejected attempt contributes no metrics. Both Soak arms use the corrected harness.

Original Stress finished the independent 500-player server and saved a valid report before the 1,000-player tier failed. All 1,000 clients passed welcome verification, but TM0168's header froze in steady state. Generator lag peaked at 5 ms. The reviewed run passed both tiers. The 1,000-player row stands alone. The [incomplete Stress report](reviewed/failed-original-stress.json) and [rejected Soak report](reviewed/failed-reviewed-soak.json) retain the failure status.

## Paper with matched input

The two arms use identical configuration and the same reviewed load test. For 1,000 players only the reviewed results are valid. See the [reproduction commands](#how-to-repeat-the-run). **Standard compares pre-review → reviewed. Measured Quick, Stress and Soak compare unoptimized → reviewed.** Measured Quick uses one and ten players. It checks welcome delivery and population. It does not track steady animation progress. Standard uses 100 players. Its idle phase has zero players online. TitleManager main-thread mean/p99 and whole-server p99 are milliseconds per tick. CPU, allocation and logged GC pauses are whole Paper JVM phase totals. Heap is measured after a separate full collection. Tasks are peak/final pending plugin Bukkit tasks sampled at tick end. See [measurement scope](../../testing/load-test/MEASUREMENTS.md).

| Players (pair) | Phase | Ticks | Plugin mean/p99 | Paper p99 | CPU ms | Alloc MiB | GC ms | Heap MiB | Tasks |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | steady | 120 → 120 | 0.224/0.695 → 0.332/0.860 | 12.881 → 8.238 | 1,322 → 1,381 | 27.4 → 23.6 | 0.0 → 0.0 | 252.0 → 251.7 | 3/1 → 3/2 |
| 10 | steady | 120 → 120 | 0.388/1.373 → 0.424/1.176 | 6.276 → 4.114 | 2,906 → 1,990 | 130.6 → 105.6 | 7.6 → 0.0 | 262.1 → 262.9 | 21/0 → 3/2 |
| 100 (1) | idle | 120 → 120 | 0.000/0.000 → 0.000/0.000 | 1.295 → 1.266 | 418 → 431 | 1.6 → 1.6 | 0.0 → 0.0 | 216.6 → 216.4 | 0/0 → 0/0 |
| 100 (1) | steady | 122 → 122 | 1.764/3.256 → 1.671/3.383 | 6.819 → 10.427 | 5,150 → 5,625 | 882.0 → 888.1 | 13.7 → 13.0 | 347.9 → 347.9 | 3/3 → 3/3 |
| 100 (1) | static | 123 → 123 | 0.000/0.000 → 0.000/0.000 | 8.283 → 7.408 | 2,750 → 2,134 | 145.1 → 92.4 | 0.0 → 0.0 | 347.0 → 340.2 | 0/0 → 0/0 |
| 100 (1) | animated | 122 → 122 | 3.827/8.396 → 3.457/9.194 | 11.064 → 11.408 | 6,033 → 5,493 | 2,016.0 → 2,001.8 | 13.4 → 10.8 | 359.3 → 352.4 | 1/0 → 1/1 |
| 100 (2) | idle | 120 → 120 | 0.000/0.000 → 0.000/0.000 | 1.956 → 1.363 | 464 → 418 | 1.6 → 1.6 | 0.0 → 0.0 | 216.5 → 216.6 | 0/0 → 0/0 |
| 100 (2) | steady | 124 → 124 | 1.758/2.997 → 1.563/3.117 | 10.031 → 9.717 | 6,469 → 6,348 | 914.0 → 909.0 | 15.0 → 15.0 | 348.2 → 348.1 | 3/3 → 3/3 |
| 100 (2) | static | 124 → 122 | 0.000/0.000 → 0.000/0.000 | 7.396 → 10.378 | 2,345 → 1,850 | 96.1 → 79.0 | 0.0 → 0.0 | 340.7 → 340.4 | 0/0 → 0/0 |
| 100 (2) | animated | 123 → 122 | 3.730/8.793 → 3.349/8.510 | 11.268 → 10.583 | 5,917 → 5,489 | 2,088.4 → 2,024.8 | 17.6 → 13.0 | 353.0 → 352.4 | 1/0 → 1/1 |
| 500 | steady | 123 → 122 | 8.292/16.759 → 7.261/16.350 | 33.369 → 27.600 | 32,336 → 10,765 | 5,862.8 → 4,382.5 | 55.3 → 52.2 | 793.3 → 770.5 | 310/134 → 3/3 |
| 1,000 reviewed | steady | 123 | 18.497/33.556 | 66.017 | 24,453 | 8,958.9 | 88.5 | 1,315.0 | 3/3 |

Both revisions missed the provisional plugin mean/p99 goals of 0.02/0.1 ms for one player and 0.05/0.25 ms for ten. The reviewed mean rose at both populations. Plugin p99 rose at one and fell at ten, while Paper p99 and total allocation fell at both. All 22 Quick sessions passed the client checks, with the expected population throughout each 120-tick steady window. A single pair per population leaves the timing changes uncertain.

Both matched Standard comparisons passed the fingerprint and client checks. The reviewed steady means fell 5% and 11% relative to pre-review, while plugin p99 rose about 4% in each pair. The animated means fell about 10% and their p99 moved in opposite directions. Whole-server steady CPU and Paper p99 were mixed. Idle and static windows had zero measured plugin calls or pending tasks. Two short pairs cannot establish statistical significance. The second-worst tick sets p99 in each steady sample.

Against the unoptimized plugin at 500, plugin mean fell 12%, Paper CPU fell 67% and pending Bukkit tasks peaked at three versus 310. Reduced probe overhead may contribute to the CPU change. At 1,000 the reviewed run completed 123 ticks with a Paper p99 above 50 ms. Both measured tiers missed the [provisional goals](../agents/performance.md#evaluate-measurements). These single runs cannot support a firm scaling limit.

The [separate fresh Standard run](reviewed/fresh-standard-100-0.json) at `0365172` had the same Git tree as `5469805` but different configuration, harness and JAR fingerprints from the upgrade runs. It passed all client checks. Plugin steady mean/p99 was 1.760/3.925 ms and Paper p99 was 12.741 ms.

### Separate burst measurements

| Players (pair) | Phase | Ticks | Plugin mean/p99 | Paper p99 | CPU ms | Alloc MiB | GC ms | Heap MiB | Tasks |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | join | 35 → 36 | 0.742/15.740 → 0.915/22.991 | 24.737 → 21.032 | 3,957 → 3,703 | 304.5 → 366.3 | 0.0 → 0.0 | – → – | 13/0 → 3/2 |
| 1 | disconnect | 45 → 45 | 0.277/9.328 → 0.177/3.084 | 73.035 → 25.557 | 847 → 532 | 68.5 → 11.3 | 0.0 → 0.0 | 255.6 → 248.2 | 2/0 → 3/0 |
| 10 | join | 36 → 38 | 1.365/35.562 → 1.409/22.917 | 132.716 → 80.631 | 6,573 → 5,818 | 429.4 → 418.2 | 0.0 → 0.0 | – → – | 4/2 → 3/3 |
| 10 | disconnect | 46 → 43 | 0.504/18.742 → 0.246/6.607 | 107.528 → 74.517 | 1,171 → 841 | 29.0 → 24.6 | 0.0 → 0.0 | 251.4 → 251.2 | 13/0 → 3/0 |
| 100 (1) | join | 53 → 49 | 3.201/53.689 → 3.526/52.058 | 253.178 → 176.146 | 14,797 → 14,897 | 1,339.6 → 1,363.6 | 13.5 → 14.9 | – → – | 3/3 → 3/3 |
| 100 (1) | reload-static | 5 → 5 | 18.221/80.810 → 16.218/78.662 | 83.309 → 81.517 | 783 → 655 | 36.7 → 37.1 | 0.0 → 0.0 | – → – | 2/0 → 2/0 |
| 100 (1) | reload-animated | 5 → 5 | 11.009/41.446 → 10.211/37.020 | 43.880 → 39.247 | 375 → 350 | 68.0 → 68.5 | 0.0 → 0.0 | – → – | 1/1 → 1/1 |
| 100 (1) | broadcast | 44 → 44 | 4.177/10.688 → 3.824/9.576 | 12.706 → 11.469 | 2,270 → 2,285 | 719.9 → 715.0 | 4.8 → 4.1 | – → – | 1/1 → 1/1 |
| 100 (1) | world-change | 7 → 9 | 6.519/27.191 → 5.512/29.773 | 177.155 → 232.841 | 2,429 → 4,085 | 355.2 → 359.3 | 0.0 → 0.0 | – → – | 1/1 → 1/1 |
| 100 (1) | world-broadcast | 73 → 73 | 3.759/10.131 → 3.560/6.259 | 21.372 → 81.393 | 10,390 → 11,051 | 2,364.9 → 2,384.1 | 17.0 → 19.4 | – → – | 1/1 → 1/1 |
| 100 (1) | disconnect | 28 → 29 | 1.008/17.683 → 0.925/21.118 | 354.668 → 366.975 | 1,380 → 1,682 | 104.3 → 86.9 | 0.0 → 0.0 | 297.5 → 296.9 | 2/0 → 2/0 |
| 100 (2) | join | 50 → 51 | 3.230/38.056 → 3.672/39.537 | 134.395 → 238.409 | 15,466 → 16,188 | 1,359.0 → 1,382.0 | 18.0 → 17.6 | – → – | 3/3 → 3/3 |
| 100 (2) | reload-static | 5 → 5 | 17.928/85.399 → 16.676/80.508 | 88.003 → 83.213 | 845 → 789 | 47.4 → 37.8 | 0.0 → 0.0 | – → – | 2/0 → 2/0 |
| 100 (2) | reload-animated | 5 → 5 | 10.375/38.390 → 10.489/37.943 | 41.260 → 40.001 | 377 → 407 | 70.1 → 69.2 | 0.0 → 0.0 | – → – | 1/0 → 1/0 |
| 100 (2) | broadcast | 44 → 44 | 3.540/10.923 → 3.810/9.740 | 70.228 → 11.796 | 2,326 → 2,222 | 779.6 → 722.0 | 5.1 → 4.4 | – → – | 1/1 → 1/1 |
| 100 (2) | world-change | 7 → 9 | 7.357/28.790 → 5.538/27.375 | 171.324 → 169.069 | 2,638 → 3,045 | 364.8 → 380.0 | 4.0 → 0.0 | – → – | 1/1 → 1/1 |
| 100 (2) | world-broadcast | 72 → 73 | 3.323/8.104 → 3.459/8.729 | 28.133 → 75.192 | 9,283 → 10,373 | 2,333.5 → 2,392.4 | 16.6 → 19.5 | – → – | 1/1 → 1/1 |
| 100 (2) | disconnect | 28 → 29 | 0.962/19.334 → 0.886/19.837 | 386.215 → 348.347 | 1,590 → 1,440 | 84.8 → 89.7 | 0.0 → 0.0 | 297.2 → 297.1 | 2/0 → 2/0 |
| 500 | join | 320 → 318 | 4.918/24.994 → 5.386/21.909 | 99.675 → 88.572 | 81,557 → 51,749 | 13,094.1 → 11,982.6 | 248.8 → 221.6 | – → – | 1004/152 → 3/3 |
| 500 | disconnect | 4 → 4 | 39.216/156.756 → 25.462/100.719 | 1,821.517 → 1,790.754 | 6,931 → 4,357 | 462.5 → 261.1 | 0.0 → 0.0 | 553.6 → 272.1 | 2588/2588 → 3/2 |
| 1,000 reviewed | join | 509 | 10.717/40.736 | 204.729 | 128,021 | 32,880.6 | 556.9 | – | 3/3 |
| 1,000 reviewed | disconnect | 1 | 168.955/168.955 | 3,560.328 | 7,608 | 681.1 | 0.0 | 275.2 | 2/2 |

Reload peaks fell in both Standard pairs, but each static reload still had a plugin spike near 80 ms. World-targeted broadcast Paper p99 rose in both pairs, despite mixed plugin tails. The 1,000-player disconnect lasted a single measured tick with a 3.56 s Paper spike and two plugin tasks pending. These observations cannot establish queue drainage.

### Client cost and HUD traffic

These totals cover the separate client JVM for the entire session, including joins, any reloads and disconnects. Full-session HUD bytes rose 9% at one player and 8% at ten. Quick provides no separate steady traffic count. Soak covers three cycles of 100 new identities.

| Players (pair) | Client CPU ms | Client allocated MiB | HUD bytes |
| --- | --- | ---: | ---: |
| 1 | 323 → 326 | 17.1 → 17.8 | 85,003 → 92,666 |
| 10 | 1,144 → 1,091 | 104.0 → 109.1 | 849,968 → 918,692 |
| 100 (1) | 6,466 → 6,215 | 6,552.2 → 6,283.1 | 52,760,132 → 50,830,013 |
| 100 (2) | 6,367 → 6,272 | 6,519.3 → 6,366.2 | 52,681,490 → 51,711,117 |
| 500 | 17,877 → 16,680 | 7,135.8 → 8,271.7 | 69,331,084 → 79,971,064 |
| 1,000 reviewed | 47,097 | 19,505.4 | 185,944,459 |
| Soak | 7,214 → 7,856 | 4,172.9 → 4,596.0 | 29,505,565 → 33,892,588 |

The checked intervals below exclude joins and disconnects. Per-tick rates divide each client interval by its Paper phase tick count. The boundaries can differ by one tick or polling interval. Packet sizes include the packet ID and omit frame lengths.

| Players (pair) | Phase | Packets | Bytes | Packets/tick | Bytes/tick |
| --- | --- | ---: | ---: | ---: | ---: |
| 100 (1) | steady | 20,784 → 20,324 | 5,504,610 → 5,426,037 | 170.4 → 166.6 | 45,120 → 44,476 |
| 100 (1) | animated | 112,675 → 108,955 | 20,013,548 → 19,591,612 | 923.6 → 893.1 | 164,045 → 160,587 |
| 100 (2) | steady | 21,297 → 20,828 | 5,590,820 → 5,571,844 | 171.8 → 168.0 | 45,087 → 44,934 |
| 100 (2) | animated | 113,517 → 109,975 | 20,380,895 → 19,890,854 | 922.9 → 901.4 | 165,698 → 163,040 |
| 500 | steady | 89,594 → 99,289 | 24,959,304 → 26,690,066 | 728.4 → 813.8 | 202,921 → 218,771 |
| 1,000 reviewed | steady | 186,239 | 51,188,918 | 1,514.1 | 416,170 |

Steady bytes per tick fell 1.4% and 0.3% against pre-review. At 500 they rose 7.8% against the original at similar tick counts. The [continuous animation Scenario](../../testing/hud-simulation/src/test/kotlin/AnimationStallTest.kt) verifies progress when frame arrivals overlap display updates. Static live intervals delivered zero packets. More frequent visible updates could explain some growth. A sample every 100 ms cannot establish whether each intervening packet changed the display, so the traffic increase remains a cost.

### Soak

Each cycle included two reloads, a world change and three empty seconds after disconnect. Context and cache counts come from the plugin managers. Job counts include both roots. Heap and platform threads refer to the whole JVM. [Probe details](../../testing/load-test/SCALE.md#soak) explain the scope and blind spots.

| Cycle | Phase | Contexts/cache | Jobs | Threads | Pending | Heap MiB | Retained players |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | steady | 100/100 → 100/100 | 12872 → 7303 | 247 → 229 | 3 → 3 | 352.6 → 347.9 | – |
| 1 | cleanup | 0/0 → 0/0 | 2 → 2 | 251 → 230 | 0 → 0 | 289.0 → 285.5 | 1 → 0 |
| 2 | steady | 100/100 → 100/100 | 12779 → 7303 | 248 → 227 | 6 → 2 | 360.7 → 356.0 | – |
| 2 | cleanup | 0/0 → 0/0 | 2 → 2 | 249 → 228 | 0 → 0 | 270.5 → 284.6 | 1 → 0 |
| 3 | steady | 100/100 → 100/100 | 12824 → 7303 | 249 → 228 | 24 → 3 | 361.2 → 356.6 | – |
| 3 | cleanup | 0/0 → 0/0 | 2 → 2 | 249 → 228 | 0 → 0 | 269.7 → 268.7 | 1 → 0 |

Both versions verified 300 sessions. Cleanup after every cycle found zero contexts, player cache entries and pending tasks with just the two root jobs. The original retained a different player at each cleanup. The reviewed run retained none. Retained players are checked only after disconnect. The reviewed active heap rose 8.7 MiB while cleanup heap fell 16.8 MiB. Three cycles cannot establish long-term stability.

## How to repeat the run

Use the [benchmark](../../testing/hud-simulation/BENCHMARKS.md) and [Paper prerequisites](../../testing/load-test/README.md), including the [Stress and Soak requirements](../../testing/load-test/SCALE.md). On 16 December 2026 the Apple M5 Pro host ran macOS 27.2.1 with 18 logical CPUs and 48 GiB. Simulator and Paper ran Temurin 25.0.5.1+2 with G1. The simulator used a 2 GiB maximum heap, 1.20.4 git-Paper-499 and the Bukkit API. Paper 1.21.11 build 133 ran through Aspire 17.0.2 with the agent on, JFR off, 2 GiB maximum heap or 5 GiB for Stress, and a separate 1 GiB loopback client JVM. Runs were serial. Desktop activity and power state were uncontrolled.

All 11 comparator checks passed with `python3 .github/scripts/test_compare_hud.py`. The unoptimized benchmark checkout `f3b43da` has the same plugin and simulator as `3d1506f`. Run the benchmark in each clean checkout in T T C C T C T C C T T C order, with T for the target and C for the candidate. Keep the JSON outside the checkouts as `target-1.json` through `target-6.json` and `candidate-1.json` through `candidate-6.json`. Run the comparison commands from this checkout to replay the archived results.

```sh
./gradlew --offline hudBenchmark -PbenchmarkPlayers=100 -PbenchmarkWarmups=3 -PbenchmarkSamples=3
python3 .github/scripts/compare-hud.py docs/performance/reviewed .github/hud-limits.json
for i in 1 2
do
  python3 apps/load-test/compare_standard.py \
    docs/performance/reviewed/control-standard-100-$i.json \
    docs/performance/reviewed/candidate-standard-100-$i.json
done
```

The local measurement commits are identified below by parent and harness. Recreating them yields new commit IDs. Check the load-test tree with `git rev-parse HEAD:apps/load-test`. The two Standard comparisons report the same configuration and workload fingerprint, `449dc974a650b1d99dda74f9d7e547a4d04d1833b2b07454d1385b2ea7e8f7ad`. Archived JSON omits local CSV paths.

| Workloads | Parent | Measurement commit | Load-test tree |
| --- | --- | --- | --- |
| Standard attempts, measured Quick and Stress original | `3d1506f` | `4ed59cb` | `e9b72a9` |
| Standard controls before review | `cb6dc56` | `9eec625` | `e9b72a9` |
| Standard, measured Quick and Stress reviewed | `5469805` | `24804c6` | `e9b72a9` |
| Soak original | `3d1506f` | `57ac8c0` | `a17f898` |
| Soak reviewed | `28e11d7` | `49f92eb` | `a17f898` |

For each matched Paper pair, copy the exact reviewed harness onto both parents and seed both with the original `advanced.yml`. The two included parts of the [earlier measurement patch](combined.patch) add that fixture and copy it before each server starts. The reviewed harness already includes the disconnect acknowledgement. Use a disposable clean checkout for each parent and save the printed logs, CSV and JSON outside it. Use `5469805` for the harness in measured Quick, Standard and Stress and `28e11d7` for Soak. Both harnesses are in the same repository as the parent checkouts.

```sh
reviewed=54698053ccdb1509821f20cfc50a97cd3cdab19a
# For Soak, set reviewed=28e11d7 before continuing.
patch=$(mktemp)
git show "$reviewed:docs/performance/combined.patch" > "$patch"
git restore --source="$reviewed" --staged --worktree -- apps/load-test
git apply --index --include=apps/load-test/fixtures/upgrade/advanced.yml \
  --include=apps/load-test/run.py "$patch"
git commit -m 'Measure reviewed harness with original settings'
git rev-parse HEAD HEAD:apps/load-test
```

Only after accepting the [Minecraft EULA](https://aka.ms/MinecraftEULA), explicitly run the selected profile. The order was rejected original Standard 1, reviewed Standard 1, reviewed Stress, rejected reviewed Soak, reviewed Standard 2, rejected original Standard 2, original Stress, two pre-review Standard controls and original then reviewed Soak. Measured Quick followed in original 1, reviewed 1, reviewed 10, original 10 order. The controls were added after the original failures, so they ran after both reviewed Standards. Differences may include drift during the session. Each Stress invocation starts a separate server for each of 500 and 1,000 players.

```sh
./gradlew --offline loadTest -PacceptMinecraftEula=true -PloadTestPlayers=1
./gradlew --offline loadTest -PacceptMinecraftEula=true -PloadTestPlayers=10
./gradlew --offline loadTest -PacceptMinecraftEula=true -PloadTestProfile=standard
./gradlew --offline loadTest -PacceptMinecraftEula=true -PloadTestProfile=stress
./gradlew --offline loadTest -PacceptMinecraftEula=true -PloadTestProfile=soak -PloadTestCycles=3
```
