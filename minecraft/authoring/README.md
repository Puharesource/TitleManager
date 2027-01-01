# Validate a Minecraft design offline

Custom readers, provider checks and extension decoders require [experimental opt-in](../../docs/contracts.md#choose-an-extension-point).

`minecraft-authoring` accepts source documents supplied by the host. Add the [YAML adapter](../yaml/README.md) to parse documents or build [Sidebar Definitions](../sidebar/README.md) directly in code. No server, filesystem, provider lookup or player session is required. Call the validator when the design or evidence changes.

```kotlin
@file:OptIn(dev.tarkan.titlemanager.ExperimentalTitleManagerApi::class)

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

An `ERROR` blocks acceptance. A `WARNING` explains a fallback or another issue to review. An `UNCHECKED` result needs evidence. Successful checks add no finding. The [CLI](../../docs/offline-validation.md) includes these fields in `diagnostics` and can emit additional codes for plugin-specific checks.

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

## Register extension settings

Use an `extensions` mapping at the root of a design. Each key is a full engine identifier, compared case-insensitively. A section cannot claim a short alias, override a core setting or change expression parsing.

```yaml
title: Shop
rows: [Offers]
extensions:
  shop:wave:
    speed: 2
```

Register the section on the same owner as its effect. Here the host already has an `AnimationEngine` named `engine`. Use the authoring types in `dev.tarkan.titlemanager.minecraft.authoring`.

```kotlin
val owner = engine.owner()
val speed = ExtensionField("speed", ExtensionField.Kind.INTEGER, true, "Steps per second")
val wave = ExtensionSection("shop:wave", listOf(speed)) {
    val value = it.mapping().getValue("speed")
    if (value.integer() < 1) value.fail("shop.slow", "Speed must be positive", "Use 1")
    value.integer()
}
wave.register(owner)

val source = YamlReader.read("shop.yml", yaml)
val settings = ExtensionSettings(source, engine)
check(settings[wave] == 2)
check(ExtensionSettings.schema(engine).getValue("shop:wave").single().name == "speed")
owner.close()
check(ExtensionSettings(source, engine).diagnostics.single().code == "extension.unavailable")
```

The schema lists names, types, required flags and help text for completion. Refresh it when registrations change. Only providers visible to this engine contribute. Closing an owner revokes its sections and effects together. Previously decoded values belong to the caller. Read again after any registration change.

The reader checks required fields, types and unknown keys before invoking the decoder. Validate nested mappings and sequences inside the decoder. Use `SourceValue.fail` at the offending field for a located Diagnostic. Return a typed model without activating anything. Keep the original source for saving, including data with no registered decoder. The [external YAML example](../../scripts/contracts/consumer/yaml/src/commonMain/kotlin/ShopDemo.kt) exercises registration, removal and reopening.

### Host integration

- For Sidebar validation, use `DesignValidator(engine).sidebar { ... }`. It reports invalid settings and missing providers. It recognizes registered effects without invoking them. Select the expression grammar separately.
- For other readers, allow `extensions` only at the root. Read `ExtensionSettings(source, engine)` once per document. Report its Diagnostics and catch `SourceException` before installing the design. Never include these subtrees in text discovery or migration. A missing provider gives a live `extension.unavailable` warning and its values stay opaque.
- The Bukkit configuration loader accepts a host engine through `ConfigurationManager(resources, directory, engine)`. Read the model with `manager.extensionSettings[fileName]?.get(wave)`. Inside the loader call `readExtensions(file.name, source)` when moving a display to a shared reader. The standard plugin and CLI load without third-party decoders and report unavailable sections.
- Editors can use the release schema for the envelope and `ExtensionSettings.schema(engine)` for known providers. Save changes against the original document. Preserve unedited YAML subtrees. Combine two sections only when their identifiers differ. Validate the result before replacing a file.

Loading scales with document size and the fields supplied. Only documents with sections require a second parse in the older Bukkit readers. Shared readers reuse the same source tree. No provider lookup or decoding belongs in a player update.

## Player list and Actionbar designs

Use `PlayerListSource` or `ActionbarSource` with a document from `YamlReader.read` or a custom reader. Supply the global text mode to `resolve`. A file-level `textFormat` overrides that mode for every world and animation. Keep the resolved settings for playback. The original source remains available for editing.

```kotlin
import dev.tarkan.titlemanager.minecraft.authoring.ActionbarSource
import dev.tarkan.titlemanager.minecraft.authoring.DesignValidator
import dev.tarkan.titlemanager.minecraft.authoring.PlayerListSource
import dev.tarkan.titlemanager.minecraft.formatting.TextMode
import dev.tarkan.titlemanager.minecraft.yaml.YamlReader

val lists = PlayerListSource(YamlReader.read("player-list.yml", "header: Hi\nfooter: Info\nworlds: {shop: {header: Shop}}"))
    .resolve(TextMode.MINIMESSAGE, inheritWorlds = true)
check(lists.worlds.getValue("shop").footer.value == "Info")
val bars = ActionbarSource(YamlReader.read("actionbar.yml", "text: '\${offer}'\nworlds: {shop: {enabled: true}}"))
    .resolve(TextMode.MIXED)
val findings = DesignValidator().animation("animations/offer.txt", "[2]%{balance}")
    .expressions(lists.activeFields + bars.activeFields)
check(findings.single().code == "provider.unknown")
```

The installed plugin passes `inheritWorlds = true` for `schemaVersion: 1` in `config.yml`. A world then inherits omitted fields from the main Player list. An empty string clears a field and unlisted worlds use the main settings. The original one-argument overload keeps whole-layout replacements and the implicit Nether layout unless you supply `worlds`. Use `worlds: {}` for one layout everywhere in both formats.

An Actionbar world inherits omitted settings. If several worlds enable the same inherited background, `activeFields` includes the authored text once at its original location. Named foreground messages remain available with the background disabled.

Both update intervals count milliseconds. A named Actionbar duration accepts bare whole ticks, `20t` or elapsed units such as `1.5s`. Keep its `clock` when scheduling expiry. Omit the lifetime for native expiry or set `persistent: true` without a duration. [The external YAML examples](../../scripts/contracts/consumer/yaml/src/commonMain/kotlin) check both readers.

## Reusing a Definition in an installed display

The [Sidebar adapter](../../apps/bukkit-plugin/src/main/kotlin/dev/tarkan/titlemanager/bukkit/configuration/ScoreboardConfiguration.kt) illustrates the split between reading a design and binding a player.

1. In the configuration loader, call `YamlReader.read(file.name, file.readText())` and `readExtensions(file.name, source)` once. Pass the original tree to the portable source model. Decode known settings strictly and preserve omissions until the parent is available. The model resolves world defaults and builds Definitions. The converter reads its proposal through the same model.
2. Keep the original `SourceLocation` on each compiled field. Pass it to `ConfiguredText` so CLI Diagnostics point at the author’s field, including inherited text. For Sidebars, `ResolvedSidebar.line(index)` visits all alternatives in authored order. Use the host’s `ScoreStyleParser` overload for named styles. The shared reader checks the formatted sample contains only the supplied number.
3. Validate references on startup and before activating a reload. Check unselected alternatives too. The host can register animation names on the configuration’s `DesignValidator` without executing them. Keep integration and rendering checks in the host.
4. Read the selected Definition from the current configuration. Select fields for that connection’s capabilities and bind only those fields to player inputs. Keep display jobs and delivery caches scoped to the connection. When retiring a feature-specific configuration registration, update consumers to use the current configuration and test replacement, disconnect and reload through the installed service.

## Link Boss bars to Countdowns

Read both designs before starting a timer or replacing a display. For example, the [linked clocks](../../skills/titlemanager-minecraft-config/examples/linked-clocks) run side by side in a [Scenario](../../testing/hud-simulation/SCENARIOS.md). With 10 server ticks per second the four-second bar disappears at tick 40. The 80-tick bar disappears at tick 80.

```kotlin
import dev.tarkan.titlemanager.minecraft.authoring.BossBarSource
import dev.tarkan.titlemanager.minecraft.authoring.CountdownSource
import dev.tarkan.titlemanager.minecraft.authoring.DesignValidator
import dev.tarkan.titlemanager.minecraft.yaml.YamlReader

val events = YamlReader.read("events.yml", "countdowns: {race: {duration: 80}}")
val clocks = CountdownSource(events).resolve()
val document = YamlReader.read("bars.yml", """
    enabled: true
    bars:
      round:
        type: controlled
        text: Race
        progress: {countdown: race, follow: true}
""".trimIndent())
val bars = BossBarSource(document).resolve(clocks)
check(DesignValidator().expressions(bars.activeFields).isEmpty())
check(bars.bars.getValue("round").inWorld("arena").progress?.countdown == "race")
```

A bare duration counts server ticks. Update intervals count milliseconds. [Minecraft time](../time/README.md) keeps each clock through playback and label formatting. Explicit-offset timestamps work in the portable reader. Supply `CountdownDates` for named zones. The JVM plugin and offline validator both use the same zone rules, rejecting ambiguous local times without an offset. Each positive Milestone must use the timer's clock. A deadline uses elapsed thresholds.

A progress link reads a named timer. Set `follow: true` only on a controlled bar to tie its lifetime to that run. World overrides can change its appearance while retaining that lifetime. Report `SourceException.diagnostic` for invalid input, including `countdown.missing`, `countdown.clock` or `bossbar.lifetime`. Use `bars.delivery(support)` for capability evidence. Unknown support requires a platform check. Unavailable support skips configured bars with a warning and leaves other displays available.

### Reload integration

Resolve timer definitions, bar links and message references before changing the active configuration. Validate reachable expressions with the same engine and candidate animation files. Keep this work on the load path. Share the resolved definitions across viewers. A player joining should only need an Instance and the applicable world settings.

The installed host transfers configured timelines and their clock through `CountdownService`. Close subscriptions on the retiring service before binding replacements. Attach `BossBarActivations` after the new timer service so the first frame uses the current reading. Retain the plugin's independently owned timers and activation handles. [LinkedClocksTest](../../testing/hud-simulation/src/test/kotlin/LinkedClocksTest.kt) covers three reloads, a rejected candidate, work after expiry and the differing finish times. A broader reload coordinator should keep those ordering and ownership guarantees.

## Resolve Welcomes and Announcements

Give both readers one `MessageLibrary` per configuration. Pass the resolved Actionbars, Boss bars and Countdowns when messages refer to them. Use `MessageLibrary()` for standalone designs without references. The [YAML consumer](../../scripts/contracts/consumer/yaml/src/commonMain/kotlin/ShopDemo.kt) shows the whole setup.

```kotlin
val library = MessageLibrary(actions, bars, clocks)
val greeting = YamlReader.read("welcome.yml", """
    variants:
      offer: {actionbar: {reference: offer, delay: 4t}}
    firstJoin: {title: Hello}
""".trimIndent())
val welcome = WelcomeSource(greeting).resolve(library)
check(welcome.firstJoin.variants.getValue("default").message.title == "Hello")

val news = YamlReader.read("announcements.yml", """
    messages:
      offer: {title: Sale, delay: 1s}
    schedules:
      shop:
        interval: 60s
        messages: [{reference: offer, delay: 0t}]
""".trimIndent())
val announcements = AnnouncementSource(news).resolve(library)
check(announcements.messages.getValue("offer").message.delay == TitleManagerDuration.seconds(1))
check(announcements.schedules.getValue("shop").messages.single().message.delay == TitleManagerDuration.ticks(0))
```

- A direct greeting replaces inherited variants. Otherwise, omitted settings inherit from the parent. Select the first visit before world-specific join settings. Use `worlds[world]?.onEnter` only for world changes. For older split files, call `SplitWelcomeSource(document).titles()` or `.actionbars()` separately. Each half has its own `firstJoin`, `onJoin(world)` and `worlds[world]` for entry.
- Each schedule applies its defaults, the named definition and then local changes. Keep selection history per schedule. For a Countdown event pass its source value to `announcements.resolve(event)`. Missing links report `announcement.missing`, `actionbar.missing`, `bossbar.missing` or `countdown.missing` through `SourceException.diagnostic`. Validate all variants and manual messages before activation.
- Preview with `--welcome=preview` or `--announcements=preview`. Welcome conversion creates a unified file and retains the split sources. Announcement conversion backs up the selected file on apply. Legacy `interval: 60` counts 1,200 ticks. At 10 TPS that takes 120 seconds. Conversion writes `60s` for 60 elapsed seconds. Title phases stay in ticks. See [ADR 0011](../../docs/adr/0011-preserve-the-clock-of-shared-durations.md).

### Reload integration for #809

Resolve the complete candidate and validate reachable animations before detaching anything. Keep the current announcement service for plugin registrations. Attach its new displays and settings before starting schedules, preserving histories by schedule ID. Close pending configuration-owned visits when replacing the listener. Keep programmatic Countdown deadlines and owner registrations across a Welcome edit. [MessageReloadTest](../../testing/hud-simulation/src/test/kotlin/MessageReloadTest.kt) verifies that a rejected edit leaves pending work intact.
