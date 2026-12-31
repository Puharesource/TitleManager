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

Implementing delivery requires [experimental opt-in](../../docs/contracts.md#choose-an-extension-point). Building or sampling a Definition needs none.

Register a `SidebarDelivery` under `Sidebars.delivery`. If it can replace, style and hide scores, also register the `CustomSidebarValues` marker under `Sidebars.customValues` with a per-connection probe. Use `Sidebars(platform).show(player, design, elapsedMillis, inputs)` for explicit requests. Check every returned `Support` diagnostic.

- Only full value support enables custom formatting. Otherwise the row uses its complete authored fallback, or joins the label and value with a space. Empty columns add no separator. Native scores stay visible. Affected previews carry a warning and the server reports degraded support with the probe reason.
- Unknown or unavailable Sidebar delivery rejects the request before reading inputs. A Titles-only host can omit both keys. A precomputed state whose value capability no longer matches receives an unknown result. Resample for the current connection before retrying.
- For live updates, call `design.watch` with a shared Playback, a connection key and the result of the value probe. Read `instance.current` for initial delivery. The listener marks a viewer dirty once between reads. After a Playback operation returns, send `instance.current` for each dirty viewer. Keep all calls serialized and listeners nonthrowing. Close the Instance on replacement or disconnect, and disconnect the Playback recipient when its connection ends.
- The two prepared layouts belong to the immutable Definition. Only selected fields subscribe. A change samples the affected fields and a read visits at most 15 rows, reusing unchanged rows. Static fields need no timer. After a stall advance directly to the host time. Inspect `playback.nextWakeMillis` after changes and cleanup.

## Show a Definition through the installed Bukkit plugin

Compile against `dev.tarkan.titlemanager:bukkit-api`. It includes the Sidebar API transitively. Declare TitleManager as a plugin dependency and acquire the service once for your enabled plugin. Call it on the Bukkit main thread.

```java
var sidebars = TitleManagerServices.requireFor(owner).getSidebars();
var shop = SidebarDefinition.builder().heading("Shop").row("Coins", "10").build();
var session = sidebars.show(player, shop);
owner.getLogger().info(session.getSupport().getReason());
session.update(SidebarDefinition.builder().heading("Closed").build());
session.close();
```

Share a Definition with another owner or connection. The plugin gives each application its own clock, input subscriptions and objective. Supply a read-only registry of fast, synchronous providers for changing values.

```kotlin
val sidebars = TitleManagerServices.requireFor(owner).sidebars
val coins = placeholder("coins", null)
val amount = Content { _, input -> AnimationFrame(checkNotNull(input.display(coins)), null) }
val shop = SidebarDefinition.builder().heading("Shop")
    .row(SidebarLine(literal("Coins"), amount)).build()
val inputs = Placeholders<Player>().provider("coins") { viewer, _ -> balances[viewer.uniqueId] ?: 0 }
val session = sidebars.show(player, shop, inputs)
balances[player.uniqueId] = 35
session.changed(Request("coins"))
```

Import `TitleManagerServices` from `dev.tarkan.titlemanager.bukkit.api` and the layout types from `dev.tarkan.titlemanager.minecraft.hud.sidebar`. See the [Java](../../scripts/contracts/consumer/bukkit/src/main/java/JavaPlugin.java) and [Kotlin](../../scripts/contracts/consumer/bukkit/src/main/kotlin/KotlinPlugin.kt) packaged consumers for complete imports.

- Call `changed` after changing the value for a provider name and optional argument. The session rereads subscribed inputs and keeps the original animation timeline. Timed fields supply the delay to their next frame. The plugin samples once at the current elapsed time after a stall. Static content schedules nothing.
- Call `update` with a complete Definition to start its timeline at zero on the same objective. It reuses unchanged converted fields and removes obsolete scores. Call `show` again to claim a fresh objective even for identical content. Close the handle to end the session early. Replacement, disconnect and owner disable invalidate old handles. A configuration reload preserves the installed handle and its timeline.
- Check `support.level` and `support.reason` after applying a Definition. A degraded result reports fallback or truncation encountered during that call. Later frame warnings also appear in HUD diagnostics. An unavailable route throws `UnsupportedOperationException` before providers run.
- `sidebars.show(player, title, lines)` and `sidebars.show(player, sidebar)` keep their formatted strings and configured refresh policy. Use the first for legacy bottom-first lines and the second for structured top-first rows. Definition strings are literal.

## Installed configurations and previews

The plugin, packaged validator and simulation read the same [YAML source](../yaml/README.md). Omit `textFormat` to inherit the global mode. An omitted setting in a world inherits from structured `rows`. A legacy main `content` block gives each world its own defaults. The validator's `--sidebar-rows=preview` compares the original and proposed effective layouts before an explicit conversion.

Try the [two-column example](../../skills/titlemanager-minecraft-config/examples/columns/sidebar.yml) in a [Scenario](../../testing/hud-simulation/SCENARIOS.md). Join the Nether as Alice with 24 ms ping. On 1.20.4, expect a red heading, Alice in aqua, a green 24ms and a gold bold 2 next to Rank. Switch to 1.20.2 for the complete Latency fallback, inline player name and visible native scores. Both versions keep the empty row. Changing the value leaves the ordering score intact.

Hosts with an existing playback clock can use `definition.layout(customValues)` to subscribe only to selected fields. Visit the heading and each `row(index)` in reading order. A custom value replaces the number. Otherwise join a supplied value inline and display the plan's numeric text if present. The ordering score plus one is the Bukkit adapter index. The installed host keeps its legacy animation cadence, placeholder refresh intervals and resource pack notifications. The [balance Scenario](../../testing/hud-simulation/src/test/kotlin/SidebarValueDeliveryTest.kt) checks a single score update for Alice, no packets for Bob and no recurring work in a static world.

## Integration points

- **Conformance (#799)**. Reuse the two capability keys and test each probe per connection, including absent delivery and missing value support. Inspect both the diagnostic and the state received by the adapter.
- **Website (#813)**. Build `./gradlew :minecraft:sidebar:jsNodeProductionLibraryDistribution` and install `minecraft/sidebar/build/dist/js/productionLibrary` as `@titlemanager/sidebar`. Import the re-exported Content, placeholders, animation and Rich text from this same module. Use the sample providers, label their values as examples and let visitors seek without waiting for a server.
