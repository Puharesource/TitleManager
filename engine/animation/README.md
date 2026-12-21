# TitleManager Animation

Add `dev.tarkan.titlemanager:engine-animation` to a JVM or Kotlin Multiplatform project. It includes [Text](../text/README.md). Your game owns the display and supplies the time. Evaluating a frame starts no jobs and sends no messages.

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

## JavaScript and TypeScript

Build with `./gradlew :engine:animation:jsNodeProductionLibraryDistribution` and install `engine/animation/build/dist/js/productionLibrary` as a local package. Use safe integer milliseconds. The ES module also exports Text, including `InlineIcon` for custom graphics.

```ts
import { richText, typewriter } from "@titlemanager/animation"

const run = typewriter(richText("Castle"), 50).prepare().startAt(1000)
console.log(run.frameAt(1247).content.plainText())
run.close()
```

Run `./gradlew :engine:animation:allTests :modules:core:allTests` and the [public contract checks](../../docs/contracts.md). The latter exercise the [packaged ES module](../../scripts/contracts/animation.mjs) and an external Kotlin build. Existing Core animations retain their own grammar, timings and playback interfaces during migration.
