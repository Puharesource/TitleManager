# Server compatibility performance

**Original result for a36c4068 — blocked by 100-player join allocations.** The comparator commands completed. The [evaluation rule](../agents/performance.md#evaluate-measurements) blocks a repeatable regression over 10%. Main-thread bytes attributed to the plugin during the join burst increased by **28.42%**. The slowest measurement window was early in the initial connections. Subsequent profiling traced the increase to the first conversion of a Sidebar score. Repeat both comparisons for the final candidate and use its PR Evidence for the release decision.

## Follow-up investigation

A diagnostic 100-player Quick run on each build recorded class loads and unthrottled JFR allocation samples. Main-thread class loading under the first Paper score conversion accounted for about 10 MB of samples on the pre-compatibility build and 48 MB on a36c4068’s packaged JAR. The new private Gson protects old servers from incompatible library versions. Paper processes its classes on first use.

Paper capability detection now converts one sample through both serializers at enable, before accepting the adapter. A packaged test with a missing private Gson class rejects that path before a player joins. The check runs once per adapter detection, retains no player state and sends no packets. It leaves Spigot’s API selection unchanged.

The diagnostic join totals were 133.2 MB before compatibility work, 174.5 MB with lazy conversion and 126.4 MB with the probe. Whole-server setup allocations rose from 7.879 GB to 7.932 GB between the last two runs. The probe moves initialization into startup. These single runs locate the cost and do not establish a total memory saving. Use repeated [Standard comparisons](../../scripts/doctor/README.md#skyhaven-in-300) with JFR off for the gate.

[Issue #885](https://github.com/Puharesource/TitleManager/issues/885) compares candidate `a36c406878c7e760e54d9b1f815b63ce59e5af06` (C) with `f9612d121e8c83bc90319e91dcb33e13f8be23ef` (T), the same branch immediately before the compatibility work. Main `f1930c97a77bc9f75ba6dd22cb9e68f98bcd4a52` (M) predates the shipped design and Standard workload. Use T to isolate the compatibility changes. The [live packet checks](../compatibility-885.md) cover the same JAR.

Clean detached checkouts ran sequentially on an Apple M5 Pro, 18 logical CPUs, 48 GiB, macOS 27.2.1 ARM64 and Temurin 25.0.5.1+2. The [performance procedure](../agents/performance.md) was run with Gradle offline and two workers. All benchmarks kept the existing budgets.

## HUD CPU and memory

Six JVMs per revision ran `./gradlew --offline --max-workers=2 hudBenchmark -PbenchmarkPlayers=100 -PbenchmarkWarmups=3 -PbenchmarkSamples=3`. Each sample measured 60 ticks. The shuffled order was C T M M C T C M T T C M T M C M T C. See the [matched table](compatibility-885/hud-comparison.md) and [main comparison](compatibility-885/hud-vs-main.md).

Both comparators exited successfully. Against T, shipped main-thread CPU fell 1.8%, total CPU fell 1.8%, allocations rose 0.1% and retained memory was unchanged. Idle retained bytes were inconclusive (T 2,240, M 2,300, C 2,548). The old defaults on M cannot supply a relative baseline for shipped content. All other matched comparisons passed.

The [shipped Scenario](../../testing/hud-simulation/src/test/kotlin/ShippedHudTest.kt) checks 40 lookups, 240 scheduled operations, 34 packets and 12,462 bytes across ticks 80–119. Ticks 120–124 produced four packets and 852 bytes for the affected viewer and three packets and 800 bytes for the other. The stall case allows only one resumed Player list update. No additional repeating work was introduced. The async preference path for Spigot runs once per connection and the class loader is shared while stores are open. Paper uses its existing pre-login path. The live timings below cover Paper only.

## Standard Paper

Each run used `./gradlew --offline --max-workers=2 loadTest -PloadTestProfile=standard` on Paper 1.21.11 build 133 with separate loopback clients, the measurement agent enabled and JFR off. All eight runs verified 100 players and disconnected all of them. All had zero static main-thread plugin calls. The final two pairs reversed the order after the first two showed higher candidate join p99s.

| Order | T steady mean / p99 ms | C steady mean / p99 ms | T join p99 ms | C join p99 ms |
| --- | ---: | ---: | ---: | ---: |
| 1 · T then C | 0.425 / 1.850 | 0.443 / 1.645 | 51.748 | 71.144 |
| 2 · T then C | 0.457 / 1.600 | 0.436 / 1.754 | 39.480 | 98.380 |
| 3 · C then T | 0.466 / 4.415 | 0.507 / 2.792 | 71.879 | 102.329 |
| 4 · C then T | 0.453 / 1.635 | 0.426 / 1.958 | 45.436 | 71.244 |

The table uses medians of four per-run measures. Each p99 is a median of percentiles. Short burst windows can contain very few ticks. Paper tick time includes server work and excludes the separate load generator.

| Phase | T plugin mean / p99 ms | C plugin mean / p99 ms | Paper p99 T / C ms |
| --- | ---: | ---: | ---: |
| idle | 0.000 / 0.000 | 0.000 / 0.000 | 1.189 / 1.396 |
| join | 3.021 / 48.592 | 3.323 / 84.812 | 170.482 / 252.398 |
| steady | 0.455 / 1.743 | 0.439 / 1.856 | 8.999 / 9.706 |
| reload-static | 20.253 / 100.697 | 14.706 / 98.831 | 103.081 / 101.071 |
| static | 0.000 / 0.000 | 0.000 / 0.000 | 7.182 / 7.483 |
| reload-animated | 11.004 / 25.952 | 11.766 / 28.565 | 28.316 / 30.889 |
| animated | 4.577 / 11.703 | 4.783 / 12.369 | 15.453 / 15.931 |
| broadcast | 4.209 / 11.626 | 4.611 / 11.881 | 14.546 / 15.003 |
| world-change | 5.341 / 20.747 | 5.512 / 20.556 | 153.588 / 145.482 |
| world-broadcast | 3.370 / 8.498 | 3.604 / 9.086 | 65.360 / 68.361 |
| disconnect | 0.698 / 14.089 | 0.679 / 15.086 | 299.925 / 309.240 |

### Join burst and steady state

| Pair | Join allocations T / C (bytes) | Join main-thread CPU T / C (ms) |
| --- | ---: | ---: |
| 1 | 131,664,872 / 170,593,432 | 297.927 / 328.149 |
| 2 | 134,424,456 / 168,094,024 | 306.512 / 319.418 |
| 3 | 131,847,992 / 170,048,000 | 299.142 / 333.814 |
| 4 | 132,302,376 / 169,183,320 | 314.223 / 321.260 |

Every candidate join allocation total exceeded every control. The medians were 132,075,184 → 169,615,660 bytes. Even the lowest candidate exceeded the highest control by 25%. Median join CPU rose 7.22%. The largest plugin callback totals fell in ticks 8–11 of each join window, counting from zero. The same candidate ticks allocated 51–74 MB on the main thread. Individual spikes depend on first-use work and the number of simultaneous joiners. These samples do not isolate a dependency, class loader or callback.

Steady main-thread allocations were 28.03 → 28.49 MB and CPU was 73.56 → 72.72 ms across the phase. The candidate median steady mean was below the provisional 0.5 ms goal. One candidate run averaged 0.507 ms. Both revisions missed the provisional 1 ms p99 goal in every run. Compare Paper ticks separately. The third candidate run reached Paper p99 of 39.465 ms during steady state.

## Distribution

The [main comparison](compatibility-885/distro-main.md) measured 22,980,681 → 23,591,641 bytes (+2.66%). The [matched comparison](compatibility-885/distro-target.md) measured 23,183,973 → 23,591,641 bytes (+1.76%). Private Gson adds 265,069 compressed bytes so old server Gson cannot break serialization. The compatible Adventure 4.26.1 family and Examination add 52,862 net bytes under net.kyori. ZIP overhead increased 64,726 bytes. SQLite natives were unchanged. See the [collector procedure](../tooling-review.md#compare-the-bukkit-distribution).

## Reproduce the comparisons

Use the [recorded inputs](compatibility-885/) from the candidate checkout. For main, copy the six main reports to target-1.json through target-6.json in a separate directory alongside the candidate reports. Standard JSON omits the local CSV path. Original per-tick files and console logs stay with the local measurements.

```sh
reports=docs/performance/compatibility-885
python3 .github/scripts/compare-hud.py "$reports" .github/hud-limits.json --require-shipped
for pair in 1 2 3 4; do
  python3 testing/load-test/compare_standard.py "$reports/standard-target-$pair.json" "$reports/standard-candidate-$pair.json"
done
```
