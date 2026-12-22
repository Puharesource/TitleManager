# Runtime evidence for the 3.0.0 candidate

These historical timings cover `32e4cbe950bcb61c219c1ad4948f64eccc4bad4f`. Later [review changes](../candidate.md#review-follow-up) require a new comparison on the final commit.

See the [acceptance report](../candidate.md) for revisions, scope and artifact checks. Runs used one Apple M5 Pro, 18 logical CPUs, 48 GiB, macOS 27.2.1, Temurin 25.0.5.1+2 and G1. We serialized the runs and kept other builds and load tests off the machine. The checks used clean worktrees with `git rev-parse HEAD` and `git status --porcelain` before and after each run.

## Work and packets

[WorkScenarioTest](../../testing/hud-simulation/src/test/kotlin/WorkScenarioTest.kt) asserts these exact totals on 1.20.4. The default route is Bukkit API. Each row covers the indicated ticks for one player.

| Scenario | Ticks | Renders | Lookups | Conversions | Scheduled | Packets | Bytes |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Static Player list, initial | 0–1 | 2 | 0 | 2 | 2 | 1 | 12 |
| Static Player list, unchanged | 2–1200 | 0 | 0 | 0 | 0 | 0 | 0 |
| Static Sidebar, initial | 0–2 | 2 | 0 | 2 | 2 | 7 | 263 |
| Static Sidebar, unchanged | 3–1200 | 0 | 0 | 0 | 0 | 0 | 0 |
| Unchanged external rank | 2–25 | 0 | 1 | 0 | 1 | 0 | 0 |
| Changed external rank | 26–45 | 1 | 1 | 1 | 2 | 1 | 17 |
| Repeated animation, first delivery | 0–2 | 2 | 0 | 4 | 4 | 8 | 272 |
| Repeated animation, same frame | 3–12 | 0 | 0 | 0 | 0 | 0 | 0 |
| Explicit Actionbar refresh, automatic | 51–112 | 1 | 0 | 1 | 3 | 1 | 32 |
| Explicit Actionbar refresh, forced NMS | 51–112 | 1 | 0 | 1 | 3 | 1 | 9 |

[BuiltInRefreshTest](../../testing/hud-simulation/src/test/kotlin/BuiltInRefreshTest.kt) changed Alice’s balance from 15 to 25 with one scheduled operation, one packet and nine bytes over ticks 5–8. Bob saw 7 and had zero work from ticks 5–200. Three reconnects released Alice’s subscriptions. World changes updated only the affected clocks and counts. [ActionbarDeliveryTest](../../testing/hud-simulation/src/test/kotlin/ActionbarDeliveryTest.kt) verified foreground expiry relative to the final packet and protected replacement and background displays from stale closes.

The repeated animation prepared two frames. The Actionbar replay also verified the 1.8.8 automatic route at 10 bytes. Two viewers on shipped defaults received 72 Player list and 270 Sidebar packets over ticks 26–85 with no lookups. The Sidebar used 48 renders and conversions. Fifty simulated days of static content and the interval after disconnect recorded zero work. [MatrixTargetTest](../../testing/hud-simulation/src/test/kotlin/MatrixTargetTest.kt) checks 75 version selections and 32 delivery targets against independent references. These checks complement live Paper on one version.

[SharedAnimationTest](../../testing/hud-simulation/src/test/kotlin/SharedAnimationTest.kt) recorded six packets across two recipients for samples at 0, 200 and 250 ms, skipping three intermediate reveals. One or ten synchronized recipients required two renders, two prepared frames, 12 conversions per recipient and three Player list packets each. [BukkitHandoffTest](../../testing/hud-simulation/src/test/kotlin/BukkitHandoffTest.kt) retained two pending operations during 4,096 replacements, delivered the fresh header, command Title and separate Actionbar and drained the queue. [AnnouncementScenarioTest](../../testing/hud-simulation/src/test/kotlin/AnnouncementScenarioTest.kt) covers ordering after a stall.

## HUD benchmark
Target `4154eea5bf1e5474a3462918cf8bed8c275d2754`
Candidate `32e4cbe950bcb61c219c1ad4948f64eccc4bad4f`
Shipped defaults changed from `1365882a1fb3e211bd13e3a00d47a50f3e031bb1ac451f498008b0d8e68758da` to `4c001d2267671fecf37cbedb3ea807dda0c427225746c58d43ae2b8ee566ca8c`. Only absolute limits apply to shipped defaults.

100 players, 60 ticks per sample. Medians of six JVM medians.

| Workload | Metric | Target | Candidate | Change | Result |
|---|---|---:|---:|---:|---|
| idle | mainThreadCpuNanos | 63000 | 63000 | +0.0% | PASS |
| idle | totalCpuNanos | 127000 | 144000 | +13.4% | INCONCLUSIVE |
| idle | allocatedBytes | 12536 | 12536 | +0.0% | PASS |
| idle | retainedBytes | 3648 | 896 | -75.4% | PASS |
| static | mainThreadCpuNanos | 168000 | 174000 | +3.6% | PASS |
| static | totalCpuNanos | 222000 | 229000 | +3.2% | PASS |
| static | allocatedBytes | 113336 | 113336 | +0.0% | PASS |
| static | retainedBytes | 797104 | 725656 | -9.0% | PASS |
| default | mainThreadCpuNanos | 77797500 | 80464000 | +3.4% | PASS |
| default | totalCpuNanos | 143659000 | 146698500 | +2.1% | PASS |
| default | allocatedBytes | 329563948 | 325200420 | -1.3% | PASS |
| default | retainedBytes | 8706100 | 8652140 | -0.6% | PASS |
| heavy | mainThreadCpuNanos | 52704000 | 53773500 | +2.0% | PASS |
| heavy | totalCpuNanos | 187514500 | 189795500 | +1.2% | PASS |
| heavy | allocatedBytes | 323202792 | 315550152 | -2.4% | PASS |
| heavy | retainedBytes | 8821508 | 8769344 | -0.6% | PASS |
| placeholders | mainThreadCpuNanos | 1514500 | 1530000 | +1.0% | PASS |
| placeholders | totalCpuNanos | 5589000 | 5309500 | -5.0% | PASS |
| placeholders | allocatedBytes | 7185448 | 7026904 | -2.2% | PASS |
| placeholders | retainedBytes | 5239588 | 5183776 | -1.1% | PASS |
| shipped | mainThreadCpuNanos | n/a | 158864000 | n/a | NO BASELINE |
| shipped | totalCpuNanos | n/a | 162061000 | n/a | NO BASELINE |
| shipped | allocatedBytes | n/a | 389178504 | n/a | NO BASELINE |
| shipped | retainedBytes | n/a | 15892848 | n/a | NO BASELINE |

Run [the six-per-revision comparison](../agents/performance.md#compare-cpu-and-memory) with 100 players, three warmups and three samples. Each invocation used a fresh JVM, 2 GiB maximum heap, simulator 1.20.4 git-Paper-499, automatic Bukkit API. We saved each JSON under the following shuffled names, in order.

```text
target-3 candidate-2 candidate-5 candidate-3 candidate-1 target-6
candidate-4 target-4 candidate-6 target-2 target-5 target-1
```

All five fixed workload digests matched. Idle total CPU increased by 17 microseconds per 60 ticks. The six JVM medians overlap, so the apparent increase is inconclusive. Idle retention was variable, with candidate medians from 752 to 42,320 bytes. The table shows no reliable regression or absolute breach. The changed shipped filename digest prevents a relative claim there. The candidate passed the default allocation and retention limits applied to that workload.

## Standard Paper

Follow the [EULA prerequisites](../../testing/load-test/README.md#one-time-setup) and [Standard procedure](../../testing/load-test/STANDARD.md). The saved opt-in was already present. Run `./gradlew loadTest -PloadTestProfile=standard` on clean revisions in this order.

1. Original target, candidate, original target, candidate.
2. Matched control, candidate, matched control, candidate.

Paper 1.21.11 build 133 ran with a 1–2 GiB G1 heap, JFR off, 100 clients and no supplied configuration. Copy each printed `run-*.json`, tick CSV, console and Gradle log outside the checkout. Use the candidate's `python3 testing/load-test/compare_standard.py BEFORE.json AFTER.json` in chronological pairs.

The unchanged comparator rejects both original pairs at `workload`. Keep those runs as observations only. Their scripts, fixture names and generated filenames differ. Writing a populated legacy Sidebar alongside a populated new one would cause a filename conflict. The control always replaces the active file.

To reproduce the exact control tree in a **fresh disposable checkout** containing both commits, use Bash and macOS sed. This changes only the load test setup, client and filenames. The tree check verifies the complete diff against the target, independent of commit metadata.

```bash
set -eu
git switch --detach 4154eea5bf1e5474a3462918cf8bed8c275d2754
git restore --source 32e4cbe950bcb61c219c1ad4948f64eccc4bad4f -- testing/{hud-client,load-test}
sed -i '' 's/:minecraft:core/:modules:core/' testing/hud-client/build.gradle.kts
sed -i '' 's/:apps:load-test:installDist/:testing:load-test:installDist/;s|workingDir("apps/load-test")|workingDir("testing/load-test")|' build.gradle.kts
printf '\ninclude("testing:hud-client")\ninclude("testing:load-test")\n' >> settings.gradle.kts
src=apps/bukkit-plugin/src/main/kotlin/dev/tarkan/titlemanager/bukkit/configuration/ConfigurationFiles.kt
sed -i '' 's/scoreboard.yml/sidebar.yml/;s/announcer.yml/announcements.yml/;s/hooks.yml/integrations.yml/' "$src"
resources=modules/bukkit/defaults/src/main/resources
for dir in "$resources"/{DefaultConfigs,LegacyConfigs}; do
    git mv "$dir"/{scoreboard,sidebar}.yml
    git mv "$dir"/{announcer,announcements}.yml
done
git mv "$resources"/DefaultConfigs/{hooks,integrations}.yml
git add "$src" build.gradle.kts settings.gradle.kts testing
test "$(git write-tree)" = 6fba84c4d6b5285d7d190f6a8bbff49bb388baaf
git commit -m 'Match target Paper controls to candidate workloads and generated names (#816)'
```

The time tables show TitleManager main-thread mean/p99 and Paper's overall p99 in milliseconds per tick. CPU (ms) and allocation (MiB) cover whole phases. Retained MiB follows a full collection where available. Durations vary with completion time. Client costs cover the whole run and use a separate JVM. HUD bytes are uncompressed.

Both matched pairs passed the unchanged comparator with configuration and workload SHA-256 `34acb8e2b26443a8b82499c2c40488026a05a503b3b78adefef41b4ef0887aa4`. Across all eight reports, the 13 generated configuration files and four fixture files matched byte-for-byte after mapping the names. The same candidate JAR ran four times. The control JAR's SHA-256 was `6f31e9f702f024ba29f940dc82129fffceaf8a090b452793cbeb4e8b674f3a95`. All 100 clients passed each required checkpoint, including the three static rows and 15 animated rows after reload. Each Paper log recorded two successful reloads. Every run finished with zero players.

The original rehearsal checked the HUD set and the two Standard series separately and used the standalone comparator for the matched pairs. To restore the historical control, reproduce the tree above and use the exact archived commit `3528e55e3bc5a9a8ba8f5e5bd857bfc13e4dd65d` for its reports. A new commit with identical files has a different identity and needs fresh reports. For a new candidate, substitute its full SHA in the restore command, verify the expected tree and use [Doctor's matched control invocation](../../scripts/doctor/README.md#standard-across-the-800-filename-migration). Keep the original pairs, logs and CSVs alongside the matched evidence.

### Original target and candidate

| Phase | Target 1 | Candidate 1 | Target 2 | Candidate 2 |
| --- | ---: | ---: | ---: | ---: |
| idle | 0.000/0.000 · 1.279 | 0.000/0.000 · 1.286 | 0.000/0.000 · 1.793 | 0.000/0.000 · 1.205 |
| join | 4.797/43.846 · 189.678 | 5.057/86.452 · 259.965 | 4.807/40.769 · 192.045 | 4.866/84.333 · 257.474 |
| steady | 2.482/7.522 · 12.950 | 2.391/7.629 · 13.528 | 2.454/7.653 · 12.070 | 2.539/7.552 · 12.477 |
| reload-static | 21.725/101.952 · 104.291 | 13.130/88.362 · 90.733 | 20.222/94.851 · 97.260 | 12.641/85.138 · 88.129 |
| static | 0.000/0.000 · 7.414 | 0.000/0.000 · 7.289 | 0.000/0.000 · 7.499 | 0.000/0.000 · 7.022 |
| reload-animated | 15.159/51.114 · 53.716 | 11.179/30.317 · 32.657 | 14.680/47.786 · 50.304 | 9.361/21.540 · 23.751 |
| animated | 5.283/14.110 · 17.501 | 5.723/15.144 · 18.369 | 5.303/13.652 · 16.959 | 5.711/14.851 · 18.154 |
| broadcast | 5.323/13.405 · 16.402 | 5.217/14.024 · 26.382 | 5.485/13.728 · 16.809 | 5.175/11.716 · 14.847 |
| world-change | 5.262/13.275 · 133.058 | 5.444/23.318 · 138.713 | 7.381/20.733 · 137.291 | 6.210/23.041 · 143.619 |
| world-broadcast | 4.343/10.508 · 72.525 | 4.401/10.270 · 18.970 | 4.651/11.542 · 66.764 | 4.494/10.704 · 20.403 |
| disconnect | 0.857/17.181 · 310.430 | 0.691/16.185 · 288.428 | 0.671/15.252 · 303.503 | 0.702/11.801 · 289.148 |

| Run | Report | Client CPU ms | Allocated MiB | Heap MiB | HUD packets | HUD bytes |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| 1 Target | `run-9m2hte1a` | 6,672.7 | 7,460.4 | 74.9 | 306,699 | 56,420,712 |
| 1 Candidate | `run-r_p_vfis` | 6,536.2 | 7,310.8 | 389.1 | 299,093 | 55,066,485 |
| 2 Target | `run-1oyu_93r` | 6,807.6 | 7,564.0 | 175.3 | 310,804 | 57,285,615 |
| 2 Candidate | `run-95eujh7a` | 6,664.5 | 7,404.1 | 21.9 | 303,648 | 55,857,144 |

### Matched control and candidate

| Phase | Control 1 | Candidate 1 | Control 2 | Candidate 2 |
| --- | ---: | ---: | ---: | ---: |
| idle | 0.000/0.000 · 1.734 | 0.000/0.000 · 1.290 | 0.000/0.000 · 1.346 | 0.000/0.000 · 0.909 |
| join | 4.711/40.819 · 137.321 | 4.973/82.132 · 253.529 | 4.657/37.539 · 125.715 | 4.643/81.831 · 239.455 |
| steady | 2.410/7.617 · 13.124 | 2.313/7.616 · 13.345 | 2.452/9.334 · 14.059 | 2.830/7.891 · 18.254 |
| reload-static | 21.267/103.746 · 106.320 | 13.305/89.579 · 92.418 | 20.840/100.617 · 102.872 | 12.568/83.817 · 86.084 |
| static | 0.000/0.000 · 7.363 | 0.000/0.000 · 6.924 | 0.000/0.000 · 7.255 | 0.000/0.000 · 6.431 |
| reload-animated | 14.969/50.156 · 52.555 | 11.592/30.821 · 33.049 | 19.522/41.507 · 43.587 | 10.710/21.819 · 75.671 |
| animated | 5.450/13.951 · 17.820 | 5.295/14.323 · 18.067 | 5.079/13.910 · 17.077 | 5.399/12.555 · 14.711 |
| broadcast | 5.120/12.284 · 15.837 | 5.650/13.687 · 17.340 | 5.052/12.191 · 15.311 | 4.942/11.931 · 14.551 |
| world-change | 6.166/26.413 · 197.284 | 6.559/22.147 · 135.401 | 6.606/21.482 · 132.330 | 5.829/25.478 · 185.493 |
| world-broadcast | 4.508/10.751 · 24.366 | 4.655/10.861 · 20.326 | 4.607/12.958 · 21.224 | 4.439/10.786 · 26.280 |
| disconnect | 0.570/10.411 · 284.073 | 0.729/20.415 · 304.166 | 0.718/13.257 · 344.492 | 0.660/12.978 · 277.160 |

| Phase, Paper CPU / allocation / retained | Control 1 | Candidate 1 | Control 2 | Candidate 2 |
| --- | ---: | ---: | ---: | ---: |
| idle | 413.7 / 1.6 / 217.6 | 409.4 / 1.6 / 217.1 | 405.7 / 1.6 / 217.6 | 326.4 / 1.6 / 217.0 |
| join | 13310.1 / 1353.4 / — | 14172.9 / 1316.7 / — | 13853.2 / 1348.0 / — | 12877.1 / 1339.7 / — |
| steady | 5270.9 / 913.3 / 355.3 | 4524.3 / 852.9 / 355.4 | 4887.1 / 876.1 / 355.4 | 5248.0 / 883.2 / 355.5 |
| reload-static | 1248.2 / 63.8 / — | 1072.3 / 131.9 / — | 1192.4 / 63.4 / — | 1089.0 / 76.3 / — |
| static | 3198.0 / 90.7 / 343.7 | 2442.8 / 90.5 / 353.4 | 3318.3 / 152.2 / 350.4 | 1669.6 / 85.4 / 346.8 |
| reload-animated | 719.1 / 73.1 / — | 534.1 / 70.3 / — | 479.2 / 44.7 / — | 940.3 / 128.5 / — |
| animated | 3666.8 / 2045.4 / 355.2 | 3645.4 / 1935.4 / 359.6 | 3646.5 / 1808.5 / 355.1 | 2827.8 / 2043.7 / 359.7 |
| broadcast | 1275.2 / 720.5 / — | 1264.6 / 684.8 / — | 1197.7 / 653.6 / — | 1218.1 / 698.6 / — |
| world-change | 3246.6 / 367.5 / — | 1948.2 / 362.3 / — | 2259.9 / 368.0 / — | 2694.9 / 331.9 / — |
| world-broadcast | 9615.1 / 2327.8 / — | 8388.2 / 2397.2 / — | 8056.0 / 2453.8 / — | 8944.0 / 2442.0 / — |
| disconnect | 1395.8 / 63.3 / 298.4 | 1120.7 / 62.6 / 302.0 | 1460.0 / 59.2 / 298.5 | 1340.4 / 65.0 / 302.1 |

| Run | Report | Client CPU ms | Allocated MiB | Heap MiB | HUD packets | HUD bytes |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| 1 Control | `run-991n8d5d` | 6,631.3 | 7,543.2 | 165.2 | 309,864 | 57,018,251 |
| 1 Candidate | `run-9hb35r4c` | 6,726.0 | 7,502.6 | 124.3 | 307,427 | 56,779,388 |
| 2 Control | `run-mqj44yrc` | 6,574.6 | 7,364.7 | 432.1 | 301,293 | 55,576,216 |
| 2 Candidate | `run-z0g2lrbx` | 6,554.3 | 7,732.7 | 358.4 | 318,178 | 58,568,550 |

### Interpretation

- **Steady state.** The plugin mean fell in one matched pair and rose in the other. Paper p99 rose in both. All four matched means and p99s exceed the [provisional targets](../agents/performance.md#evaluate-measurements). Two matched pairs cannot establish a reliable change. No confidence claim follows from differences among the unmatched reports.
- **Join burst.** The candidate's plugin p99 more than doubled in both matched pairs. Paper p99 rose by about 115 ms each time. The 50–51 ticks per burst make p99 sensitive to one tick. In all four candidate CSVs the costliest plugin tick occurred with 30 players connected, 213 main-thread calls and 41.4–41.6 MiB allocated. The matched controls peaked at two and four players with 25.6 and 24.4 MiB respectively. Whole-burst plugin CPU was 240.5 → 252.5 and 237.9 → 233.0 ms. By the first common population of 35, cumulative main-thread elapsed time was 88.59 → 92.01 and 85.24 → 89.77 ms. A comparable [earlier run](composition.md) on unchanged commit `1a234d20` recorded 77.244 and 42.200 ms p99 with first batches of 25 and one. Different batch sizes can concentrate work on one tick.
- **Join allocation.** Summing the tick CSV’s `mainBytes` over join ticks with 1–35 players gives 33.70 → 42.95 and 32.15 → 43.04 MiB. Across the entire burst, main-thread allocations were 82.98 → 93.64 and 82.14 → 90.35 MiB. The extra 9.25 and 10.89 MiB through player 35 deserve further investigation. The next 13 ticks adding five players apiece had one extra callback per new player. A separate MockBukkit probe found one extra Boss bar listener. Isolating it saved only about 0.2 MiB on the first mock join. The probe could not explain the live difference. Two pairs do not establish statistical reliability or identify a cause. Profile allocations by stack on the first 35 joins to distinguish initialization from per-player costs.
- **Static and animated displays.** Static phases recorded zero plugin main-thread calls, allocation and HUD packets in all eight runs. Paper continued ticking. Animated allocation and plugin means moved in opposite directions between pairs. Paper retained about 4.5 MiB more after animation and about 3.6 MiB more at disconnect on the candidate. A full-server heap sample cannot attribute these differences to specific player resources.
- **Reload and clients.** Each candidate static reload took seven ticks versus five on the control. Lower plugin mean per tick does not establish a faster reload. Client CPU, allocations and packet volume varied between runs. Keep live observations separate from exact Scenario counts and the shuffled CPU and memory comparison.
