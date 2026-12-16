# Plugin performance

Apply these requirements to changes that can affect the running plugin, including shared code, dependencies and shipped defaults. Documentation and other changes that cannot affect the plugin are exempt from runtime benchmarks and load tests. Explain the exemption in the PR's Evidence section.

## Before implementation

Identify how often the work runs and how its cost scales with players, worlds and configured content. Check which inputs can trigger updates, which calculations can be shared, which operations require the main thread, what gets allocated and which packets can be sent. Decide how to test those costs before writing the feature.

Follow [the HUD work and threading priorities](../adr/0005-avoid-unnecessary-hud-work-before-adding-parallelism.md). After initial delivery, unchanged static HUD content must cause no recurring rendering, allocations, scheduled wake-ups, placeholder lookups or packets. Test necessary refreshes separately.

For animation changes, simulate a stall that spans multiple frames. Verify that playback resumes at the current frame on the original timeline without replaying obsolete frames. Check that commands, announcements, explicit API requests and required client state transitions survive the stall.

For delivery changes, check [redundant packet suppression within a display session](../adr/0007-suppress-redundant-packets-within-a-display-session.md). Include version-specific conversions, replacement sessions and the effect of time on client state.

Bound caches and define invalidation or eviction. Share immutable data where possible. Test that repeated disconnects release player references after cleanup and that reloads do not accumulate jobs, threads or cache entries. Retained memory should scale with active content.

## Before opening a PR

1. Run deterministic checks on every PR. Assert exact work and packet counts alongside timed client state. Add or extend performance coverage for each new runtime feature. Document any justified coverage exemption.
2. For runtime changes, run the relevant CPU and memory benchmarks and explicitly run the standard real-server profile, even for draft PRs. Compare the target branch and candidate on the same machine under matching conditions. Record both revisions, hardware, JVM, server build, configuration and workload.
3. Stop and report failed or unavailable required checks before opening the PR. A coverage exemption does not waive the standard profile for a runtime change.
4. Include before-and-after measurements, check outcomes and any exemptions in the PR's Evidence section. Explain any accepted regression. Never automatically relax a budget.

Run [the HUD benchmark](../../apps/hud-simulation/BENCHMARKS.md) with `./gradlew hudBenchmark`. Report any unavailable real-server launcher as a verification gap. Simulated time and Gradle suite duration cannot establish live tick cost. See [the testing decision](../adr/0006-measure-plugin-performance-separately-from-simulated-time.md).

## Implementation order

1. Count renders, placeholder lookups, conversions, scheduled work, packets and bytes in reproducible scenarios. Add CPU and memory benchmarks. Verify that CI detects an intentional regression.
2. Build the isolated Aspire Java AppHost, Paper server and automated client runner. Verify that the standard profile exercises all intended displays and reports server costs separately from client costs.
3. Capture the unoptimized baseline and repeat it to quantify measurement noise. Calibrate absolute limits before enforcing them.
4. Optimize packet delivery and retire both [obsolete settings](../adr/0007-suppress-redundant-packets-within-a-display-session.md#configuration-upgrades). Test fresh defaults, 2.x migration, existing files with either or both keys, reloads without repeated warnings and rejection of unrelated unknown keys.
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

The [Standard profile](../../apps/load-test/STANDARD.md) covers shipped defaults, static and heavily animated displays, placeholders, broadcasts, bursts of joins and disconnects, world changes and reloads. Verify that clients receive the intended HUD throughout each workload.
