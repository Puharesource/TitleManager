# A Titles-only Minecraft platform

Add `dev.tarkan.titlemanager:minecraft-platform` to a JVM or Kotlin Multiplatform project. It brings [Text](../../engine/text/README.md) transitively. The [example server](../../scripts/contracts/consumer/platform/src/commonMain/kotlin/TitlesDemo.kt) implements only `TitleDelivery`. It stores one current Title per connection in memory. No server, scheduler or plugin runs.

## Run the example

From the repository root with JDK 25, publish locally, then run the separate consumer build.

```sh
./gradlew syncPublicMavenRepository
./gradlew -p scripts/contracts/consumer -Prepository="$PWD/build/maven-repository" \
  -PtitleManagerCoreVersion="$(sed -n 's/^titleManagerCoreVersion=//p' gradle.properties)" \
  -PtitleManagerJvmVersion="$(sed -n 's/^titleManagerJvmVersion=//p' gradle.properties)" \
  :platform:jvmRun :platform:compileKotlinJs :platform:verifyPortableDependencies
```

The JVM example checks a styled greeting, its subtitle and expiry, a replacement, a clear, a fallback and three rejected requests. Only four shows and one clear reach the server. The dependency check allows only Platform, Text and Kotlin platform dependencies on JVM and JS compile and runtime classpaths.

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

## Integrate a server adapter

Calls run in the caller's context. A host must route work to the current owner, check the connection and Display session immediately before a send or clear, and release state on disconnect. Use a fresh connection ID for each visit. This synchronous entry point does not queue operations or guard delayed closures.

Choose each delivery mechanism independently and explain the route in the probe. For example, a Sidebar adapter can declare a separate key for custom values. Keep final comparisons of converted output in the adapter. The example exercises intended state. Verify actual delivery independently with [Reference packets](../../docs/adr/0002-verify-packet-generation-independently-of-titlemanager.md), [HUD Scenarios](../../apps/hud-simulation/SCENARIOS.md) and real server checks.
