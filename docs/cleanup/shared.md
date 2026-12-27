# Shared libraries and build cleanup

For [#765](https://github.com/Puharesource/TitleManager/issues/765), the
[detekt pilot](../detekt.md) matched the following 19 existing findings
against `97b38b43`. None were new. The review covers Core, HUD client,
Bukkit API, their tests and build logic. Spotless checks the Gradle Kotlin
scripts separately. This list has no effect on scanner results.

## Bukkit API

`AdventureText.kt` catches `IllegalArgumentException` from shadow validation
and throws a MiniMessage parse exception with the original message. This
preserves the input context but loses the cause (`SwallowedException`).
Check cause propagation and the diagnostic shown to an administrator together
before changing the translation.

## Complexity

These are the individual `CyclomaticComplexMethod` results above 14.
Keep behaviour changes separate from formatting. The last column identifies
what to preserve when revisiting each method.

| Source and method | Score | Review |
| --- | ---: | --- |
| Bukkit API · `AdventureText.toComponent` | 16 | Server surfaces can need both the image and fallback. JSON export skips the wrapper. |
| Bukkit API · `InlineObjects.inlineTags` | 23 | Resolve slots once after MiniMessage splits arguments and report missing values. |
| Core · `MotionPlan.length` | 15 | The per-effect bounds include the ticker's message limit and the overall frame cap. |
| Core · `MotionPlan.frame` | 28 | Tickers ease within each message. Applying easing to the full sequence can skip messages. |
| Core · `MotionPlan.transform` | 83 | Separate individual effects when adding extension points. Compare glyph source indices as well as visible text. |
| Core · `TitleManagerCoreApi.kt` · `render` | 16 | Flush accumulated text with the previous style before a formatting code changes it. |
| Core · `TitleManagerCoreApi.kt` · `formatLegacyGradient` | 20 | Keep the default stops, decoration flags and conflicting colour-space diagnostics together in option tests. |
| Core · `GradientSampler.hueDelta` | 17 | Equal hues and exact half turns need distinct short and long interpolation rules, including rounding tolerance. |
| Core · `TitleManagerSelector.select` | 21 | Compare seeded JVM and JS replays across eligibility changes, repeat avoidance and shuffle resets. |
| HUD · `BossBar.bossBarPacket` | 21 | The fog bit and packet ID depend on protocol version. |
| HUD · `Client.decode` | 19 | A decoder declining a packet must leave the payload available to the next decoder. |
| HUD · `Components.nbtComponent` | 30 | Preserve the nesting limit and reject unsupported field types before descending. |
| HUD · `Components.child` | 17 | A missing colour inherits from the parent, while a reset clears the colour. |
| HUD · `PlayerList.playerListPacket` | 33 | Separate legacy actions from modern flag combinations and retain roster size validation. |
| HUD · `Sidebar.apply` | 18 | Removing an objective clears its scores and can change which Sidebar is visible. |
| HUD · `Sidebar.sidebarPacket` | 50 | Review packet ID tables separately from field decoding, particularly legacy text and modern score resets. |
| HUD · `HudPreview.previewAnimation` | 37 | Check split gradients at grapheme boundaries with the same timing and format. |
| HUD · `Viewer.receive` | 19 | Keep earlier connections inspectable without applying their packets to the current Client. |
