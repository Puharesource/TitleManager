# Reactive playback

Add `dev.tarkan.titlemanager:engine-playback` to a Kotlin Multiplatform project, or `engine-playback-jvm` from Maven. Playback includes [Animation](../animation/README.md), [Placeholder](../placeholder/README.md) and [Text](../text/README.md). It starts no jobs and uses no platform scheduler.

## Drive a balance row

Give each independently updated field a `Content`. The same field can serve explicit previews and live updates. Here the host uses names as connection keys for a single session.

```kotlin
import dev.tarkan.titlemanager.engine.animation.AnimationFrame
import dev.tarkan.titlemanager.engine.placeholder.*
import dev.tarkan.titlemanager.engine.playback.*

val balances = mutableMapOf("Alice" to 10, "Bob" to 30)
val registry = Placeholders<String>().provider("coins") { name, _ -> balances[name] }
val coins = placeholder("coins").map { "Coins $it" }
val row = Content { _, values -> AnimationFrame(checkNotNull(values.display(coins)), null) }
val preview = row.frameAt(0, registry.evaluate("Alice"))

val live = Playback(registry)
live.watch("Alice", row) { println("Alice sees ${it.plainText()}") }
val bob = live.watch("Bob", row) { println("Bob sees ${it.plainText()}") }
balances["Alice"] = 20
live.changed("Alice", Request("coins")) // Only Alice sees another update
check(live.nextWakeMillis == null)
bob.close()
live.disconnect("Alice")
```

- Supply immutable, comparable inputs. Configure providers and aliases before use. Send notifications for the underlying provider's exact request, including its argument. Use a connection key whose equality and hash stay stable. Close a replaced field, and disconnect the old connection when it leaves.
- Each active recipient shares one value per provider request, including missing values. If a world determines the argument to a second request, changing that world moves the field to the new request. The last unsubscribe releases the value. Alias resolution, transformations and display use the same Evaluation as explicit previews.
- Reuse the same pure `Content` for compatible viewers. For example, prepare `val title = typewriter("Quest", 50)` once and use `Content { elapsed, _ -> title.frameAt(elapsed) }`. Synchronized fields share the latest input-independent sample. The cache keeps at most one sample per active content and start time. Each viewer keeps its own last displayed value. Never capture viewer data in shared content.
- Observers receive the initial Rich text and subsequent differences. Keep delivery-specific refreshes, clears, commands and announcements in the host. A failing field or observer closes its subscription. The remaining fields in the update still run before the first exception propagates. A failed provider refresh leaves its previous value and deadline intact. Supply missing values as null.

## Host clock and execution

Playback starts at zero. Call `advanceTo(nowMillis)` before starting a group at a new time. The next absolute deadline is `nextWakeMillis`. Recheck it after any operation, including cancellation. Null means the host can sleep until a notification. After a stall, advance once to the current time. Use explicit evaluation for backwards seeks.

For externally sampled inputs, use a positive refresh interval in milliseconds.

```kotlin
val live = Playback(registry) { _, request ->
    if (request.name == "coins") 1_000L else null
}
```

The host serializes all operations on the thread required by its providers. Playback calls providers synchronously. To use different owners, arrange reads on the appropriate owners, expose immutable snapshots from the providers and post change notifications to the playback owner. Do not reenter playback from a callback. For custom explicit lookup routing, `registry.evaluateWith` hands the host the resolved request and optional provider after alias expansion.

## JavaScript and TypeScript

Build with `./gradlew :engine:playback:jsNodeProductionLibraryDistribution`. Install `engine/playback/build/dist/js/productionLibrary` as a local package. Use the re-exported types and safe integer milliseconds. See the [packaged example](../../scripts/contracts/playback.mjs).

```ts
import { Content, Placeholders, ReactivePlayback, placeholder } from "@titlemanager/playback"

const registry = new Placeholders<string>().provider("coins", () => 10)
const live = new ReactivePlayback(registry, () => 1000)
const row = new Content((_, values) => ({
  content: values.display(placeholder("coins"))!,
  remainingMillis: null,
}))
const field = live.watch("Alice", row, text => console.log(text.plainText()))
live.advanceTo(1000)
field.close()
```

## Verification

Run the [published consumers](../../docs/contracts.md), `./gradlew :engine:playback:allTests` and, on Apple silicon with Xcode selected, `./gradlew -PverifyMacosArm64 :engine:playback:macosArm64Test`. The [balance](../../testing/hud-simulation/src/test/kotlin/BuiltInRefreshTest.kt) and [shared animation](../../testing/hud-simulation/src/test/kotlin/SharedAnimationTest.kt) Scenarios use playback as a host calling the existing Player list API with simple literals. The standalone plugin keeps its existing renderer.

### Focused JVM comparison

After publishing locally, run the [external consumer benchmark](../../scripts/contracts/consumer/playback/src/jvmMain/java/PlaybackBenchmark.java) on JDK 25.

```sh
./gradlew syncPublicMavenRepository
./gradlew -p scripts/contracts/consumer -Prepository="$PWD/build/maven-repository" \
  -PtitleManagerCoreVersion="$(sed -n 's/^titleManagerCoreVersion=//p' gradle.properties)" \
  -PtitleManagerJvmVersion="$(sed -n 's/^titleManagerJvmVersion=//p' gradle.properties)" \
  :playback:jvmRun --args=benchmark
```

Each sample compares the same final labels and number of deliveries across 100 viewers and 2,000 host steps of 50 ms. Explicit evaluation computes every field on each step. Reactive playback advances the clock even while idle. The benchmark excludes setup and initial delivery, alternates order, warms up three times and reports three samples per case. It measures calling-thread CPU and allocation only. Empty polls read unchanged values every step to stress necessary refreshes. The [full performance checks](../../docs/agents/performance.md) cover retained heap, server load and plugin comparisons separately.
