# Measure plugin performance separately from simulated time

The [simulated server](0001-share-a-simulated-server-between-packet-tests-and-the-viewer.md) advances a controllable clock, so a scenario can meet every delivery deadline in simulated time while consuming too much CPU on a real server. Require deterministic work and packet checks on every pull request, CPU and memory benchmarks for runtime changes, and a separate, explicitly invoked Minecraft server load test to measure the effect on server ticks.

## Consequences

Every new runtime feature needs performance coverage or an explicit justification for an exemption. Deterministic budget violations and statistically reliable regressions above the [blocking thresholds](../agents/performance.md#evaluate-measurements) block merging. Agents must run the standard load profile before opening a runtime pull request, including a draft.

Use 100 online players as the primary workload. Measure idle cost with no players, fixed overhead with one, smaller and larger servers with 10 and 500, and stress behavior with 1,000. Exercise bursts of joins and disconnects, world changes and configuration reloads separately from steady operation.

Use Aspire only for the real-server environment. Expose test profiles through Gradle and keep the regular build, benchmarks and production plugin independent of Aspire. Run Paper and the automated clients in separate processes so their CPU and memory measurements can be distinguished.

Write the AppHost in Java to use the project's existing JDK. Aspire 17's [Java AppHost support](https://github.com/microsoft/aspire/blob/v17.0.2/src/Aspire.Hosting.CodeGeneration.Java/README.md) is experimental. Enable `features.experimentalPolyglotJava` only in the load test project. If Java support prevents reliable orchestration, use a TypeScript AppHost while keeping the same Gradle entry points.

Use lightweight measurements for plugin work, including main-thread time, pending work, packet counts and bytes. Use Java Flight Recorder on demand to investigate CPU, allocations, garbage collection and contention. Measure profiling overhead separately and leave detailed profiling off by default in production.
