# A shared Minecraft Sidebar

Add `dev.tarkan.titlemanager:minecraft-sidebar` to a Kotlin Multiplatform project, or `minecraft-sidebar-jvm` from Maven. The library uses [Playback](../../engine/playback/README.md) and [Minecraft Platform](../platform/README.md) on JVM and JS. It starts no jobs and depends on no Bukkit or simulation classes.

Load an existing design with the optional [YAML adapter](../yaml/README.md).

## Preview a Definition

```kotlin
val design = SidebarDefinition.builder()
    .heading("Shop")
    .row("Coins", "10")
    .row("")
    .row("Home")
    .build()

val inputs = Placeholders<String>().evaluate("Alice")
val state = design.frameAt(175, inputs, true)
check(state.rows.first().score == 2)
check(state.rows.first().value?.plainText() == "10")
```

All strings are literal. Use `literal(richText)` for styled spans and Inline elements. Use `Content` for a heading or column that depends on the elapsed milliseconds or an input. An explicit seek takes a fresh Evaluation for one viewer, may go backwards and sends nothing. The last argument tells the preview whether the renderer supports custom values.

Each builder snapshots its rows on build. Use `builder()` for structured rows in reading order and `legacyBuilder()` for bottom-first content. Blank and repeated lines count towards the limit. A sixteenth line makes the build fail. Scores count down from the row count minus one to zero. Structured rows hide scores by default and legacy rows show them. A row can override visibility or style. A supplied custom value wins even when empty.

Read `SidebarState.heading` and draw every row in order. The numeric `score` is the ordering key. A null `value` hides the right column. Otherwise render the supplied Rich text. For delivery, `custom` distinguishes a fixed value from a numeric score. A shorter state replaces the entire previous list.

## Run the two hosts

Run [the presentation check](../../docs/contracts.md#compare-playback-on-macos-arm64-jvm-and-chromium). The [strict TypeScript preview](../../scripts/contracts/sidebar.ts) and [in-memory server](../../scripts/contracts/consumer/sidebar/src/commonMain/kotlin/SidebarDemo.kt) must agree with [six reference frames](../../scripts/contracts/sidebar.txt). The browser uses only the packaged ES module. Alice starts with 10 coins, Bob with 20, and both start at Home. At 175 ms they see the first three letters of Shop. Only Alice gains coins and moves to the End. The last sample removes one repeated line.

The [Java example](../../scripts/contracts/consumer/sidebar/src/jvmMain/java/JavaSidebar.java) and [Node example](../../scripts/contracts/sidebar.mjs) check legacy ordering. Run `./gradlew :minecraft:sidebar:allTests` for repeated rows, limits, styling, fallback and exact work counts. Run `python3 scripts/contracts/check.py` for packaged consumers.

## Connect a host

Register a `SidebarDelivery` under `Sidebars.delivery`. If it can replace, style and hide scores, also register the `CustomSidebarValues` marker under `Sidebars.customValues` with a per-connection probe. Use `Sidebars(platform).show(player, design, elapsedMillis, inputs)` for explicit requests. Check every returned `Support` diagnostic.

- Only full value support enables custom formatting. Otherwise the row uses its complete authored fallback, or joins the label and value with a space. Empty columns add no separator. Native scores stay visible. Affected previews carry a warning and the server reports degraded support with the probe reason.
- Unknown or unavailable Sidebar delivery rejects the request before reading inputs. A Titles-only host can omit both keys. A precomputed state whose value capability no longer matches receives an unknown result. Resample for the current connection before retrying.
- For live updates, call `design.watch` with a shared Playback, a connection key and the result of the value probe. Read `instance.current` for initial delivery. The listener marks a viewer dirty once between reads. After a Playback operation returns, send `instance.current` for each dirty viewer. Keep all calls serialized and listeners nonthrowing. Close the Instance on replacement or disconnect, and disconnect the Playback recipient when its connection ends.
- The two prepared layouts belong to the immutable Definition. Only selected fields subscribe. A change samples the affected fields and a read visits at most 15 rows, reusing unchanged rows. Static fields need no timer. After a stall advance directly to the host time. Inspect `playback.nextWakeMillis` after changes and cleanup.

## Integration points

- **Bukkit (#791)**. Keep one [PlayerQueue](../platform/README.md#queue-work-for-a-player) slot under `Sidebars.delivery`. Submit required updates and removals in order. Recheck the exact connection and session on its owner. Compare after target-specific conversion and truncation. Test packet counts and client state with independent Scenarios. This library alone cannot establish packet behaviour.
- **Conformance (#799)**. Reuse the two capability keys and test each probe per connection, including absent delivery and missing value support. Inspect both the diagnostic and the state received by the adapter.
- **YAML (#801)**. Resolve world inheritance, text modes and omitted settings before building. Keep authored order for the selected builder. Reverse legacy rows exactly once when explicitly converting to structured rows. Preserve effective score visibility.
- **Website (#813)**. Build `./gradlew :minecraft:sidebar:jsNodeProductionLibraryDistribution` and install `minecraft/sidebar/build/dist/js/productionLibrary` as `@titlemanager/sidebar`. Import the re-exported Content, placeholders, animation and Rich text from this same module. Use the sample providers, label their values as examples and let visitors seek without waiting for a server.
