# A Titles-only Minecraft platform

Implementing a host requires [experimental opt-in](../../docs/contracts.md#choose-an-extension-point). The portable Title and support result types remain stable.

Add `dev.tarkan.titlemanager:minecraft-platform` to a JVM or Kotlin Multiplatform project. It brings [Text](../../engine/text/README.md) transitively. The [example server](../../scripts/contracts/consumer/platform/src/commonMain/kotlin/TitlesDemo.kt) implements only `TitleDelivery`. It stores one current Title per connection in memory. A separate queue example uses a manually driven scheduler. Neither example starts a server or plugin.

## Run the example

From the repository root with JDK 25, publish locally, then run the separate consumer build.

```sh
./gradlew syncPublicMavenRepository
./gradlew -p scripts/contracts/consumer -Prepository="$PWD/build/maven-repository" \
  -PtitleManagerCoreVersion="$(sed -n 's/^titleManagerCoreVersion=//p' gradle.properties)" \
  -PtitleManagerJvmVersion="$(sed -n 's/^titleManagerJvmVersion=//p' gradle.properties)" \
  :platform:jvmRun :platform:compileKotlinJs :platform:verifyPortableDependencies
```

The JVM example checks a styled greeting, its subtitle and expiry, a replacement, a clear, a fallback and three rejected requests. Only four shows and one clear reach the first server. In the queue example only the replacement reaches the second server. The dependency check allows only Platform, Text, the opt-in annotations and Kotlin platform dependencies on JVM and JS compile and runtime classpaths.

## Build a host

Register the implementations your host provides. Use the same typed key instance for registration, discovery and requests. Each build snapshots its registrations. Java callers can use `MinecraftPlatform.builder()` and `platform.getTitles()`.

```kotlin
val platform = MinecraftPlatform.builder()
    .provide(Capabilities.titles, delivery)
    .build()

val player = PlayerConnection("alex", "first")
val support = platform.support(Capabilities.titles, player)
val result = platform.titles.show(player, Title(richText("Welcome")), 30)
platform.titles.clear(player)
```

- Omit the player when asking about the whole platform. A provider can supply a `SupportProbe` as the third argument to `provide`. It receives null for a platform query and a connection for an individual query. Without a probe the provider declares full support.
- Requests check the current evidence even if the caller skipped discovery. Full and degraded requests run synchronously. A degraded adapter supplies the fallback it describes in `Support.reason`. Unknown and unavailable requests return the reason without calling the adapter. Missing providers are unavailable.
- `TitleDelivery.show` replaces **both** lines. A null subtitle removes a previous subtitle. Use `ActiveTitle.at(tick)` and `opacityAt(tick)` on the same clock as the supplied start tick. Expiry is exclusive. Sampling any tick takes constant work, starts no timer and causes no delivery. An explicit repeat starts a fresh presentation.
- Other independent keys cover player names, permissions, player commands, scheduling and disconnect events. Close a scheduled task to cancel it and an event registration to unsubscribe. See the [common tests](src/commonTest/kotlin/dev/tarkan/titlemanager/minecraft/platform/CapabilityTest.kt) for combinations. A new library can publish its own `Capability<T>` and use `platform.request` without changing existing providers. The example uses a Sidebar clear to demonstrate rejection.

## Actionbar timing

A host can use `dev.tarkan.titlemanager.minecraft.hud.actionbar.ActionbarTimeline` without registering a transport. Use elapsed milliseconds from the first due frame. The [installed Bukkit Actionbars service](../../platforms/bukkit/api/README.md) shares these timing rules.

- Call `nativeFrame` for a new native frame, including a frame due while suspended. `nativeRemaining` measures time until the foreground ends.
- Call `delivered` only after a successful write. `visible` tracks the client's three seconds of visibility. Resuming a suspended native message updates visibility while preserving the original foreground deadline.
- While a persistent or timed display is active, send the current frame when it changes or `refreshDue` returns true. A stall needs just one current frame. The host checks suspension and timed expiry before sending.

## Queue work for a player

Direct platform calls run in the caller's context. To cross execution contexts, give each connection a single `PlayerQueue` shared by all display owners in the runtime. Keep `playerId` stable across visits and supply a fresh `connectionId` per visit. Both are opaque strings. The adapter owns the mapping to native players.

```kotlin
val queue = PlayerQueue(player, scheduler, 64)
val warning = queue.replace(Capabilities.titles)
val result = warning.submit { current ->
    platform.titles.show(current, Title(richText("Combat")), 42)
}
check(result == Submission.ACCEPTED)

// A newer Title makes a late expiry harmless.
val expiry = warning.end { current -> platform.titles.clear(current) }
check(expiry != Submission.FULL)
```

- Use `queue.submit` for explicit requests, commands and Announcements. They run in submission order even across changes of Display session. Use `replace` for a single display slot, keyed by its shared capability instance. Use the resulting session for delayed updates, expiry and closures. Replacing it removes its pending work, including any queued clear.
- Use `session.submit` for each required transition or refresh. Use `session.frame` for disposable animation samples and read the original Timeline at delivery. Each new sample replaces the pending sample for the session. Use `session.end` for a final transition. Use `session.close()` to discard work without writing to the client.
- Check every submission. `ACCEPTED` means queued or run inline. `STALE` means the session or connection has ended. `FULL` leaves the request with its caller. Pause that producer and retry after space becomes available, or report rejection to the caller. A full queue leaves an attempted end retryable. The example uses 64 as a host choice. Capacity covers pending operations across all slots. A burst needs one scheduler callback, and each turn handles at most the initial pending count. Idle queues schedule nothing.
- On disconnect, remove the queue by exact connection and call `queue.close()`. Clear the native mapping and per-connection caches. Closure cancels pending work, invalidates late callbacks and leaves the borrowed scheduler open. A scheduling failure retires the queue and propagates to the host.

## Scope work to an integration

Create one `DisplayOwner` per integration. Transfer each session, scheduled cancellation handle and event registration with `owner.own(resource)`. Save the returned handle and close it when the resource finishes, including on disconnect. This removes the resource from the owner. Keep the shared connection queue and scheduler with the host.

On integration shutdown call `owner.close()` on the execution thread required by the resources. Cleanup runs once in reverse registration order and tries every resource even if one fails. A late transfer closes the supplied resource immediately and throws. The [example](../../scripts/contracts/consumer/platform/src/commonMain/kotlin/TitlesDemo.kt) retires a quest and its timer while a combat warning still uses the shared queue.

## Integrate a server adapter

A host can register each execution capability independently. Use `Capabilities.scheduling` for player work and pass a null player for global work. Use `Capabilities.worldExecution` for a host world ID and `Capabilities.backgroundExecution` for work on immutable data. Close the returned handle to cancel a task.

- [**Bukkit Titles**](../../platforms/bukkit/titles/README.md). Accept the native player at the entry point. Resolve the exact queued connection again when running on its current owner, including after a region move. Keep ownership for the duration of the callback. Reject offline or mismatched connections. Finish probes, conversion and writes synchronously inside the session operation. A second unguarded handoff loses the ownership check.
- **Sidebar**. Share one slot key across providers. Capture the session before background preparation. Submit the result through that same session, so a change of owner invalidates the prepared update. Keep mandatory row removals in ordered updates. Keep the queue alive for other displays when replacing a Sidebar.
- **Conformance**. Run the [published suite](../../testing/platform-conformance/README.md) against your own adapter. The [in-memory host](src/commonTest/kotlin/dev/tarkan/titlemanager/minecraft/platform/RoutingTest.kt) rejects access from the wrong region, moves players before delivery and runs a late callback after reconnect. The [JVM tests](src/jvmTest/kotlin/dev/tarkan/titlemanager/minecraft/platform/ConcurrentRoutingTest.kt) exercise independent threads, concurrent producers and cleanup. The [stall Scenario](../../testing/hud-simulation/src/test/kotlin/PlayerQueueScenarioTest.kt) feeds a queue into the existing Bukkit API and checks client timing, work, packets and bytes.

Choose each delivery mechanism independently and explain the route in the probe. For example, a Sidebar adapter can declare a separate key for custom values. Keep final comparisons of converted output in the adapter. The example exercises intended state. Verify actual delivery independently with [Reference packets](../../docs/adr/0002-verify-packet-generation-independently-of-titlemanager.md), [HUD Scenarios](../../testing/hud-simulation/SCENARIOS.md) and real server checks.
