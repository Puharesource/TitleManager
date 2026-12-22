# Due HUD updates on shared deadlines

[Issue #568](https://github.com/Puharesource/TitleManager/issues/568)
compares a scheduler with the existing flows at `44e0200`. Both versions
use one virtual thread per dispatched worker task. Worker policy is
evaluated separately in [#569](https://github.com/Puharesource/TitleManager/issues/569).

## Decision

Keep shared deadlines for precomputed animations and provider refreshes,
and batch ready Bukkit handoffs. Retain the flows for per-player inputs,
session cancellation and delivery. Keep the existing worker policy for
this change.

- In both animated runs, Paper used about 19–20 CPU seconds instead of
  25 over the sampled phase. TitleManager mean main-thread time fell by
  19% and 4%. Paper p99 improved in both pairs, while TitleManager p99
  was mixed. The agent also incurs less overhead with fewer Bukkit
  callbacks. The measurements include this effect.
- Peak pending Bukkit tasks fell from 115 and 193 to one during heavy
  animation. Both runs ended with zero after disconnect. Async callback
  volume stayed high. The simulator showed lower main CPU, allocations
  and retention for every populated workload in both pairs. Both
  candidate runs were below the calibrated absolute limits, including
  heavy and placeholder retention where the base exceeded them.
- Shipped defaults remain above the provisional main-thread targets.
  Main time, p99 and total CPU moved in opposite directions between pairs.
  The change makes no reliable improvement claim for these timings.
  Paper retained heap after steady state was similar. Idle and static
  phases had zero plugin callbacks on both revisions.
- Static reload spikes rose in both pairs, reaching 193 ms in C2.
  Animated GC pause time also rose, reaching 29 ms over C2. These
  warrant further samples. The static reload measurements contain only
  five to seven ticks per run. We accept the uncertainty for the
  repeatable reduction in recurring animated work. No budgets changed.

## Scope

Each active Sidebar can have a heading and 15 independently timed rows.
Each Player list has two fields. In the baseline a precomputed loop wakes for each frame,
then again after 10 ms of settling, then debounces before delivery. A
placeholder with a refresh interval uses a separate timer. Coincident
deliveries can each enqueue a task on Bukkit. Neither the empty server nor
an unchanged static field needs any of this work.

The experiment groups waits by absolute deadline across players. It keeps
one alarm for the earliest deadline and removes cancelled waits. A loop with
all frames longer than a tick skips the intermediate wake. For shorter
frames, Bukkit can sample the new value inside the settling window. Those
loops retain the second wait to preserve the same packet timing. A
single Bukkit task takes a snapshot of the handoffs already due. Worker
calculations, Bukkit calls, integration lookups, session ownership and
the effective packet comparison stay on their original paths. Built-in
change signals, sampled clocks and finite messages keep their existing
timing rules.

## Timed checks

All 140 tests passed with `./gradlew :apps:hud-simulation:test`.
[DueUpdatesTest](../../testing/hud-simulation/src/test/kotlin/DueUpdatesTest.kt)
checks the first two rows below through the Scenario API.

Two attempts to profile the earlier baseline `0e646f0` failed the Standard
animated workload. The Player list and Sidebar continuously produced
changes while the trailing debounce waited for a quiet interval. Both
sides of this comparison include the correction from [#567](https://github.com/Puharesource/TitleManager/issues/567).
Neither failed attempt contributes timing results.

The first version of the scheduler also combined waits on one-tick loops.
The heavy workload validation exposed a two-color loop that appeared frozen, and
`AnimationStallTest` caught a late heading at tick 5. The final candidate
passes both cases without changing their expected Client state.

| Scenario | Existing | Candidate | Delivery |
| --- | ---: | ---: | --- |
| Two players, fixed Sidebar heading and two rows plus Player list | 8 | 1 | Pending Bukkit tasks before tick 4, zero added afterwards |
| Matching four-tick cycles, third player disconnects | 8 | 6 | Scheduled instants per remaining player on ticks 2–6, eight packets on tick 6 |
| Rank header and animated footer | 41 | 33 | Scheduled instants, 3 lookups, 11 packets and 176 bytes |
| Long Sidebar row becoming short | 18 | 14 | Scheduled instants, 13 packets including the suffix clear |
| Slow Bukkit tick across many frames | 5 | 4 | Scheduled instants during the stall, one current-frame packet |

The Scenario counter merges continuations of a display session at a
single instant. It measures a different quantity from Paper callbacks
and queued Bukkit tasks. Cancellation, replacement and reload checks
include a quiet interval after the last player disconnects.

## Comparison

Clean revisions `44e0200` (B) and `6e54e5e` (C) on an Apple M5 Pro
with 18 logical CPUs, 48 GiB RAM, macOS 27.2.1, Temurin 25.0.5.1+2
and G1. The scheduler and worker experiments share baseline runs. We ran
the comparison workloads sequentially with no concurrent load tests.
Other desktop activity including background file scanning is a source
of noise. These two pairs per workload are exploratory and do not
replace the six-run CPU and memory comparison required for a PR.

```sh
./gradlew hudBenchmark -PbenchmarkPlayers=100 -PbenchmarkWarmups=3 -PbenchmarkSamples=3
./gradlew loadTest -PacceptMinecraftEula=true -PloadTestProfile=standard
python3 apps/load-test/compare_standard.py <base-report> <candidate-report>
```

### CPU and memory

Order B1, C1, C2, B2. Values are medians of three samples of 60
ticks on the 1.20.4 simulator with 100 players (idle has zero).
CPU includes the simulator. MockBukkit retains completed task entries.
Grouping initial deliveries reduces the cost of copying that list on
subsequent ticks, even on a static HUD. The simulated heap savings
should not be extrapolated to Paper.

| Workload | Run | Main CPU ms | Total CPU ms | Allocated bytes | Retained bytes |
| --- | --- | ---: | ---: | ---: | ---: |
| idle | B1 | 0.068 | 0.106 | 12,536 | 3,168 |
| idle | C1 | 0.066 | 0.142 | 12,536 | 3,264 |
| idle | B2 | 0.070 | 0.152 | 12,536 | 4,096 |
| idle | C2 | 0.043 | 0.105 | 12,536 | 34,008 |
| static | B1 | 0.240 | 0.300 | 300,536 | 1,515,208 |
| static | C1 | 0.149 | 0.207 | 113,336 | 770,944 |
| static | B2 | 0.228 | 0.286 | 300,536 | 1,514,576 |
| static | C2 | 0.155 | 0.206 | 113,336 | 770,952 |
| default | B1 | 108.591 | 180.694 | 358,967,256 | 21,647,704 |
| default | C1 | 94.595 | 190.704 | 327,519,440 | 8,602,520 |
| default | B2 | 122.464 | 215.432 | 358,513,656 | 21,675,584 |
| default | C2 | 84.495 | 161.813 | 331,160,272 | 8,602,488 |
| heavy | B1 | 136.575 | 296.126 | 449,792,520 | 73,605,992 |
| heavy | C1 | 58.831 | 211.589 | 308,895,528 | 8,795,176 |
| heavy | B2 | 164.450 | 376.334 | 448,640,520 | 73,688,000 |
| heavy | C2 | 61.321 | 232.502 | 316,068,168 | 8,794,976 |
| placeholders | B1 | 3.377 | 8.865 | 10,669,728 | 7,092,416 |
| placeholders | C1 | 3.224 | 9.090 | 9,905,424 | 5,176,712 |
| placeholders | B2 | 3.580 | 9.039 | 10,641,672 | 7,092,656 |
| placeholders | C2 | 2.887 | 8.261 | 10,172,608 | 5,176,712 |

### Standard

Order B1, C1, B2, C2. Both comparisons passed the matching-settings
check for Paper 1.21.11 build 133 with JFR off. All 100 clients verified
the expected HUD. Main time is TitleManager elapsed time per tick.
Pending counts include Bukkit tasks at tick end. A batch can hold many
operations, so the drop in task count does not measure work inside a
batch. Paper CPU and allocations cover the whole server JVM over each
phase. Short phases have few ticks, so the reported p99 can represent
a single spike.

| Phase | Run | Ticks | Main mean / p99 ms | Paper p99 ms | Main callbacks | Async callbacks | Pending max / final | Paper CPU ms | Alloc MiB | Live MiB |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| idle | B1 | 120 | 0.000 / 0.000 | 1.182 | 0 | 0 | 0/0 | 339 | 1.6 | 216.6 |
| idle | C1 | 120 | 0.000 / 0.000 | 0.821 | 0 | 0 | 0/0 | 274 | 1.6 | 216.7 |
| idle | B2 | 121 | 0.000 / 0.000 | 0.737 | 0 | 0 | 0/0 | 265 | 1.6 | 216.2 |
| idle | C2 | 121 | 0.000 / 0.000 | 0.545 | 0 | 0 | 0/0 | 198 | 1.6 | 216.4 |
| steady | B1 | 123 | 2.074 / 4.804 | 12.350 | 21,892 | 307,333 | 114/59 | 12186 | 1066.9 | 349.3 |
| steady | C1 | 123 | 2.119 / 6.078 | 13.767 | 432 | 310,211 | 3/3 | 11596 | 1060.0 | 348.1 |
| steady | B2 | 124 | 2.406 / 5.363 | 13.543 | 23,328 | 310,453 | 178/6 | 11329 | 1084.9 | 347.7 |
| steady | C2 | 123 | 2.066 / 5.229 | 9.922 | 425 | 309,720 | 3/3 | 13247 | 1049.5 | 347.9 |
| static | B1 | 123 | 0.000 / 0.000 | 6.359 | 0 | 0 | 0/0 | 2816 | 77.5 | 340.6 |
| static | C1 | 122 | 0.000 / 0.000 | 4.859 | 0 | 0 | 0/0 | 1737 | 88.0 | 340.4 |
| static | B2 | 122 | 0.000 / 0.000 | 4.071 | 0 | 0 | 0/0 | 1504 | 87.4 | 340.3 |
| static | C2 | 122 | 0.000 / 0.000 | 4.227 | 0 | 0 | 0/0 | 1751 | 83.7 | 340.5 |
| animated | B1 | 123 | 7.605 / 16.296 | 21.644 | 114,686 | 1,290,170 | 115/33 | 25111 | 2806.4 | 353.4 |
| animated | C1 | 123 | 6.177 / 15.710 | 18.009 | 253 | 1,294,001 | 1/1 | 19378 | 2779.8 | 352.8 |
| animated | B2 | 124 | 6.914 / 15.269 | 20.653 | 115,952 | 1,304,568 | 193/16 | 25131 | 2819.1 | 355.1 |
| animated | C2 | 121 | 6.620 / 15.484 | 17.183 | 360 | 1,269,014 | 1/1 | 19711 | 2700.0 | 352.2 |
| join | B1 | 52 | 4.578 / 45.822 | 248.492 | 9,065 | 123,786 | 186/23 | 18036 | 1462.4 | — |
| join | C1 | 50 | 4.244 / 48.028 | 470.995 | 742 | 116,619 | 3/3 | 17650 | 1422.4 | — |
| join | B2 | 51 | 4.635 / 69.702 | 285.439 | 9,383 | 125,530 | 196/6 | 18004 | 1478.8 | — |
| join | C2 | 51 | 3.994 / 58.805 | 219.275 | 736 | 121,057 | 3/3 | 17868 | 1428.7 | — |
| reload-static | B1 | 5 | 21.039 / 101.085 | 104.478 | 868 | 13,305 | 580/0 | 1101 | 53.6 | — |
| reload-static | C1 | 5 | 22.726 / 106.394 | 108.838 | 8 | 15,736 | 3/0 | 1113 | 58.0 | — |
| reload-static | B2 | 7 | 18.927 / 120.522 | 123.162 | 786 | 12,664 | 783/0 | 1156 | 45.0 | — |
| reload-static | C2 | 7 | 29.338 / 192.761 | 196.189 | 5 | 13,089 | 2/0 | 1127 | 45.1 | — |
| reload-animated | B1 | 5 | 15.811 / 53.190 | 55.714 | 3,401 | 36,548 | 1,700/0 | 1061 | 89.5 | — |
| reload-animated | C1 | 5 | 12.956 / 43.328 | 45.519 | 4 | 36,042 | 1/0 | 860 | 87.8 | — |
| reload-animated | B2 | 3 | 18.867 / 45.495 | 47.374 | 1,701 | 23,389 | 1,700/0 | 703 | 56.2 | — |
| reload-animated | C2 | 5 | 15.063 / 49.546 | 51.262 | 6 | 36,321 | 1/0 | 933 | 87.8 | — |
| broadcast | B1 | 44 | 8.000 / 19.455 | 24.282 | 40,698 | 461,252 | 144/6 | 9501 | 998.6 | — |
| broadcast | C1 | 44 | 6.126 / 14.526 | 16.531 | 122 | 470,066 | 1/0 | 6713 | 1012.0 | — |
| broadcast | B2 | 44 | 8.833 / 14.819 | 20.179 | 46,777 | 487,454 | 81/0 | 9699 | 1085.3 | — |
| broadcast | C2 | 44 | 6.714 / 16.127 | 18.044 | 157 | 469,042 | 1/1 | 7111 | 1005.2 | — |
| world-change | B1 | 9 | 11.710 / 49.139 | 201.334 | 8,046 | 98,232 | 2,428/20 | 4694 | 453.9 | — |
| world-change | C1 | 10 | 9.265 / 52.883 | 307.136 | 273 | 102,760 | 1/1 | 4477 | 439.1 | — |
| world-change | B2 | 7 | 9.295 / 48.224 | 254.053 | 3,955 | 65,368 | 2,446/11 | 2354 | 334.5 | — |
| world-change | C2 | 9 | 8.941 / 37.786 | 187.413 | 273 | 96,326 | 1/1 | 4196 | 452.3 | — |
| world-broadcast | B1 | 72 | 8.517 / 21.700 | 107.872 | 67,663 | 766,003 | 1,383/6 | 23095 | 2850.7 | — |
| world-broadcast | C1 | 73 | 6.894 / 14.877 | 125.949 | 284 | 786,974 | 1/1 | 19773 | 2886.0 | — |
| world-broadcast | B2 | 73 | 9.096 / 18.854 | 77.818 | 71,656 | 787,062 | 1,631/70 | 22840 | 2907.0 | — |
| world-broadcast | C2 | 71 | 7.330 / 18.305 | 84.034 | 258 | 746,879 | 1/1 | 20377 | 2730.7 | — |
| disconnect | B1 | 28 | 1.541 / 24.369 | 375.278 | 3,663 | 56,937 | 1,647/0 | 2357 | 111.7 | 298.0 |
| disconnect | C1 | 25 | 1.552 / 33.397 | 446.728 | 212 | 48,029 | 2/0 | 2145 | 82.1 | 297.4 |
| disconnect | B2 | 24 | 2.068 / 42.134 | 482.974 | 3,513 | 56,799 | 1,593/0 | 2723 | 95.8 | 297.7 |
| disconnect | C2 | 25 | 2.032 / 34.938 | 475.964 | 212 | 75,282 | 2/0 | 2664 | 130.0 | 297.4 |

Client CPU, allocations and packet counts cover the full session.
GC pause time covers the two sampled animated phases on Paper.
The report names identify the local JSON, tick CSV and Paper logs
under the respective checkouts’ `apps/load-test/build/` directories.

| Run | Report | Client CPU ms | Client alloc MiB | HUD packets | HUD bytes | Paper steady / animated GC ms |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| B1 | `run-qsnl5w7z` | 5717 | 6525.7 | 294,637 | 53,421,203 | 18.2 / 13.7 |
| C1 | `run-16naddti` | 6013 | 6565.6 | 295,894 | 53,238,686 | 20.0 / 16.0 |
| B2 | `run-7ufo5muq` | 5821 | 6596.0 | 297,395 | 53,573,854 | 18.8 / 15.1 |
| C2 | `run-2e4e3ivc` | 5820 | 6410.9 | 289,323 | 51,821,336 | 18.1 / 29.2 |
