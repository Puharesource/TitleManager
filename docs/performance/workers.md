# HUD worker evaluation (#569)

## Decision

Keep one shared pool per runtime. Allow one worker when the JVM sees at most two processors and up to two otherwise. Start workers on demand and retire them after 30 seconds idle. On the 18-processor host, the cap leaves CPU headroom for Paper and other plugins. This experiment compares these limits with the previous virtual-thread policy. It does not determine the optimum pool size. We saw no reason to introduce per-player workers, split small tasks further or restore a tuning switch.

Bound the shared queue at 4,096 runnable turns. This allows more than two turns per active field for a 100-player, 16-field Sidebar burst. It is a safety bound, independent of player count. Under saturation the submitting thread performs the turn immediately without waiting for space. The caller can be the server thread, a worker submitting children or a timer. This can spend additional CPU in the current tick. The two-worker limit applies to pool threads. There is no queue of excess submissions or fallback that silently drops a live coroutine. Normal shutdown still signals rejection for coroutine cancellation.

The public API test holds workers in a render callback and submits 4,096 Actionbar replacements. While workers remain held, Alice sees a clear then “Ready”, Bob sees “Wait”, and closing the old Player list handle leaves the new one intact. Releasing workers does not replay stale requests. Another test dispatches displays for 12 players, observes at most two rendering threads and verifies they exit after reload. The update check uses interruptible I/O and is cancelled on disable. The affinity test exercises both a one-shot message and an animation file that read a player's display name.

## Timing and checks

The initial affinity change added a Bukkit handoff for each unbound variable. Seven simulation tests exposed late messages or clock values from the next tick. The follow-up at `5b09a49` captures direct contextual variables at request time for immediate messages already on the server thread. Delayed requests and contextual animation-file variables use the server handoff during playback. Pure formatting, including color-only animation files, stays on the worker. The live comparisons predate that timing correction. The final integration measurements belong to #570.

The simulation, core JVM and selected plugin tests passed after integration, including the seven original failures. The two-processor rerun also passed. With a single worker, one message can finish before the clear while the second player occupies a queue slot. The test starts its ordering check at the explicit clear.

```sh
./gradlew :apps:hud-simulation:test :apps:bukkit-plugin:test --tests HudWorkerTest --tests TitleManagerPluginApiTest --tests TitleManagerPluginLifecycleTest --tests TitleManagerPluginUpdateTest :modules:core:jvmTest --continue
JAVA_TOOL_OPTIONS=-XX:ActiveProcessorCount=2 ./gradlew :apps:bukkit-plugin:test --tests HudWorkerTest --rerun
```

## Scope

The server captures shared inputs. Player list and Sidebar jobs render immutable text and prepare updates off-thread when they can. A player can have up to 15 Sidebar rows plus the heading, two Player list fields and timed Title and Actionbar jobs. Animation changes, input updates, explicit requests and cancellations each wake a subset of those flows. The number of coroutine turns also depends on the number of fields and placeholders combined within a line. Each due frame can involve several short turns before a packet is ready. Multiple turns can finish with no packet.

The comparison keeps the per-display scheduler fixed at `44e0200`. The two earlier Standard attempts at `0e646f0` failed the animated phase for three and two players respectively. A trailing debounce could keep deferring delivery when the next frame arrived every 50 ms. Both arms include the bounded delay correction in #567. Neither includes the scheduling experiment in #568.

The candidate also sends optional startup network I/O to an interruptible I/O coroutine and resolves unbound variable lookups on Bukkit's server thread. The fixtures have update checks disabled and use bound inputs for recurring built-ins. Both arms keep the existing main-thread adapter and integration handoffs. The worker pool still runs the shaded coroutine dispatch tasks measured by the Paper probe.

## Method

The host was an Apple M5 Pro with 18 logical CPUs and 48 GiB RAM on macOS 27.2.1, running Temurin 25.0.5.1+2. The live profiles used Paper 1.21.11 build 133 with G1 and a 1–2 GiB heap. The clients ran in a separate JVM. All Paper tests were isolated and had explicit EULA consent. Perform only with the [required prerequisites and consent](../../testing/load-test/README.md).

```sh
./gradlew hudBenchmark -PbenchmarkPlayers=100 -PbenchmarkWarmups=3 -PbenchmarkSamples=3
./gradlew loadTest -PacceptMinecraftEula=true -PloadTestProfile=standard
python3 apps/load-test/compare_standard.py TARGET.json CANDIDATE.json
```

These are exploratory runs. The shared baseline ran twice with the first #568 candidate run between them. The independent worker runs followed the scheduling trials. Ordering, short sampling windows and background system activity limit attribution. This experiment does not replace the six shuffled benchmark pairs and alternating Standard pairs required for PR evidence.

## Two processors visible to Paper

The [measurement patch](workers-probe.patch) sets `-XX:ActiveProcessorCount=2` for the Paper JVM. This changes processor-based sizing across the server but does not restrict host CPU time. The client JVM was unchanged. Apply and commit the same patch separately on the baseline and candidate to reproduce `d2286b4` and `ff541f3`. Both ran the same measured Quick workloads, in baseline 1, baseline 100, candidate 100, candidate 1 order.

```sh
./gradlew loadTest -PacceptMinecraftEula=true -PloadTestPlayers=1 -PloadTestJfr=true
./gradlew loadTest -PacceptMinecraftEula=true -PloadTestPlayers=100 -PloadTestJfr=true
jfr print --events jdk.JavaMonitorEnter,jdk.ThreadPark,jdk.VirtualThreadPinned,jdk.JVMInformation --stack-depth 64 RUN.jfr
```

The patch samples the candidate's worker pool size and queue depth at tick end and counts every overflow separately. The baseline uses virtual threads without a comparable executor queue. Peaks can miss short bursts. Bukkit task counts include delayed work and exclude the worker queue. Neither kind of queue represents the number of active sessions or suspended timers.

One shared worker ran in each candidate trial. At 100 players the peak sampled steady queue was 11 turns and ended at zero. At one player the queue peaked at 12 during join and sampled zero throughout steady state. No overflow occurred. The 100-player steady Bukkit peak rose from 147 to 243. All four runs drained after disconnect.

The one-player test includes small jobs where dispatch cost matters. Steady CPU and allocation fell slightly, while both tails rose. At 100 players steady CPU and allocation fell and p99 improved, but plugin mean time and Paper disconnect p99 rose. These single pairs are inconclusive. The JVM-wide CPU and allocation values include Paper and agent overhead.

Across the four JFR recordings, no recorded monitor enter, park or virtual-thread pin with a TitleManager stack implicated worker dispatch contention. Exclude idle pool waits, dispatcher parking and coroutine timer sleeps. The 100-player runs did record 89 and 92 SQLite lock parks and 93 authentication waits apiece outside the HUD pool. JFR profile thresholds miss short waits.

The tables report TitleManager main-thread mean and p99 and Paper p99 in milliseconds per tick. CPU is process milliseconds over the phase. Allocation and post-GC retention are server MiB. Client totals cover the whole run.

### One player

The reports are `run-ivxutdvq` for `d2286b4` and `run-g79olns3` for `ff541f3`.

| Phase | Revision | Plugin mean / p99 | Paper p99 | CPU | Allocated | Retained | Bukkit pending peak | Worker peak / end |
|---|---|---:|---:|---:|---:|---:|---:|---:|
| idle | `d2286b4` | 0.000 / 0.000 | 0.773 | 265 | 1.6 | 216.7 | 0 | — |
| idle | `ff541f3` | 0.000 / 0.000 | 0.796 | 242 | 1.6 | 216.9 | 0 | 0 / 0 |
| join | `d2286b4` | 1.336 / 41.558 | 26.136 | 2932 | 383.3 | — | 5 | — |
| join | `ff541f3` | 1.119 / 33.593 | 25.445 | 2988 | 388.5 | — | 3 | 12 / 0 |
| steady | `d2286b4` | 0.205 / 0.382 | 3.532 | 957 | 25.1 | 250.6 | 4 | — |
| steady | `ff541f3` | 0.196 / 0.425 | 3.662 | 894 | 23.4 | 250.7 | 4 | 0 / 0 |
| disconnect | `d2286b4` | 0.208 / 5.651 | 27.166 | 366 | 12.3 | 248.1 | 4 | — |
| disconnect | `ff541f3` | 0.195 / 5.605 | 32.372 | 394 | 11.5 | 248.2 | 3 | 0 / 0 |

- `d2286b4` client CPU 295 ms, allocated 17.9 MiB, HUD 386 packets, 0.09 MiB.
- `ff541f3` client CPU 335 ms, allocated 17.8 MiB, HUD 385 packets, 0.09 MiB.

### 100 players

The reports are `run-raztv2vn` for `d2286b4` and `run-jv165rgi` for `ff541f3`.

| Phase | Revision | Plugin mean / p99 | Paper p99 | CPU | Allocated | Retained | Bukkit pending peak | Worker peak / end |
|---|---|---:|---:|---:|---:|---:|---:|---:|
| idle | `d2286b4` | 0.000 / 0.000 | 0.825 | 223 | 1.6 | 216.9 | 0 | — |
| idle | `ff541f3` | 0.000 / 0.000 | 0.832 | 273 | 1.6 | 216.9 | 0 | 0 / 0 |
| join | `d2286b4` | 4.962 / 86.198 | 480.672 | 13204 | 1656.6 | — | 203 | — |
| join | `ff541f3` | 4.286 / 68.925 | 469.696 | 11660 | 1575.1 | — | 215 | 9 / 5 |
| steady | `d2286b4` | 1.646 / 3.351 | 16.322 | 5407 | 1056.3 | 347.5 | 147 | — |
| steady | `ff541f3` | 1.775 / 3.097 | 13.806 | 4898 | 913.2 | 348.1 | 243 | 11 / 0 |
| disconnect | `d2286b4` | 1.585 / 34.534 | 523.122 | 2026 | 164.8 | 252.7 | 297 | — |
| disconnect | `ff541f3` | 1.434 / 28.167 | 575.252 | 1768 | 150.8 | 253.1 | 295 | 11 / 0 |

- `d2286b4` client CPU 3430 ms, allocated 1112.9 MiB, HUD 42580 packets, 9.75 MiB.
- `ff541f3` client CPU 3637 ms, allocated 1141.3 MiB, HUD 43852 packets, 9.94 MiB.

## Standard on 18 logical processors

Both pairs passed all 100 client checks and the Standard comparator with JFR off. The baseline reports were `run-qsnl5w7z` and `run-7ufo5muq`. Candidate `a47ba23` produced `run-5kwefmtf` and `run-9x0032by` respectively. The ranges use the units above. Standard used the original probes and sampled pending Bukkit tasks only.

| Phase | Revision | Plugin mean / p99 | Paper p99 | CPU | Allocated | Retained | Bukkit pending peak |
|---|---|---:|---:|---:|---:|---:|---:|
| idle | `44e0200` | 0.000 / 0.000 | 0.737–1.182 | 265–339 | 1.6 | 216.2–216.6 | 0 |
| idle | `a47ba23` | 0.000 / 0.000 | 0.440–1.530 | 171–221 | 1.6 | 216.3–216.5 | 0 |
| join | `44e0200` | 4.578–4.635 / 45.822–69.702 | 248.492–285.439 | 18004–18036 | 1462.4–1478.8 | — | 186–196 |
| join | `a47ba23` | 3.982–4.262 / 36.346–45.661 | 204.319–259.650 | 15244–16534 | 1377.0–1384.4 | — | 225–246 |
| steady | `44e0200` | 2.074–2.406 / 4.804–5.363 | 12.350–13.543 | 11329–12186 | 1066.9–1084.9 | 347.7–349.3 | 114–178 |
| steady | `a47ba23` | 1.492–1.550 / 2.867–3.338 | 10.164–11.178 | 6101–6692 | 917.3–923.9 | 347.7–348.0 | 128–151 |
| reload-static | `44e0200` | 18.927–21.039 / 101.085–120.522 | 104.478–123.162 | 1101–1156 | 45.0–53.6 | — | 580–783 |
| reload-static | `a47ba23` | 17.162–17.950 / 81.954–84.897 | 84.714–87.618 | 772–884 | 47.4–47.6 | — | 542–546 |
| static | `44e0200` | 0.000 / 0.000 | 4.071–6.359 | 1504–2816 | 77.5–87.4 | 340.3–340.6 | 0 |
| static | `a47ba23` | 0.000 / 0.000 | 3.162–6.985 | 1726–1889 | 85.7–142.1 | 340.2–346.6 | 0 |
| reload-animated | `44e0200` | 15.811–18.867 / 45.495–53.190 | 47.374–55.714 | 703–1061 | 56.2–89.5 | — | 1700 |
| reload-animated | `a47ba23` | 12.847–13.653 / 43.135–51.656 | 45.070–54.225 | 511–529 | 64.8–69.4 | — | 1700 |
| animated | `44e0200` | 6.914–7.605 / 15.269–16.296 | 20.653–21.644 | 25111–25131 | 2806.4–2819.1 | 353.4–355.1 | 115–193 |
| animated | `a47ba23` | 4.217–5.154 / 9.025–9.991 | 15.265–15.545 | 6834–8231 | 2098.5–2155.5 | 352.3–359.3 | 276–309 |
| disconnect | `44e0200` | 1.541–2.068 / 24.369–42.134 | 375.278–482.974 | 2357–2723 | 95.8–111.7 | 297.7–298.0 | 1593–1647 |
| disconnect | `a47ba23` | 1.001–1.023 / 23.587–24.778 | 351.156–378.564 | 1301–1588 | 57.7–64.5 | 297.2–297.8 | 1550–1560 |

- `44e0200` client CPU 5717–5821 ms, allocated 6525.7–6596.0 MiB, HUD 294637–297395 packets, 50.95–51.09 MiB.
- `a47ba23` client CPU 5929–5931 ms, allocated 6485.7–6736.4 MiB, HUD 292853–304796 packets, 50.12–52.28 MiB.

Both pairs show lower recurring main-thread mean and p99, Paper p99, CPU and allocation for the shipped defaults and heavy animation. Steady CPU fell 41–50% and animated CPU 67–73%. The main-thread targets remain out of reach. Whole-server heap after steady state was similar. GC pauses totaled 18.2–18.8 ms versus 14.3–15.0 ms in steady state and 13.7–15.1 ms versus 11.0–11.9 ms during heavy animation.

Both candidates still completed roughly 1.3 million async callbacks during the animated phase. A portion of the savings may come from reduced per-thread bookkeeping in the probe. Delivery continued with 114,977 and 115,773 animated packets versus 114,480 and 112,336. Static and idle windows had zero plugin callbacks and static delivered zero packets. The second static window had higher whole-server allocation despite zero plugin callbacks.

Animated pending Bukkit peaks increased, and 40 and 78 tasks were still pending at the end of that active phase. Both candidates ended disconnect with zero. The scheduling change in [#568](scheduling.md) addresses the volume of Bukkit submissions separately. World-change Paper p99 rose from 201 to 242 ms in pair one and fell from 254 to 164 ms in pair two. The short burst measurements and small client CPU increase remain inconclusive.

## Simulation

The simulator replaces the dispatcher, so this measures workload and memory consistency. Values are per-JVM medians over three 60-tick samples after three warmups. CPU is milliseconds, allocation and retained heap are MiB.

| Revision | Workload | Main CPU | Total CPU | Allocated | Retained |
|---|---|---:|---:|---:|---:|
| `44e0200` | idle | 0.068–0.070 | 0.106–0.152 | 0.012 | 0.003–0.004 |
| `44e0200` | static | 0.228–0.240 | 0.286–0.300 | 0.287 | 1.444–1.445 |
| `44e0200` | default | 108.591–122.464 | 180.694–215.432 | 341.905–342.338 | 20.645–20.671 |
| `44e0200` | heavy | 136.575–164.450 | 296.126–376.334 | 427.857–428.956 | 70.196–70.274 |
| `44e0200` | placeholders | 3.377–3.580 | 8.865–9.039 | 10.149–10.175 | 6.764 |
| `a47ba23` | idle | 0.051–0.061 | 0.107–0.119 | 0.012 | 0.003–0.004 |
| `a47ba23` | static | 0.236–0.243 | 0.291–0.299 | 0.287 | 1.444 |
| `a47ba23` | default | 115.190–127.336 | 203.162–226.876 | 341.644–342.265 | 20.645–20.652 |
| `a47ba23` | heavy | 157.411–167.601 | 350.368–383.786 | 429.108–430.512 | 70.237–70.280 |
| `a47ba23` | placeholders | 3.660–3.822 | 9.354–10.034 | 10.139–10.189 | 6.764 |
| `5b09a49` | idle | 0.077 | 0.176 | 0.012 | 0.004 |
| `5b09a49` | static | 0.152 | 0.211 | 0.108 | 0.735 |
| `5b09a49` | default | 81.690 | 156.675 | 311.636 | 8.204 |
| `5b09a49` | heavy | 61.423 | 224.745 | 294.787 | 8.388 |
| `5b09a49` | placeholders | 3.483 | 9.341 | 9.400 | 4.937 |

The baseline and isolated worker candidate both exceed the calibrated heavy and placeholder retention limits. After merging #568 at `d03eff5` and correcting timing, one combined run at `5b09a49` was within all nine absolute limits. Heavy retention was 8,795,016 bytes against 50,261,860 and placeholder retention 5,176,712 against 5,753,902. No limit changed. CPU varied between runs. The final repeated comparison belongs to #570.
