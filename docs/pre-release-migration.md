# Moving to the 3.0.0 pre-release layout

Recompile integrations that used earlier snapshots. Change the installed plugin dependency from `dev.tarkan.titlemanager:titlemanager-bukkit-api` to `dev.tarkan.titlemanager:bukkit-api` (compile only). Acquire the service through `TitleManagerServices`. The provider implementation and registration are internal. Core stays available transitively as `titlemanager-core` (`titlemanager-core-jvm` for Maven). The [BOM and examples](contracts.md) use the published names. Gradle project paths are local to this checkout.

Hosts using embedded Titles, implementing a platform, providing storage or reading custom configuration must review the [experimental opt-in](contracts.md#choose-an-extension-point).

The [JVM upgrade rehearsal](contracts.md#rehearse-a-jvm-upgrade) compiles integrations after these moves. Use the first stable 3.0.0 archive for later release comparisons.

## Migrate standalone configuration

The pre-release JSON configuration adapter has been withdrawn under [ADR 0025](adr/0025-share-definitions-across-authoring-formats.md). Convert standalone designs to YAML and use [`minecraft-yaml`](../minecraft/yaml/README.md) or `minecraft-yaml-jvm` with the BOM. Pass the document name and text to `YamlReader.sidebar` or `YamlReader.read`. Quote labels that could mean null and check field types because YAML preserves scalar spelling until decoding. Editors should retain the original YAML when updating extension data.

For designs built in code, use [SidebarDefinition.builder()](../minecraft/sidebar/README.md) directly. Compare both routes with `./gradlew :minecraft:yaml:allTests` and check published examples with `python3 scripts/contracts/check.py`. Installed YAML files, JSON diagnostics, schemas, automation output and runtime state imports are unaffected.

## Change imports

All names below share the prefix `dev.tarkan.titlemanager.`. The [packaged Kotlin consumer](../scripts/contracts/consumer/bukkit/src/main/kotlin/KotlinPlugin.kt) uses the replacements. The [Java example](../scripts/contracts/consumer/bukkit/src/main/java/JavaPlugin.java) checks a qualified animation.

| Earlier name | Use now | Callers checked |
| --- | --- | --- |
| `color.GradientSampler`, `TitleManagerCoreApi.createGradient` | `engine.color.Gradient` | Bukkit consumer, HUD preview and website |
| `TitleManagerCoreApi.parseColor`, `parseColorRgb`, `parseLegacyHexColorRgb` | `engine.color.parseColor`, `parseColorRgb`, `parseHexColorRgb` | JVM and Node colour tests, website picker |
| `animation.graphemeEnds` | `engine.text.graphemeEnds` | Legacy characters, Bukkit styled animations, HUD preview and external Kotlin. Offsets still count UTF-16 code units. |
| `parser.IntermediaryLineNode` | `engine.placeholder.Expression` | Animation compilation, parsed lines and MiniMessage preparation |
| `parser.IntermediaryTextNode` | `engine.placeholder.Literal` | Alias evaluation, icons, legacy parser tests and animation previews |
| `parser.IntermediaryVariablePlaceholderNode` | `engine.placeholder.Variable` | Placeholder pipelines, refresh dependencies, configuration and offline validation |
| `parser.IntermediaryAnimationPlaceholderNode` | `engine.placeholder.AnimationCall` | Animation references, Boss bars, diagnostics and the HUD Designer examples |

The four Kotlin aliases already referred to these engine types. The [Core signatures](../minecraft/core/api) remove the old grapheme and colour forwards. Recompile against the engine types. `IntermediaryParsedAnimationLine` retains timing and the selected grammar. Keep legacy parsing for unversioned designs. Opt in explicitly to qualified expressions, including in animation files.

`TitleManagerCoreApi` supplies timelines and Minecraft gradient formatting. Import the underlying `Gradient` and colour functions directly from `@titlemanager/engine`, `@titlemanager/color` or the [Core re-exports](../scripts/contracts/color.mjs). The [plugin](../apps/bukkit-plugin/src/main/kotlin/dev/tarkan/titlemanager/bukkit/context/PlayerContext.kt) and [external animation](../scripts/contracts/consumer/src/commonMain/kotlin/Animation.kt) consume `Animation.flow`. For deterministic playback without coroutines use [Engine Animation](../engine/animation/README.md).

## Update build and test paths

| Earlier path | Current owner and consumers |
| --- | --- |
| `modules/core` | [Minecraft Core](../minecraft/core) owns Minecraft animations and selection. Use `@titlemanager/core` in browser projects. Scripts reading the generated ES module directly now use `TitleManager-minecraft-core.mjs`. |
| `modules/bukkit/defaults` | The [plugin resources](../apps/bukkit-plugin/src/main/resources) hold the original four resource trees. Schema tests, load tests, documentation generation and browser fixtures read them there. JAR paths stay the same. |
| `modules/bukkit` and `modules/nms` | [Bukkit](../platforms/bukkit) owns the API, runtime contracts and adapters. Each legacy NMS factory shares its versioned packet sink package. Service discovery still uses the runtime contract. |
| `apps/hud-simulation`, `apps/load-test` and `modules/hud-*` | [Testing](../testing) owns the simulator, client and load tests. Simulation uses both Paper writer builds because they compile against different server versions. Each writer loads in its own versioned package. |

Use `TitleManagerServices.requireFor(plugin)` to acquire the installed service. The standalone application owns display delivery and `bukkit.plugin.diagnostics`. Only the API library defines `bukkit.api`. Runtime contracts retain `bukkit.diagnostics`.

Server operators can replace the plugin JAR in place. Keep existing settings, including legacy file names, split Welcome files and 2.x migration inputs. The server compatibility matrix and forced adapter selection remain in the [simulation checks](../testing/hud-simulation/MATRIX.md).

For historical measurements use the paths in the measured checkout. The CI benchmark collector accepts either report location. Run [Doctor](../scripts/doctor/README.md) from the candidate. A Git rename preserves an existing detekt finding only when its rule, message and diagnostic source line match.

## Migrate a 2.3.6 plugin

The [2.3.6 v2 API](https://github.com/Puharesource/TitleManager/blob/2.3.6/src/main/kotlin/io/puharesource/mc/titlemanager/api/v2/TitleManagerAPI.kt) is **source and binary incompatible** with 3.0. Updating the server JAR or converting YAML cannot upgrade another plugin's bytecode. Replace `io.puharesource.mc:TitleManager` with the [compile-only Bukkit API](../platforms/bukkit/titles/README.md#use-the-installed-service), migrate the calls and recompile your plugin. Deploy the rebuilt JAR alongside TitleManager 3.0. Keep TitleManager classes out of your own JAR.

The 2.3.6 plugin implemented `io.puharesource.mc.titlemanager.api.v2.TitleManagerAPI`. Remove the cast of `getPlugin("TitleManager")`. For a required dependency, keep `depend: [TitleManager]` in `plugin.yml` and store the result of `TitleManagerServices.requireFor(this)` in your plugin's `onEnable`. Pass your plugin as the owner. For an optional integration use `softdepend: [TitleManager]`, check that TitleManager is enabled before loading integration classes and handle a null result from `findFor(this)`.

| 2.3.6 operation | 3.0 migration |
| --- | --- |
| `sendTitle`, `sendSubtitle`, `sendTitles`, `sendTimings` | Send both lines together with `manager.titles.show(player, title)`. Use a [portable Title](../platforms/bukkit/titles/README.md#use-the-installed-service) with explicit tick phases. A new Title replaces both lines. |
| `sendTitlesWithPlaceholders`, `sendProcessedTitles` | Use `manager.titles.show(player, title, subtitle)` with trusted templates. The string overload accepts an optional `Timing` in milliseconds. Use literal Rich text for untrusted text. |
| `sendActionbar`, `sendActionbarWithPlaceholders` | `manager.actionbars.send(player, message)` interprets legacy formatting and expressions. |
| `setHeader`, `setFooter`, `setHeaderAndFooter` | Keep both lines in your plugin and call `manager.playerLists.show(player, header, footer)`. |
| `giveScoreboard`, `setScoreboardTitle`, `setScoreboardValue`, `removeScoreboardValue` | Keep the layout in your plugin. Show a [Sidebar Definition](../minecraft/sidebar/README.md) with `manager.sidebars.show(player, definition)`. Call `update(definition)` on that session for edits. |
| `clearTitles`, `clearActionbar`, `removeScoreboard` | Save each returned session. Call `close()` on the one you want to end. |
| `replaceText`, `addAnimation`, `toTitleAnimation`, `fromJavaScript` | The installed service has no v2 parser, global animation registry or JavaScript runner. Use trusted templates or port custom logic to the [Placeholder](../engine/placeholder/README.md) and [Animation](../engine/animation/README.md) libraries. |

## Put requests in the Player list template

Earlier 3.0 snapshots could run a second PlaceholderAPI lookup when a nickname in a legacy API Player list contained a token. Now `manager.playerLists.show(player, "%{nick}", "")` shows a nickname such as `%hud_rank%` literally, just like a configured field. To request a rank, put `%{papi:hud_rank|default:Guest}` in the header, footer or an authored alias.

Keep formatting and transformations in the template. Values from players and providers cannot add requests, MiniMessage tags, ampersand colours or transformations. This also applies to Vault group names. A preformatted rank such as `§aGuide` keeps its existing colour. Use structured Rich text for explicit styles.

## Bind installed displays to your plugin

Earlier 3.0 snapshots exposed `TitleManagerApi`, `TitleManagerServices.require(plugin)`, `TitleManagerServices.get(plugin)` and direct Bukkit registration. These entry points have been removed. The Bukkit provider now exposes only owner binding. Replace calls to `TitleManagerProvider.install` or direct service lookup with the installed plugin and its owner-bound API. Recompile after switching to `dev.tarkan.titlemanager.bukkit.api.TitleManagerServices.requireFor(plugin)` or `findFor(plugin)`. Acquire on the server thread in `onEnable`. The handle survives configuration reloads. Reacquire after disable. For transformations needed during startup validation, keep using `TitleManagerServices.transformations(plugin)` in `onLoad`.

The old calls below used `TitleManagerApi`. The replacements start at the returned `TitleManager` object and omit the owner argument. Java uses getters such as `getTitles()` for Kotlin properties.

| Earlier operation | Owner-bound call |
| --- | --- |
| `showTitle(player, title)` | `titles.show(player, title)` for a portable Title with exact ticks |
| `showTitle(player, title, subtitle, timing)` | `titles.show(player, title, subtitle, timing)` for legacy strings with expressions |
| `showTitle(player, richText[, timing])` | `titles.show(player, richText[, timing])` for literal text. Both text overloads accept an optional millisecond `Timing`. |
| `sendActionbar(player, message[, duration])` | `actionbars.send(player, message[, duration])` for a single send, a TitleManager duration or a Kotlin elapsed duration |
| `showActionbar`, `showPersistentActionbar`, `suspendActionbar` | `actionbars.show(player, id)`, `actionbars.showPersistent(player, message)`, `actionbars.suspendFor(player)` |
| `setPlayerListHeaderAndFooter` | `playerLists.show(player, header, footer)` |
| `setSidebar(player, title, lines)` | `sidebars.show(player, title, lines)` keeps the first string at the bottom with visible scores |
| `setSidebar(player, sidebar)` | `sidebars.show(player, sidebar)` starts at the top and hides scores by default |
| `setSidebar(player, definition, inputs)` | `sidebars.show(player, definition[, inputs])` follows the Definition's own ordering |
| `bossBarSupport(player)` | `bossBars.support(player)` for a connection or `bossBars.support()` for the server |
| `showBossBar(player, display)` | `bossBars.show(player, display)` for an independent native bar. Use `bossBarDisplay(...)` in Kotlin for omitted arguments. |
| `showBossBar(owner, player, id, ...)`, `broadcastBossBar(owner, ...)` | `bossBars.show(player, id, ...)`, `bossBars.broadcast(...)` with the same optional audience, settings and linked Countdown |
| `createCountdown(owner, id, duration[, uuid])` | `countdowns.serverWide(id, duration)` or `countdowns.personal(uuid, id, duration)` |
| `createCountdown(owner, id, timing, uuid, policy)` | `countdowns.personal(uuid, id, timing, policy)` or `countdowns.serverWide(id, timing)` for a null UUID and `CONTINUE` |
| `announcements(owner)` | `announcements` for messages and schedules |
| `clearTitle`, `clearActionbar`, `clearPlayerListHeaderAndFooter`, `clearSidebar` | Keep each returned session and call `close()`. There is no global clear. |

A replacement closes the old session. Closing that old handle again or disabling its owner leaves the replacement intact. Native Boss bars can coexist. Each closes independently when its handle closes, its owner stops or its player disconnects.

The [Java integration](../scripts/contracts/consumer/bukkit/src/main/java/JavaPlugin.java) and [Kotlin replacement](../scripts/contracts/consumer/bukkit/src/main/kotlin/KotlinOwnership.kt) exercise all five displays against the [packaged plugin](contracts.md#verify-the-staged-libraries). Run `./gradlew :testing:hud-simulation:test --tests '*InstalledTitleOwnerTest' --tests '*InstalledSidebarTest' --tests '*InstalledBossBarTest'` to inspect client state, packet counts and idle work.

## Compare the plugin archive

On macOS ARM64 with Temurin 25 and Gradle 9.9.4, build each checkout with `./gradlew --offline -I .github/scripts/distribution.init.gradle :apps:bukkit-plugin:distributionInputs`. Use the [distribution comparison](tooling-review.md#compare-the-bukkit-distribution) on those outputs. These measurements compare the immediate predecessor `a3f0514b` with the #814 plugin, including the complexity refactors. They measure downloads only.

| Bytes | Before | After | Change |
| --- | ---: | ---: | ---: |
| JAR | 23,433,777 | 23,434,968 | +1,191 |
| TitleManager classes and package resources, compressed | 3,085,801 | 3,089,203 | +3,402 |
| `javax.inject`, compressed | 1,547 | 0 | −1,547 |
| Kotlin, compressed | 1,765,208 | 1,765,199 | −9 |
| Other resources, compressed | 50,506 | 50,507 | +1 |
| ZIP overhead | 1,549,970 | 1,549,314 | −656 |

Longer adapter and service names and extracted display and authoring helpers account for the change in TitleManager code. The only removed third-party coordinate was `javax.inject:javax.inject:1`, which came through Maven tooling on the server classpath. Dagger was already absent. No external coordinate was added. The Commons Logging bridge remains relocated for SLF4J.

The four default and legacy resource trees, SQLite classes and native files, licenses and notices match byte for byte. Of seven service descriptors, only the runtime factory list changed. All 15 provider classes resolve to archive entries in each build. The [staged consumer check](contracts.md#verify-the-staged-libraries) starts the plugin in MockBukkit. The [Showcase download test](../website/tests/package.spec.ts) consumes a customised ZIP on two simulated versions.
