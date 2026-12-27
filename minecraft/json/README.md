# Load a Sidebar from JSON

Use `dev.tarkan.titlemanager:minecraft-json` for Kotlin Multiplatform (JVM and JS), or `minecraft-json-jvm` with the [Maven BOM](../../engine/README.md). The reader takes a document name for Diagnostics and a string supplied by the host. It opens no files. The plugin continues to use [YAML](../yaml/README.md).

```kotlin
import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.minecraft.json.JsonReader

val source = """
    {
      "schemaVersion": 1,
      "title": "<gold>Shop",
      "textFormat": "mixed",
      "rows": ["Items", {"text": "Price", "value": "25", "fallback": "Price 25"}],
      "showScores": true,
      "worlds": {"lobby": {"showScores": false}}
    }
""".trimIndent()
val shop = JsonReader.sidebar("shop.json", source).resolve()
val lobby = shop.worlds.getValue("lobby").definition
val inputs = Placeholders<Unit>().evaluate(Unit)
check(lobby.frameAt(0, inputs, true).row(0).value == null)
check(lobby.frameAt(0, inputs, true).row(1).value?.plainText() == "25")
check(lobby.frameAt(0, inputs, false).row(1).text.plainText() == "Price 25")
```

The lobby inherits rows and a styled heading. It hides numeric scores on capable clients. A client without custom values sees the inline fallback and native scores. Use the same [settings, defaults and expression compiler](../yaml/README.md#format-and-defaults) as for YAML. Resolve when the design changes and reuse the Definition during playback.

## Validation and editing

- Use `DesignValidator().sidebar { JsonReader.sidebar(name, text) }` for [Diagnostics](../authoring/README.md). Direct calls throw `SourceException` for invalid syntax or structure. Locations include the supplied name, field path and one-based line and UTF-16 column.
- Write strings for labels and values, booleans for switches and integers for versions and intervals. An omitted setting can inherit. Explicit `false`, `""` and `[]` can override. Explicit `null` fails for Sidebar settings.
- Use `JsonReader.read(name, text)` for a `SourceValue` tree before validation. Scalar kinds retain JSON types and numbers keep their original spelling. The reader rejects duplicate keys, trailing commas, comments and more than 64 levels of nesting. It reads directly into the source tree to retain coordinates and avoid an intermediate object model. The adapter adds no parser dependency.

To save edits, update the original source tree and pass it to `JsonWriter.write(source)`. It preserves [extension settings](../authoring/README.md#register-extension-settings), key order, nulls and number spelling. It writes compact JSON, so whitespace and escape spelling may change. Give new scalar values a kind. Untyped scalars become strings.

Run `./gradlew :minecraft:json:allTests` to compare styled frames and validation on JVM and Node. The [Kotlin example](../../scripts/contracts/consumer/json/src/commonMain/kotlin/ShopDemo.kt) and [Java example](../../scripts/contracts/consumer/bom/src/main/java/Label.java) run against local publications in `python3 scripts/contracts/check.py`.
