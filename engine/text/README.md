# TitleManager Text

Use `dev.tarkan.titlemanager:engine-text` in a Kotlin Multiplatform common source set or a Gradle JVM application. Maven JVM applications use `engine-text-jvm`. The library needs only Kotlin's platform libraries. For a local build run `./gradlew syncPublicMavenRepository :engine:text:jsNodeProductionLibraryDistribution`. Add `build/maven-repository` alongside Maven Central and use the version in `titleManagerCoreVersion`.

## Show a guild badge

All strings are literal. A child inherits each unset style property. Use `false` to disable a decoration or shadow colour `0` to turn off a shadow. Applications choose their own font names and colour notation. Keep application-defined Inline elements immutable.

```kotlin
import dev.tarkan.titlemanager.engine.text.InlineElement
import dev.tarkan.titlemanager.engine.text.RichStyle
import dev.tarkan.titlemanager.engine.text.RichText

data class Crest(val guild: Int, override val fallback: String) : InlineElement

val crest = Crest(27, "[Sun]")
val style = RichStyle().withFont("Guild Hall 12pt")
val label = RichText("e", style, listOf(RichText("\u0301"), RichText(element = crest), RichText("!")))
val frame = label.truncate(2).styleGraphemes { index, inherited -> inherited.withBold(index == 1) }
check(frame.plainText() == "e\u0301[Sun]")
check(frame.runs().last().element === crest)
```

Use `runs()` for rendering. It returns nonempty spans in display order with inheritance resolved. `plainText()` substitutes each explicit fallback and omits elements with no fallback. A renderer may instead draw the icon or choose an automatic fallback. The original element survives transformations.

For repeated reveals call `val units = label.graphemes()` once. Show `RichText(children = units.take(count))` at each step. Segmentation joins adjacent text before determining boundaries. Even if a combining mark, flag or joined emoji spans multiple styles, it occupies one step. Each part retains its style and receives the same index in `styleGraphemes`. Each icon takes one step regardless of the length of its fallback.

## Browser

Install `engine/text/build/dist/js/productionLibrary` as a local package. It includes TypeScript declarations. Wrap the host's immutable icon value in `InlineIcon`.

```js
import { InlineIcon, RichStyle, richText, runs, styleGraphemes } from "@titlemanager/text"

const icon = new InlineIcon({ guild: 27 }, "[Sun]")
const label = richText("e", RichStyle.empty().withFont("Guild Hall 12pt"), [
  richText("\u0301"), richText("", undefined, [], icon), richText("!")
])
const frame = styleGraphemes(label.truncate(2), (index, style) => style.withBold(index === 1))
console.log(frame.plainText(), runs(frame).at(-1).element === icon)
```

## Existing Minecraft callers

Core supplies `dev.tarkan.titlemanager.text.toPortable` and `toMinecraft`. Player heads, Sprites and named icons implement `InlineElement`. Conversion preserves their sources, alternatives and style hierarchy. Converting back checks Minecraft font keys and uses a custom element's literal fallback, rejecting it if no fallback was supplied. Kotlin plugins using the installed service should use the portable `richText` factory when omitting constructor arguments. See [shaded plugin contracts](../../docs/contracts.md#calls-from-an-installed-plugin).

## Platform checks

Run `./gradlew :engine:text:allTests` and the [contract checks](../../docs/contracts.md). JVM uses `Pattern` with `\X` and JavaScript uses `Intl.Segmenter`. Both retain the previous Core segmentation behaviour. Unicode support depends on the platform version. The macOS ARM64 verification target uses Foundation’s composed character sequences. All three return exclusive UTF-16 offsets. Run the [same fixtures](src/commonTest/kotlin/dev/tarkan/titlemanager/engine/text/RichTextTest.kt) on Apple silicon with the [native contract checks](../../docs/contracts.md#compare-playback-on-macos-arm64-jvm-and-chromium).
