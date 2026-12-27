# Plugin performance

Apply these requirements to changes that can affect the running plugin, including shared code, dependencies and shipped defaults. Documentation and other changes that cannot affect the plugin are exempt from runtime benchmarks and load tests. Explain the exemption in the PR's Evidence section.

## Before implementation

Identify how often the work runs and how its cost scales with players, worlds and configured content. Check which inputs can trigger updates, which calculations can be shared, which thread each operation requires, what gets allocated and which packets can be sent. Decide how to test those costs before writing the feature.

Follow [the HUD work and threading priorities](../adr/0007-avoid-unnecessary-hud-work-before-adding-parallelism.md). After initial delivery, unchanged static HUD content must cause no recurring rendering, allocations, scheduled wake-ups, placeholder lookups or packets. Test necessary refreshes separately.

For animation changes, simulate a stall that spans multiple frames. Verify that playback resumes at the current frame on the original timeline without replaying obsolete frames. Check that commands, announcements, explicit API requests and required client state transitions survive the stall.

For delivery changes, check [redundant packet suppression within a display session](../adr/0009-suppress-redundant-packets-within-a-display-session.md). Include version-specific conversions, replacement sessions and the effect of time on client state.

Bound caches and define invalidation or eviction. Share immutable data where possible. Test that repeated disconnects release player references after cleanup and that reloads do not accumulate jobs, threads or cache entries. Retained memory should scale with active content.

## Before opening a PR

Run `./gradlew check` for every PR. Add or extend performance coverage for each new runtime feature, or justify the specific coverage gap in Evidence. Use [Scenarios](../../testing/hud-simulation/SCENARIOS.md) to assert exact work and packet counts alongside timed Client state. [Simulated time and suite duration](../adr/0008-measure-plugin-performance-separately-from-simulated-time.md) cannot establish live tick cost.

**For every runtime PR, including drafts**, run both comparisons below before opening the PR. A coverage exemption waives neither benchmarks nor Standard. If any required check fails or is unavailable, stop and report the command, failure or missing prerequisite and which evidence is missing. Leave the PR unopened until the check passes.

Use clean target and candidate checkouts on the same quiet machine. Record both commits with `git rev-parse HEAD`. Match hardware, JVM, server build, configuration, workload and profiler settings across revisions. Run the comparisons sequentially and record the order.

### Compare CPU and memory

Run the [HUD benchmark](../../testing/hud-simulation/BENCHMARKS.md#pull-request-checks) from each checkout. Run six times per revision in shuffled order to match CI. Use one fresh, shared directory outside both checkouts for the reports.

```sh
./gradlew hudBenchmark -PbenchmarkPlayers=100 -PbenchmarkWarmups=3 -PbenchmarkSamples=3
```

After **each** run, copy `testing/hud-simulation/build/reports/hud-benchmark.json` into that directory as `target-1.json` through `target-6.json` or `candidate-1.json` through `candidate-6.json`. Targets before the [module move](../pre-release-migration.md) write the same file under `apps/hud-simulation/build/reports/`. From the candidate checkout, supply the directory to the comparator.

```sh
python3 .github/scripts/compare-hud.py /path/to/reports .github/hud-limits.json --require-shipped
```

### Compare live ticks

Follow the [Paper prerequisites and one-time EULA setup](../../testing/load-test/README.md). Run [Standard](../../testing/load-test/STANDARD.md) explicitly in both checkouts only if you accept the [Minecraft EULA](https://aka.ms/MinecraftEULA). Quick with a custom player count skips required workloads.

```sh
./gradlew loadTest -PloadTestProfile=standard
```

Alternate revisions across repeated pairs. From the candidate checkout, compare the printed `run-*.json` paths for each pair, target first. Preserve the reports and accompanying logs. A single pair is inconclusive.

```sh
python3 testing/load-test/compare_standard.py /path/to/target.json /path/to/candidate.json
```

### PR Evidence

Use the existing **Before** and **After** entries in [Evidence](../../.agents/skills/pr/SKILL.md#evidence). Give the exact commands and check outcomes. For runtime changes, record revisions, environment, settings and repetitions. Include both comparison tables and the affected Scenario counts. Separate TitleManager time from Paper tick health and client costs, and bursts from steady state. Explain uncertainty, exemptions and any accepted regression, including its benefit. Never automatically relax a budget.

**Runtime example.** Suppose a Player list change reuses a static header while the footer animates. In a Scenario with ten footer changes, show the header render count before and after, verify all ten updates arrived on time and check each player's name. Run both comparisons above. If CPU falls but retained heap rises, report both and explain how the extra state is bounded.

**Reading a Standard comparison.** This control pair used unchanged plugin code on an Apple M5 Pro, macOS 27.2.1, Temurin 25.0.5.1+2 and Paper 1.21.11 build 133. All 100 clients passed the HUD checks. The change in tick time is inconclusive.

| Shipped defaults, steady state | TitleManager mean / p99 ms per tick | Paper p99 ms per tick |
| --- | ---: | ---: |
| Before (`d54d077`) | 2.093 / 3.603 | 11.560 |
| After (`fa60c59`) | 1.974 / 3.191 | 10.169 |

**Documentation-only example.** “Before, the README omitted the Standard command. After, it links to the verified invocation. Only Markdown changed, so the plugin, its dependencies and shipped defaults are unchanged. CPU and memory benchmarks and Paper are exempt.” Include the actual `./gradlew check` result. For any other non-runtime change, identify why the changed code cannot reach the plugin.

## Implementation order

1. Count renders, placeholder lookups, conversions, scheduled work, packets and bytes in reproducible scenarios. Add CPU and memory benchmarks. Verify that CI detects an intentional regression.
2. Build the isolated Aspire Java AppHost, Paper server and automated client runner. Verify that the standard profile exercises all intended displays and reports server costs separately from client costs.
3. Use the [original measurements and calibrated limits](../performance/README.md) to compare later work. Repeat measurements to quantify noise before enforcing any additional absolute limit.
4. Optimize packet delivery and retire both [obsolete settings](../adr/0009-suppress-redundant-packets-within-a-display-session.md#configuration-upgrades). Test fresh defaults, 2.x migration, existing files with either or both keys, reloads without repeated warnings and rejection of unrelated unknown keys.
5. Share rendering and refresh placeholders according to their dependencies. Test that an external placeholder updates even on an otherwise static Sidebar row and that players never see each other's values.
6. Compare centralized scheduling and bounded parallelism with the existing flows. Adopt measured improvements that preserve timing, session ownership and thread safety.
7. Compare each change with its predecessor and the combined result with the original baseline. Report measured changes alongside the timed HUD checks.

## Evaluate measurements

Evaluate main-thread time, total CPU, allocation and retained memory independently. Flag statistically reliable regressions over 5% and block those over 10%. Block deterministic budget violations and breaches of calibrated absolute limits. Report inconclusive results separately. When the expected cost is zero, check absolute work counts instead of percentages.

These are **provisional** targets for TitleManager's main-thread time per server tick under the default configuration in steady state. Calibrate them on representative hardware before using them to block changes. Report bursts and reloads separately.

| Online players | Mean | 99th percentile |
|---:|---:|---:|
| 0 | Near zero | Near zero |
| 1 | ≤ 0.02 ms | ≤ 0.1 ms |
| 10 | ≤ 0.05 ms | ≤ 0.25 ms |
| 100 | ≤ 0.5 ms | ≤ 1 ms |
| 500 | ≤ 2.5 ms | ≤ 5 ms |
| 1,000 | ≤ 5 ms | ≤ 10 ms |

## Real-server profiles

Run these explicitly on an isolated Paper server with automated clients. Measure the server separately from the load generator. Keep real-server tests outside routine CI and release jobs.

| Profile | Players | When to run |
|---|---:|---|
| Quick | 10 | On demand for a smoke test |
| Standard | 100 | Before opening any runtime PR |
| Stress | 500–1,000 | On request to evaluate scaling |
| Soak | Sustained load | On request to check long-term stability |

The [Standard profile](../../testing/load-test/STANDARD.md) covers shipped defaults, static and heavily animated displays, placeholders, broadcasts, bursts of joins and disconnects, world changes and reloads. Verify that clients receive the intended HUD throughout each workload.
