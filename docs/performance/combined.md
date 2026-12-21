# Combined HUD validation before review

For the latest measurements see [validation after review](reviewed.md). This report preserves the earlier workload and results. Its live animation checks differ from the current ones.

[Issue #570](https://github.com/Puharesource/TitleManager/issues/570) checks the combined scheduler and worker pool against the [original](README.md) for [#548](https://github.com/Puharesource/TitleManager/issues/548). The final build passed deterministic checks, all 20 benchmark comparisons and all nine calibrated memory limits after fixing a blocking placeholder regression. No limit changed.

**The live timing goals remain unmet at every nonzero population.** At 1,000 players, the combined server completed 120 steady ticks versus 70 originally. Peak pending Bukkit tasks fell from 2,436 to three, but TitleManager still occupied 21.7 ms per tick on average. Stress clients received more HUD bytes. The short Soak returned measured plugin resources to idle after each cycle. This leaves long-term retention open.

See the [measurements](#paper-with-matched-inputs), [reproduction commands](#reproduce-the-comparisons) and [contributor checks](#contributor-checks). The [archive](combined) includes both failed and passing simulator comparisons and the Paper JSON for unprofiled runs.

## What the clients saw

The [matrix](../../testing/hud-simulation/src/test/kotlin/MatrixTargetTest.kt) selects an adapter for 75 advertised releases and checks independent reference coverage for 31 representative Server versions. Automatic and forced routes share a decoded Client. These are deterministic checks of serialized output and simulated timing. Only Paper 1.21.11 was exercised live.

[WorkScenarioTest](../../testing/hud-simulation/src/test/kotlin/WorkScenarioTest.kt) provides a common before/after comparison. Counts below are renders / lookups / conversions / scheduled instants and packets / serialized bytes. Scheduled instants count distinct observed times, separate from pending Bukkit tasks.

| Scenario | Original work | Combined work | Original → combined delivery |
| --- | ---: | ---: | --- |
| Empty, 1,200 ticks | 0/0/0/0 | 0/0/0/0 | 0/0 → 0/0 |
| Fixed Player list, initial | 2/0/2/2 | 2/0/2/2 | 1/12 → 1/12 |
| Fixed Sidebar, initial | 2/0/2/2 | 2/0/2/2 | 7/263 → 7/263 |
| Both fixed displays after setup, through tick 1,200 | 0/0/0/0 | 0/0/0/0 | 0/0 → 0/0 |
| Unchanged Guest rank, ticks 2–25 | 2/2/0/3 | 0/1/0/1 | 0/0 → 0/0 |
| Guest to Guide, ticks 26–45 | 2/2/2/4 | 1/1/1/2 | 1/17 at tick 42 → 1/17 at tick 41 |
| Actionbar refresh during fade, tick 52 | 1/0/1/3 | 1/0/1/3 | 1/10 → 1/10 on 1.8.8, 1/32 → 1/32 on 1.20.4, 1/9 → 1/9 on forced NMS |

The refresh restores opacity from 0.5 to 1, expires at tick 112 and preserves the Title and its original times, title, subtitle order. The combined checks also hold fixed displays for 50 simulated days, then run empty for another 50 with no recurring HUD operations.

- [Sidebar](../../testing/hud-simulation/src/test/kotlin/SidebarUpdateTest.kt) verifies a prefix change, suffix change and explicit suffix clear in order. The five-frame sequence delivers 13 packets, 422 bytes on 1.12.2 and 1,102 bytes on 1.13 and 1.17.1. Tails clipped to identical output add zero packets.
- [External refresh](../../testing/hud-simulation/src/test/kotlin/ExternalRefreshScenarioTest.kt) updates a standalone rank row and a different player's header by tick 23. Three lookups apiece yield 8 packets / 335 bytes and 11 / 176 respectively, including the animated footer. The invalid reload preserves existing timers. [Built-ins](../../testing/hud-simulation/src/test/kotlin/BuiltInRefreshTest.kt) cover visibility, rosters and clocks.
- [Sessions](../../testing/hud-simulation/src/test/kotlin/DisplaySessionTest.kt) cover welcome timing, replacement, reconnect and reload. [Stalls](../../testing/hud-simulation/src/test/kotlin/AnimationStallTest.kt) of 400 and 59,800 ms produce one current-frame packet of 11 bytes on tick 2, then the original tick 6 deadline. Separate cases preserve commands and announcements.
- With [shared deadlines](../../testing/hud-simulation/src/test/kotlin/DueUpdatesTest.kt), two players' fixed displays require one queued callback. The [worker test](../../apps/bukkit-plugin/src/test/kotlin/HudWorkerTest.kt) holds workers while 4,096 Actionbars are superseded. Alice receives a clear and Ready, Bob receives Wait and stale work stays silent after release. At most two workers serve 12 players and exit on reload. Player lookups on both one-shot and animated paths run on the server thread.
- [Configuration](../../apps/bukkit-plugin/src/test/kotlin/ConfigurationManagerTest.kt) and [lifecycle](../../apps/bukkit-plugin/src/test/kotlin/TitleManagerPluginLifecycleTest.kt) cover fresh files, 2.x migration, each retired key and both together, one warning across reloads, intact files and strict rejection of other unknown keys. With the old opt-out set to false, two identical frames still add zero work after setup (8 packets / 272 bytes).

## Regression caught before release

The first comparison against `88c16ce` failed. The placeholder workload's simulated main CPU rose from 1,772,500 to 3,034,000 ns per 60 ticks (+71.2%). Even its smallest candidate JVM median (2,716,000 ns) exceeded the largest original median (2,343,000 ns) by more than 10%. Total CPU rose 4.7%, allocation fell 19.1% and retention fell 1.0%. The other 19 comparisons passed. None of those results waive the main-thread block.

Replay the [rejected measurements](combined/blocked) with `python3 .github/scripts/compare-hud.py docs/performance/combined/blocked .github/hud-limits.json` (exit 1). The shuffled order was C T T T T C T T C C C C, where T denotes target and C denotes candidate. An unrelated dependency installation and antivirus activity overlapped part of the target runs. These are measurements on a working machine. CPU noise and drift can affect the decision.

The [regression fix](../../testing/hud-simulation/src/test/kotlin/ExternalRefreshScenarioTest.kt) shares simultaneous periodic reads for one player's matching tokens and moves clock notifications to workers. The server thread still reads the provider. The test verifies a single lookup across three fields and both displays while a new explicit session obtains the current value. An unchanged subsequent sample adds no packet. The rank checks above retain their exact delivery requirements.

## HUD benchmark

Target `f3b43da79a71450474eb03bc78517c2af0c3e52a`
Candidate `cb6dc565ef5b9fe36b4e6deaa686b113540d6e6e`

100 players, 60 ticks per sample. Medians of six JVM medians.

| Workload | Metric | Target | Candidate | Change | Result |
|---|---|---:|---:|---:|---|
| idle | mainThreadCpuNanos | 66500 | 68500 | +3.0% | PASS |
| idle | totalCpuNanos | 138500 | 132500 | -4.3% | PASS |
| idle | allocatedBytes | 12536 | 12536 | +0.0% | PASS |
| idle | retainedBytes | 3480 | 3300 | -5.2% | PASS |
| static | mainThreadCpuNanos | 251000 | 184000 | -26.7% | PASS |
| static | totalCpuNanos | 308000 | 238500 | -22.6% | PASS |
| static | allocatedBytes | 300536 | 113336 | -62.3% | PASS |
| static | retainedBytes | 3072836 | 788064 | -74.4% | PASS |
| default | mainThreadCpuNanos | 97113500 | 87623000 | -9.8% | PASS |
| default | totalCpuNanos | 219034500 | 165210500 | -24.6% | PASS |
| default | allocatedBytes | 372198392 | 325891572 | -12.4% | PASS |
| default | retainedBytes | 29473408 | 8631116 | -70.7% | PASS |
| heavy | mainThreadCpuNanos | 113964500 | 58709000 | -48.5% | PASS |
| heavy | totalCpuNanos | 795174500 | 212563000 | -73.3% | PASS |
| heavy | allocatedBytes | 970866504 | 308635608 | -68.2% | PASS |
| heavy | retainedBytes | 45699696 | 8818816 | -80.7% | PASS |
| placeholders | mainThreadCpuNanos | 1866000 | 1829000 | -2.0% | PASS |
| placeholders | totalCpuNanos | 9178500 | 6294000 | -31.4% | PASS |
| placeholders | allocatedBytes | 12327888 | 6911740 | -43.9% | PASS |
| placeholders | retainedBytes | 5230936 | 5158024 | -1.4% | PASS |

All 20 comparisons and all nine [absolute limits](../../.github/hud-limits.json) passed without edits. The revised order was T T C C T C T C C T T C, with fresh JVMs on both sides. Main and total CPU cover 60 simulated ticks, including harness costs. They do not measure live tick times. Static allocations include the simulation loop. Check the exact zero-work assertions above for HUD inactivity.

Every combined JVM median was below every original one for total CPU, allocation and retained bytes on all populated workloads. Main CPU showed the same separation for static and heavy workloads. The default and placeholder main CPU ranges overlapped. For example, placeholder JVM medians spanned 1.763–2.001 ms before and 1.636–1.898 ms after. The small median difference is inconclusive. Idle CPU and retention also overlap. The [comparator](../../testing/hud-simulation/BENCHMARKS.md#reliability-and-budgets) tests for regressions. PASS alone does not demonstrate a speedup.

## Paper with matched inputs

The two Standard pairs supply idle and 100-player measurements from the same runs. Measured Quick covers 1 and 10. Stress covers 500 and 1,000. Quick verifies welcome delivery and population. Standard and Stress also check steady animation and personalized Client state. Stress uses smaller view and tracking distances. Compare revisions at the same population.

Timings are milliseconds per server tick. CPU and allocation are phase totals for TitleManager's instrumented main-thread callbacks / whole Paper JVM, including the agent. GC sums logged server pauses. Heap is whole-server post-collection retention in MiB. Tasks are peak / final tick-end samples of plugin Bukkit work. These include delayed tasks and miss short bursts, worker queues and suspended coroutines. See [measurement scope](../../testing/load-test/MEASUREMENTS.md).

| Players | Run | Ticks | Plugin mean / p99 | Paper p99 | CPU ms | Alloc MiB | GC ms | Heap MiB | Tasks |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 0 | Original 1 | 120 | 0.000 / 0.000 | 0.804 | 0.0 / 195 | 0.00 / 1.6 | 0.0 | 216.5 | 0/0 |
| 0 | Original 2 | 120 | 0.000 / 0.000 | 1.276 | 0.0 / 395 | 0.00 / 1.6 | 0.0 | 216.4 | 0/0 |
| 0 | Combined 1 | 120 | 0.000 / 0.000 | 0.802 | 0.0 / 286 | 0.00 / 1.6 | 0.0 | 216.6 | 0/0 |
| 0 | Combined 2 | 120 | 0.000 / 0.000 | 0.947 | 0.0 / 306 | 0.00 / 1.6 | 0.0 | 216.7 | 0/0 |
| 1 | Original | 120 | 0.253 / 0.734 | 8.169 | 31.2 / 1437 | 0.76 / 27.7 | 0.0 | 251.4 | 4/0 |
| 1 | Combined | 120 | 0.154 / 0.383 | 7.314 | 19.0 / 736 | 0.56 / 25.2 | 0.0 | 250.7 | 3/2 |
| 10 | Original | 120 | 0.320 / 0.622 | 6.674 | 36.1 / 2619 | 7.42 / 129.5 | 7.1 | 262.4 | 5/1 |
| 10 | Combined | 121 | 0.320 / 0.782 | 11.762 | 38.8 / 1958 | 5.66 / 106.7 | 10.2 | 262.4 | 3/3 |
| 100 | Original 1 | 125 | 1.746 / 3.334 | 11.768 | 227.2 / 14014 | 72.29 / 1200.9 | 16.6 | 352.9 | 85/8 |
| 100 | Original 2 | 123 | 1.841 / 2.825 | 7.953 | 235.7 / 13313 | 72.37 / 1173.7 | 17.3 | 352.6 | 38/7 |
| 100 | Combined 1 | 124 | 1.565 / 3.593 | 12.210 | 189.2 / 6998 | 58.00 / 912.0 | 14.8 | 348.4 | 3/2 |
| 100 | Combined 2 | 122 | 1.616 / 4.406 | 11.065 | 188.1 / 5798 | 55.91 / 904.5 | 14.2 | 347.9 | 3/3 |
| 500 | Original | 123 | 9.606 / 19.312 | 41.631 | 1167.5 / 34194 | 350.90 / 5827.1 | 57.0 | 786.8 | 636/225 |
| 500 | Combined | 123 | 8.642 / 18.001 | 43.593 | 991.4 / 12909 | 275.96 / 4465.6 | 39.0 | 771.6 | 3/3 |
| 1000 | Original | 70 | 38.008 / 120.828 | 190.942 | 2393.4 / 49370 | 617.17 / 10813.0 | 108.7 | 1351.3 | 2436/1018 |
| 1000 | Combined | 120 | 21.658 / 46.334 | 83.168 | 2303.2 / 24231 | 575.59 / 9376.1 | 93.5 | 1317.3 | 3/3 |

The [provisional mean / p99 goals](../agents/performance.md#evaluate-measurements) are near zero with no players, then 0.02/0.1, 0.05/0.25, 0.5/1, 2.5/5 and 5/10 ms in order of increasing population. Both versions recorded zero plugin callbacks and no pending work at idle. **Every populated row missed both goals.** The one-player timings improved. At ten, plugin mean was essentially flat and both tails rose. At 500, plugin mean and tail fell but Paper p99 rose.

At 1,000 players the original completed 70 steady ticks in roughly six seconds versus 120 combined. TitleManager mean / p99 fell from 38.008 / 120.828 to 21.658 / 46.334 ms. Peak pending tasks fell from 2,436 to three. Whole-server CPU per tick fell from about 705 to 202 ms across all cores and allocation from 154 to 78 MiB. Paper p99 remained above 50 ms. With only 70 ticks the original p99 is its maximum. The single Quick and Stress comparisons cannot establish significance.

**The 100-player means improved, but the tails worsened.** In both pairs steady TitleManager mean fell 10–12% and Paper CPU fell 50–56%. Plugin p99 rose from 3.334 to 3.593 ms and from 2.825 to 4.406 ms. Both Paper tails rose too. The default p99 increase warrants longer measurements. The second-worst tick determines p99 here. Two pairs cannot establish the reliable separation required by the simulator regression policy. Main-thread callbacks fell sharply with batching, so the reduction in probe overhead may explain part of the CPU savings.

### Bursts and other Standard workloads

The short phases can contain just one or two observations. CPU, allocation and GC here cover all of Paper. Join duration depends on login rate. Disconnect samples may end before outstanding tasks have drained.

| Run | Phase | Ticks | Plugin mean / p99 | Paper p99 | CPU ms | Alloc MiB | GC ms | Tasks |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 100 Original 1 | join | 50 | 3.489 / 39.843 | 206.694 | 18864 | 1387.8 | 16.3 | 89/7 |
| 100 Original 1 | reload-static | 5 | 30.361 / 140.877 | 143.674 | 1791 | 62.2 | 0.0 | 680/0 |
| 100 Original 1 | static | 122 | 0.000 / 0.000 | 2.772 | 2794 | 85.8 | 0.0 | 0/0 |
| 100 Original 1 | reload-animated | 5 | 14.872 / 57.319 | 59.377 | 1163 | 88.1 | 0.0 | 1700/0 |
| 100 Original 1 | animated | 122 | 6.801 / 23.369 | 30.361 | 23275 | 2523.9 | 18.3 | 304/0 |
| 100 Original 1 | broadcast | 44 | 5.547 / 15.285 | 19.939 | 7484 | 931.1 | 4.9 | 127/0 |
| 100 Original 1 | world-change | 7 | 10.192 / 28.605 | 170.092 | 3077 | 408.4 | 3.0 | 2281/85 |
| 100 Original 1 | world-broadcast | 73 | 5.784 / 17.142 | 83.946 | 20898 | 2569.9 | 33.2 | 1197/0 |
| 100 Original 1 | disconnect | 29 | 1.628 / 34.412 | 388.711 | 2560 | 124.6 | 0.0 | 1262/0 |
| 100 Original 2 | join | 52 | 3.082 / 37.860 | 190.677 | 17608 | 1371.6 | 19.3 | 48/11 |
| 100 Original 2 | reload-static | 7 | 20.077 / 130.272 | 132.941 | 1657 | 66.4 | 0.0 | 599/0 |
| 100 Original 2 | static | 123 | 0.000 / 0.000 | 6.783 | 2209 | 146.2 | 0.0 | 0/0 |
| 100 Original 2 | reload-animated | 5 | 16.388 / 59.669 | 62.034 | 1334 | 91.4 | 0.0 | 1700/149 |
| 100 Original 2 | animated | 124 | 5.964 / 22.160 | 27.041 | 21863 | 2645.2 | 18.5 | 182/0 |
| 100 Original 2 | broadcast | 44 | 5.920 / 20.554 | 26.218 | 7639 | 920.0 | 4.5 | 336/0 |
| 100 Original 2 | world-change | 7 | 8.930 / 26.570 | 163.256 | 3340 | 380.6 | 3.1 | 2310/16 |
| 100 Original 2 | world-broadcast | 73 | 5.837 / 13.234 | 33.802 | 24643 | 2524.8 | 16.2 | 256/119 |
| 100 Original 2 | disconnect | 27 | 1.142 / 24.325 | 371.075 | 2617 | 100.7 | 2.7 | 1440/0 |
| 100 Combined 1 | join | 51 | 3.347 / 51.196 | 208.880 | 15715 | 1355.0 | 19.9 | 3/3 |
| 100 Combined 1 | reload-static | 5 | 20.544 / 99.723 | 101.877 | 1068 | 47.8 | 0.0 | 2/0 |
| 100 Combined 1 | static | 122 | 0.000 / 0.000 | 5.043 | 3063 | 89.6 | 0.0 | 0/0 |
| 100 Combined 1 | reload-animated | 5 | 9.991 / 35.237 | 37.063 | 331 | 68.9 | 0.0 | 1/0 |
| 100 Combined 1 | animated | 122 | 3.104 / 7.413 | 9.198 | 4793 | 2041.1 | 9.4 | 1/0 |
| 100 Combined 1 | broadcast | 44 | 3.800 / 9.318 | 11.121 | 2118 | 735.9 | 5.8 | 1/0 |
| 100 Combined 1 | world-change | 10 | 10.093 / 41.745 | 312.139 | 2922 | 365.1 | 0.0 | 1/1 |
| 100 Combined 1 | world-broadcast | 73 | 4.897 / 12.987 | 116.605 | 11219 | 2398.2 | 25.4 | 1/1 |
| 100 Combined 1 | disconnect | 22 | 1.764 / 32.925 | 629.120 | 1723 | 79.2 | 0.0 | 2/0 |
| 100 Combined 2 | join | 50 | 3.220 / 23.683 | 315.507 | 14911 | 1340.6 | 14.1 | 3/3 |
| 100 Combined 2 | reload-static | 5 | 20.718 / 89.810 | 93.696 | 1012 | 37.0 | 0.0 | 2/0 |
| 100 Combined 2 | static | 122 | 0.000 / 0.000 | 6.075 | 1836 | 87.5 | 0.0 | 0/0 |
| 100 Combined 2 | reload-animated | 5 | 9.797 / 34.814 | 37.358 | 315 | 69.8 | 0.0 | 1/0 |
| 100 Combined 2 | animated | 124 | 3.107 / 7.021 | 10.984 | 5475 | 2223.2 | 14.8 | 1/0 |
| 100 Combined 2 | broadcast | 44 | 3.839 / 10.839 | 13.254 | 2024 | 743.1 | 6.4 | 1/1 |
| 100 Combined 2 | world-change | 7 | 5.909 / 24.369 | 175.607 | 1787 | 350.3 | 0.0 | 1/1 |
| 100 Combined 2 | world-broadcast | 73 | 3.479 / 7.954 | 23.138 | 8182 | 2416.0 | 24.8 | 1/1 |
| 100 Combined 2 | disconnect | 26 | 0.914 / 18.120 | 395.734 | 1662 | 84.7 | 0.0 | 2/0 |
| 500 Original | join | 314 | 6.426 / 36.958 | 148.212 | 90292 | 13000.1 | 272.9 | 645/335 |
| 500 Original | disconnect | 3 | 69.394 / 207.262 | 2,685.111 | 8545 | 458.0 | 0.0 | 2758/2758 |
| 500 Combined | join | 319 | 6.704 / 27.297 | 101.968 | 60650 | 12093.4 | 256.5 | 3/3 |
| 500 Combined | disconnect | 3 | 41.443 / 124.308 | 2,022.019 | 5389 | 258.2 | 0.0 | 4/4 |
| 1000 Original | join | 431 | 19.343 / 121.121 | 345.012 | 267064 | 45907.7 | 781.4 | 3297/2658 |
| 1000 Original | disconnect | 2 | 144.338 / 288.158 | 4,612.095 | 13776 | 1102.3 | 17.3 | 5793/5793 |
| 1000 Combined | join | 493 | 12.838 / 68.702 | 225.357 | 135880 | 37143.5 | 623.6 | 3/3 |
| 1000 Combined | disconnect | 1 | 181.387 / 181.387 | 3,322.344 | 5895 | 648.4 | 0.0 | 4/4 |

Both Stress populations still had multi-second Paper disconnects. At 1,000, the combined sample covered only one tick and four tasks remained, compared with two ticks and 5,793 pending on the original. Neither sample proves eventual cleanup. See the longer empty windows in Soak.

All 100 clients passed each phase of both Standard pairs, including Title and targeted Actionbar timing, world changes and both reloads. The animated-phase plugin p99 fell from 22–23 to 7–8 ms. Both reload tails improved, but each static reload still had a plugin spike near 90–100 ms. Static itself recorded zero callbacks and no HUD packets. Paper p99 rose for joins, world changes and disconnects in both pairs. These short bursts are reasons to investigate even with lower whole-server CPU.

### Traffic and client cost

The client JVM reports its own full-session CPU, allocation and packet volume. HUD bytes include packet IDs and exclude frame lengths. Standard and Stress also report the separate client steady verification interval. Treat packet volume as an observation alongside client checks and achieved tick rate. Standard's client logs separately record each checked phase.

| Players | Run | CPU ms | Alloc MiB | Packets | Bytes | Steady packets | Steady bytes |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | Original | 315 | 17.0 | 350 | 83,509 | — | — |
| 1 | Combined | 270 | 17.4 | 366 | 89,115 | — | — |
| 10 | Original | 1,070 | 101.5 | 3,512 | 852,543 | — | — |
| 10 | Combined | 1,089 | 108.4 | 3,770 | 910,136 | — | — |
| 100 | Original 1 | 5,831 | 4,812.5 | 212,682 | 37,380,882 | 18,019 | 5,033,628 |
| 100 | Original 2 | 5,840 | 5,051.2 | 223,926 | 39,203,606 | 18,142 | 5,026,133 |
| 100 | Combined 1 | 5,753 | 6,516.8 | 294,550 | 52,720,406 | 21,780 | 5,716,992 |
| 100 | Combined 2 | 5,877 | 6,556.1 | 296,082 | 53,163,461 | 20,834 | 5,512,696 |
| 500 | Original | 17,098 | 6,976.7 | 261,904 | 67,932,439 | 86,993 | 24,585,065 |
| 500 | Combined | 16,191 | 8,541.8 | 333,284 | 82,521,730 | 103,188 | 27,441,857 |
| 1000 | Original | 46,005 | 18,641.1 | 699,461 | 185,178,980 | 152,268 | 44,110,397 |
| 1000 | Combined | 47,703 | 23,184.0 | 908,929 | 223,953,241 | 218,297 | 56,897,382 |

Every Stress client verified, with maximum generator lag of 25 ms. Standard clients allocated more memory and received more data in both pairs, while their CPU moved in opposite directions. A faster tick rate does not explain all the traffic growth.

Divide the checked packet and byte totals by ticks completed in the corresponding Paper phase. These rates are approximate because the client and server windows can differ by one tick or polling interval. The rates below are totals across all connected players.

| Workload | Original packets/tick | Combined packets/tick | Original bytes/tick | Combined bytes/tick |
| --- | ---: | ---: | ---: | ---: |
| Standard steady 1 | 144.2 | 175.6 | 40,269 | 46,105 |
| Standard steady 2 | 147.5 | 170.8 | 40,863 | 45,186 |
| Standard animated 1 | 676.9 | 929.2 | 116,550 | 167,206 |
| Standard animated 2 | 727.5 | 928.6 | 127,336 | 167,366 |
| Stress 500 | 707.3 | 838.9 | 199,879 | 223,105 |
| Stress 1,000 | 2,175.3 | 1,819.1 | 630,149 | 474,145 |

At 1,000 the combined run delivered more total bytes over six seconds but 25% fewer per completed tick. At 500 it delivered 12% more bytes per tick and in Standard steady 11–14% more. The animated fixtures delivered 82,577 and 90,213 packets originally versus 113,364 and 115,148 combined, at identical tick counts within each pair.

Both [animated fixtures](../../testing/load-test/fixtures/animated) use one-tick frames and 50 ms update intervals. The [continuous animation Scenario](../../testing/hud-simulation/src/test/kotlin/AnimationStallTest.kt) verifies changed Client fields and eight packets on ticks 2–5 at 50 ms versus three at 100 ms. The bounded delay avoids postponing delivery indefinitely when the next frame arrives during the wait. This supports a cadence explanation. Static live checks observed zero packets and the exact clipped-output and repeated-frame checks above found no redundant sends. The live decoder samples animation progress every 100 ms and aggregates traffic. It cannot establish that every extra packet changed visible state. The higher traffic at equal tick counts remains a cost and a reason to inspect per-frame delivery before further changes.

### Repeated disconnect and reload

Three cycles use 100 new identities each, two reloads, a trip to the Nether for half the players and three empty seconds after the disconnect interval. The [resource probe](../../testing/load-test/SCALE.md#soak) checks managers across generations after collection. Jobs include both roots. Threads cover the entire JVM and exclude virtual threads.

| Run | Phase | Contexts | Cache entries | Jobs | Threads | Pending | Heap MiB | Retained players |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Original | 1 steady | 100 | 100 | 12929 | 247 | 33 | 353.7 | — |
| Original | 1 cleanup | 0 | 0 | 2 | 248 | 0 | 288.6 | TM0058 |
| Original | 2 steady | 100 | 100 | 12845 | 245 | 0 | 361.1 | — |
| Original | 2 cleanup | 0 | 0 | 2 | 246 | 0 | 270.6 | TM0176 |
| Original | 3 steady | 100 | 100 | 12816 | 246 | 0 | 360.8 | — |
| Original | 3 cleanup | 0 | 0 | 2 | 246 | 0 | 270.5 | TM0296 |
| Combined | 1 steady | 100 | 100 | 7644 | 230 | 3 | 348.5 | — |
| Combined | 1 cleanup | 0 | 0 | 2 | 240 | 0 | 288.7 | — |
| Combined | 2 steady | 100 | 100 | 7631 | 237 | 2 | 356.3 | — |
| Combined | 2 cleanup | 0 | 0 | 2 | 238 | 0 | 267.9 | — |
| Combined | 3 steady | 100 | 100 | 7602 | 238 | 2 | 356.7 | — |
| Combined | 3 cleanup | 0 | 0 | 2 | 238 | 0 | 269.0 | — |

Both builds verified 300 sessions, with at most 5 ms observed generator lag. Each cleanup found zero contexts, cache entries and pending tasks and just the two root jobs. The original retained a different player at each collection, with no repeat. No disconnected player remained in the combined samples. The probe cannot identify ownership or detect every detached job. Combined active heap rose 8.15 MiB and active platform threads rose by eight. Cleanup heap fell 19.75 MiB and threads fell by two. Three cycles cannot establish long-term memory stability.

### Fresh installation and contention

Two separate Standard runs used unmodified `cb6dc56`, with JFR off and then on (`-PloadTestJfr=true`). All 100 clients passed in each. The new `advanced.yml` has SHA-256 prefix `7d5cc6a1`, versus `9be7a889` in the matched upgrade runs. Keep them separate. The [fresh run](combined/fresh-standard-100-0.json) measured TitleManager steady mean / p99 of 1.501 / 3.396 ms and Paper p99 of 11.232 ms. With JFR these were 1.630 / 4.230 and 17.567 ms. Whole-server CPU was 6,661 then 5,438 ms and GC pauses totaled 14.7 then 17.9 ms. One pair cannot isolate recording overhead.

```sh
jfr print --events jdk.JavaMonitorEnter,jdk.ThreadPark,jdk.VirtualThreadPinned --stack-depth 64 RUN.jfr
```

All 346 recorded parks on TitleManager HUD 1 and 2 were idle waits in `ThreadPoolExecutor.getTask` and `ArrayBlockingQueue.poll`. None of the 18 monitor-enter events had a TitleManager stack and there were no virtual-thread pin events. Outside the HUD pool, 98 parks included SQLite player storage and 100 authentication threads waited in blocking coroutines. JFR thresholds miss short waits. Neither this recording nor the Bukkit probe rules out momentary worker saturation. The [earlier worker study](workers.md) used dedicated instrumentation for queue occupancy on its own revisions. The local recording contains machine-specific data and stays outside the archive.

### How the combined design compares with the individual changes

Use only the fresh, unprofiled Standard result for context against the earlier fresh-default experiments. [Shared deadlines](scheduling.md) alone brought steady peak Bukkit tasks down to three and animated peaks to one, with steady means of 2.066–2.119 ms. [Bounded workers](workers.md) alone gave means of 1.492–1.550 ms but peak tasks of 128–151 steady and 276–309 animated. The combination measured 1.501 ms and peaks of three steady and one animated. The heavy animated mean was 3.418 ms compared with 6.177–6.620 and 4.217–5.154 ms in those experiments. Later changes include the affinity and provider corrections. These earlier runs were separate experiments with other revisions. They cannot isolate the contribution of either change or establish an interaction effect at other populations.

## Reproduce the comparisons

Use the [benchmark prerequisites](../../testing/hud-simulation/BENCHMARKS.md), [Paper setup](../../testing/load-test/README.md) and [scale requirements](../../testing/load-test/SCALE.md). On 16 December 2026 the host was an Apple M5 Pro, 18 logical CPUs, 48 GiB, macOS 27.2.1 arm64. The measuring JVMs ran Temurin 25.0.5.1+2 and G1. The simulator used the 1.20.4 Bukkit API with git-Paper-499, 2 GiB maximum heap. Paper 1.21.11 build 133 ran with the agent on, JFR off, 2 GiB maximum heap (5 GiB for Stress), a separate 1 GiB client JVM on loopback and Aspire 17.0.2. Dependencies and Paper downloads were cached. Workloads ran serially. Other desktop activity and power state were uncontrolled.

The unoptimized benchmark checkout `f3b43da` has the same plugin, fixtures and simulator as the [original](README.md) `3d1506f`. Its differences are documentation, archives, calibrated limits and comparator tests. The benchmark supplies the same `advanced.yml` to both sides. Each workload checks the decoded HUD before measuring. In clean checkouts record `git rev-parse HEAD`, then run once per JVM in the order reported. Copy each JSON immediately into a shared directory outside the checkouts as `target-1.json` through `target-6.json` or `candidate-1.json` through `candidate-6.json`. The [archived reports](combined) use this layout. Compare from the candidate checkout.

```sh
./gradlew --offline hudBenchmark -PbenchmarkPlayers=100 -PbenchmarkWarmups=3 -PbenchmarkSamples=3
python3 .github/scripts/compare-hud.py docs/performance/combined .github/hud-limits.json
```

Paper creates a new server and clients for each run. Original `advanced.yml` includes the retired `threadPoolSize` and `preventDuplicatePackets`. Changing that file breaks the matching guarantee. For equivalent upgrade measurements, apply and commit the [measurement patch](combined.patch) in each clean checkout. It changes only the load test, seeding the same original file and waiting for Paper's acknowledgement of the disconnect phase before closing clients. This avoids [misattributing departures to a reload](README.md#cleanup) without discarding ticks. Keep the patch out of normal builds. Unpatched Standard still starts with fresh defaults.

Only after accepting the [Minecraft EULA](https://aka.ms/MinecraftEULA), run these commands explicitly. Keep each printed JSON, tick CSV and logs. The archived reports omit local CSV paths. Compare Standard reports in target-first order and check the same fingerprints at every other population.

```sh
run_profile() { ./gradlew --offline loadTest -PacceptMinecraftEula=true "$@"; }
run_profile -PloadTestProfile=standard
run_profile -PloadTestPlayers=1
run_profile -PloadTestPlayers=10
run_profile -PloadTestProfile=stress
run_profile -PloadTestProfile=soak -PloadTestCycles=3

for i in 1 2
do
  python3 apps/load-test/compare_standard.py \
    docs/performance/combined/target-standard-100-$i.json \
    docs/performance/combined/candidate-standard-100-$i.json
done
```

Paper measured the original `3d1506f` as `10e1bd6` and the combined `cb6dc56` as `22162b1`. These measurement commits add identical harness changes and no plugin edits. Apply the patch to those two parent revisions with `git apply /path/to/combined.patch`. The resulting trees were verified against both measurement commits. The Standard comparison fingerprint is `9bb1329b3c7120b36e5675a8a92ae68047f0bd15ab4398d77c8e29fe6e8494d4`. Matched arms share the same metadata except for the plugin hash and revision. The candidate plugin hash also matches its fresh installation.

The run order was original Standard 1, Quick 1 and 10, Stress, Soak, then the combined fresh runs without and with JFR. The upgraded candidate ran Standard 1, Quick 10 and 1, Stress, Soak, Standard 2. Original Standard 2 closed the reverse-order pair. Stress always ran 500 then 1,000. The original measurements started while the simulator regression was under investigation. Runs were separated from each other and from the simulator comparisons.

The [regular test harness](../../testing/load-test/src/main/kotlin/Standard.kt) now includes the same disconnect acknowledgement. The [regression test](../../testing/load-test/src/test/kotlin/DisconnectTest.kt) failed on the old driver because it returned during `2-reload-steady` and passed after the change. The focused `./gradlew --offline :apps:load-test:test` and full check passed at `585dbce`. The added test dependency changes the workload fingerprint. Reproduce historical pairs from the specified parents or use the same new harness on both sides.

Each of the seven upgraded candidate servers logged one warning naming both retired keys, including Standard and Soak across reloads. No seeded file was changed for matching. No EULA file or world is part of the archive.

## Contributor checks

1. Start with a [Scenario](../../testing/hud-simulation/SCENARIOS.md). For the provider change, verify the value before and after the deadline, count the shared poll and require zero redundant sends. Then test that a replacement gets fresh input.
2. Run the following in a clean combined checkout. The full check passed with 657 tests at the measured revision and 658 after the disconnect regression test, with no skips. The repeat passed all 142 simulation tests and 21 shared client tests on each of JVM and JS. All 11 comparator tests passed, including a deliberate 11% allocation regression, its restored control, and an absolute-limit breach with zero relative change.

   ```sh
   ./gradlew check
   ./gradlew --offline :apps:hud-simulation:test --rerun \
     :modules:hud-client:jvmTest --rerun :modules:hud-client:jsNodeTest --rerun
   python3 .github/scripts/test_compare_hud.py
   ```

3. Run both comparisons above before a runtime PR, including a draft. [CI](../../.github/workflows/ci.yml) runs the deterministic checks and checks relevant PR benchmarks. The [loadTest task](../../build.gradle.kts) remains separate. Neither the full check nor the benchmark invoked it. No workflow runs a live profile.
4. In [PR Evidence](../../.agents/skills/pr/SKILL.md#evidence), give **Before** and **After** with exact commands, revisions, environment, order, workload, Scenario counts, both comparison tables and exceptions. Report the first failed comparison alongside the correction. Keep provisional timing misses explicit and stop on failed or unavailable mandatory checks.
