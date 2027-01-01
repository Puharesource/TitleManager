# TitleManager 3.0.0-SNAPSHOT configuration

Use these split files under `plugins/TitleManager/`. Each YAML block is the shipped file.
Keep existing filenames when editing an installation. Fresh installs use the first name in each pair.
- `placeholders.yml` or `placeholder.yml`
- `sidebar.yml` or `scoreboard.yml`
- `announcements.yml` or `announcer.yml`

Use just one populated file per pair. If both contain settings, validation reports both names.
If neither contains settings, TitleManager checks for 2.x migration before creating defaults.
Renaming alone preserves row order and timing.

A star represents a map key such as a world name. Int and Long are whole numbers.
Fresh installs use `schemaVersion: 1` in `config.yml`. The older `configVersion` records release metadata.
An unmarked `config.yml` is a 2.x migration source. Back up the folder before conversion.
Set `formatting.textFormat` in `config.yml`. The default is `minimessage`. An older `advanced.yml` defaults to `legacy`.
Keep aliases, named formats and refresh overrides in `placeholders.yml`. Older `placeholder.yml` also accepts global date and number settings.
Override `textFormat` in an individual feature file. Use `mixed` while moving from ampersand codes to paired tags.
For example, write `title: '<gold><bold>Welcome</bold> %{player}!</gold>'`. Keep animation arguments unchanged.

## Preview legacy text conversion

After any 2.x migration, back up the 3.x folder. Run `java -jar TitleManager.jar ./candidate --text-format=preview` on a copy.
Stop here to cancel. Review each proposed file and warning. After approval, repeat with `--text-format=apply`.
The greeting `&b&lWelcome &f%{player}` becomes `<aqua><bold>Welcome </bold></aqua><white>%{player}</white>`.
A colour change ends bold. Keep player and integration values inside placeholders. Treat their returned text as data.
Keep ambiguous features intact and review the reported paths. Convert one feature by copying just its proposed edits.
Check shared animation frames and aliases before moving a mixed feature to minimessage. YAML highlighting cannot validate tags.

Replay the example as a fresh ZIP with [settings](../examples/rich-text/advanced.yml), [Welcome](../examples/rich-text/welcome.yml),
[Player list](../examples/rich-text/player-list.yml), [Sidebar](../examples/rich-text/sidebar.yml), [Boss bars](../examples/rich-text/boss-bars.yml)
and [styles](../examples/rich-text/styles.yml). Include [status](../examples/rich-text/animations/status.txt),
[rank](../examples/rich-text/animations/rank.txt) and [event](../examples/rich-text/animations/event.txt) under `animations/`.
Compare Alice and Bob before and after conversion. At tick 22, each sees their name in white and a gold exclamation mark on the Actionbar.

## `config.yml`

| Key | Type | Unit | Required |
| --- | --- | --- | --- |
| `schemaVersion` | Int | — | yes |
| `configVersion` | Int | — | no |
| `mode` | InstalledMode | — | no |
| `general` | object | — | no |
| `general.debug` | Boolean | — | no |
| `general.checkForUpdates` | Boolean | — | no |
| `general.updateTrack` | ReleaseTrack | — | no |
| `formatting` | object | — | no |
| `formatting.textFormat` | TextFormat | — | no |
| `formatting.locale` | String | — | no |
| `formatting.dateFormat` | String | — | no |
| `formatting.numberFormat` | object | — | no |
| `formatting.numberFormat.enabled` | Boolean | — | no |
| `formatting.numberFormat.format` | String | — | no |
| `formatting.fontFallbacks` | map of object | — | no |
| `formatting.fontFallbacks.*.font` | String | — | no |
| `formatting.fontFallbacks.*.text` | String | — | no |
| `formatting.fontFallbacks.*.packId` | String | — | no |
| `integrations` | object | — | no |
| `integrations.bungeeCord` | Boolean | — | no |

```yaml
schemaVersion: 1
mode: standard

general:
  debug: false
  checkForUpdates: false
  updateTrack: stable

formatting:
  textFormat: minimessage
  locale: en-US
  dateFormat: "HH:mm"
  numberFormat:
    enabled: true
    format: "#,###.##"

integrations:
  bungeeCord: false
```

## `placeholders.yml`

| Key | Type | Unit | Required |
| --- | --- | --- | --- |
| `aliases` | map of String | — | no |
| `formats` | map of object | — | no |
| `formats.*.pattern` | String | — | yes |
| `formats.*.prefix` | String | — | no |
| `formats.*.suffix` | String | — | no |
| `refreshIntervalsMilliseconds` | map of Long | — | no |
| `refreshIntervals` | map of String | — | no |

```yaml
# Use %{server-label} in any message. Formats apply to numbers.
aliases:
  server-label: Skyhaven
formats:
  whole: {pattern: "#,##0"}
# Example override for a provider you use: {'%{papi:luckperms_prefix}': 5s}
refreshIntervals: {}
```

When you omit keys from an existing file, the plugin uses these values.

```text
aliases: {}
formats: {}
refreshIntervals: {}
```

Older installations can keep the following split settings. Keep global options in one place.

## `advanced.yml`

| Key | Type | Unit | Required |
| --- | --- | --- | --- |
| `configVersion` | Int | — | no |
| `debug` | Boolean | — | no |
| `usingConfig` | Boolean | — | no |
| `usingBungeeCord` | Boolean | — | no |
| `checkForUpdates` | Boolean | — | no |
| `textFormat` | TextFormat | — | no |
| `fontFallbacks` | map of object | — | no |
| `fontFallbacks.*.font` | String | — | no |
| `fontFallbacks.*.text` | String | — | no |
| `fontFallbacks.*.packId` | String | — | no |

```yaml
textFormat: minimessage
debug: false
usingConfig: true
usingBungeeCord: false
checkForUpdates: false
```

When you omit keys from an existing file, the plugin uses these values.

```text
configVersion: 0
debug: false
usingConfig: true
usingBungeeCord: false
checkForUpdates: false
textFormat: "legacy"
fontFallbacks: {}
```

Use `<font:minecraft:uniform>Online</font>` or a pack font such as `<font:myserver:heading>Online</font>` without registration.
For a logo in a private-use character, add `fontFallbacks: {myserver:logo: {text: My Server}}` to advanced.yml.
Set `packId` beside `text` to the required resource pack UUID. Distribute the pack yourself.
A limited adapter or known pack failure uses the default font and substitutes the literal text for each private-use character.
With unknown pack status, capable adapters keep the font. Check glyphs in game even after a successful download.

### Text shadows

In MiniMessage or mixed mode try `<shadow:black:0.8>Welcome <shadow:gold:0.5>%{name}</shadow>!</shadow>`.
The exclamation mark returns to black. Use `<!shadow>☆</!shadow>` to disable the shadow on one symbol.
Named colours and #RRGGBB default to 0.25 opacity. Use 0 to 1 or specify #RRGGBBAA, whose alpha takes precedence.
In styles.yml use `shadow: {color: '#663300', opacity: 0.8}`, `shadow: false` or omit the property to inherit.

Try a pulsing Sidebar with [settings](../examples/shadows/advanced.yml), [styles](../examples/shadows/styles.yml),
[rows](../examples/shadows/sidebar.yml) and two files under `animations/`, [warning](../examples/shadows/animations/warning.txt)
and [recipient](../examples/shadows/animations/recipient.txt). Use these files as the Scenario design directory.
On 1.21.4 the red shadows pulse every ten ticks while the gradient and dot stay fixed. At tick 44 the
warning and name lose their shadows. At tick 54 the warning inherits black and the name returns to the client default.
Replay on 1.21.3 to check the text and colours. Overrides need a compatible adapter and server and client versions
of 1.21.4 or newer. Use `--server-version=1.21.3` to check fallback warnings and fix any colour or opacity errors.
For Java or Kotlin plugins, use `HudText.shadow("#663300", 0.8)` or `TextShadow.disabled()`.
Omit the shadow on the child span to inherit the parent setting.

### Animated icons

Replay [the Sidebar](../examples/mining/sidebar.yml), [icons](../examples/mining/icons.yml) and
[target](../examples/mining/animations/target.txt) together. Use MiniMessage or mixed mode.
Use `<head:%{player}>` for the receiving player or `<head:%{player}:false>` to hide the outer layer.
Give each icon one sprite or head. Use readable fallback text, or `fallback: ''` beside a visible name.
On 1.21.5 Alice sees Diamond at tick 5 and Emerald at tick 25. Native graphics require a compatible
adapter and client from 1.21.9. Leave vanilla item atlases automatic for the move from `minecraft:blocks`
to `minecraft:items` in 1.21.11. Explicit atlases stay fixed. Validate keys offline and verify skins,
live placeholder values and resource pack contents in game.

### Named styles

New standard installations include `styles.yml` and `icons.yml`. In MiniMessage or mixed mode use the same style in several displays.
For example, set `title: '<style:heading>Online</style>'` in sidebar.yml and `header: '<style:heading>Hi <green>%{name}</green>!</style>'` in player-list.yml.
Change the heading color and run `/tm reload` to update both displays. Legacy fields stay unchanged.
Use case-sensitive names with letters, digits, dots, underscores or hyphens. Omitted properties inherit.
Set `bold`, `italic`, `underlined`, `strikethrough` or `obfuscated` to false to disable a decoration.
For a logo, write `footer: "<style:server-logo>\uE000</style>"`. A fallback applies to the whole font and must agree with advanced.yml.

```yaml
styles:
  heading: {color: '#FFD700', bold: true, font: myserver:heading}
  server-logo: {font: myserver:logo, fallback: {font: minecraft:default, text: My Server}}
```

### HUD timing

Set `refreshIntervals` in `placeholders.yml` with quoted keys like `%{papi:luckperms_prefix}`, `%{balance}` or `%{group}` before transformations.
Use `5s` for elapsed time or `100t` for ticks. Keep legacy `refreshIntervalsMilliseconds` in milliseconds and use one map per file.
Review `--placeholders=preview` before using `--placeholders=apply` to back up and convert raw requests and old overrides.
Use `updateInterval: 50ms` for the Player list, Sidebar, Actionbar and Boss bars. Omit `updateIntervalMilliseconds` in the same layout.
Split Welcomes accept `delay: 1.5s` or `delayMilliseconds: 1500`. Use one spelling per root, first join or world.
Bare whole numbers on the new keys count server ticks. At 10 TPS, `delay: 20` takes two seconds. Use `delay: 1s` for elapsed time.
Title phases count client ticks. Use `fadeIn: 20t`, `stay: 40t` and `fadeOut: 20t`. Keep file and inline animation markers like `[20]` unchanged.

## `player-list.yml`

| Key | Type | Unit | Required |
| --- | --- | --- | --- |
| `enabled` | Boolean | — | no |
| `updateInterval` | String | ticks or elapsed | no |
| `updateIntervalMilliseconds` | Long | milliseconds | no |
| `header` | String | — | no |
| `footer` | String | — | no |
| `textFormat` | TextFormat | — | no |
| `worlds` | map of object | — | no |
| `worlds.*.enabled` | Boolean | — | no |
| `worlds.*.updateInterval` | String | ticks or elapsed | no |
| `worlds.*.updateIntervalMilliseconds` | Long | milliseconds | no |
| `worlds.*.header` | String | — | no |
| `worlds.*.footer` | String | — | no |

```yaml
enabled: true
updateInterval: 50ms

# Try ${left-to-right} or ${right-to-left} from animations/ as a divider.
# The glacier gradient in gradients.yml moves one step every 200 ms.
header: "${cgradient:[0;200;0][glacier]<bold>Skyhaven</bold>}"
# Count only players this viewer can see. The clock uses config.yml's dateFormat.
footer: "<gray>Online  <aqua>%{safe-online}</aqua>   <dark_gray>•</dark_gray>   Time  <white>%{server-time}</white></gray>"
```

When you omit keys from an existing file, the plugin uses these values.

```text
enabled: true
updateInterval: "50ms"
header: "\n${shine:[0;2;0][0;25;0][0;25;0][&3;&b]My Server}\n"
footer: "\n<gray>World time: <aqua>%{12h-world-time}</aqua></gray>\n<gray>Server time:\
  \ <aqua>%{server-time}</aqua></gray>\n\n${right-to-left} <gray><aqua>%{safe-online}</aqua>/<aqua>%{max}</aqua>\
  \ Online Players</gray> ${left-to-right}"
textFormat: null
worlds: {}
```

### Override a Player list header

With `schemaVersion: 1` in `config.yml`, the shop keeps the main footer and interval. The arena clears its footer.
The quiet world hides both fields. Omit `worlds` to use the main settings everywhere, including the Nether.

```yaml
header: Lobby
footer: Info
updateInterval: 500ms
worlds:
  shop: {header: Shop}
  arena: {footer: ''}
  quiet: {enabled: false}
```

In older installations each world replaces the whole list. Omitting `worlds` adds a Nether layout. Use `worlds: {}` to remove it.
Before switching to versioned global settings, record each world's effective header, footer, enabled state and interval explicitly.
Include the Nether if used. Check the same worlds after restart.

Missing animations in enabled Player lists and Actionbars or named Actionbar messages block activation. Restore the named file and reload.

## `placeholder.yml`

| Key | Type | Unit | Required |
| --- | --- | --- | --- |
| `locale` | String | — | no |
| `numberFormat` | object | — | no |
| `numberFormat.enabled` | Boolean | — | no |
| `numberFormat.format` | String | — | no |
| `dateFormat` | String | — | no |
| `aliases` | map of String | — | no |
| `formats` | map of object | — | no |
| `formats.*.pattern` | String | — | yes |
| `formats.*.prefix` | String | — | no |
| `formats.*.suffix` | String | — | no |
| `refreshIntervalsMilliseconds` | map of Long | — | no |
| `refreshIntervals` | map of String | — | no |

```yaml
locale: "en-US"
numberFormat:
  enabled: true
  format: "#,###.##"
dateFormat: "EEE, dd MMM yyyy HH:mm:ss z"
aliases: {}
formats: {}
```

## `welcome.yml`

| Key | Type | Unit | Required |
| --- | --- | --- | --- |
| `title` | String | — | no |
| `subtitle` | String | — | no |
| `timings` | object | — | no |
| `timings.fadeIn` | String | ticks or elapsed | no |
| `timings.stay` | String | ticks or elapsed | no |
| `timings.fadeOut` | String | ticks or elapsed | no |
| `delay` | String | ticks or elapsed | no |
| `actionbar` | string or object | — | no |
| `bossBar` | string or object | — | no |
| `enabled` | Boolean | — | no |
| `weight` | Double | — | no |
| `selection` | String | — | no |
| `avoidRepeats` | Boolean | — | no |
| `variants` | map of object | — | no |
| `variants.*.title` | String | — | no |
| `variants.*.subtitle` | String | — | no |
| `variants.*.timings` | object | — | no |
| `variants.*.timings.fadeIn` | String | ticks or elapsed | no |
| `variants.*.timings.stay` | String | ticks or elapsed | no |
| `variants.*.timings.fadeOut` | String | ticks or elapsed | no |
| `variants.*.delay` | String | ticks or elapsed | no |
| `variants.*.actionbar` | string or object | — | no |
| `variants.*.bossBar` | string or object | — | no |
| `variants.*.enabled` | Boolean | — | no |
| `variants.*.weight` | Double | — | no |
| `textFormat` | TextFormat | — | no |
| `actionbarTextFormat` | TextFormat | — | no |
| `firstJoin` | object | — | no |
| `firstJoin.title` | String | — | no |
| `firstJoin.subtitle` | String | — | no |
| `firstJoin.timings` | object | — | no |
| `firstJoin.timings.fadeIn` | String | ticks or elapsed | no |
| `firstJoin.timings.stay` | String | ticks or elapsed | no |
| `firstJoin.timings.fadeOut` | String | ticks or elapsed | no |
| `firstJoin.delay` | String | ticks or elapsed | no |
| `firstJoin.actionbar` | string or object | — | no |
| `firstJoin.bossBar` | string or object | — | no |
| `firstJoin.enabled` | Boolean | — | no |
| `firstJoin.weight` | Double | — | no |
| `firstJoin.selection` | String | — | no |
| `firstJoin.avoidRepeats` | Boolean | — | no |
| `firstJoin.variants` | map of object | — | no |
| `firstJoin.variants.*.title` | String | — | no |
| `firstJoin.variants.*.subtitle` | String | — | no |
| `firstJoin.variants.*.timings` | object | — | no |
| `firstJoin.variants.*.timings.fadeIn` | String | ticks or elapsed | no |
| `firstJoin.variants.*.timings.stay` | String | ticks or elapsed | no |
| `firstJoin.variants.*.timings.fadeOut` | String | ticks or elapsed | no |
| `firstJoin.variants.*.delay` | String | ticks or elapsed | no |
| `firstJoin.variants.*.actionbar` | string or object | — | no |
| `firstJoin.variants.*.bossBar` | string or object | — | no |
| `firstJoin.variants.*.enabled` | Boolean | — | no |
| `firstJoin.variants.*.weight` | Double | — | no |
| `worlds` | map of object | — | no |
| `worlds.*.title` | String | — | no |
| `worlds.*.subtitle` | String | — | no |
| `worlds.*.timings` | object | — | no |
| `worlds.*.timings.fadeIn` | String | ticks or elapsed | no |
| `worlds.*.timings.stay` | String | ticks or elapsed | no |
| `worlds.*.timings.fadeOut` | String | ticks or elapsed | no |
| `worlds.*.delay` | String | ticks or elapsed | no |
| `worlds.*.actionbar` | string or object | — | no |
| `worlds.*.bossBar` | string or object | — | no |
| `worlds.*.enabled` | Boolean | — | no |
| `worlds.*.weight` | Double | — | no |
| `worlds.*.selection` | String | — | no |
| `worlds.*.avoidRepeats` | Boolean | — | no |
| `worlds.*.variants` | map of object | — | no |
| `worlds.*.variants.*.title` | String | — | no |
| `worlds.*.variants.*.subtitle` | String | — | no |
| `worlds.*.variants.*.timings` | object | — | no |
| `worlds.*.variants.*.timings.fadeIn` | String | ticks or elapsed | no |
| `worlds.*.variants.*.timings.stay` | String | ticks or elapsed | no |
| `worlds.*.variants.*.timings.fadeOut` | String | ticks or elapsed | no |
| `worlds.*.variants.*.delay` | String | ticks or elapsed | no |
| `worlds.*.variants.*.actionbar` | string or object | — | no |
| `worlds.*.variants.*.bossBar` | string or object | — | no |
| `worlds.*.variants.*.enabled` | Boolean | — | no |
| `worlds.*.variants.*.weight` | Double | — | no |
| `worlds.*.onJoin` | object | — | no |
| `worlds.*.onJoin.title` | String | — | no |
| `worlds.*.onJoin.subtitle` | String | — | no |
| `worlds.*.onJoin.timings` | object | — | no |
| `worlds.*.onJoin.timings.fadeIn` | String | ticks or elapsed | no |
| `worlds.*.onJoin.timings.stay` | String | ticks or elapsed | no |
| `worlds.*.onJoin.timings.fadeOut` | String | ticks or elapsed | no |
| `worlds.*.onJoin.delay` | String | ticks or elapsed | no |
| `worlds.*.onJoin.actionbar` | string or object | — | no |
| `worlds.*.onJoin.bossBar` | string or object | — | no |
| `worlds.*.onJoin.enabled` | Boolean | — | no |
| `worlds.*.onJoin.weight` | Double | — | no |
| `worlds.*.onJoin.selection` | String | — | no |
| `worlds.*.onJoin.avoidRepeats` | Boolean | — | no |
| `worlds.*.onJoin.variants` | map of object | — | no |
| `worlds.*.onJoin.variants.*.title` | String | — | no |
| `worlds.*.onJoin.variants.*.subtitle` | String | — | no |
| `worlds.*.onJoin.variants.*.timings` | object | — | no |
| `worlds.*.onJoin.variants.*.timings.fadeIn` | String | ticks or elapsed | no |
| `worlds.*.onJoin.variants.*.timings.stay` | String | ticks or elapsed | no |
| `worlds.*.onJoin.variants.*.timings.fadeOut` | String | ticks or elapsed | no |
| `worlds.*.onJoin.variants.*.delay` | String | ticks or elapsed | no |
| `worlds.*.onJoin.variants.*.actionbar` | string or object | — | no |
| `worlds.*.onJoin.variants.*.bossBar` | string or object | — | no |
| `worlds.*.onJoin.variants.*.enabled` | Boolean | — | no |
| `worlds.*.onJoin.variants.*.weight` | Double | — | no |
| `worlds.*.onEnter` | object | — | no |
| `worlds.*.onEnter.title` | String | — | no |
| `worlds.*.onEnter.subtitle` | String | — | no |
| `worlds.*.onEnter.timings` | object | — | no |
| `worlds.*.onEnter.timings.fadeIn` | String | ticks or elapsed | no |
| `worlds.*.onEnter.timings.stay` | String | ticks or elapsed | no |
| `worlds.*.onEnter.timings.fadeOut` | String | ticks or elapsed | no |
| `worlds.*.onEnter.delay` | String | ticks or elapsed | no |
| `worlds.*.onEnter.actionbar` | string or object | — | no |
| `worlds.*.onEnter.bossBar` | string or object | — | no |
| `worlds.*.onEnter.enabled` | Boolean | — | no |
| `worlds.*.onEnter.weight` | Double | — | no |
| `worlds.*.onEnter.selection` | String | — | no |
| `worlds.*.onEnter.avoidRepeats` | Boolean | — | no |
| `worlds.*.onEnter.variants` | map of object | — | no |
| `worlds.*.onEnter.variants.*.title` | String | — | no |
| `worlds.*.onEnter.variants.*.subtitle` | String | — | no |
| `worlds.*.onEnter.variants.*.timings` | object | — | no |
| `worlds.*.onEnter.variants.*.timings.fadeIn` | String | ticks or elapsed | no |
| `worlds.*.onEnter.variants.*.timings.stay` | String | ticks or elapsed | no |
| `worlds.*.onEnter.variants.*.timings.fadeOut` | String | ticks or elapsed | no |
| `worlds.*.onEnter.variants.*.delay` | String | ticks or elapsed | no |
| `worlds.*.onEnter.variants.*.actionbar` | string or object | — | no |
| `worlds.*.onEnter.variants.*.bossBar` | string or object | — | no |
| `worlds.*.onEnter.variants.*.enabled` | Boolean | — | no |
| `worlds.*.onEnter.variants.*.weight` | Double | — | no |

```yaml
# The same greeting runs on first visits and return visits.
textFormat: minimessage
enabled: true
delay: 1s
timings: {fadeIn: 8t, stay: 32t, fadeOut: 10t}
variants:
  greeting:
    title: "${shine:[0;3;0][0;9;0][0;20;0][&b;&f]<bold>Skyhaven</bold>}"
    subtitle: "<white>Welcome, <yellow>%{name}</yellow>!</white>"
    actionbar: {delay: 72t, text: "<gray>Press <aqua>Tab</aqua> for the player list</gray>"}

# A world greeting replaces the main greeting on entry.
worlds:
  world_the_end:
    title: "<light_purple><bold>The End</bold></light_purple>"
    subtitle: "<white>Watch your step, <yellow>%{name}</yellow>!</white>"
    actionbar: {delay: 72t, text: "<gray>Keep an eye on the sky</gray>"}
```

A fresh installation generates `welcome.yml`. Existing split Welcomes stay active until a non-empty `welcome.yml` takes precedence.
Preview an explicit conversion with `--welcome=preview` and compare simulated visits before `--welcome=apply`.
Both split and unified Welcomes wait for the configured delay before starting animations and native Actionbars.
A static Title with zero fades loses the split renderer's extra 20 ticks of stay. Check its end time too.
Use `actionbarTextFormat` to keep a different text format for the inline Actionbar.

Use [one greeting](../examples/welcome/single/welcome.yml) or [named variants](../examples/welcome/variants/welcome.yml).
Keep direct content and `variants` at separate levels. Each enabled variant inherits omitted settings.
Defaults are no delay, Title phases of 20t, 40t and 20t, native Actionbar expiry, weight 1 and `selection: random`.
Choose `sequential` for file order, `shuffle` for one visit per eligible ID per cycle or `weighted` for positive relative weights.
The default `avoidRepeats: true` removes the last choice when another is eligible. Two unequal weights then alternate
and trigger a warning. Set `avoidRepeats: false` for proportional draws. One eligible ID can always repeat.

For the variants example include [Boss bars](../examples/welcome/variants/boss-bars.yml) alongside `welcome.yml`.
A first visit shows the introduction after 1s. Minecraft 1.8 skips the Boss bar. Set `welcomeVariant` to `greeting` in the Scenario
for the returning player to check the Title at 1s and the Actionbar from 5s to 10s. Clear the ID and replay
with a fixed seed to compare all visits. An unavailable override suppresses the greeting for that context.
Disconnecting, changing worlds or reloading cancels pending parts. Only the first delivery advances history,
once per player UUID and effective context. Keep stable IDs when editing. Strategy changes reset cycle progress.

A first visit uses `firstJoin` or the root greeting. A return uses the exact world or the root.
Only configured destinations greet on entry. The [world example](../examples/welcome/world/welcome.yml)
shares the Nether Title between `onJoin` and `onEnter`. Each overrides the Actionbar.
Use `enabled: false` to silence a context without fallback.

## `welcome-title.yml`

| Key | Type | Unit | Required |
| --- | --- | --- | --- |
| `enabled` | Boolean | — | no |
| `delay` | String | ticks or elapsed | no |
| `delayMilliseconds` | Long | milliseconds | no |
| `title` | String | — | no |
| `subtitle` | String | — | no |
| `fadeIn` | String | client ticks | no |
| `stay` | String | client ticks | no |
| `fadeOut` | String | client ticks | no |
| `textFormat` | TextFormat | — | no |
| `firstJoin` | object | — | no |
| `firstJoin.enabled` | Boolean | — | no |
| `firstJoin.delay` | String | ticks or elapsed | no |
| `firstJoin.delayMilliseconds` | Long | milliseconds | no |
| `firstJoin.title` | String | — | no |
| `firstJoin.subtitle` | String | — | no |
| `firstJoin.fadeIn` | String | client ticks | no |
| `firstJoin.stay` | String | client ticks | no |
| `firstJoin.fadeOut` | String | client ticks | no |
| `worlds` | map of object | — | no |
| `worlds.*.enabled` | Boolean | — | no |
| `worlds.*.delay` | String | ticks or elapsed | no |
| `worlds.*.delayMilliseconds` | Long | milliseconds | no |
| `worlds.*.title` | String | — | no |
| `worlds.*.subtitle` | String | — | no |
| `worlds.*.fadeIn` | String | client ticks | no |
| `worlds.*.stay` | String | client ticks | no |
| `worlds.*.fadeOut` | String | client ticks | no |

```yaml
enabled: true
delay: 1s
title: "Welcome to My Server"
subtitle: "Hope you enjoy your stay"
fadeIn: 20t
stay: 40t
fadeOut: 20t
firstJoin:
  enabled: true
  delay: 1s
  title: "Welcome to My Server"
  subtitle: "Hope you enjoy your stay"
  fadeIn: 20t
  stay: 40t
  fadeOut: 20t
worlds:
  "world_nether":
    enabled: true
    delay: 1s
    title: "${shine:[0;2;0][&4;&c]Welcome to My Server}"
    subtitle: "<red>Hope you enjoy your stay</red>"
    fadeIn: 20t
    stay: 40t
    fadeOut: 20t

  "world_the_end":
    enabled: true
    delay: 1s
    title: "<dark_purple>Welcome to the End!</dark_purple>"
    subtitle: "<light_purple>Hope you enjoy your stay</light_purple>"
    fadeIn: 20t
    stay: 40t
    fadeOut: 20t
```

When you omit keys from an existing file, the plugin uses these values.

```text
enabled: true
delay: "1000ms"
title: "Welcome to My Server"
subtitle: "Hope you enjoy your stay"
fadeIn: "20t"
stay: "40t"
fadeOut: "20t"
textFormat: null
firstJoin:
  enabled: true
  delay: "1000ms"
  title: "Welcome to My Server"
  subtitle: "Hope you enjoy your stay"
  fadeIn: "20t"
  stay: "40t"
  fadeOut: "20t"
worlds:
  "nether-world":
    enabled: true
    delay: "1000ms"
    title: "Welcome to My Server"
    subtitle: "Hope you enjoy your stay"
    fadeIn: "20t"
    stay: "40t"
    fadeOut: "20t"
```

## `actionbar.yml`

| Key | Type | Unit | Required |
| --- | --- | --- | --- |
| `textFormat` | TextFormat | — | no |
| `enabled` | Boolean | — | no |
| `updateInterval` | String | ticks or elapsed | no |
| `updateIntervalMilliseconds` | Long | milliseconds | no |
| `text` | String | — | no |
| `worlds` | map of object | — | no |
| `worlds.*.enabled` | Boolean | — | no |
| `worlds.*.updateInterval` | String | ticks or elapsed | no |
| `worlds.*.updateIntervalMilliseconds` | Long | milliseconds | no |
| `worlds.*.text` | String | — | no |
| `worlds.*.animationMode` | ActionbarAnimationMode | — | no |
| `animationMode` | ActionbarAnimationMode | — | no |
| `messages` | map of object | — | no |
| `messages.*.text` | String | — | yes |
| `messages.*.duration` | TitleManagerDuration | ticks or elapsed | no |
| `messages.*.persistent` | Boolean | — | no |
| `messages.*.expiration` | Expiration | — | no |
| `messages.*.animationMode` | ActionbarAnimationMode | — | no |

```yaml
# The background is independent of Welcome messages, commands and API sends.
enabled: false
updateInterval: 50ms
text: "<aqua>%{name}</aqua> <gray>|</gray> <white>%{ping}ms</white>"
# Worlds inherit omitted settings.
worlds:
  world_nether:
    text: "<red>The Nether</red> <gray>|</gray> <white>%{ping}ms</white>"
  world_the_end:
    enabled: false
```

When you omit keys from an existing file, the plugin uses these values.

```text
textFormat: null
enabled: false
updateInterval: "50ms"
text: "%{name} | %{ping}ms"
worlds: {}
animationMode: "loop"
messages: {}
```

The Background Actionbar is off by default. Worlds inherit enabled, text and the positive update interval.
Worlds also inherit `animationMode: loop`. Set `animationMode: hold` to keep the last frame and refresh its placeholders.
A hidden background advances without sending frames. It returns with the current frame and fresh values.
Set enabled to true in just one world to show it there. Commands, Welcomes and API sends work independently.
Define named foreground messages under `messages`. For example, `reward: {text: 'Thanks %{name}!', duration: 3s}`.
Set a positive `duration` with optional `expiration: clear` or `fade`, or use `persistent: true`. Omit both for native expiry.
Only timed and persistent messages support `animationMode: loop` or `hold`.
Send one with `/tm actionbar show Alice reward` or override its duration once with `/tm actionbar bc -message=reward -duration=10s`.
Use `/tm actionbar list`, `active Alice`, `clear Alice` or `clearall` to inspect and clear foreground messages.

Try the [background and reward](../examples/actionbar/actionbar.yml) with its [animation](../examples/actionbar/animations/status.txt),
[delayed Welcome](../examples/actionbar/welcome-actionbar.yml) and [schedule](../examples/actionbar/announcements.yml).
In the Scenario, set Bob’s ping to 33 at tick 30. At tick 46 the reward switches directly to `world · 33 ms`.
Set `actionbarSuspended` to true on a player step. Deadlines still advance while output is suspended.

## `boss-bars.yml`

| Key | Type | Unit | Required |
| --- | --- | --- | --- |
| `textFormat` | TextFormat | — | no |
| `enabled` | Boolean | — | no |
| `updateInterval` | String | ticks or elapsed | no |
| `updateIntervalMilliseconds` | Long | milliseconds | no |
| `maxVisibleBars` | Int | — | no |
| `bars` | map of object | — | no |
| `bars.*.enabled` | Boolean | — | no |
| `bars.*.type` | BossBarType | — | no |
| `bars.*.duration` | TitleManagerDuration | ticks or elapsed | no |
| `bars.*.order` | Int | — | no |
| `bars.*.mandatory` | Boolean | — | no |
| `bars.*.text` | String | — | yes |
| `bars.*.color` | String | — | no |
| `bars.*.style` | String | — | no |
| `bars.*.progress` | percentage, source or object | — | no |
| `bars.*.progress.value` | String | — | no |
| `bars.*.progress.current` | String | — | no |
| `bars.*.progress.max` | String | — | no |
| `bars.*.progress.countdown` | String | — | no |
| `bars.*.progress.follow` | Boolean | — | no |
| `bars.*.progress.inverted` | Boolean | — | no |
| `bars.*.progress.transition` | TitleManagerDuration | ticks or elapsed | no |
| `bars.*.effects` | object | — | no |
| `bars.*.effects.darkenSky` | Boolean | — | no |
| `bars.*.effects.playMusic` | Boolean | — | no |
| `bars.*.effects.fog` | Boolean | — | no |
| `bars.*.worlds` | map of object | — | no |
| `bars.*.worlds.*.enabled` | Boolean | — | no |
| `bars.*.worlds.*.order` | Int | — | no |
| `bars.*.worlds.*.mandatory` | Boolean | — | no |
| `bars.*.worlds.*.text` | String | — | no |
| `bars.*.worlds.*.color` | String | — | no |
| `bars.*.worlds.*.style` | String | — | no |
| `bars.*.worlds.*.progress` | percentage, source or object | — | no |
| `bars.*.worlds.*.progress.value` | String | — | no |
| `bars.*.worlds.*.progress.current` | String | — | no |
| `bars.*.worlds.*.progress.max` | String | — | no |
| `bars.*.worlds.*.progress.countdown` | String | — | no |
| `bars.*.worlds.*.progress.follow` | Boolean | — | no |
| `bars.*.worlds.*.progress.inverted` | Boolean | — | no |
| `bars.*.worlds.*.progress.transition` | TitleManagerDuration | ticks or elapsed | no |
| `bars.*.worlds.*.effects` | object | — | no |
| `bars.*.worlds.*.effects.darkenSky` | Boolean | — | no |
| `bars.*.worlds.*.effects.playMusic` | Boolean | — | no |
| `bars.*.worlds.*.effects.fog` | Boolean | — | no |

```yaml
# Enable persistent bars here. Start the others with /tm bossbar broadcast -bar=server-capacity or -bar=double-xp.
enabled: false
bars:
  server-info:
    type: persistent
    order: 30
    text: "<aqua>Welcome to Skyhaven,</aqua> <white>%{name}</white>"
    color: blue
    style: solid
    progress: 100
  server-capacity:
    type: controlled
    order: 40
    text: "${left-to-right} %{safe-online}/%{max} online"
    color: green
    style: segmented-10
    progress: { current: "%{safe-online}", max: "%{max}" }
  double-xp:
    type: timed
    order: 20
    duration: 10m
    text: "<yellow><bold>Double XP</bold></yellow>"
    color: yellow
    progress: remaining
```

When you omit keys from an existing file, the plugin uses these values.

```text
textFormat: null
enabled: false
updateInterval: "50ms"
maxVisibleBars: null
bars: {}
```

Set `enabled: true` in `boss-bars.yml` to start persistent bars and follow Countdowns automatically in standard mode.
With `schemaVersion: 1` in `config.yml`, commands, integrations, Welcomes and Announcements can request timed or controlled bars even with automatic bars off.
For example, use `/tm bb show Alice double-xp`. The bar's own switch, player preferences and server support still apply.
Before migration, keep `usingConfig: true` in `advanced.yml` and `enabled: true` in `boss-bars.yml` for named requests.
Start the animated capacity meter with `/tm bb bc -bar=server-capacity` and the ten-minute event with `/tm bb bc -bar=double-xp`.
Use `/tm bb remove server-capacity` to end the meter. Verify live counts in game after offline validation.
For a Replay, combine the [settings](../examples/boss-bars/advanced.yml), [bars](../examples/boss-bars/boss-bars.yml),
[schedule](../examples/boss-bars/announcements.yml) and [Welcome](../examples/boss-bars/welcome-title.yml).
On 1.20.4, Race has 75% left at tick 22. Set `pluginBossBar` to true on a player step.
Quest stays at 50% when Race and fog disappear at tick 82. Check sound effects in game.
Use `type: persistent` (default), plain or formatted text and a percentage from 0 to 100. Only timed bars take a positive duration.
By default, timed and controlled bars wait for activation. Use `type: timed` with `duration: 10m` and `progress: remaining` for a draining bar.
Use `20t` for server ticks or `1s` for elapsed time. Omit duration for `type: controlled` to keep the bar until stopped.
Reconnection and reload preserve deadlines. A restart discards temporary bars.
For a named Countdown in `countdowns.yml`, use `text: "Time left %{countdown:event}"` and `progress: {countdown: event}` to read its remaining percentage. Add `inverted: true` for elapsed percentage.
Only `type: controlled` with no duration can use `progress: {countdown: event, follow: true}` to appear on start, freeze on pause and disappear on cancellation, reset or completion.
Set `progress: '%{xp-percentage}'` for a live percentage or `progress: {current: '%{online}', max: '%{max}'}` for capacity.
For health use `progress: {current: '%{health}', max: '%{max-health}', transition: 300ms}`. Supply raw numbers without a percent sign.
Use `elapsed` to fill over a timed bar's lifetime. Reverse any source with `inverted: true`, for example `progress: {value: 75, inverted: true}`.
Use placeholders or animation files independently for text, color, style and progress. For `color: '${event-colors}'`, write `[20]green` and `[20]blue` on separate lines in `animations/event-colors.txt`.
Transitions default to off. Live values clamp to 0–100. Invalid frames retain the last good property. Check `/tm diagnostics` for the setting.
Choose pink, blue, red, green, yellow, purple or white. Styles are solid, segmented-6, segmented-10, segmented-12 and segmented-20.
Lower `order` values come first. The default is 0 and ties keep configuration order.
Omit `maxVisibleBars` for no limit. Bars with `mandatory: true` reserve slots and stay visible beyond the limit or when players hide optional bars.
Use `worlds: {world_nether: {color: red}, world_the_end: {enabled: false}}` on a bar to inherit other settings. Hidden bars keep time and contribute no effects.
Effects default to off. Minecraft 1.8 skips Boss bars. Fog and music are linked on 1.9 through 1.13.0.

## `welcome-actionbar.yml`

| Key | Type | Unit | Required |
| --- | --- | --- | --- |
| `enabled` | Boolean | — | no |
| `delay` | String | ticks or elapsed | no |
| `delayMilliseconds` | Long | milliseconds | no |
| `title` | String | — | no |
| `duration` | TitleManagerDuration | ticks or elapsed | no |
| `textFormat` | TextFormat | — | no |
| `firstJoin` | object | — | no |
| `firstJoin.enabled` | Boolean | — | no |
| `firstJoin.delay` | String | ticks or elapsed | no |
| `firstJoin.delayMilliseconds` | Long | milliseconds | no |
| `firstJoin.title` | String | — | no |
| `firstJoin.duration` | TitleManagerDuration | ticks or elapsed | no |
| `worlds` | map of object | — | no |
| `worlds.*.enabled` | Boolean | — | no |
| `worlds.*.delay` | String | ticks or elapsed | no |
| `worlds.*.delayMilliseconds` | Long | milliseconds | no |
| `worlds.*.title` | String | — | no |
| `worlds.*.duration` | TitleManagerDuration | ticks or elapsed | no |

```yaml
enabled: true
delay: 1s
title: "Welcome to My Server"
firstJoin:
  enabled: true
  delay: 1s
  title: "Welcome to My Server"
worlds:
  "world_the_end":
    enabled: true
    delay: 1s
    title: "${shine:[0;2;0][&5;&d]Welcome to My Server}"
```

When you omit keys from an existing file, the plugin uses these values.

```text
enabled: true
delay: "1000ms"
title: "Welcome to My Server"
duration: null
textFormat: null
firstJoin:
  enabled: true
  delay: "1000ms"
  title: "Welcome to My Server"
  duration: null
worlds:
  "nether-world":
    enabled: true
    delay: "1000ms"
    title: "Welcome to My Server"
    duration: null
```

Use positive lifetimes. The validator accepts `duration: 20t` for server ticks or `duration: 1m30s` for elapsed time. Bare whole numbers count ticks.
At 10 TPS, `/tm actionbar msg -duration=20t Alice Ready` lasts two seconds and `/tm actionbar msg -duration=1s Bob Ready` lasts one.
Timed Actionbars clear by default. Add `-expiration=fade` to let Minecraft remove the message three seconds after its last refresh.
Use `/tm actionbar bc -persistent Maintenance` to keep a message visible until cleared or replaced. Omit lifetime flags for native expiry.
Timed and persistent commands loop by default. Add `-animationMode=hold` to keep the final frame.
Keep legacy units. `delayMilliseconds: 20` means 20 milliseconds. Legacy Announcer `interval: 1` schedules 20 server ticks, even at 10 TPS.
Set `duration` separately at the root, under `firstJoin` or in a world. Omit it for native expiry.
With `delay: 2s` and `duration: 5s`, the current Actionbar stays visible for two seconds before the five-second Welcome. The current background then returns.
Players can toggle Welcomes with `/tm actionbar toggle welcome` or `/tm actionbar toggle` and the background with `/tm actionbar toggle persistent`.

## `sidebar.yml`

| Key | Type | Unit | Required |
| --- | --- | --- | --- |
| `enabled` | Boolean | — | no |
| `updateInterval` | String | ticks or elapsed | no |
| `updateIntervalMilliseconds` | Long | milliseconds | no |
| `title` | String | — | no |
| `content` | String | — | no |
| `rows` | list of strings or objects | — | no |
| `rows[].text` | String | — | no |
| `rows[].value` | String | — | no |
| `rows[].showScore` | Boolean | — | no |
| `rows[].scoreStyle` | String | — | no |
| `rows[].fallback` | String | — | no |
| `showScores` | Boolean | — | no |
| `scoreStyle` | String | — | no |
| `schemaVersion` | Int | — | no |
| `configVersion` | Int | — | no |
| `textFormat` | TextFormat | — | no |
| `worlds` | map of object | — | no |
| `worlds.*.enabled` | Boolean | — | no |
| `worlds.*.updateInterval` | String | ticks or elapsed | no |
| `worlds.*.updateIntervalMilliseconds` | Long | milliseconds | no |
| `worlds.*.title` | String | — | no |
| `worlds.*.content` | String | — | no |
| `worlds.*.rows` | list of strings or objects | — | no |
| `worlds.*.rows[].text` | String | — | no |
| `worlds.*.rows[].value` | String | — | no |
| `worlds.*.rows[].showScore` | Boolean | — | no |
| `worlds.*.rows[].scoreStyle` | String | — | no |
| `worlds.*.rows[].fallback` | String | — | no |
| `worlds.*.showScores` | Boolean | — | no |
| `worlds.*.scoreStyle` | String | — | no |
| `worlds.*.inheritScoreStyle` | Boolean | — | no |

```yaml
enabled: true
updateInterval: 50ms
# Pause between passes so the heading rests while players read the rows.
title: "${shine:[0;3;0][0;25;0][0;25;0][&b;&f]<bold>Status</bold>}"

# Values align on the right. Older servers show them beside each label.
showScores: false
rows:
  - {text: "<gray>Player</gray>", value: "<white>%{name}</white>"}
  - {text: "<gray>Online</gray>", value: "<aqua>%{safe-online}</aqua>"}
  - {text: "<gray>Time</gray>", value: "<white>%{server-time}</white>"}
```

Use at most 15 rows, counting repeated and blank entries. Choose one layout per world.
Use `schemaVersion: 1` for the Sidebar format or omit the key to keep existing behaviour. Keep legacy `configVersion` metadata separate.
The main Sidebar defaults to 50 milliseconds between updates.
Write `rows` top first. A string is shorthand for `text`.
`showScores` — Show ordering numbers where supported. Defaults to true for content and false for rows.
Set `showScore` on a row to override `showScores`. Worlds inherit settings and replace whole row lists.
For example, `rows: [Top, '', Bottom]` reserves a blank line. Use `rows: []` to clear the list in one world.
Legacy `content` starts at the bottom and replaces the whole layout per world.
Omitting `worlds` keeps the legacy Nether override for `content` only.
Applying a conversion saves the original as `sidebar.yml.backup` or `scoreboard.yml.backup`, adding a number if needed.
Preview with `--sidebar-rows=preview` before using `--sidebar-rows=apply`. A world can set `inheritScoreStyle: false` to keep native numbers under a styled main layout.

### Preview a design with an optional provider

Use namespace:name under extensions. Missing providers produce an extension.unavailable warning. Their settings are preserved without evaluation.
Zip [the Dispatch Sidebar](../examples/dispatch/sidebar.yml) at the root and [its animation](../examples/dispatch/animations/route.txt) under `animations/`.
Preview on 1.20.4. Alice and Bob see their own names. The Route value shows East at tick 10 and West at tick 30.
Keep `dispatch:map` and its comments intact. Only its provider knows how to interpret the marker.
Removing `animations/route.txt` causes an `animation.missing` error because a Sidebar row uses it.

## `gradients.yml`

| Key | Type | Unit | Required |
| --- | --- | --- | --- |
| `gradients` | map of object | — | yes |
| `gradients.*.colorSpace` | String | — | yes |
| `gradients.*.precision` | Int | — | yes |
| `gradients.*.colors` | list of String | — | yes |

```yaml
# Use a name in ${cgradient:[glacier]Skyhaven} or ${cycle:glacier}.
gradients:
  glacier:
    colorSpace: OKLCH
    precision: 16
    colors: ['#63ffde', '#68daff', '#a8a2ff']

  sunset:
    colorSpace: 'HSL'
    precision: 100
    colors:
      - '#833AB4'
      - '#FD1D1D'
      - '#FCB045'

  sublime-vivid:
    colorSpace: 'HSL'
    precision: 100
    colors:
      - '#FC466B'
      - '#3F5EFB'

  pink-flavour:
    colorSpace: 'HSL'
    precision: 100
    colors:
      - '#800080'
      - '#ffc0cb'

  orange-fun:
    colorSpace: 'HSL'
    precision: 100
    colors:
      - '#fc4a1a'
      - '#f7b733'

  argon:
    colorSpace: 'HSL'
    precision: 100
    colors:
      - '#03001e'
      - '#7303c0'
      - '#ec38bc'
      - '#fdeff9'

  rainbow:
    colorSpace: 'HSL Long'
    precision: 100
    colors:
      - '#FF0000'
      - '#FF0001'

  aurora:
    colorSpace: 'OKLCH Long'
    precision: 100
    colors:
      - '#ff6a90'
      - 'oklch(80% .3 160)'
```

## `styles.yml`

| Key | Type | Unit | Required |
| --- | --- | --- | --- |
| `styles` | map of object | — | yes |
| `styles.*.color` | String | — | no |
| `styles.*.font` | String | — | no |
| `styles.*.bold` | Boolean | — | no |
| `styles.*.italic` | Boolean | — | no |
| `styles.*.underlined` | Boolean | — | no |
| `styles.*.strikethrough` | Boolean | — | no |
| `styles.*.obfuscated` | Boolean | — | no |
| `styles.*.shadow` | false or object | — | no |
| `styles.*.shadow.color` | String | — | yes |
| `styles.*.shadow.opacity` | Double | — | no |
| `styles.*.fallback` | object | — | no |
| `styles.*.fallback.font` | String | — | no |
| `styles.*.fallback.text` | String | — | no |
| `styles.*.fallback.packId` | String | — | no |

```yaml
# Reuse a style in MiniMessage with <style:accent>News</style>.
styles:
  accent: {color: aqua, bold: true}
  label: {color: gray}
```

## `icons.yml`

| Key | Type | Unit | Required |
| --- | --- | --- | --- |
| `icons` | map of object | — | yes |
| `icons.*.sprite` | String | — | no |
| `icons.*.head` | String | — | no |
| `icons.*.atlas` | String | — | no |
| `icons.*.fallback` | String | — | no |

```yaml
# Use <icon:diamond> in MiniMessage. Older clients see the fallback text.
icons:
  diamond: {sprite: item/diamond, fallback: Diamond}
```

## `announcements.yml`

| Key | Type | Unit | Required |
| --- | --- | --- | --- |
| `textFormat` | TextFormat | — | no |
| `enabled` | Boolean | — | no |
| `announcements` | map of object | — | no |
| `announcements.*.interval` | Long | seconds | no |
| `announcements.*.timings` | object | — | no |
| `announcements.*.timings.fadeIn` | String | client ticks | no |
| `announcements.*.timings.stay` | String | client ticks | no |
| `announcements.*.timings.fadeOut` | String | client ticks | no |
| `announcements.*.titles` | list of String | — | no |
| `announcements.*.actionbar` | list of String | — | no |
| `messages` | map of object | — | no |
| `messages.*.title` | String | — | no |
| `messages.*.subtitle` | String | — | no |
| `messages.*.timings` | object | — | no |
| `messages.*.timings.fadeIn` | String | ticks or elapsed | no |
| `messages.*.timings.stay` | String | ticks or elapsed | no |
| `messages.*.timings.fadeOut` | String | ticks or elapsed | no |
| `messages.*.delay` | String | ticks or elapsed | no |
| `messages.*.actionbar` | string or object | — | no |
| `messages.*.bossBar` | string or object | — | no |
| `messages.*.chat` | list of string or object | — | no |
| `schedules` | map of object | — | no |
| `schedules.*.enabled` | Boolean | — | no |
| `schedules.*.interval` | String | ticks or elapsed | yes |
| `schedules.*.initialDelay` | String | ticks or elapsed | no |
| `schedules.*.selection` | String | — | no |
| `schedules.*.avoidRepeats` | Boolean | — | no |
| `schedules.*.persistSelection` | Boolean | — | no |
| `schedules.*.defaults` | object | — | no |
| `schedules.*.defaults.title` | String | — | no |
| `schedules.*.defaults.subtitle` | String | — | no |
| `schedules.*.defaults.timings` | object | — | no |
| `schedules.*.defaults.timings.fadeIn` | String | ticks or elapsed | no |
| `schedules.*.defaults.timings.stay` | String | ticks or elapsed | no |
| `schedules.*.defaults.timings.fadeOut` | String | ticks or elapsed | no |
| `schedules.*.defaults.delay` | String | ticks or elapsed | no |
| `schedules.*.defaults.actionbar` | string or object | — | no |
| `schedules.*.defaults.bossBar` | string or object | — | no |
| `schedules.*.messages` | list of string or object | — | yes |

```yaml
# Enable automatic schedules only when the messages are ready to broadcast.
# Named messages remain available to commands even when scheduling is off.
enabled: false

messages:
  welcome:
    title: "<aqua><bold>Skyhaven</bold></aqua>"
    subtitle: "<white>Welcome, %{name}!</white>"
    actionbar: "<gray>Invite a friend to explore with you</gray>"
  reminder:
    title: "<yellow><bold>Build together</bold></yellow>"
    subtitle: "<white>Respect other builds</white>"
    actionbar: "<aqua>Leave a sign by your creations</aqua>"

schedules:
  example:
    interval: 60s
    defaults:
      timings:
        fadeIn: 20t
        stay: 40t
        fadeOut: 20t
    messages:
      - welcome
      - reminder
```

When you omit keys from an existing file, the plugin uses these values.

```text
textFormat: null
enabled: false
announcements: {}
messages: {}
schedules: {}
```

Enable `schedules` with top-level `enabled: true` for automatic Titles, Actionbars and Boss bars. Disable individual schedules with `enabled: false`.
Each schedule waits one `interval` before starting unless you set `initialDelay`. Use `0s` to start immediately. Intervals run between starts.
On an empty server the timer continues without selecting an entry. Simultaneous schedules run in file order.
Choose `sequential` (default), `random`, `shuffle` or `weighted` for each schedule. A positive finite `weight` defaults to 1.
With two entries, `avoidRepeats: true` forces alternation after the first draw. Keep it off for a 90/10 split.
Reload keeps history. For restarts use `persistSelection: true` and stable IDs. Give repeated references distinct IDs and name inline entries before reordering.
Run `/tm announce preview event` or `/tm ann preview -schedule=promotions event`, even with scheduling off.
A schedule entry can be a name, an inline message or an object with `reference` and overrides. Give inline entries an `id` or preview by position, such as `#2`.
Use `actionbar: {reference: reward, duration: 5s}` for a named message from `actionbar.yml` with a local duration. `actionbar: reward` displays the literal text.
Inline and named Actionbars accept the same lifetime, expiration and animation settings. Replacing an Actionbar leaves the Title running.
Inherit `defaults`, then the message, then local overrides. Use `20t` or `1s` for durations. Bare numbers count ticks in the new fields.
Use a short Actionbar string or `{text: Hi, delay: 2s, duration: 5s}`.
Use `bossBar: double-xp`, `bossBar: {text: Hi, duration: 5s}` or `bossBar: {reference: double-xp, duration: 30s}`.
Override `text`, `color`, `style`, `progress` and `duration` locally. Omit duration for a controlled bar. A bar with `follow: true` requires an active Countdown and cannot have a duration.
Global bars include late arrivals at current progress. Scoped sends keep their original audience. Minecraft 1.8 skips the bar and keeps supported displays.
The validator also checks Countdown milestone, completion and cancellation messages. Private previews show Titles, subtitles, Actionbars and Boss bars with their configured delays.
Reload keeps the next activation and applies new text then. A changed interval starts over. A new schedule uses its initial delay.
Removing a schedule drops pending sends and lets visible displays finish. Legacy rotations restart at the first pair after a full interval.

Replay Quest with the [schedule](../examples/announcements/announcements.yml),
[personal Countdown](../examples/announcements/countdowns.yml), [background](../examples/announcements/actionbar.yml),
[Boss bar](../examples/announcements/boss-bars.yml) and [settings](../examples/announcements/advanced.yml).
Include the disabled [Welcome Title](../examples/announcements/welcome-title.yml), [Welcome Actionbar](../examples/announcements/welcome-actionbar.yml),
[Player list](../examples/announcements/player-list.yml) and [Sidebar](../examples/announcements/sidebar.yml).
At tick 16 run `/tm cd start -player=Alice challenge`. At tick 23 use `/tm ann cancel quests`.
Alice keeps her personal message while Bob returns to Lobby. Use `/tm ann pause quests` to hold future activations.

For a separate rotation replay, pause `quests` before tick 10. Run `/tm ann pause tours` and privately preview `/tm ann preview -schedule=tours exit`.
Everyone sees Gate on `/tm ann next tours`. Run `/tm cd start -player=Bob orientation`. Only Bob sees Guide. Resume tours to see Map after 40 ticks.
The `news` schedule uses `selection: weighted` with the same definitions and its own history. Each player sees their name in the shared choice.

For explicit conversion, preview with `--announcements=preview` and compare every pair. Keep `interval: 60` as `60s` and `fadeIn: 20` as `20t`.
Use `--announcements=apply` after review. The original stays beside the selected file with a `.backup` suffix, then `.backup-1` and so on.
At 10 TPS the legacy minute takes 120 seconds. The converted interval takes 60 seconds, subject to the next update.

For each legacy announcement, omitted keys use these values.

```text
interval: 60
timings:
  fadeIn: "20t"
  stay: "40t"
  fadeOut: "20t"
titles: []
actionbar: []
```

## `countdowns.yml`

| Key | Type | Unit | Required |
| --- | --- | --- | --- |
| `countdowns` | map of object | — | no |
| `countdowns.*.duration` | String | ticks or elapsed | no |
| `countdowns.*.deadline` | String | — | no |
| `countdowns.*.startsAt` | String | — | no |
| `countdowns.*.timezone` | String | — | no |
| `countdowns.*.start` | String | — | no |
| `countdowns.*.scope` | String | — | no |
| `countdowns.*.onDisconnect` | String | — | no |
| `countdowns.*.persistent` | Boolean | — | no |
| `countdowns.*.format` | String | — | no |
| `countdowns.*.inactiveText` | String | — | no |
| `countdowns.*.completedText` | String | — | no |
| `countdowns.*.milestones` | map of string or object | — | no |
| `countdowns.*.onComplete` | string or object | — | no |
| `countdowns.*.onCancel` | string or object | — | no |
| `adHocRetention` | String | ticks or elapsed | no |
| `textFormat` | TextFormat | — | no |

```yaml
# Replace the empty map below with named timers. For example:
# countdowns:
#   double-xp: { duration: 2h, start: automatic, format: compact }
#   christmas:
#     deadline: "2027-12-24T18:00:00"
#     timezone: Europe/Copenhagen
countdowns: {}
```

Use one positive `duration` or one `deadline` per Countdown. Bare durations count server ticks.
Set `milestones` to positive, distinct durations on the same clock, each with a message such as `5s: {actionbar: Soon}`.
For a reusable Announcement, define `messages: {warning: {title: Soon}}` in `announcements.yml` and use `milestones: {5s: warning}` in a Countdown.
Use `onComplete: {reference: warning, title: Done}` or `onCancel: {title: Stopped}`. Overrides apply only to that delivery. Schedules can stay disabled.
Personal messages go only to the timer's player. Delays start at the crossing. Reload updates future messages on active timers.
Only the latest crossed warning appears. Extending above its threshold arms it again. Restoring a timer skips offline warnings and completions.
Use `onComplete` at zero and `onCancel` for early cancellation. Reset sends neither. Countdowns cannot run commands.
Server-wide timers use `scope: global`. Durations default to `start: manual` and deadlines to `start: automatic`.
Give each timestamp an offset or set `timezone`. Use `startsAt` before the deadline to measure progress from a fixed origin.
Automatic personal timers start on join unless the player already has a running or paused instance. Reload keeps existing runs.
Use `persistent: true` to restore a relative timer after shutdown. Offline time advances running elapsed timers and deadlines only.
Set `adHocRetention` at the root to keep ended ad hoc runs for a duration (default `5m`). Never include `countdown-state.json` in a design.
Only `scope: player` accepts `onDisconnect`. Choose `continue` (default), `cancel` or, for durations, `pause`.
A disconnect pause resumes on return. A manual pause stays in effect. Continuing timers can expire offline.
Use `format: mm:ss` (default), `compact`, `verbose` or a duration pattern. Inactive text defaults to empty and completed text to formatted zero.

Try the [Countdown definitions](../examples/countdowns/countdowns.yml) with the [Player list](../examples/countdowns/player-list.yml).
At 10 TPS the event and doors finish after ten seconds. Each player's round takes twenty seconds online. Replace the simulation dates before deployment.
Try [two Countdowns](../examples/linked-clocks/countdowns.yml) and [linked Boss bars](../examples/linked-clocks/boss-bars.yml) at 10 TPS.
At tick 20 the elapsed bar shows 2s and 50%, while the tick bar shows 3s and 75%. They disappear at ticks 40 and 80 respectively.
Use `%{countdown:event}` for remaining time. After the name, add `:remaining`, `:elapsed`, `:seconds`, `:percentage`, `:state` or a pattern as in `%{countdown:event:HH:mm:ss}`.
Keep the bare `%{countdown}` alias and the independent `${countdown:10}` animation separate. The animation counts from ten to one in one-second steps.
The validator flags undeclared names for a runtime check. Confirm the spelling or start an ad hoc timer with `/tm cd start bonus 30s`.
Use synthetic players for previews. Exclude `data/`, `playerinfo.sqlite` and `countdown-state.json` from all packages.

## Registered values

Each row lists equivalent spellings. Define literal or computed aliases in `placeholders.yml`.
Under `aliases`, set `Health: Vitality`, `reading: '%{builtin:health|fixed:2}'` and `status: '%{Health} %{reading}'` to show each player's points with a label.
Aliases may reference one another in any order. If validation reports a cycle, break the chain at the named key and reload.
Names ignore case. An alias named `Health` keeps its value in `%{health}`. Use `%{builtin:health}` to read the player's health.

The [Player list example](../examples/player-status/player-list.yml) shows all 37 values for the recipient.
Its [alias](../examples/player-status/placeholder.yml) supplies a label. `%{builtin:health:1}` rounds the actual points to one decimal place.
With 25% progress at level 30, `%{xp}/%{xp-required}` gives `28/112`. The server can still report 900 accumulated points in `%{total-xp}`.
Check `/tm diagnostics` for fallback readings and missing APIs. Use `%{is-swimming|default:Unknown}` to distinguish missing support from `false`.

| Syntax | Value and requirements |
| --- | --- |
| `%{max-players}`, `%{max}` | Local capacity |
| `%{online-players}`, `%{online}` | Local count. With BungeeCord, append a server name as in `%{online:lobby}`. Without it this still counts local players. |
| `%{safe-online}`, `%{safe-online-players}` | Local players visible to this player |
| `%{bungeecord-online}`, `%{bungeecord-online-players}` | Network count via BungeeCord |
| `%{server}`, `%{server-name}` | Local server name via BungeeCord |
| `%{balance}`, `%{money}` | Vault economy service, formatted by `placeholder.yml` |
| `%{group}`, `%{group-name}` | Vault permissions service with group support |
| `%{world-online}`, `%{world-players}` | Players in this world |
| `%{world}`, `%{world-name}` | Current world name |
| `%{world-time}` | World time in ticks |
| `%{server-time}` | Server clock formatted by `formatting.dateFormat` in `config.yml` |
| `%{24h-world-time}` | World clock in the indicated format |
| `%{12h-world-time}` | World clock in the indicated format |
| `%{name}`, `%{player}`, `%{username}` | Player username |
| `%{displayname}`, `%{display-name}`, `%{nickname}`, `%{nick}` | Formatted display name |
| `%{strippeddisplayname}`, `%{stripped-displayname}`, `%{stripped-nickname}`, `%{stripped-nick}` | Plain display name |
| `%{ping}` | Player latency in milliseconds |
| `%{tps}` | Paper TPS. Use `%{tps:1}`, `%{tps:5}` or `%{tps:15}` for minutes and `%{tps:short}` for all three. |
| `%{color:#ffaa00}`, `%{colour:#ffaa00}`, `%{c:#ffaa00}` | Colour the following text with hex or OKLCH, e.g. `%{color:oklch(70% 0.2 150)}` |
| `%{gradient:[#ffaa00,#ffff55]Ravenhold}` | Blend hex or OKLCH stops in RGB by default. Add `oklch` or `oklch long` to choose the hue path. |
| `%{papi:vault_eco_balance}`, `%{builtin:papi:vault_eco_balance}` | PlaceholderAPI value for this player. Check the expansion on the server. Use `%{papi:vault_eco_balance\|compact\|default:N/A}` for an optional decimal balance. |
| `%{health}`, `%{builtin:health}` | Current health in points, excluding absorption. Displays up to two decimal places. |
| `%{max-health}`, `%{builtin:max-health}` | Effective maximum points, including modifiers. Client health scaling leaves this unchanged. |
| `%{health-percentage}`, `%{builtin:health-percentage}` | Current points as a percentage of maximum, from 0 to 100. Write `%{health-percentage}%` to include the sign. |
| `%{hearts}`, `%{builtin:hearts}` | Current points divided by two, including fractional hearts. |
| `%{max-hearts}`, `%{builtin:max-hearts}` | Effective maximum points divided by two. |
| `%{absorption}`, `%{builtin:absorption}` | Extra absorption points. Older servers use the player handle and report this in diagnostics. |
| `%{level}`, `%{builtin:level}` | Current experience level. |
| `%{xp}`, `%{builtin:xp}` | Points earned in the current level. At level 30 with 25% progress this is 28. |
| `%{xp-required}`, `%{builtin:xp-required}` | Full cost of advancing one level, such as 112 at level 30. |
| `%{xp-remaining}`, `%{builtin:xp-remaining}` | Points still needed for the next level. At level 30 with 25% progress this is 84. |
| `%{xp-percentage}`, `%{builtin:xp-percentage}` | Level progress from 0 to 100. Write `%{xp-percentage}%` to include the sign. |
| `%{total-xp}`, `%{builtin:total-xp}` | Server's accumulated XP counter. A direct level change can leave this unchanged. |
| `%{food}`, `%{builtin:food}` | Current food points. |
| `%{food-percentage}`, `%{builtin:food-percentage}` | Percentage of a full 20-point food bar. At 16 points this is 80. |
| `%{saturation}`, `%{builtin:saturation}` | Current saturation. |
| `%{exhaustion}`, `%{builtin:exhaustion}` | Current exhaustion. |
| `%{air}`, `%{builtin:air}` | Remaining air in ticks, with a minimum of zero. |
| `%{max-air}`, `%{builtin:max-air}` | Player's maximum air in ticks, including changes made by plugins. |
| `%{air-percentage}`, `%{builtin:air-percentage}` | Remaining air as a percentage of maximum air, from 0 to 100. A zero or negative maximum gives 0. |
| `%{air-seconds}`, `%{builtin:air-seconds}` | Remaining air in nominal seconds (20 ticks per second). At 240 ticks this is 12. |
| `%{gamemode}`, `%{builtin:gamemode}` | Current game mode, such as Survival. Use `%{gamemode:upper}` for SURVIVAL. The `lower` and `title` shorthands also work. |
| `%{uuid}`, `%{builtin:uuid}` | Player UUID with hyphens. |
| `%{locale}`, `%{builtin:locale}` | Current client locale, such as en_us. Older servers use the legacy Spigot API and report this in diagnostics. |
| `%{is-flying}`, `%{builtin:is-flying}` | `true` while flying. Permission to fly alone gives `false`. |
| `%{is-sneaking}`, `%{builtin:is-sneaking}` | Whether the player is sneaking, as `true` or `false`. |
| `%{is-sprinting}`, `%{builtin:is-sprinting}` | Whether the player is sprinting, as `true` or `false`. |
| `%{is-swimming}`, `%{builtin:is-swimming}` | Swimming state, as `true` or `false`. Standing in water gives `false`. Servers without a swimming API report `unavailable`. |
| `%{is-op}`, `%{builtin:is-op}` | Whether the player is a server operator, as `true` or `false`. |
| `%{x}`, `%{builtin:x}` | Block position rounded down. At -0.2 this shows -1. Use `%{x:1}` for -0.2. Calculations use the precise position. |
| `%{y}`, `%{builtin:y}` | Block position rounded down. At -0.2 this shows -1. Use `%{y:1}` for -0.2. Calculations use the precise position. |
| `%{z}`, `%{builtin:z}` | Block position rounded down. At -0.2 this shows -1. Use `%{z:1}` for -0.2. Calculations use the precise position. |
| `%{coordinates}`, `%{builtin:coordinates}` | X, Y and Z block positions rounded down, such as -1, 64, -3. |
| `%{yaw}`, `%{builtin:yaw}` | Horizontal rotation in degrees. South is 0 and West is 90. |
| `%{pitch}`, `%{builtin:pitch}` | Vertical rotation in degrees. Positive values point down. |
| `%{direction}`, `%{builtin:direction}` | Nearest of eight compass directions, such as Southwest. |
| `%{biome}`, `%{builtin:biome}` | Biome at the player's feet, such as Dark Forest. Servers with one biome per column ignore height and report this in diagnostics. |
| `%{dimension}`, `%{builtin:dimension}` | Overworld, Nether, The End or Custom. Use `%{world}` for the world's name. |
| `%{server-label}` | Example alias from `placeholders.yml`. Change it to your server name. |

## Registered animations

| Syntax | Effect |
| --- | --- |
| `${aurora:Aurora}` | Drift mirrored colours through the text |
| `${bounce:[width=9]Welcome to the lobby}` | Pan to both ends of a long line |
| `${cgradient:[sunset]Ravenhold}` | Fit a moving gradient to the text length |
| `${comet:Starfall}` | Sweep a bright point and fading tail across text |
| `${countdown:10}` | Count down from ten |
| `${counter:1250;1750}` | Count between two values |
| `${cycle:sunset}` | Cycle the colour of following text |
| `${decode:Secret}` | Pass a deciphering light over the letters |
| `${dissolve:Vanishing}` | Scatter letters and bring them back |
| `${embers:Nether}` | Flicker between coals and sparks |
| `${enchanting:Fortune}` | Translate shifting runes into a message |
| `${equalizer:Music}` | Animate a bank of signal levels |
| `${flare:Victory}` | Send twin highlights outwards |
| `${flipboard:ARENA}` | Turn through letters to reach a destination |
| `${glitch:Signal}` | Break the signal in short bursts |
| `${gradient:[sunset]Ravenhold}` | Move a named gradient across text |
| `${heartbeat:Revive}` | Pulse twice and rest |
| `${left-to-right}` | Shipped file `animations/left-to-right.txt` |
| `${lightning:Thunder}` | Flash a branching streak, then let it fade |
| `${loot:Diamond}` | Reveal a hidden reward with a flash |
| `${marquee:[0;2;0][8]Ravenhold}` | Scroll through eight characters at a time |
| `${mining:<sprite:item/diamond_pickaxe>}` | Mine a row of blocks |
| `${morph:Knight;Night}` | Replace a word while keeping matching letters |
| `${motion:[steps=scramble~sparkle~dissolve]Legendary}` | Sequence effects with ~ and layer lighting with + |
| `${odometer:198;205}` | Roll the digits into a new number |
| `${progress:7;10}` | Fill a track toward a target |
| `${projectile:<sprite:item/ender_pearl>}` | Launch an item and show its impact |
| `${pulse:Beacon}` | Breathe through a palette |
| `${radar:2;6}` | Scan a track for marked positions |
| `${regen:6}` | Refill hearts with a highlight |
| `${right-to-left}` | Shipped file `animations/right-to-left.txt` |
| `${ripple:Echo}` | Send successive rings through a word |
| `${roulette:Gold;Iron;Coal;Diamond}` | Spin through choices and land on the last |
| `${scramble:Diamond}` | Lock shifting symbols into place |
| `${shine:[0;2;0][&6;&e]Ravenhold}` | Sweep yellow across gold |
| `${shuffle:<sprite:item/bow>;<sprite:item/diamond>;<sprite:item/emerald>}` | Shuffle items and return them to their slots |
| `${sparkle:Enchanted}` | Catch individual letters in the light |
| `${spinner:N;E;S;W}` | Step through rotating symbols |
| `${split:Victory}` | Open the text from its centre |
| `${text_delete:Ravenhold}` | Erase the text |
| `${text_write:Ravenhold}` | Type the text |
| `${ticker:Parkour;Sky Wars;Bow Duel}` | Wipe between messages |
| `${timer:10}` | Count down through warning colours |
| `${transfer:<sprite:item/emerald>}` | Send an item along a fading trail |
| `${typewriter:Welcome}` | Write and erase a message with a cursor |
| `${wave:Ocean}` | Roll a colour wave through the text |
| `${words:Ready Set Go}` | Reveal one word at a time |

Use tick timings for shine, marquee and file frames. A file line starting with `[0;20;0]` holds for 1000 ms.
`cycle`, `gradient` and `cgradient` require the referenced name in `gradients.yml`. The shipped example uses `sunset`.

In `minimessage` and `mixed` mode, place spans and placeholders inside the effect, for example
`${text_write:<gold><bold>Hi %{name}!</bold></gold>}` or `${marquee:[0;4;0][3]<font:hud:heading>🪐 Café</font>}`.
Each pass measures the resolved text. Emoji and letters with combining marks advance as complete characters.
A nested colour overrides the moving gradient or shine on that span. Put the colour outside the effect to let it animate.

## Minecraft compatibility

Target Minecraft 1.8 through 26.3 on Java 11 or later.
Full covers the default HUD. Partial means a display or custom Title timing is missing. Unsupported means no maintained route.
Every listed release offers Titles and a Sidebar. Boss bars are optional. Default timing ignores custom fades and stay.
For example, Minecraft 1.7.10 is unsupported.

Without a matching revision module, 1.8 through 1.11.2 uses default Title timing and lacks Actionbar and Player list.
On 1.12 through 1.16.1 the API fallback lacks only the Player list.

Verified Spigot builds on Java 11 for Minecraft 1.8, 1.8.3, 1.8.4, 1.8.5, 1.8.6, 1.8.7, 1.8.8, 1.9, 1.9.2, 1.9.4, 1.10, 1.10.2, 1.11, 1.11.1, 1.11.2, 1.12.2, 1.13, 1.13.2, 1.14.4, 1.15.2, 1.16.1, 1.16.3, 1.16.5.
Verified Spigot builds on Java 16 for Minecraft 1.17.1.
Verified Spigot builds on Java 17 for Minecraft 1.20.3. Requires an external classpath with matching server libraries.
Verified Spigot builds on Java 21 for Minecraft 1.21.2.
Verified Spigot builds on Java 25 for Minecraft 26.1.
Verified Paper builds on Java 11 for Minecraft 1.12, 1.12.1. Start the patched JAR directly. The old Paperclip launcher rejects this JVM.
Verified Paper builds on Java 11 for Minecraft 1.13.1, 1.14, 1.14.1, 1.14.2, 1.14.3, 1.15, 1.15.1, 1.16.2, 1.16.4.
Verified Paper builds on Java 16 for Minecraft 1.17.
Verified Paper builds on Java 17 for Minecraft 1.18, 1.18.1.
Verified Paper builds on Java 25 for Minecraft 1.18.2, 1.19, 1.19.1, 1.19.2, 1.19.3, 1.19.4, 1.20, 1.20.1, 1.20.2, 1.20.4, 1.20.5, 1.20.6, 1.21, 1.21.1, 1.21.3, 1.21.4, 1.21.5, 1.21.6, 1.21.7, 1.21.8, 1.21.9, 1.21.10, 1.21.11, 26.1.1, 26.1.2, 26.2, 26.3.

Use a Java version your server accepts. Some older launchers reject newer JVMs before loading any plugin. Other builds and forks remain unverified.
Check the [live build results](https://github.com/Puharesource/TitleManager/issues/885) before installing. The table describes adapter selection. Confirm the selected route with `/tm diagnostics`.

| Server versions | Player list | Actionbar | Colour | Title timing | Boss bar | Support |
| --- | --- | --- | --- | --- | --- | --- |
| 1.8, 1.8.3, 1.8.4, 1.8.5, 1.8.6, 1.8.7, 1.8.8 | yes | yes | legacy | custom | no | Full |
| 1.8.1, 1.8.2, 1.8.9 | no | no | legacy | default | no | Partial |
| 1.9, 1.9.2, 1.9.4, 1.10, 1.10.2, 1.11, 1.11.1, 1.11.2, 1.12, 1.12.1, 1.12.2, 1.13, 1.13.1, 1.13.2, 1.14, 1.14.1, 1.14.2, 1.14.3, 1.14.4, 1.15, 1.15.1, 1.15.2 | yes | yes | legacy | custom | yes | Full |
| 1.9.1, 1.9.3, 1.10.1 | no | no | legacy | default | yes | Partial |
| 1.16 | no | yes | RGB | custom | yes | Partial |
| 1.16.1, 1.16.2, 1.16.3, 1.16.4, 1.16.5, 1.17, 1.17.1, 1.18, 1.18.1, 1.18.2, 1.19, 1.19.1, 1.19.2, 1.19.3, 1.19.4, 1.20, 1.20.1, 1.20.2, 1.20.3, 1.20.4, 1.20.5, 1.20.6, 1.21, 1.21.1, 1.21.2, 1.21.3, 1.21.4, 1.21.5, 1.21.6, 1.21.7, 1.21.8, 1.21.9, 1.21.10, 1.21.11, 26.1, 26.1.1, 26.1.2, 26.2, 26.3 | yes | yes | RGB | custom | yes | Full |

A legacy server maps RGB to the nearest of 16 colours. A Client version before 1.16 also needs the legacy palette.
Through 1.12.2, budget 32 UTF-16 units for a Sidebar heading and two fields of 16 for each row, including formatting.
