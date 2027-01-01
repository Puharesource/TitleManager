import dev.tarkan.titlemanager.bukkit.configuration.ActionbarFile
import dev.tarkan.titlemanager.bukkit.configuration.AdvancedConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.AnnouncerEntryConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.AnnouncerFile
import dev.tarkan.titlemanager.bukkit.configuration.BossBarProgress
import dev.tarkan.titlemanager.bukkit.configuration.BossBarsConfigurationFile
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationFiles
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationResourceProvider
import dev.tarkan.titlemanager.bukkit.configuration.CountdownFile
import dev.tarkan.titlemanager.bukkit.configuration.GlobalConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.GradientsConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.IconsConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.MAX_SCOREBOARD_LINES
import dev.tarkan.titlemanager.bukkit.configuration.PlaceholderConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.PlayerListFile
import dev.tarkan.titlemanager.bukkit.configuration.ReusablePlaceholders
import dev.tarkan.titlemanager.bukkit.configuration.ScoreboardFile
import dev.tarkan.titlemanager.bukkit.configuration.ShadowSettings
import dev.tarkan.titlemanager.bukkit.configuration.SidebarRow
import dev.tarkan.titlemanager.bukkit.configuration.StylesConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.TimeUnit
import dev.tarkan.titlemanager.bukkit.configuration.WelcomeActionbarConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.WelcomeConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.WelcomeTitleConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.decodeSettings
import dev.tarkan.titlemanager.bukkit.configuration.readDefaultConfiguration
import dev.tarkan.titlemanager.minecraft.yaml.YamlReader
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.serializer
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText

fun main(args: Array<String>) {
    val target = Path.of(args[1])
    target.parent.createDirectories()
    target.writeText(hudConfigurationGuide(args[0]))
}

fun hudConfigurationGuide(version: String): String = buildString {
    appendLine("# TitleManager $version configuration")
    appendLine()
    appendLine("Use these split files under `plugins/TitleManager/`. Each YAML block is the shipped file.")
    appendLine("Keep existing filenames when editing an installation. Fresh installs use the first name in each pair.")
    for ((current, historical) in ConfigurationFiles.historicalNames) {
        if (current !in configurationModels) continue
        appendLine("- `$current` or `$historical`")
    }
    appendLine()
    appendLine("Use just one populated file per pair. If both contain settings, validation reports both names.")
    appendLine("If neither contains settings, TitleManager checks for 2.x migration before creating defaults.")
    appendLine("Renaming alone preserves row order and timing.")
    appendLine()
    appendLine("A star represents a map key such as a world name. Int and Long are whole numbers.")
    appendLine("Fresh installs use `schemaVersion: 1` in `config.yml`. The older `configVersion` records release metadata.")
    appendLine("An unmarked `config.yml` is a 2.x migration source. Back up the folder before conversion.")
    appendLine("Set `formatting.textFormat` in `config.yml`. The default is `minimessage`. An older `advanced.yml` defaults to `legacy`.")
    appendLine("Keep aliases, named formats and refresh overrides in `placeholders.yml`. Older `placeholder.yml` also accepts global date and number settings.")
    appendLine("Override `textFormat` in an individual feature file. Use `mixed` while moving from ampersand codes to paired tags.")
    appendLine("For example, write `title: '<gold><bold>Welcome</bold> %{player}!</gold>'`. Keep animation arguments unchanged.")
    appendLine()
    appendLine("## Preview legacy text conversion")
    appendLine()
    appendLine("After any 2.x migration, back up the 3.x folder. Run `java -jar TitleManager.jar ./candidate --text-format=preview` on a copy.")
    appendLine("Stop here to cancel. Review each proposed file and warning. After approval, repeat with `--text-format=apply`.")
    appendLine("The greeting `&b&lWelcome &f%{player}` becomes `<aqua><bold>Welcome </bold></aqua><white>%{player}</white>`.")
    appendLine("A colour change ends bold. Keep player and integration values inside placeholders. Treat their returned text as data.")
    appendLine("Keep ambiguous features intact and review the reported paths. Convert one feature by copying just its proposed edits.")
    appendLine("Check shared animation frames and aliases before moving a mixed feature to minimessage. YAML highlighting cannot validate tags.")
    appendLine()
    appendLine("Replay the example as a fresh ZIP with [settings](../examples/rich-text/advanced.yml), [Welcome](../examples/rich-text/welcome.yml),")
    appendLine("[Player list](../examples/rich-text/player-list.yml), [Sidebar](../examples/rich-text/sidebar.yml), [Boss bars](../examples/rich-text/boss-bars.yml)")
    appendLine("and [styles](../examples/rich-text/styles.yml). Include [status](../examples/rich-text/animations/status.txt),")
    appendLine("[rank](../examples/rich-text/animations/rank.txt) and [event](../examples/rich-text/animations/event.txt) under `animations/`.")
    appendLine("Compare Alice and Bob before and after conversion. At tick 22, each sees their name in white and a gold exclamation mark on the Actionbar.")
    val files = ConfigurationFiles
    val resources = ConfigurationResourceProvider { ConfigurationFiles::class.java.classLoader.getResourceAsStream(it) }
    section(files.GLOBAL_FILE_NAME, resources)
    section(files.PLACEHOLDERS_FILE_NAME, resources)
    appendLine()
    appendLine("Older installations can keep the following split settings. Keep global options in one place.")
    section(files.ADVANCED_CONFIGURATION_FILE_NAME, resources)
    appendLine()
    appendLine("Use `<font:minecraft:uniform>Online</font>` or a pack font such as `<font:myserver:heading>Online</font>` without registration.")
    appendLine("For a logo in a private-use character, add `fontFallbacks: {myserver:logo: {text: My Server}}` to advanced.yml.")
    appendLine("Set `packId` beside `text` to the required resource pack UUID. Distribute the pack yourself.")
    appendLine("A limited adapter or known pack failure uses the default font and substitutes the literal text for each private-use character.")
    appendLine("With unknown pack status, capable adapters keep the font. Check glyphs in game even after a successful download.")
    appendLine()
    appendLine("### Text shadows")
    appendLine()
    appendLine("In MiniMessage or mixed mode try `<shadow:black:0.8>Welcome <shadow:gold:0.5>%{name}</shadow>!</shadow>`.")
    appendLine("The exclamation mark returns to black. Use `<!shadow>☆</!shadow>` to disable the shadow on one symbol.")
    appendLine("Named colours and #RRGGBB default to 0.25 opacity. Use 0 to 1 or specify #RRGGBBAA, whose alpha takes precedence.")
    appendLine("In styles.yml use `shadow: {color: '#663300', opacity: 0.8}`, `shadow: false` or omit the property to inherit.")
    appendLine()
    appendLine("Try a pulsing Sidebar with [settings](../examples/shadows/advanced.yml), [styles](../examples/shadows/styles.yml),")
    appendLine("[rows](../examples/shadows/sidebar.yml) and two files under `animations/`, [warning](../examples/shadows/animations/warning.txt)")
    appendLine("and [recipient](../examples/shadows/animations/recipient.txt). Use these files as the Scenario design directory.")
    appendLine("On 1.21.4 the red shadows pulse every ten ticks while the gradient and dot stay fixed. At tick 44 the")
    appendLine("warning and name lose their shadows. At tick 54 the warning inherits black and the name returns to the client default.")
    appendLine("Replay on 1.21.3 to check the text and colours. Overrides need a compatible adapter and server and client versions")
    appendLine("of 1.21.4 or newer. Use `--server-version=1.21.3` to check fallback warnings and fix any colour or opacity errors.")
    appendLine("For Java or Kotlin plugins, use `HudText.shadow(\"#663300\", 0.8)` or `TextShadow.disabled()`.")
    appendLine("Omit the shadow on the child span to inherit the parent setting.")
    appendLine()
    appendLine("### Animated icons")
    appendLine()
    appendLine("Replay [the Sidebar](../examples/mining/sidebar.yml), [icons](../examples/mining/icons.yml) and")
    appendLine("[target](../examples/mining/animations/target.txt) together. Use MiniMessage or mixed mode.")
    appendLine("Use `<head:%{player}>` for the receiving player or `<head:%{player}:false>` to hide the outer layer.")
    appendLine("Give each icon one sprite or head. Use readable fallback text, or `fallback: ''` beside a visible name.")
    appendLine("On 1.21.5 Alice sees Diamond at tick 5 and Emerald at tick 25. Native graphics require a compatible")
    appendLine("adapter and client from 1.21.9. Leave vanilla item atlases automatic for the move from `minecraft:blocks`")
    appendLine("to `minecraft:items` in 1.21.11. Explicit atlases stay fixed. Validate keys offline and verify skins,")
    appendLine("live placeholder values and resource pack contents in game.")
    appendLine()
    appendLine("### Named styles")
    appendLine()
    appendLine("New standard installations include `styles.yml` and `icons.yml`. In MiniMessage or mixed mode use the same style in several displays.")
    appendLine("For example, set `title: '<style:heading>Online</style>'` in sidebar.yml and `header: '<style:heading>Hi <green>%{name}</green>!</style>'` in player-list.yml.")
    appendLine("Change the heading color and run `/tm reload` to update both displays. Legacy fields stay unchanged.")
    appendLine("Use case-sensitive names with letters, digits, dots, underscores or hyphens. Omitted properties inherit.")
    appendLine("Set `bold`, `italic`, `underlined`, `strikethrough` or `obfuscated` to false to disable a decoration.")
    appendLine("For a logo, write `footer: \"<style:server-logo>\\uE000</style>\"`. A fallback applies to the whole font and must agree with advanced.yml.")
    appendLine()
    appendLine("```yaml")
    appendLine("styles:")
    appendLine("  heading: {color: '#FFD700', bold: true, font: myserver:heading}")
    appendLine("  server-logo: {font: myserver:logo, fallback: {font: minecraft:default, text: My Server}}")
    appendLine("```")
    appendLine()
    appendLine("### HUD timing")
    appendLine()
    appendLine("Set `refreshIntervals` in `placeholders.yml` with quoted keys like `%{papi:luckperms_prefix}`, `%{balance}` or `%{group}` before transformations.")
    appendLine("Use `5s` for elapsed time or `100t` for ticks. Keep legacy `refreshIntervalsMilliseconds` in milliseconds and use one map per file.")
    appendLine("Review `--placeholders=preview` before using `--placeholders=apply` to back up and convert raw requests and old overrides.")
    appendLine("Use `updateInterval: 50ms` for the Player list, Sidebar, Actionbar and Boss bars. Omit `updateIntervalMilliseconds` in the same layout.")
    appendLine("Split Welcomes accept `delay: 1.5s` or `delayMilliseconds: 1500`. Use one spelling per root, first join or world.")
    appendLine("Bare whole numbers on the new keys count server ticks. At 10 TPS, `delay: 20` takes two seconds. Use `delay: 1s` for elapsed time.")
    appendLine("Title phases count client ticks. Use `fadeIn: 20t`, `stay: 40t` and `fadeOut: 20t`. Keep file and inline animation markers like `[20]` unchanged.")
    section(files.PLAYER_LIST_CONFIGURATION_FILE_NAME, resources)
    appendLine()
    appendLine("### Override a Player list header")
    appendLine()
    appendLine("With `schemaVersion: 1` in `config.yml`, the shop keeps the main footer and interval. The arena clears its footer.")
    appendLine("The quiet world hides both fields. Omit `worlds` to use the main settings everywhere, including the Nether.")
    appendLine()
    appendLine("```yaml")
    appendLine("header: Lobby")
    appendLine("footer: Info")
    appendLine("updateInterval: 500ms")
    appendLine("worlds:")
    appendLine("  shop: {header: Shop}")
    appendLine("  arena: {footer: ''}")
    appendLine("  quiet: {enabled: false}")
    appendLine("```")
    appendLine()
    appendLine("In older installations each world replaces the whole list. Omitting `worlds` adds a Nether layout. Use `worlds: {}` to remove it.")
    appendLine("Before switching to versioned global settings, record each world's effective header, footer, enabled state and interval explicitly.")
    appendLine("Include the Nether if used. Check the same worlds after restart.")
    appendLine()
    appendLine("Missing animations in enabled Player lists and Actionbars or named Actionbar messages block activation. Restore the named file and reload.")
    section(files.PLACEHOLDER_CONFIGURATION_FILE_NAME, resources)
    section(files.WELCOME_CONFIGURATION_FILE_NAME, resources)
    appendLine()
    appendLine("A fresh installation generates `welcome.yml`. Existing split Welcomes stay active until a non-empty `welcome.yml` takes precedence.")
    appendLine("Preview an explicit conversion with `--welcome=preview` and compare simulated visits before `--welcome=apply`.")
    appendLine("Both split and unified Welcomes wait for the configured delay before starting animations and native Actionbars.")
    appendLine("A static Title with zero fades loses the split renderer's extra 20 ticks of stay. Check its end time too.")
    appendLine("Use `actionbarTextFormat` to keep a different text format for the inline Actionbar.")
    appendLine()
    appendLine("Use [one greeting](../examples/welcome/single/welcome.yml) or [named variants](../examples/welcome/variants/welcome.yml).")
    appendLine("Keep direct content and `variants` at separate levels. Each enabled variant inherits omitted settings.")
    appendLine("Defaults are no delay, Title phases of 20t, 40t and 20t, native Actionbar expiry, weight 1 and `selection: random`.")
    appendLine("Choose `sequential` for file order, `shuffle` for one visit per eligible ID per cycle or `weighted` for positive relative weights.")
    appendLine("The default `avoidRepeats: true` removes the last choice when another is eligible. Two unequal weights then alternate")
    appendLine("and trigger a warning. Set `avoidRepeats: false` for proportional draws. One eligible ID can always repeat.")
    appendLine()
    appendLine("For the variants example include [Boss bars](../examples/welcome/variants/boss-bars.yml) alongside `welcome.yml`.")
    appendLine("A first visit shows the introduction after 1s. Minecraft 1.8 skips the Boss bar. Set `welcomeVariant` to `greeting` in the Scenario")
    appendLine("for the returning player to check the Title at 1s and the Actionbar from 5s to 10s. Clear the ID and replay")
    appendLine("with a fixed seed to compare all visits. An unavailable override suppresses the greeting for that context.")
    appendLine("Disconnecting, changing worlds or reloading cancels pending parts. Only the first delivery advances history,")
    appendLine("once per player UUID and effective context. Keep stable IDs when editing. Strategy changes reset cycle progress.")
    appendLine()
    appendLine("A first visit uses `firstJoin` or the root greeting. A return uses the exact world or the root.")
    appendLine("Only configured destinations greet on entry. The [world example](../examples/welcome/world/welcome.yml)")
    appendLine("shares the Nether Title between `onJoin` and `onEnter`. Each overrides the Actionbar.")
    appendLine("Use `enabled: false` to silence a context without fallback.")
    section(files.WELCOME_TITLE_CONFIGURATION_FILE_NAME, resources)
    section(files.ACTIONBAR_CONFIGURATION_FILE_NAME, resources)
    appendLine()
    appendLine("The Background Actionbar is off by default. Worlds inherit enabled, text and the positive update interval.")
    appendLine("Worlds also inherit `animationMode: loop`. Set `animationMode: hold` to keep the last frame and refresh its placeholders.")
    appendLine("A hidden background advances without sending frames. It returns with the current frame and fresh values.")
    appendLine("Set enabled to true in just one world to show it there. Commands, Welcomes and API sends work independently.")
    appendLine("Define named foreground messages under `messages`. For example, `reward: {text: 'Thanks %{name}!', duration: 3s}`.")
    appendLine("Set a positive `duration` with optional `expiration: clear` or `fade`, or use `persistent: true`. Omit both for native expiry.")
    appendLine("Only timed and persistent messages support `animationMode: loop` or `hold`.")
    appendLine("Send one with `/tm actionbar show Alice reward` or override its duration once with `/tm actionbar bc -message=reward -duration=10s`.")
    appendLine("Use `/tm actionbar list`, `active Alice`, `clear Alice` or `clearall` to inspect and clear foreground messages.")
    appendLine()
    appendLine("Try the [background and reward](../examples/actionbar/actionbar.yml) with its [animation](../examples/actionbar/animations/status.txt),")
    appendLine("[delayed Welcome](../examples/actionbar/welcome-actionbar.yml) and [schedule](../examples/actionbar/announcements.yml).")
    appendLine("In the Scenario, set Bob’s ping to 33 at tick 30. At tick 46 the reward switches directly to `world · 33 ms`.")
    appendLine("Set `actionbarSuspended` to true on a player step. Deadlines still advance while output is suspended.")
    section(files.BOSS_BARS_CONFIGURATION_FILE_NAME, resources)
    appendLine()
    appendLine("Set `enabled: true` in `boss-bars.yml` to start persistent bars and follow Countdowns automatically in standard mode.")
    appendLine("With `schemaVersion: 1` in `config.yml`, commands, integrations, Welcomes and Announcements can request timed or controlled bars even with automatic bars off.")
    appendLine("For example, use `/tm bb show Alice double-xp`. The bar's own switch, player preferences and server support still apply.")
    appendLine("Before migration, keep `usingConfig: true` in `advanced.yml` and `enabled: true` in `boss-bars.yml` for named requests.")
    appendLine("Start the animated capacity meter with `/tm bb bc -bar=server-capacity` and the ten-minute event with `/tm bb bc -bar=double-xp`.")
    appendLine("Use `/tm bb remove server-capacity` to end the meter. Verify live counts in game after offline validation.")
    appendLine("For a Replay, combine the [settings](../examples/boss-bars/advanced.yml), [bars](../examples/boss-bars/boss-bars.yml),")
    appendLine("[schedule](../examples/boss-bars/announcements.yml) and [Welcome](../examples/boss-bars/welcome-title.yml).")
    appendLine("On 1.20.4, Race has 75% left at tick 22. Set `pluginBossBar` to true on a player step.")
    appendLine("Quest stays at 50% when Race and fog disappear at tick 82. Check sound effects in game.")
    appendLine("Use `type: persistent` (default), plain or formatted text and a percentage from 0 to 100. Only timed bars take a positive duration.")
    appendLine("By default, timed and controlled bars wait for activation. Use `type: timed` with `duration: 10m` and `progress: remaining` for a draining bar.")
    appendLine("Use `20t` for server ticks or `1s` for elapsed time. Omit duration for `type: controlled` to keep the bar until stopped.")
    appendLine("Reconnection and reload preserve deadlines. A restart discards temporary bars.")
    appendLine("For a named Countdown in `countdowns.yml`, use `text: \"Time left %{countdown:event}\"` and `progress: {countdown: event}` to read its remaining percentage. Add `inverted: true` for elapsed percentage.")
    appendLine("Only `type: controlled` with no duration can use `progress: {countdown: event, follow: true}` to appear on start, freeze on pause and disappear on cancellation, reset or completion.")
    appendLine("Set `progress: '%{xp-percentage}'` for a live percentage or `progress: {current: '%{online}', max: '%{max}'}` for capacity.")
    appendLine("For health use `progress: {current: '%{health}', max: '%{max-health}', transition: 300ms}`. Supply raw numbers without a percent sign.")
    appendLine("Use `elapsed` to fill over a timed bar's lifetime. Reverse any source with `inverted: true`, for example `progress: {value: 75, inverted: true}`.")
    appendLine("Use placeholders or animation files independently for text, color, style and progress. For `color: '\${event-colors}'`, write `[20]green` and `[20]blue` on separate lines in `animations/event-colors.txt`.")
    appendLine("Transitions default to off. Live values clamp to 0–100. Invalid frames retain the last good property. Check `/tm diagnostics` for the setting.")
    appendLine("Choose pink, blue, red, green, yellow, purple or white. Styles are solid, segmented-6, segmented-10, segmented-12 and segmented-20.")
    appendLine("Lower `order` values come first. The default is 0 and ties keep configuration order.")
    appendLine("Omit `maxVisibleBars` for no limit. Bars with `mandatory: true` reserve slots and stay visible beyond the limit or when players hide optional bars.")
    appendLine("Use `worlds: {world_nether: {color: red}, world_the_end: {enabled: false}}` on a bar to inherit other settings. Hidden bars keep time and contribute no effects.")
    appendLine("Effects default to off. Minecraft 1.8 skips Boss bars. Fog and music are linked on 1.9 through 1.13.0.")
    section(files.WELCOME_ACTIONBAR_CONFIGURATION_FILE_NAME, resources)
    appendLine()
    appendLine("Use positive lifetimes. The validator accepts `duration: 20t` for server ticks or `duration: 1m30s` for elapsed time. Bare whole numbers count ticks.")
    appendLine("At 10 TPS, `/tm actionbar msg -duration=20t Alice Ready` lasts two seconds and `/tm actionbar msg -duration=1s Bob Ready` lasts one.")
    appendLine("Timed Actionbars clear by default. Add `-expiration=fade` to let Minecraft remove the message three seconds after its last refresh.")
    appendLine("Use `/tm actionbar bc -persistent Maintenance` to keep a message visible until cleared or replaced. Omit lifetime flags for native expiry.")
    appendLine("Timed and persistent commands loop by default. Add `-animationMode=hold` to keep the final frame.")
    appendLine("Keep legacy units. `delayMilliseconds: 20` means 20 milliseconds. Legacy Announcer `interval: 1` schedules 20 server ticks, even at 10 TPS.")
    appendLine("Set `duration` separately at the root, under `firstJoin` or in a world. Omit it for native expiry.")
    appendLine("With `delay: 2s` and `duration: 5s`, the current Actionbar stays visible for two seconds before the five-second Welcome. The current background then returns.")
    appendLine("Players can toggle Welcomes with `/tm actionbar toggle welcome` or `/tm actionbar toggle` and the background with `/tm actionbar toggle persistent`.")
    section(files.SCOREBOARD_CONFIGURATION_FILE_NAME, resources)
    appendLine()
    appendLine("Use at most $MAX_SCOREBOARD_LINES rows, counting repeated and blank entries. Choose one layout per world.")
    appendLine("Use `schemaVersion: $sidebarVersion` for the Sidebar format or omit the key to keep existing behaviour. Keep legacy `configVersion` metadata separate.")
    appendLine(sidebarIntervalHelp)
    appendLine("Write `rows` top first. A string is shorthand for `text`.")
    appendLine("`showScores` — $sidebarScoreHelp")
    appendLine("Set `showScore` on a row to override `showScores`. Worlds inherit settings and replace whole row lists.")
    appendLine("For example, `rows: [Top, '', Bottom]` reserves a blank line. Use `rows: []` to clear the list in one world.")
    appendLine("Legacy `content` starts at the bottom and replaces the whole layout per world.")
    appendLine("Omitting `worlds` keeps the legacy Nether override for `content` only.")
    appendLine("Applying a conversion saves the original as `sidebar.yml.backup` or `scoreboard.yml.backup`, adding a number if needed.")
    appendLine("Preview with `--sidebar-rows=preview` before using `--sidebar-rows=apply`. A world can set `inheritScoreStyle: false` to keep native numbers under a styled main layout.")
    appendLine()
    appendLine("### Preview a design with an optional provider")
    appendLine()
    appendLine(EXTENSION_HELP)
    appendLine("Zip [the Dispatch Sidebar](../examples/dispatch/sidebar.yml) at the root and [its animation](../examples/dispatch/animations/route.txt) under `animations/`.")
    appendLine("Preview on 1.20.4. Alice and Bob see their own names. The Route value shows East at tick 10 and West at tick 30.")
    appendLine("Keep `dispatch:map` and its comments intact. Only its provider knows how to interpret the marker.")
    appendLine("Removing `animations/route.txt` causes an `animation.missing` error because a Sidebar row uses it.")
    section(files.GRADIENTS_CONFIGURATION_FILE_NAME, resources)
    section(files.STYLES_CONFIGURATION_FILE_NAME, resources)
    section(files.ICONS_CONFIGURATION_FILE_NAME, resources)
    section(files.ANNOUNCER_CONFIGURATION_FILE_NAME, resources)
    appendLine()
    appendLine("Enable `schedules` with top-level `enabled: true` for automatic Titles, Actionbars and Boss bars. Disable individual schedules with `enabled: false`.")
    appendLine("Each schedule waits one `interval` before starting unless you set `initialDelay`. Use `0s` to start immediately. Intervals run between starts.")
    appendLine("On an empty server the timer continues without selecting an entry. Simultaneous schedules run in file order.")
    appendLine("Choose `sequential` (default), `random`, `shuffle` or `weighted` for each schedule. A positive finite `weight` defaults to 1.")
    appendLine("With two entries, `avoidRepeats: true` forces alternation after the first draw. Keep it off for a 90/10 split.")
    appendLine("Reload keeps history. For restarts use `persistSelection: true` and stable IDs. Give repeated references distinct IDs and name inline entries before reordering.")
    appendLine("Run `/tm announce preview event` or `/tm ann preview -schedule=promotions event`, even with scheduling off.")
    appendLine("A schedule entry can be a name, an inline message or an object with `reference` and overrides. Give inline entries an `id` or preview by position, such as `#2`.")
    appendLine("Use `actionbar: {reference: reward, duration: 5s}` for a named message from `actionbar.yml` with a local duration. `actionbar: reward` displays the literal text.")
    appendLine("Inline and named Actionbars accept the same lifetime, expiration and animation settings. Replacing an Actionbar leaves the Title running.")
    appendLine("Inherit `defaults`, then the message, then local overrides. Use `20t` or `1s` for durations. Bare numbers count ticks in the new fields.")
    appendLine("Use a short Actionbar string or `{text: Hi, delay: 2s, duration: 5s}`.")
    appendLine("Use `bossBar: double-xp`, `bossBar: {text: Hi, duration: 5s}` or `bossBar: {reference: double-xp, duration: 30s}`.")
    appendLine("Override `text`, `color`, `style`, `progress` and `duration` locally. Omit duration for a controlled bar. A bar with `follow: true` requires an active Countdown and cannot have a duration.")
    appendLine("Global bars include late arrivals at current progress. Scoped sends keep their original audience. Minecraft 1.8 skips the bar and keeps supported displays.")
    appendLine("The validator also checks Countdown milestone, completion and cancellation messages. Private previews show Titles, subtitles, Actionbars and Boss bars with their configured delays.")
    appendLine("Reload keeps the next activation and applies new text then. A changed interval starts over. A new schedule uses its initial delay.")
    appendLine("Removing a schedule drops pending sends and lets visible displays finish. Legacy rotations restart at the first pair after a full interval.")
    appendLine()
    appendLine("Replay Quest with the [schedule](../examples/announcements/announcements.yml),")
    appendLine("[personal Countdown](../examples/announcements/countdowns.yml), [background](../examples/announcements/actionbar.yml),")
    appendLine("[Boss bar](../examples/announcements/boss-bars.yml) and [settings](../examples/announcements/advanced.yml).")
    appendLine("Include the disabled [Welcome Title](../examples/announcements/welcome-title.yml), [Welcome Actionbar](../examples/announcements/welcome-actionbar.yml),")
    appendLine("[Player list](../examples/announcements/player-list.yml) and [Sidebar](../examples/announcements/sidebar.yml).")
    appendLine("At tick 16 run `/tm cd start -player=Alice challenge`. At tick 23 use `/tm ann cancel quests`.")
    appendLine("Alice keeps her personal message while Bob returns to Lobby. Use `/tm ann pause quests` to hold future activations.")
    appendLine()
    appendLine("For a separate rotation replay, pause `quests` before tick 10. Run `/tm ann pause tours` and privately preview `/tm ann preview -schedule=tours exit`.")
    appendLine("Everyone sees Gate on `/tm ann next tours`. Run `/tm cd start -player=Bob orientation`. Only Bob sees Guide. Resume tours to see Map after 40 ticks.")
    appendLine("The `news` schedule uses `selection: weighted` with the same definitions and its own history. Each player sees their name in the shared choice.")
    appendLine()
    appendLine("For explicit conversion, preview with `--announcements=preview` and compare every pair. Keep `interval: 60` as `60s` and `fadeIn: 20` as `20t`.")
    appendLine("Use `--announcements=apply` after review. The original stays beside the selected file with a `.backup` suffix, then `.backup-1` and so on.")
    appendLine("At 10 TPS the legacy minute takes 120 seconds. The converted interval takes 60 seconds, subject to the next update.")
    fallback(serializer<AnnouncerEntryConfiguration>(), "For each legacy announcement, omitted keys use these values.")
    section(files.COUNTDOWNS_CONFIGURATION_FILE_NAME, resources)
    appendLine()
    appendLine("Use one positive `duration` or one `deadline` per Countdown. Bare durations count server ticks.")
    appendLine("Set `milestones` to positive, distinct durations on the same clock, each with a message such as `5s: {actionbar: Soon}`.")
    appendLine("For a reusable Announcement, define `messages: {warning: {title: Soon}}` in `announcements.yml` and use `milestones: {5s: warning}` in a Countdown.")
    appendLine("Use `onComplete: {reference: warning, title: Done}` or `onCancel: {title: Stopped}`. Overrides apply only to that delivery. Schedules can stay disabled.")
    appendLine("Personal messages go only to the timer's player. Delays start at the crossing. Reload updates future messages on active timers.")
    appendLine("Only the latest crossed warning appears. Extending above its threshold arms it again. Restoring a timer skips offline warnings and completions.")
    appendLine("Use `onComplete` at zero and `onCancel` for early cancellation. Reset sends neither. Countdowns cannot run commands.")
    appendLine("Server-wide timers use `scope: global`. Durations default to `start: manual` and deadlines to `start: automatic`.")
    appendLine("Give each timestamp an offset or set `timezone`. Use `startsAt` before the deadline to measure progress from a fixed origin.")
    appendLine("Automatic personal timers start on join unless the player already has a running or paused instance. Reload keeps existing runs.")
    appendLine("Use `persistent: true` to restore a relative timer after shutdown. Offline time advances running elapsed timers and deadlines only.")
    appendLine("Set `adHocRetention` at the root to keep ended ad hoc runs for a duration (default `5m`). Never include `countdown-state.json` in a design.")
    appendLine("Only `scope: player` accepts `onDisconnect`. Choose `continue` (default), `cancel` or, for durations, `pause`.")
    appendLine("A disconnect pause resumes on return. A manual pause stays in effect. Continuing timers can expire offline.")
    appendLine("Use `format: mm:ss` (default), `compact`, `verbose` or a duration pattern. Inactive text defaults to empty and completed text to formatted zero.")
    appendLine()
    appendLine("Try the [Countdown definitions](../examples/countdowns/countdowns.yml) with the [Player list](../examples/countdowns/player-list.yml).")
    appendLine("At 10 TPS the event and doors finish after ten seconds. Each player's round takes twenty seconds online. Replace the simulation dates before deployment.")
    appendLine("Try [two Countdowns](../examples/linked-clocks/countdowns.yml) and [linked Boss bars](../examples/linked-clocks/boss-bars.yml) at 10 TPS.")
    appendLine("At tick 20 the elapsed bar shows 2s and 50%, while the tick bar shows 3s and 75%. They disappear at ticks 40 and 80 respectively.")
    appendLine("Use `%{countdown:event}` for remaining time. After the name, add `:remaining`, `:elapsed`, `:seconds`, `:percentage`, `:state` or a pattern as in `%{countdown:event:HH:mm:ss}`.")
    appendLine("Keep the bare `%{countdown}` alias and the independent `\${countdown:10}` animation separate. The animation counts from ten to one in one-second steps.")
    appendLine("The validator flags undeclared names for a runtime check. Confirm the spelling or start an ad hoc timer with `/tm cd start bonus 30s`.")
    appendLine("Use synthetic players for previews. Exclude `data/`, `playerinfo.sqlite` and `countdown-state.json` from all packages.")
    dynamicHudGuide()
}

internal val configurationModels = with(ConfigurationFiles) {
    mapOf(
        GLOBAL_FILE_NAME to serializer<GlobalConfiguration>(),
        PLACEHOLDERS_FILE_NAME to serializer<ReusablePlaceholders>(),
        ADVANCED_CONFIGURATION_FILE_NAME to serializer<AdvancedConfiguration>(),
        PLAYER_LIST_CONFIGURATION_FILE_NAME to serializer<PlayerListFile>(),
        PLACEHOLDER_CONFIGURATION_FILE_NAME to serializer<PlaceholderConfiguration>(),
        WELCOME_CONFIGURATION_FILE_NAME to serializer<WelcomeConfiguration>(),
        WELCOME_TITLE_CONFIGURATION_FILE_NAME to serializer<WelcomeTitleConfiguration>(),
        ACTIONBAR_CONFIGURATION_FILE_NAME to serializer<ActionbarFile>(),
        BOSS_BARS_CONFIGURATION_FILE_NAME to serializer<BossBarsConfigurationFile>(),
        WELCOME_ACTIONBAR_CONFIGURATION_FILE_NAME to serializer<WelcomeActionbarConfiguration>(),
        SCOREBOARD_CONFIGURATION_FILE_NAME to serializer<ScoreboardFile>(),
        GRADIENTS_CONFIGURATION_FILE_NAME to serializer<GradientsConfiguration>(),
        ANNOUNCER_CONFIGURATION_FILE_NAME to serializer<AnnouncerFile>(),
        COUNTDOWNS_CONFIGURATION_FILE_NAME to serializer<CountdownFile>(),
        STYLES_CONFIGURATION_FILE_NAME to serializer<StylesConfiguration>(),
        ICONS_CONFIGURATION_FILE_NAME to serializer<IconsConfiguration>(),
    )
}

private fun StringBuilder.section(file: String, resources: ConfigurationResourceProvider) {
    section(file, resources, configurationModels.getValue(file))
}

private fun <T> StringBuilder.section(file: String, resources: ConfigurationResourceProvider, model: KSerializer<T>) {
    val yaml = resources.readDefaultConfiguration(file).trimEnd().lines().joinToString("\n") { it.trimEnd() }
    val shipped = YamlReader.read(file, yaml).decodeSettings(model)
    appendLine()
    appendLine("## `$file`")
    appendLine()
    appendLine("| Key | Type | Unit | Required |")
    appendLine("| --- | --- | --- | --- |")
    fields(model.descriptor, "")
    appendLine()
    appendLine("```yaml")
    appendLine(yaml)
    appendLine("```")
    if (shipped !is ScoreboardFile && shipped !is WelcomeConfiguration && (0 until model.descriptor.elementsCount).all(model.descriptor::isElementOptional)) {
        fallback(model, "When you omit keys from an existing file, the plugin uses these values.", shipped)
    }
}

private val defaults = Json { encodeDefaults = true }

private fun <T> StringBuilder.fallback(model: KSerializer<T>, label: String, shipped: T? = null) {
    val empty = defaults.decodeFromJsonElement(model, JsonObject(emptyMap()))
    val values = defaults.encodeToJsonElement(model, empty)
    if (shipped != null && shipped !is AnnouncerFile && values == defaults.encodeToJsonElement(model, shipped)) return

    appendLine()
    appendLine(label)
    appendLine()
    appendLine("```text")
    appendLine(values.renderDefaults(model.descriptor))
    appendLine("```")
}

private fun StringBuilder.fields(model: SerialDescriptor, prefix: String) {
    for (index in 0 until model.elementsCount) {
        val key = prefix + model.getElementName(index)
        val field = model.getElementDescriptor(index)
        val unit = model.getElementAnnotations(index).filterIsInstance<TimeUnit>().singleOrNull()?.name ?: "—"
        val required = if (model.isElementOptional(index)) "no" else "yes"
        if (key == "styles.*.shadow") {
            appendLine("| `$key` | false or object | $unit | $required |")
            fields(serializer<ShadowSettings>().descriptor, "$key.")
            continue
        }
        if (key == "bars.*.progress" || key == "bars.*.worlds.*.progress") {
            appendLine("| `$key` | percentage, source or object | $unit | $required |")
            fields(serializer<BossBarProgress>().descriptor, "$key.")
            continue
        }
        if (model.getElementName(index) == "rows" && field.kind == StructureKind.LIST) {
            appendLine("| `$key` | list of strings or objects | $unit | $required |")
            fields(serializer<SidebarRow>().descriptor, "$key[].")
            continue
        }
        appendLine("| `$key` | ${field.typeName()} | $unit | $required |")
        nestedFields(key, field)
    }
}

private fun StringBuilder.nestedFields(key: String, field: SerialDescriptor) {
    when (field.kind) {
        StructureKind.CLASS -> fields(field, "$key.")

        StructureKind.MAP -> {
            val value = field.getElementDescriptor(1)
            if (value.kind == StructureKind.CLASS) fields(value, "$key.*.")
        }

        else -> Unit
    }
}

private fun SerialDescriptor.typeName(): String = when (kind) {
    StructureKind.CLASS -> "object"

    StructureKind.MAP -> "map of ${getElementDescriptor(1).typeName()}"

    StructureKind.LIST -> "list of ${getElementDescriptor(0).typeName()}"

    else -> when (val name = serialName.substringAfterLast('.').removeSuffix("?")) {
        "JsonElement" -> "string or object"
        else -> name
    }
}
