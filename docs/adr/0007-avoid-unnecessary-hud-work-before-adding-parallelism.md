# Avoid unnecessary HUD work before adding parallelism

Suppressing redundant packets still leaves the server paying for every update it prepares. Once delivered, static HUD content should require no recurring work until a relevant input changes. For dynamic content, share calculations across players when the inputs and timing agree, and recompute only what can change.

## Consequences

Preserve correctness and compatibility first, including the timing of client state changes. A repeated Actionbar can restart its fade. Preserve that refresh even when the bytes match the previous packet.

Prioritize main-thread time and tick spikes, then total CPU, allocation and garbage collection pressure, then retained memory and network traffic. Measure each so that moving work off the main thread cannot hide a regression elsewhere.

Use bounded, shared workers for thread-safe work when measurements show a benefit. Adapt parallelism to available CPU and workload, keep thread-confined operations on their required thread, and bound pending work so a slow server cannot accumulate an ever-growing backlog.

Retire `threadPoolSize` because it does not control the current virtual-thread executor. Introduce a manual limit only if benchmarks demonstrate a need. Follow the [upgrade rules for retired settings](0009-suppress-redundant-packets-within-a-display-session.md#configuration-upgrades).

When rendering falls behind, skip obsolete intermediate animation frames and compute the current frame on the original timeline. Replaying a backlog prolongs the slowdown. Preserve commands, announcements, explicit API requests and required client state transitions, including clears and refreshes.

Share static text within a configuration and animation frames across players on the same timeline. Keep player-specific inputs and independent start times separate. Scope placeholders by their dependencies, thread requirements and freshness. Prefer explicit change signals for built-ins and integration-specific rules for known providers. For unknown providers, use a configurable refresh interval, respect server thread requirements and share lookups only when their semantics allow it. Expose expensive lookups in diagnostics.

Refresh names when they change and online counts on joins and disconnects. Refresh clocks when their displayed value changes and animations at the next required frame. Refresh Vault balances and unknown PlaceholderAPI values every second by default, with per-placeholder overrides. External placeholders must refresh even if the surrounding text never animates.

Benchmark a centralized scheduler against the existing per-display and per-row flows before replacing them. Compare equivalent workloads and verify delivery timing, especially when updates share a deadline or a player leaves while work is pending.
