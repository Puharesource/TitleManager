# Test a Minecraft adapter

The conformance helpers require [experimental opt-in](../../docs/contracts.md#choose-an-extension-point).

Add the test library to a Kotlin JVM or Multiplatform project. Use the same version as the adapter's Minecraft libraries.

```kotlin
testImplementation("dev.tarkan.titlemanager:platform-conformance:$titleManagerVersion")
```

The library brings Minecraft Platform, Sidebar and their portable dependencies. It runs synchronously and needs no server, Bukkit classes or test framework. Import checks from `dev.tarkan.titlemanager.testing.platform`. Each check throws `IllegalStateException` on a mismatch. Let the exception reach your test runner.

## A Titles-only host

Use a fresh connection with a manually driven clock starting at zero. Pass the platform and the route text you expect in support diagnostics. Supply observations from the receiving side after conversion. For example, a host whose client stores an ActiveTitle per connection can use

```kotlin
verifyTitles(platform, player, "Native Titles") { connection, tick ->
    active[connection]?.at(tick)?.let { TitleView(it.text.plainText(), it.subtitle?.plainText()) }
}
verifyMissingSidebar(platform, player)
```

The [external example](../../scripts/contracts/consumer/conformance/src/commonMain/kotlin/Conformance.kt) implements only `TitleDelivery`. The check replaces both lines, samples just before and at expiry, explicitly repeats the Title and clears it. Normalize absent or empty subtitles to null. The missing Sidebar check issues a request without a probe first. It requires no Sidebar observer.

Run only the checks matching your host.

- Use `verifyRejectedTitles` for a recipient with unknown or unavailable support. Supply a reason fragment, such as a pending handshake. The request must be rejected even before discovery.
- Use [verifySidebar](../../scripts/contracts/consumer/conformance/src/commonMain/kotlin/Routes.kt) on a connection with full Sidebar delivery. Supply the expected custom value capability separately. The client must see either the custom value or an inline value and visible numeric score. Use a separate route fragment for each feature.
- Use [verifyQueuedTitles](../../scripts/contracts/consumer/conformance/src/commonMain/kotlin/QueuedServer.kt) to test session ownership and scheduling. Implement `QueuedTitlesHost` with the adapter's own scheduling and session operations. Keep updates pending until `flush`, which advances the clock directly and returns every actual write since the last flush, in order. Record the executing owner and target at the write. Include clears and duplicates. Report remaining resources from the host after disconnect. A retained resource report checks explicit ownership and cannot prove heap reachability.

## Verify the published artifacts

From the repository root with JDK 25 run

```sh
./gradlew syncPublicMavenRepository
./gradlew -p scripts/contracts/consumer -Prepository="$PWD/build/maven-repository" \
  -PtitleManagerCoreVersion="$(sed -n 's/^titleManagerCoreVersion=//p' gradle.properties)" \
  -PtitleManagerJvmVersion="$(sed -n 's/^titleManagerJvmVersion=//p' gradle.properties)" \
  :conformance:jvmRun :conformance:compileKotlinJs :conformance:verifyPortableDependencies
```

The external build resolves only the suite coordinate directly. It runs on JVM, compiles for JS and checks both dependency graphs. The queue example must pass without faults. Seven intentional defects must each produce the expected diagnostic. [CI](../../scripts/contracts/check.py) runs the example in a disposable build.

For [#815](https://github.com/Puharesource/TitleManager/issues/815), keep the external consumer JVM classes compiled against the chosen baseline and run `ConformanceKt` with the candidate JVM artifacts and their dependencies on the runtime classpath. Exclude baseline libraries. Check the same seven failures, then recompile the unchanged consumer against the candidate and rerun. The commands above check the current publications only. No stable baseline exists yet.

## Before shipping an adapter

The [native Bukkit adapter](../../testing/hud-simulation/src/test/kotlin/BukkitTitlesTest.kt) runs the same Title check against the timed Client. Run `./gradlew :testing:hud-simulation:test --tests '*BukkitTitlesTest'`. Also verify the actual encodings against independent [Reference packets](../../docs/adr/0002-verify-packet-generation-independently-of-titlemanager.md) with both automatic and forced adapter selection. Use [HUD Scenarios](../../testing/hud-simulation/SCENARIOS.md) to check packet counts, expiry and transitions for every supported route. Verify startup, ownership, reconnects and shutdown on the real server. Follow the [plugin performance checks](../../docs/agents/performance.md), including the CPU and memory comparisons and the 100-player Standard Paper profile for runtime changes.
