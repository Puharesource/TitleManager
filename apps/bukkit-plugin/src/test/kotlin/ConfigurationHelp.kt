import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationFiles
import dev.tarkan.titlemanager.bukkit.configuration.MAX_SCOREBOARD_LINES
import dev.tarkan.titlemanager.bukkit.configuration.ScoreboardFile
import dev.tarkan.titlemanager.minecraft.yaml.YamlReader

internal const val EXTENSION_HELP = "Use namespace:name under extensions. Missing providers produce an extension.unavailable warning. Their settings are preserved without evaluation."
internal val sidebarVersion = ScoreboardFile().schemaVersion

private fun sidebarDefaults(source: String) = YamlReader.sidebar(ConfigurationFiles.SCOREBOARD_CONFIGURATION_FILE_NAME, source).resolve().main

private val legacy = sidebarDefaults("{}")
private val structured = sidebarDefaults("rows: []")
internal val sidebarIntervalHelp = "The main Sidebar defaults to ${structured.updateIntervalMilliseconds} milliseconds between updates."
internal val sidebarScoreHelp = "Show ordering numbers where supported. Defaults to ${legacy.showScores} for content and ${structured.showScores} for rows."

private val fieldHelp = mapOf(
    "textFormat" to "Choose how to interpret text formatting.",
    "actionbarTextFormat" to "Choose how to interpret text formatting.",
    "updateInterval" to "Minimum time between updates",
    "updateIntervalMilliseconds" to "Minimum time between updates",
    "delay" to "Wait before showing the message",
    "delayMilliseconds" to "Wait before showing the message",
    "duration" to "How long this lasts",
    "interval" to "Time between starts",
    "initialDelay" to "Wait before the first scheduled message",
    "fadeIn" to "Time for the Title to appear",
    "stay" to "Time the Title remains fully visible",
    "fadeOut" to "Time for the Title to disappear",
    "transition" to "Time to animate a change in progress",
    "adHocRetention" to "How long to retain ended ad hoc Countdowns",
    "enabled" to "Turn this feature or entry on or off.",
    "refreshIntervals" to "Override the 1s default with e.g. 5s or 100t. Use %{papi:luckperms_prefix}, %{balance} or %{group} without transformations.",
    "refreshIntervalsMilliseconds" to "Refresh each external placeholder every 100 to 86400000 milliseconds. The default is 1000.",
    "mode" to "Choose standard for automatic displays or api-only for requests.",
    "general" to "Logging and update checks.",
    "updateTrack" to "Least stable release track to include when checking for updates.",
    "formatting" to "Global text, date and number settings.",
    "integrations" to "Optional integrations.",
    "bungeeCord" to "Enable BungeeCord features and placeholders.",
    "debug" to "Enable diagnostic logging.",
    "usingConfig" to "Enable displays configured in YAML.",
    "usingBungeeCord" to "Enable BungeeCord features and placeholders.",
    "checkForUpdates" to "Check for newer TitleManager releases.",
    "header" to "Text above the Player list.",
    "footer" to "Text below the Player list.",
    "firstJoin" to "Welcome for a player's first visit.",
    "onJoin" to "Welcome when joining in this world.",
    "onEnter" to "Welcome when moving into this world.",
    "variants" to "Name each alternative Welcome.",
    "avoidRepeats" to "Skip the last choice when another is eligible.",
    "selection" to "Choose how to pick the next entry.",
    "persistSelection" to "Keep selection history across restarts.",
    "weight" to "Relative likelihood for weighted selection.",
    "title" to "Main text to display.",
    "subtitle" to "Smaller text below the Title.",
    "timings" to "Control the three phases of the Title.",
    "announcements" to "Legacy rotations by name.",
    "titles" to "Legacy Title messages in rotation order.",
    "expiration" to "Clear a timed Actionbar immediately or let it fade.",
    "animationMode" to "Repeat the animation or hold its final frame.",
    "bossBar" to "Name a Boss bar or supply an inline definition.",
    "bars" to "Reusable Boss bars by name.",
    "type" to "Choose how this Boss bar starts and ends.",
    "mandatory" to "Keep the bar visible even when optional bars are hidden.",
    "order" to "Lower numbers appear first.",
    "maxVisibleBars" to "Limit visible bars. Mandatory bars can exceed the limit.",
    "effects" to "Environmental effects while the bar is visible.",
    "darkenSky" to "Darken the sky.",
    "fog" to "Show fog.",
    "playMusic" to "Play boss music.",
    "progress" to "Use a percentage, source or progress settings.",
    "countdown" to "Name the Countdown that supplies progress.",
    "follow" to "Start and stop a controlled bar with the named Countdown. Omit duration and keep the same link in every world.",
    "current" to "Current amount to compare with max.",
    "max" to "Positive amount for a full bar.",
    "inverted" to "Reverse the progress direction.",
    "style" to "Choose a solid or segmented Boss bar.",
    "schedules" to "Set up automatic Announcement schedules by name.",
    "defaults" to "Settings inherited by messages in this schedule.",
    "reference" to "Name an existing definition to inherit its settings.",
    "id" to "Stable identifier for this entry.",
    "chat" to "Chat lines in display order.",
    "hover" to "Text shown when hovering over the line.",
    "click" to "Interaction when the player clicks this line.",
    "action" to "Choose the click behaviour.",
    "countdowns" to "Countdown definitions by name.",
    "deadline" to "End timestamp with an offset or a separate timezone.",
    "startsAt" to "Origin for measuring progress towards the deadline.",
    "timezone" to "Time zone for local timestamps, such as Europe/Copenhagen.",
    "scope" to "Share one timer or run it separately for each player.",
    "start" to "Start automatically or wait for a manual start.",
    "onDisconnect" to "What happens to a personal timer when the player leaves.",
    "inactiveText" to "Text to show before the timer starts.",
    "completedText" to "Text to show after the timer finishes.",
    "milestones" to "Messages keyed by positive time remaining. Use ticks for a tick timer and elapsed units for elapsed timers or deadlines.",
    "onComplete" to "Announcement when the timer reaches zero.",
    "onCancel" to "Announcement when the timer is cancelled.",
    "aliases" to "Custom placeholder names and their values or expressions.",
    "locale" to "Language tag for dates and numbers, such as en-US.",
    "dateFormat" to "Date and time pattern for placeholders.",
    "numberFormat" to "Default number formatting for placeholders.",
    "formats" to "Named number formats for placeholder transformations.",
    "pattern" to "Decimal pattern such as #,##0.00.",
    "prefix" to "Text before the formatted number.",
    "suffix" to "Text after the formatted number.",
    "gradients" to "Name each gradient for use in animations.",
    "colorSpace" to "Use the short or long path around the HSL or OKLCH colour wheel.",
    "precision" to "Number of steps in the gradient.",
    "colors" to "At least two quoted hex or OKLCH stops, such as '#ffffff' or 'oklch(80% 0.1 40)'.",
    "styles" to "Reusable text formatting by name.",
    "fontFallbacks" to "Fallback rules keyed by font identifier.",
    "font" to "Font identifier such as minecraft:default.",
    "packId" to "Lowercase UUID of the resource pack.",
    "color" to "Colour to apply.",
    "shadow" to "Use false to disable the text shadow or supply its colour and opacity.",
    "opacity" to "Shadow opacity from 0 to 1.",
    "icons" to "Reusable icons by name. Give each a sprite or a player head.",
    "sprite" to "Sprite identifier such as item/diamond.",
    "head" to "Player name, UUID or skin texture key.",
    "atlas" to "Optional texture atlas for a sprite.",
    "content" to "Legacy Sidebar text. The first line appears at the bottom.",
    "rows" to "Up to $MAX_SCOREBOARD_LINES Sidebar rows from top to bottom. Blanks and repeats count. Worlds inherit the list unless they replace it.",
    "showScore" to "Override score visibility for this row.",
    "showScores" to sidebarScoreHelp,
    "scoreStyle" to "Formatting only for the numeric score. Use value for visible text.",
    "inheritScoreStyle" to "Use the main Sidebar's score style in this world.",
    "text" to "Text to display.",
    "schemaVersion" to "Sidebar format version. Use $sidebarVersion or omit it to keep existing behaviour.",
    "configVersion" to "Legacy release metadata. Only schemaVersion selects the format.",
)

internal fun configurationHelp(model: String, key: String, unit: String?): String {
    if (model == "GlobalConfiguration" && key == "schemaVersion") return "Use 1. Without this marker config.yml is a 2.x migration source."
    if (model == "ScoreboardFile" && key == "updateInterval") return "$sidebarIntervalHelp Use 50ms or 1t. Omit updateIntervalMilliseconds."
    val help = fieldDescription(model, key)
    return when (unit) {
        null -> help
        "ticks or elapsed" -> "$help in server ticks (20 or 20t) or elapsed time (1s or 1m30s)."
        else -> "$help in $unit."
    }
}

private fun fieldDescription(model: String, key: String) = when (key) {
    "enabled" -> when (model) {
        "BossBarsConfigurationFile" -> "Start persistent bars and follow Countdowns automatically. With schemaVersion 1 in config.yml, named requests work even when false."
        "ActionbarFile" -> "Start the Background Actionbar. Named messages remain available."
        "AnnouncerFile" -> "Run automatic schedules. Named Announcements remain available."
        else -> fieldHelp.getValue(key)
    }

    "worlds" -> worldsHelp(model)

    "value" -> valueHelp(model)

    "bold", "italic", "underlined", "strikethrough", "obfuscated" -> "Toggle the $key text decoration."

    "fallback" -> fallbackHelp(model)

    else -> messageHelp(model, key)
}

private fun messageHelp(model: String, key: String) = when (key) {
    "actionbar" -> if (model == "AnnouncerEntryConfiguration") {
        "Legacy Actionbars in rotation order."
    } else {
        "Use literal text or an object with text or a named Actionbar reference."
    }

    "messages" -> if (model == "AnnouncementSchedule") {
        "List references or inline Announcements."
    } else {
        "Reusable messages by name."
    }

    "persistent" -> if (model == "CountdownSettings") {
        "Restore this timer after shutdown."
    } else {
        "Keep the Actionbar visible until cleared or replaced."
    }

    "format" -> if (model == "CountdownSettings") {
        "Use compact, verbose or a duration pattern such as mm:ss."
    } else {
        "Decimal pattern for displaying numbers."
    }

    else -> fieldHelp[key] ?: error("Missing editor help for $model.$key")
}

private fun valueHelp(model: String) = when (model) {
    "BossBarProgress" -> "Percentage or source used to fill the bar."
    "ChatClick" -> "URL, command suggestion or text to copy."
    else -> "Value to the right of the Sidebar row."
}

private fun fallbackHelp(model: String) = when (model) {
    "NamedIcon" -> "Alternative text when the icon cannot be shown. An empty string hides it."
    "NamedStyle" -> "Fallback rule for the style's font."
    else -> "Complete replacement row when the value cannot appear separately. Omit to join the label and value."
}

private fun worldsHelp(model: String) = when (model) {
    "PlayerListFile" -> "With schemaVersion 1 in config.yml, worlds inherit omitted settings. Legacy worlds replace the full list and default to a Nether layout."
    "ActionbarFile" -> "Inherit the background and override individual settings per world."
    else -> "Override settings by world name."
}
