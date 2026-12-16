# Measure live Paper performance

Use the [Quick prerequisites and EULA instructions](README.md) first. These opt-in runs measure the shipped HUD with the same client verification as Quick.

```sh
./gradlew loadTest -PacceptMinecraftEula=true -PloadTestPlayers=0
./gradlew loadTest -PacceptMinecraftEula=true -PloadTestPlayers=1
./gradlew loadTest -PacceptMinecraftEula=true -PloadTestPlayers=1 -PloadTestJfr=true
```

Omit `loadTestPlayers` for the regular Quick check without the agent. For all Standard workloads, use [the Standard invocation](STANDARD.md) instead of setting a player count.

Gradle prints a JSON report path under `apps/load-test/build/`. Keep its matching CSV of individual ticks and Paper log. The JSON includes revision and dirty status, hardware, JVM, server build, plugin and configuration hashes and requested population. Compare clean revisions on the same host with matching server, JVM, [launcher settings](AppHost.java), configuration and workload. Record other machine activity and run multiple pairs before drawing conclusions.

## Reading the phases

Every measured run includes startup, diagnostics and a four-second settling period in `setup`, then six seconds of `idle` without players. With clients, `join` spans connection through HUD verification. A two-second `warmup` precedes six seconds of `steady`. The `disconnect` window starts just before the clients leave and ends a second after the client process exits. Report bursts separately. Phase markers take effect at the next tick. Prefer comparisons per tick or per second for phases of different lengths.

| Report section | Interpretation |
| --- | --- |
| `plugin` | Mean and nearest-rank p99 of TitleManager main-thread elapsed time per tick, including zero-work ticks. Main CPU, allocated bytes and call counts are phase totals. |
| `plugin.asyncMs`, `asyncCalls` | Total wall time and completions on other threads. Concurrent intervals can overlap. Virtual threads lack individual CPU and allocation counters, so use process totals to assess moved work. |
| `plugin.pendingMax`, `pendingFinal` | Maximum and final TitleManager-owned pending Bukkit task counts sampled at tick end. These include delayed tasks and miss short-lived work and queues outside Bukkit. A HUD batch counts as one task regardless of its size. For operations within the batch and cancellation under saturation, see the [Scenario checks](../hud-simulation/SCENARIOS.md#measure-hud-work). |
| `server` | Elapsed time in Paper's packet and tick loop, excluding the normal wait for the next tick. Process CPU and allocated bytes cover all JVM threads. G1 log pause counts, total and maximum use the pause completion time. |
| `server.retainedBytes` | Whole JVM live heap after a requested full collection immediately following idle, steady or disconnect. Other phases have null. The CSV keeps these separate `retain-*` intervals out of timing summaries. |
| `clients` | Separate client JVM CPU and allocation deltas during the workload, used heap at completion, and cumulative received HUD packets and uncompressed bytes including IDs. These cover the session including joins. Zero-player runs skip client work. |

The [test agent](probe/Agent.java) instruments only the isolated Paper JVM. It wraps Paper's `processPacketsAndTick`, TitleManager-owned scheduler tasks and registered listeners, the plugin's command dispatcher and shaded coroutine dispatch tasks. Only the outermost instrumented callback on each thread counts. Time includes synchronous dependencies, stalls and GC within the callback. Inter-tick completions count toward the next observation. Tasks outside these entry points, such as independent network encoding and unrelated executor callbacks, can contribute to server totals without attribution. Recheck the hooks when changing Paper, dispatchers or scheduling.

The agent reads clocks and thread counters on callback boundaries. The tick loop includes that overhead. Reading the phase marker, sampling pending tasks and writing CSV occur outside the timed loop but consume JVM resources. Process deltas run from the previous tick sample through the current sample, starting at agent initialization for setup. Forced collections affect subsequent heap and timing behavior. Compare like-for-like measured runs and avoid treating short p99 windows as calibrated budgets.

## Optional Java Flight Recorder

`-PloadTestJfr=true` records the Paper JVM to the matching `.jfr` file with the JDK 25 `profile` settings and a 512 MiB limit. Run `jfr summary <file>` or inspect the recording in JDK Mission Control. Execution samples, sampled allocations, GC events, parks and monitor contention help locate costs. Short callbacks can fall between samples and brief lock waits can fall below thresholds. Recordings can include paths, JVM arguments and other machine details. Keep them local unless reviewed.

For an overhead check, alternate the same command with and without JFR, keeping the agent enabled in both cases. Both the agent and JFR are absent from the shipped plugin.

## Example measurements

One run per condition at revision `4f7446d` on an Apple M5 Pro, macOS ARM64, Temurin 25.0.5.1+2 and Paper 1.21.11 build 133 with shipped defaults. Both zero-player windows had 120 idle ticks, zero measured TitleManager callbacks and no GC pauses. The JFR run came first. Its extra 50.7 ms of observed server CPU over six seconds includes run-to-run noise. A single pair cannot establish a stable overhead estimate.

| Players and phase | JFR | Plugin mean / p99 ms | Server mean / p99 ms | Server CPU ms | Allocated bytes | Retained bytes |
| --- | --- | --- | --- | ---: | ---: | ---: |
| 0 idle | Off | 0 / 0 | 0.462 / 1.005 | 340.2 | 1,697,824 | 227,057,136 |
| 0 idle | On | 0 / 0 | 0.476 / 1.108 | 390.8 | 1,673,184 | 227,985,824 |
| 1 join | Off | 0.681 / 15.216 | 3.891 / 25.018 | 4,030.9 | 358,766,400 | — |
| 1 steady | Off | 0.246 / 0.811 | 2.251 / 5.201 | 1,361.1 | 27,939,176 | 262,385,568 |

The one-player join took 36 ticks and had up to 11 pending tasks. During 120 steady ticks, the plugin used 30.0 ms of main-thread CPU, allocated 820,032 bytes there and completed 3,923 asynchronous callbacks totaling 170.7 ms of elapsed time. The provisional one-player targets were exceeded. Pending tasks fell to zero after disconnect. The client JVM used 327.2 ms of CPU, allocated 18,004,344 bytes and received 358 HUD packets totaling 85,776 bytes across the session.
