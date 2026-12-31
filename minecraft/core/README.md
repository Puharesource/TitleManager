# Minecraft animations

Use `MinecraftAnimations` in the published `dev.tarkan.titlemanager:titlemanager-core` library. Gradle JVM and Kotlin Multiplatform consumers get Animation, Text, Placeholder, Minecraft Expressions and Minecraft Formatting transitively. Maven JVM projects use `titlemanager-core-jvm`. The plugin still supplies its live providers, Adventure rendering, refresh policy and packet delivery. The plugin and [standalone consumer](../../scripts/contracts/consumer/src/commonMain/kotlin/Animation.kt) use Core’s Flow entry points. Applications that only need a game-independent effect can use [Animation](../../engine/animation/README.md) directly.

## Play a configured file

```kotlin
import dev.tarkan.titlemanager.animation.MinecraftAnimations
import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.minecraft.formatting.TextMode

val files = MinecraftAnimations(TextMode.MIXED)
files.file("greeting", "[4]Ready\n<gold>Hi %{name}</gold>\n[2]Go")
val inputs = Placeholders<Unit>().evaluate(Unit, mapOf("name" to "Alice"))
val greeting = files.compile("\${greeting}", true, inputs)
val alice = greeting.startAt(100)
check(alice.frameAt(550).content.plainText() == "Go")
check(alice.frameAt(550).remainingMillis == 50L)
alice.close()
```

Pass a file's base name and contents, including any leading spaces. File names are case insensitive. An existing file takes precedence over a built-in effect with the same name. Supply named gradients with `files.gradient(name, NamedGradient(colors, colorSpace), precision)`. The mode comes from the current display. Declaring a file or compiling a field uses [legacy grammar](../../minecraft/expressions/README.md) unless that specific call opts in to qualification.

Compile once per distinct set of inputs. Compilation takes a snapshot. Nested Placeholders read from the same Evaluation. Ordinary strings remain literal, including markup and other expressions. Supply portable Rich text for a styled insertion. Share a Definition across matching players, use independent starts for each run and recompile affected fields on input changes. Resolve icons and recipient fallback at delivery. Retain the source and context for Diagnostics when a file, gradient or required input is missing.

## Preserve time and ownership

- The file reader multiplies a bracketed number or each of the three phases by 50 ms. Untimed lines inherit all phases. A standalone initial untimed file line starts with zero duration. At coincident starts, sampling selects the latest frame.
- Shine, marquee and motion use nominal 50 ms steps. Write, delete and countdown use 1 s steps. Cycle and gradient phase triples are already milliseconds. Keep the final frame on a single pass until the host ends the display. A loop restarts after the last hold.
- Sample the elapsed clock at delivery. At 10 ticks per second a 20-unit animation frame still lasts 1 s. A gameplay lifetime of 20 Server ticks lasts 2 s. Run commands, Announcement schedules, expiry and clear operations on their own clocks. Seeking skips obsolete visual frames only.
- Sidebar, Player list and Actionbar readers can pass each field and its mode to `compile`. Keep independent field refreshes and display sessions. Boss bars and Countdowns keep numeric values and their gameplay clocks separately. Welcome and Announcement readers must preserve variant selection and scheduling before choosing a visual. The plugin uses shared frame selection, character plans, motion, gradient arguments and file parsing while retaining live provider support. The snapshot API processes visual expressions and receives already evaluated inputs. Plugin-specific pipelines and resource packs stay with their hosts.

## Compare effect playback

The plugin and website use the [portable effects](../../engine/animation/README.md#animate-a-label) for reveal, marquee, shine and palette rotation. Minecraft supplies the markers and timing above. A named gradient colours each visible grapheme once, including joined emoji and combining accents. A clamped palette contains one extra sample. The separator travels with its grapheme.

Run the [timed comparison](src/test/kotlin/dev/tarkan/titlemanager/animation/EffectReplayTest.kt) on JVM and JS with `./gradlew :minecraft:core:allTests`. The [browser check](../../scripts/contracts/minecraft-animations.mjs) samples the same three graphemes at 573 ms, after two missed loops. Run the browser commands below and `bun run test` in `website` to check the shipped bundle. The [stall Scenario](../../testing/hud-simulation/src/test/kotlin/AnimationStallTest.kt) also checks that a file called `shine.txt` wins and the server sends only the current frame.

## Register an equivalent effect

The [external consumer](../../scripts/contracts/consumer/src/commonMain/kotlin/Animation.kt) registers the same reveal as `text_write` under a qualified name. The owner may be released after compiling a caller-owned Definition.

```kotlin
val engine = AnimationEngine()
val owner = engine.owner()
owner.effect("demo:write", AnimationEffect(::typewriter))
val files = MinecraftAnimations(TextMode.MINIMESSAGE, engine)
files.file("intro", "[4]Ready\n\${demo::write:<gold>%{name}</gold>}", MinecraftGrammar.QUALIFIED)
val animation = files.compile("\${intro}", true, inputs)
owner.close()
check(animation.frameAt(1200).content.plainText() == "A")
engine.close()
```

The file adapter supplies a one-second step and uses the returned frame delays until an effect reports a terminal hold. That hold counts as one frame and occupies one step in a sequence. Custom effects must be seekable. Use the engine directly for indefinite extension playback.

Snapshots allow 2,000 frames per custom effect or inline countdown by default. Compilation rejects an effect that exceeds its limit without truncating it. For a trusted hour-long countdown, use `MinecraftAnimations(TextMode.MIXED, maxEffectFrames = 3600)` in Kotlin or `new MinecraftAnimations(TextMode.MIXED, undefined, 3600)` in JavaScript. If supplying your own engine, pass it second and the limit third. Choose a positive integer and allow for the memory and preparation time of each additional frame. Existing Flow callers and the website's separate timeline safety settings keep their original limits.

## Browser and verification

Build `@titlemanager/core` with `./gradlew :minecraft:core:verifyJsPackageMetadata`. The [ES module example](../../scripts/contracts/minecraft-animations.mjs) loads the shipped left-to-right animation, supplies a name, samples a styled reveal and seeks the same legacy timeline as the Animation Playground. JavaScript uses an optional boolean for qualified grammar on each file and field. The [HUD Scenario](../../testing/hud-simulation/src/test/kotlin/AnimationStallTest.kt) checks the same pair on the simulated Client after a stall.

Run `python3 scripts/contracts/check.py` for publication and packaged plugin checks. Run `./gradlew :minecraft:core:allTests :testing:hud-simulation:test --tests '*AnimationStallTest*'` for timing and work counts. After building the formatting tests with `:minecraft:formatting:jsNodeTest`, run `bun verify-gradients.ts` in `website` with Chromium installed.

## Select and deliver a Welcome

The [portable example](../../scripts/contracts/consumer/src/commonMain/kotlin/WelcomeDemo.kt) runs without Bukkit. Create one `Welcome` per resolved context, with all variants in configuration order. Pass stable identifiers even for temporarily disabled variants. The same definition can serve concurrent visits.

1. Choose the context for the first visit, returning join or world entry. Load its `SelectionHistory` under the persistent player ID and context path.
2. Call `select` once. For each eligible part, return its delay on the original clock. Return null for missing or unavailable parts. The Title includes the subtitle. An entirely ineligible visit returns null and consumes no draw.
3. On the connection owner, call `advance` with ticks and elapsed milliseconds since arrival. Stop scheduling when it returns false. Check connection identity and current preferences at each start. A suspended Actionbar or covered Boss bar may still be waiting for visibility.
4. Call `delivered()` only after a successful send to the current connection. Save its first non-null result. Close the visit on departure and discard any unseen displays. Active displays retain their own lifetimes.

The [Bukkit adapter](../../apps/bukkit-plugin/src/main/kotlin/dev/tarkan/titlemanager/bukkit/listeners/PlayerWelcomes.kt) uses the same Title, Actionbar and Boss bar sessions as the installed service. The [shared readers](../authoring/README.md#resolve-welcomes-and-announcements) supply resolved entries and delays. Keep context paths, named references, format overrides and the distinction between absent and disabled parts. Legacy split files retain independent world mappings and millisecond delays.

## Schedule an Announcement

The [portable rotation example](../../scripts/contracts/consumer/src/commonMain/kotlin/Announcements.kt) starts two schedules from a single definition. Supply elapsed milliseconds and server ticks from the host. A late update consumes one choice and restarts the interval from that update. Supplying an empty audience advances the timer without advancing selection.

For [shared readers](../authoring/README.md#resolve-welcomes-and-announcements), follow the [design resolution and activation rules](../../platforms/bukkit/api/ANNOUNCEMENTS.md#resolve-a-design-for-live-use-or-preview). The server and offline preview can share the same schedule. Each owns its clock samples, history and delivery.
