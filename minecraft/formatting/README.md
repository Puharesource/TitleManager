# Minecraft formatting

Use `dev.tarkan.titlemanager:minecraft-formatting` in Kotlin Multiplatform or Gradle JVM applications. Maven JVM callers use `minecraft-formatting-jvm`. The library depends on [Text](../../engine/text/README.md) and Kotlin. It has no server, scheduler or Adventure runtime dependency.

## Supply text safely

```kotlin
import dev.tarkan.titlemanager.engine.text.richText
import dev.tarkan.titlemanager.minecraft.formatting.MinecraftText
import dev.tarkan.titlemanager.minecraft.formatting.TextMode
import dev.tarkan.titlemanager.text.toMinecraft

val message = MinecraftText.parse(
    "<gold><icon:coin> <tm_0>!</gold>",
    TextMode.MINIMESSAGE,
    arrayOf(richText("<red>Alex")),
)
val title = message.toMinecraft()
```

The player sees the literal name `<red>Alex` in gold. Each numbered slot inserts structured Rich text once. Unset styles inherit from the containing span. Explicit properties belong to the value and do not affect punctuation after it. A slot inside a head, sprite or icon tag supplies a literal argument fragment. For example, `<head:<tm_0>:false>` can receive a player name. Legacy mode accepts explicit slots when values are supplied and keeps ordinary tags literal.

Java callers can use `MinecraftText.parse(source, TextMode.MIXED)`. Existing Core consumers keep the `dev.tarkan.titlemanager.text` package and receive this library transitively. On the JVM, `HudText.fromAdventureJson(json).toPortable()` imports visual text and `HudText.toAdventureJson(message.toMinecraft())` exports it. Resolve named icons before JSON export or pass the Title to the installed service for recipient-specific resolution. Adventure events remain outside the visual contract.

## Supported visual language

Use the display's configured text mode, falling back to the installation's setting. The standalone parser defaults to MiniMessage. It reads no configuration and changes no defaults. The plugin keeps its existing Adventure parser, validation, named styles and per-display overrides.

| Mode | Interpretation |
| --- | --- |
| `LEGACY` | Read ampersand and section sign codes for the 16 colours, decorations, reset and repeated-marker RGB such as `&x&1&2&3&a&b&c`. Keep tags literal. A colour clears prior decorations. |
| `MINIMESSAGE` | Read the visual tags below. Keep ampersands literal. Section sign codes from existing formatted spans remain meaningful. |
| `MIXED` | Read visual tags and legacy codes. A legacy colour inside a span disables decorations while allowing its enclosing tags to close normally. |

- Named colours, `<#RRGGBB>`, `<color:…>` and the `c` and `colour` aliases affect nested text. Use `bold`, `italic`, `underlined`, `strikethrough` and `obfuscated` or `b`, `i`/`em`, `u`, `st` and `obf`. Prefix with `!` to opt out. Closing a span restores the surrounding style. Unclosed spans continue to the end. `<reset>` discards open styles. Escape a tag with `\<` and a backslash with `\\`.
- `<font:hud:heading>` selects a resource key. `<shadow:red:0.5>` sets colour and opacity. The default opacity is 0.25. An explicit `#RRGGBBAA` supplies its own alpha. `<!shadow>` disables shading.
- `<gradient:red:blue>` samples RGB across the span, including both endpoints. A final phase ranges from −1 to 1. `<rainbow>` cycles hue. A code point or Inline element occupies one position. A later grapheme reveal keeps combining marks with their base even across colours.
- `<icon:coin>`, `<sprite:item/emerald>`, `<sprite:items:'hud:item/ruby'>` and `<head:Alex:false>` retain name, source, optional atlas and hat choice as applicable. Placeholder expressions in identifiers stay unresolved. The renderer selects the atlas, pack and alternative text for each recipient. Reuse the parsed message for other recipients and repeated frames.
- Unknown tags, malformed colour or shadow arguments, invalid asset identifiers and missing slots remain literal. This is a lenient visual reader. Server configuration lint and extension resolution remain separate. Interaction tags grant no actions.

## Browser

Run `./gradlew :minecraft:formatting:jsNodeProductionLibraryDistribution` and install the local package under `minecraft/formatting/build/dist/js/productionLibrary`. It includes Text and TypeScript declarations.

```js
import { MinecraftText, TextMode, richText, runs } from "@titlemanager/formatting"

const message = MinecraftText.getInstance().parse("<gold><tm_0><icon:key>", TextMode.MINIMESSAGE, [
  richText("<red>Alex")
])
console.log(runs(message)[0].text)
```

## Verification

Run [the contract checks](../../docs/contracts.md) and the commands below. The [common examples](src/commonTest/kotlin/dev/tarkan/titlemanager/minecraft/formatting) assert resolved runs before fallback. [JVM tests](src/jvmTest/kotlin/dev/tarkan/titlemanager/minecraft/formatting/AdventureTest.kt) check their expected values against the real Adventure parser with TitleManager visual tags and the existing legacy translations. Chromium imports the same compiled tests. Native verification requires an Apple silicon Mac with Xcode selected.

```sh
./gradlew :minecraft:formatting:allTests :testing:hud-simulation:test --tests '*FormattingDeliveryTest'
./gradlew -PverifyMacosArm64 :minecraft:formatting:macosArm64Test
(cd website && bun install --frozen-lockfile && bunx playwright install chromium && bun verify-gradients.ts)
```

The [delivery Scenario](../../testing/hud-simulation/src/test/kotlin/FormattingDeliveryTest.kt) sends one parsed Title to two simulated Minecraft versions. The old client receives a readable alternative and the newer client receives a sprite. Each receives one Title packet through tick 40. Parsing runs only on explicit calls and keeps no player state.
