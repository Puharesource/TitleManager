# TitleManager Animation

Use the [complete engine](../README.md) or add `dev.tarkan.titlemanager:engine-animation` to a JVM or Kotlin Multiplatform project for Animation and [Text](../text/README.md) alone. Your game owns the display and supplies the time. Evaluating a frame starts no jobs and sends no messages.

## Run the standalone game

The [quest panel](../../scripts/contracts/consumer/animation/src/commonMain/kotlin/QuestPanel.kt) draws a ruby at the top right of a console. Its fallback takes six characters, but the icon appears in a single step. Run from the repository root with JDK 25.

```sh
./gradlew syncPublicMavenRepository
./gradlew -p scripts/contracts/consumer -Prepository="$PWD/build/maven-repository" \
  -PtitleManagerCoreVersion="$(sed -n 's/^titleManagerCoreVersion=//p' gradle.properties)" \
  -PtitleManagerJvmVersion="$(sed -n 's/^titleManagerJvmVersion=//p' gradle.properties)" \
  :animation:jvmRun :animation:verifyPortableDependencies
```

The example checks the displayed rows, including a seek after a stall. The dependency check inspects JVM and JS compile and runtime graphs. Only Animation, Text and Kotlin platform dependencies are allowed.

See [the three-target example](../../docs/contracts.md#compare-playback-on-macos-arm64-jvm-and-chromium) to compare Kotlin/Native, JVM and typed browser playback.

## Drive playback

```kotlin
val quest = typewriter("Castle", stepMillis = 50)
val first = quest.startAt(1000)
val second = quest.prepare().startAt(1100)
val current = first.frameAt(1247) // Cast, 3 ms until the next change
first.close()
val other = second.frameAt(1247) // Ca, also 3 ms until the next change
second.close()
```

Java callers use `Animations.typewriter("Castle", 50)`. Pass a literal string or structured `RichText`. The built-in typewriter starts empty, reveals one grapheme or Inline element per positive step and holds the completed content. Each request can seek in either direction.

- `AnimationDefinition.frameAt` and `PreparedAnimation.frameAt` take elapsed milliseconds from zero. The first call to `prepare`, `frameAt` or `startAt` compiles the Definition once. Call `prepare` before a time-critical update to do this work up front.
- `AnimationInstance.frameAt` takes host time on the same clock as `startAt`. Use nonnegative whole milliseconds and seek at or after the start. Serialize access to each Instance. Closing twice is safe. Evaluation after close throws.
- `remainingMillis` gives the delay from this sample to the next change. Null means the host can stop scheduling updates. After a stall, sample once at the current time. Handle commands and other required events separately. Keep game ticks and their conversions in the host.

## Animate a label

The four factories in `dev.tarkan.titlemanager.engine.animation` return reusable Definitions. Java calls the same functions on `Animations`. TypeScript exports them from `@titlemanager/engine` and `@titlemanager/animation`.

```kotlin
val label = RichText("Gate")
val blue = RichStyle().withColor("#0044ff")
val gold = RichStyle().withColor("#ffcc00")
val scroll = marquee(label, 50, 3)
val light = shine(label, 50, blue, gold)
val wave = gradient(label, 50, arrayOf("#0044ff", "#ffcc00", "#884400"))
check(scroll.frameAt(173).content.plainText() == "eGa")
check(light.frameAt(173).remainingMillis == 27L)
check(wave.frameAt(50).content.runs().first().style.color == "#ffcc00")
```

- `marquee` scrolls left forever. The width counts whole graphemes and Inline elements. A window wider than the content wraps.
- `shine` starts with the base style, moves a three-unit highlight across the label once and holds the base style. A short label stays highlighted until the trailing edge reaches it.
- `gradient` wraps a nonempty palette over the label and rotates it one position per step. Supply application colour names or sample [a Gradient](../color/README.md) first. The Definition snapshots those colours. Both colour effects preserve explicit styles on the content.

Preparation splits the label once per Definition. Each sample constructs just the requested window or styled frame. A constant window or palette needs no scheduled updates. The [staged replay](../../scripts/contracts/consumer/presentation/src/commonMain/kotlin/Replay.kt) exercises independent clocks for all four effects.

## Build another effect

An `AnimationCompiler` returns a `PreparedAnimation`. Capture only immutable, shareable inputs. Compute the current frame directly from the supplied elapsed time, without relying on visits to previous frames.

```kotlin
fun delayed(content: RichText) = AnimationDefinition {
    val hidden = RichText()
    val shown = AnimationFrame(content, null)
    PreparedAnimation { elapsed ->
        if (elapsed < 500) AnimationFrame(hidden, 500 - elapsed) else shown
    }
}
```

A typewriter prepares one list of graphemes per Definition and shares it between Instances. It copies references for the requested prefix only. The complete frame is reused. The [common tests](src/commonTest/kotlin/dev/tarkan/titlemanager/engine/animation/AnimationTest.kt) check that two runs prepare once and only requested times reach the effect. There is no global cache.

## Register and test extensions

Run the standalone game above to exercise both the [Kotlin effect and renderer](../../scripts/contracts/consumer/animation/src/commonMain/kotlin/Effects.kt) and the [Java effect](../../scripts/contracts/consumer/animation/src/jvmMain/java/JavaEffect.java) against the published Animation coordinate. Each engine has its own registrations. Acquire one owner per integration, configuration or other lifetime.

```kotlin
val clock = ManualAnimationScheduler()
val engine = AnimationEngine(clock)
val quest = engine.owner()
quest.effect("quest:delay", AnimationEffect { content, step ->
    AnimationDefinition {
        val hidden = RichText()
        val shown = AnimationFrame(content, null)
        PreparedAnimation { elapsed ->
            if (elapsed < step) AnimationFrame(hidden, step - elapsed) else shown
        }
    }
}, "delay")

val rows = mutableListOf<String>()
engine.play("delay", RichText("Go"), 50, 0) { rows.add(it.plainText()) }
clock.advanceTo(80)
check(rows == listOf("", "Go"))
check(clock.pendingCount == 0)
quest.close()
check(engine.effect("quest:delay") == null)
engine.close()
```

- Implement only `AnimationEffect.create`. Receive structured content and a positive step in milliseconds. Prepare reusable immutable data in the returned Definition. Use `engine.define` without a scheduler for direct sampling. A caller holding a Definition or Instance owns its lifetime, even after removing the registration.
- Register a qualified `namespace:name` and optional explicit short aliases. Each part allows ASCII letters, digits, dot, underscore and hyphen. Lookup ignores case. A conflicting identifier or alias rejects the entire registration. The built-in registers `titlemanager:typewriter` with the alias `typewriter` via the same operation. Adding `quest:typewriter` leaves both names intact.
- Share one `ExtensionPoint<T>` object per additional provider category. Use `quest.register(point, "quest:panel", renderer)` and `engine.find(point, "quest:panel")`. Another category can use that same identifier. For example, a configuration host can supply a typed key for settings validators and register one alongside an effect on the same owner. Lookup returns null for a missing provider. The host chooses how to report missing providers and preserve their settings.
- Keep parsing in the application. For Minecraft, choose [the grammar](../../docs/adr/0019-scope-extensions-to-an-engine.md) before lookup. For example, the qualified spelling `${quest::delay:Go}` yields `quest:delay` with argument `Go`. Pass the parsed identifier to the engine. Resolve the argument into Rich text using the effect's conventions. An adapter with its own argument grammar can register a parser with another typed key. Keep tick conversion and inherited file timings in that adapter.
- The [manual scheduler](src/commonMain/kotlin/dev/tarkan/titlemanager/engine/animation/AnimationScheduler.kt) drives deterministic previews and tests. A live host implements `AnimationScheduler.schedule` by queuing one future callback at an absolute deadline. Return a handle that cancels only that callback. Supply current host time at startup and on each wake. Serialize all access on the host's chosen thread. Skip missed frames and keep required events separate.
- `play` returns a cancellation handle. Closing the effect owner removes all its names and cancels its scheduled runs. Closing the engine also cancels built-in runs and releases its scheduler reference. The host retains the scheduler. Repeated close is safe. A failed sink ends that run and propagates the failure. The [common tests](src/commonTest/kotlin/dev/tarkan/titlemanager/engine/animation/AnimationEngineTest.kt) cover late wakes, zero work after completion, cancellation failures and shared scheduling.

## JavaScript and TypeScript

Build with `./gradlew :engine:animation:jsNodeProductionLibraryDistribution` and install `engine/animation/build/dist/js/productionLibrary` as a local package. Use safe integer milliseconds. The ES module also exports Text, including `InlineIcon` for custom graphics.

```ts
import { richText, typewriter } from "@titlemanager/animation"

const run = typewriter(richText("Castle"), 50).prepare().startAt(1000)
console.log(run.frameAt(1247).content.plainText())
run.close()
```

Use `new AnimationEngine()` for explicit sampling in a browser. The [TypeScript replay](../../scripts/contracts/presentation.ts) registers an effect with `owner.effect(id, prepare, aliases)`. The callback receives Rich text and step milliseconds and returns a function from elapsed milliseconds to `new Frame(content, remainingMillis)`. Supply null for the final delay. The [Node example](../../scripts/contracts/animation.mjs) also registers a renderer with a separate extension point.

Run `./gradlew :engine:animation:allTests :minecraft:core:allTests` and the [public contract checks](../../docs/contracts.md). The latter exercise the [packaged ES module](../../scripts/contracts/animation.mjs) and an external Kotlin build. Existing Core animations retain their own grammar, timings and playback interfaces during migration.
