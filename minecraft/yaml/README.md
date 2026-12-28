# Load a Sidebar from YAML

Use `dev.tarkan.titlemanager:minecraft-yaml` for Kotlin Multiplatform or `minecraft-yaml-jvm` for Maven. The library takes a document name and its text. The name identifies errors and never opens a file. The [external example](../../scripts/contracts/consumer/yaml/src/commonMain/kotlin/YamlDemo.kt) compares YAML with a programmatic [Sidebar Definition](../sidebar/README.md) on two kinds of client.

```kotlin
import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.minecraft.formatting.TextMode
import dev.tarkan.titlemanager.minecraft.yaml.YamlReader

val source = """
    schemaVersion: 1
    title: "<gold>Shop"
    rows: ["Items", "", {text: Price, value: "25"}]
    showScores: true
    worlds:
      lobby: {showScores: false}
""".trimIndent()
val authored = YamlReader.sidebar("sidebar.yml", source)
val layouts = authored.resolve(TextMode.MINIMESSAGE)
val layout = layouts.worlds["lobby"] ?: layouts.main
val inputs = Placeholders<String>().evaluate("Alex")
if (layout.enabled) {
    val state = layout.definition.frameAt(0, inputs, true)
    check(state.row(0).value == null)
    check(state.row(2).value?.plainText() == "25")
}
```

Read and resolve once per design change. Keep the resolved Definitions for playback. The host checks `enabled`, selects a world and supplies refreshes and capability information. Compilation scales with authored fields and world layouts. Inherited headings and rows share compiled content. Loading performs no per-player scheduling or delivery.

## Format and defaults

- Omit `schemaVersion` for existing documents or use `1`. Both accept the same syntax. Optional additions keep this version. Other versions fail before resolution. An integer `configVersion` remains legacy metadata and never selects a format.
- Structured `rows` start at the top and hide scores by default. World layouts inherit omitted settings. An empty list clears rows. An empty value replaces a number with blank text. A row can use `showScore`, `scoreStyle`, `value` and `fallback`.
- Legacy `content` begins at the bottom, including blank lines. Its main layout shows scores by default. Each named world replaces the whole layout. Omitting `worlds` retains the historical Nether override and `worlds: {}` removes it. Omitted legacy fields use the original built-in strings.
- Supply the installation's text mode. A document's `textFormat` takes precedence. No-argument resolution uses legacy formatting for existing installations. The default compiler interprets visual formatting and leaves placeholder and animation expressions literal. Pass a [ContentCompiler](../authoring/src/commonMain/kotlin/dev/tarkan/titlemanager/minecraft/authoring/SidebarSource.kt) to `resolve(globalMode, compiler)` to bind references to engine Content. The compiler receives the field, effective mode and source location when available.
- Inspect `SourceException.location` and `problem` for malformed documents. Missing optional fields stay absent in the authoring model. Explicit null fails validation. For another reader, depend on `minecraft-authoring`, construct a `SourceValue` tree with source locations and pass it to `SidebarSource`. The presentation engine and programmatic Sidebar work without a YAML dependency.

## Reader behaviour

`YamlReader.read` uses SnakeYAML Engine KMP on JVM and JavaScript. It reads a single document and preserves scalar spelling until a setting requests a specific type. For example, `0012` stays intact in a title. Plain empty values, `~` and lowercase `null` represent null. Quote these values to use them as text.

Mappings require scalar keys. A `<<` merge accepts a mapping or sequence of mappings. Explicit keys take precedence, followed by earlier mappings. Duplicate keys, anchors, aliases, explicit tags and nesting beyond 256 levels fail with a `SourceException`. Locations report one-based lines and columns when available.

## Migration and verification

Reading never rewrites a file. For a server installation, use the [offline conversion](../../website/manual/scoreboard.mdx#preview-and-convert-a-multiline-sidebar) to preview row order and score visibility in each world. The converter reverses only legacy content. Reapplying leaves structured layouts intact.

Run `./gradlew :minecraft:yaml:allTests` for JVM and Node, then `python3 scripts/contracts/check.py` for the published example.
