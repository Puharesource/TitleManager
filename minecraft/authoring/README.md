# Validate a Minecraft design offline

`minecraft-authoring` accepts source documents supplied by the host. [YAML](../yaml/README.md) and [JSON](../json/README.md) adapters are available separately. No server, filesystem, provider lookup or player session is required. Call the validator when the design or evidence changes.

```kotlin
import dev.tarkan.titlemanager.minecraft.authoring.DesignValidator
import dev.tarkan.titlemanager.minecraft.authoring.Severity
import dev.tarkan.titlemanager.minecraft.hud.sidebar.Sidebars
import dev.tarkan.titlemanager.minecraft.platform.Support
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel
import dev.tarkan.titlemanager.minecraft.yaml.YamlReader

val validator = DesignValidator()
    .animation("animations/offer.txt", "[2]%{balance}")
    .support(Sidebars.delivery.name, Support(SupportLevel.FULL, "Sidebar installed"))
    .support(Sidebars.customValues.name, Support(SupportLevel.FULL, "Custom scores supported"))

val findings = validator.sidebar {
    YamlReader.sidebar("shop.yml", "rows: ['\${offer}']")
}
val check = findings.single()
check(check.code == "provider.unknown" && check.context == "vault-economy")
check(check.severity == Severity.UNCHECKED && check.location.line == 1)
```

The check points to the first line of `animations/offer.txt`. Supplying `support("vault-economy", Support(SupportLevel.UNAVAILABLE, "No Vault"))` makes it an error. Create a fresh validator for a new set of files. The last supplied text for an animation ID replaces the previous text in this validator.

## Diagnostic contract

Use `code`, `stage`, `severity` and `context` to decide how to present each finding. Keep unknown codes visible. Show `message` to the author and offer `correction` when present. A correction is advice, never an automatic edit. `location.name` is the supplied document name, and `path` identifies the field or frame. Empty strings mean no specific document or field. Optional line and column are one-based. YAML locations point to the source value, since quoted and folded text can differ from its source. In plain animation text the column points to the expression in UTF-16 units.

| Stage | Codes | Meaning |
| --- | --- | --- |
| STRUCTURAL | `source.invalid`, `settings.conflict`, `duration.invalid` | Decoding or layout failed. Fix the source and retry. |
| SEMANTIC | `animation.missing`, `animation.cycle`, `expression.malformed`, `duration.invalid` | A reference, expression or frame timing is invalid. |
| PLATFORM | `platform.unavailable`, `platform.degraded`, `platform.unknown` | The requested display is unsupported, has a fallback or needs evidence. |
| LIVE | `provider.unavailable`, `provider.degraded`, `provider.unknown` | A reachable provider is absent, limited or unverified. |

An `ERROR` blocks acceptance. A `WARNING` explains a fallback or another issue to review. An `UNCHECKED` result needs evidence. Successful checks add no finding. The [CLI](../../README.md#validate-a-configuration-offline) includes these fields in `diagnostics` and can emit additional codes for plugin-specific checks.

## Adapting a reader

Depend on `dev.tarkan.titlemanager:minecraft-authoring` alone. The [external reader](../../scripts/contracts/consumer/authoring/src/commonMain/kotlin/LinesDemo.kt) registers a format in the host, reads the heading from the first line and maps every remaining line to a row. It validates a missing animation at its original line and renders an in-memory design.

- Implement `SidebarReader` with a lambda that constructs a `SidebarSource`. The host selects the reader and supplies the name and input. Pass the reader to `DesignValidator.sidebar`. For execution call `reader.read().resolve()` and keep the resulting Definitions.
- A `SourceValue.Scalar(location, value)` uses `Kind.UNTYPED` for formats like YAML. When the input distinguishes strings, numbers and booleans, pass a third argument such as `SourceValue.Scalar.Kind.NUMBER` to retain that distinction. Use the original number spelling. Represent explicit null with `SourceValue.Null`.

- Decode into `SourceValue` with locations and keep omissions until inheritance is resolved. Throw `SourceException` for invalid structures. Its `diagnostic` preserves the finding for callers. Supply a `SidebarSource` inside `sidebar { ... }` to cover both decoding and resolution.
- For other displays, pass enabled `SourceValue.Scalar` fields to `expressions(fields)`. Supply each file once with `animation(name, text)`. Syntax and reference checks cover all supplied animation files. Live checks follow references from the active fields. When score support is unknown, both Sidebar alternatives can be reached.
- The default grammar is `MinecraftGrammar.LEGACY`. Select `grammar(MinecraftGrammar.QUALIFIED)` explicitly for the design and its animation text. Register compiled effects with `effect("fx:rain")`. This recognizes a reference without running it. The effect implementation remains responsible for validating its argument.
- Use `support(name, support)` with the platform capability names or the built-in provider names `vault-economy`, `vault-groups`, `bungeecord` and `placeholderapi`. Hosts with their own aliases or transformations can replace the default provider check with `providers { reachable -> ... }`. Return Diagnostics for the reachable fields and use `requirement(Stage.LIVE, name, support, location)` for the standard severity mapping.
- Extensions can report their own codes through `Diagnostic` or `SourceValue.fail(code, problem, correction)`. Preserve unknown sections in the source tree. Separate validation from writing files, applying migrations and activating displays.

The [packaged consumer](../../scripts/contracts/consumer/yaml/src/commonMain/kotlin/YamlDemo.kt) exercises the API without Bukkit. The [offline validator](../../apps/bukkit-plugin/src/main/kotlin/dev/tarkan/titlemanager/bukkit/configuration/OfflineValidation.kt) also checks bundled defaults, plugin-specific expressions and integrations. Website previews keep their existing scope.
