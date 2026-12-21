import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationFiles
import dev.tarkan.titlemanager.bukkit.configuration.MAX_SCOREBOARD_LINES
import dev.tarkan.titlemanager.bukkit.configuration.ScoreboardFile
import dev.tarkan.titlemanager.minecraft.yaml.YamlReader

internal const val extensionHelp = "Use namespace:name under extensions. Missing providers produce an extension.unavailable warning. Their settings are preserved without evaluation."
internal val sidebarVersion = ScoreboardFile().schemaVersion

private fun sidebarDefaults(source: String) = YamlReader.sidebar(ConfigurationFiles.SCOREBOARD_CONFIGURATION_FILE_NAME, source).resolve().main

private val legacy = sidebarDefaults("{}")
private val structured = sidebarDefaults("rows: []")
internal val sidebarIntervalHelp = "The main Sidebar defaults to ${structured.updateIntervalMilliseconds} milliseconds between updates."
internal val sidebarScoreHelp = "Show ordering numbers where supported. Defaults to ${legacy.showScores} for content and ${structured.showScores} for rows."

private val versionHelp = mapOf(
    "schemaVersion" to "Sidebar format version. Use $sidebarVersion or omit it to keep existing behaviour.",
    "configVersion" to "Configuration version used for upgrades.",
)

internal fun configurationHelp(model: String, key: String, unit: String?): String {
    if (model == "ScoreboardFile" && key == "updateIntervalMilliseconds") return sidebarIntervalHelp
    val help = when (key) {
        "textFormat", "actionbarTextFormat" -> "Choose how to interpret text formatting."

        "updateIntervalMilliseconds" -> "Minimum time between updates"

        "delay", "delayMilliseconds" -> "Wait before showing the message"

        "duration" -> "How long this lasts"

        "interval" -> "Time between starts"

        "initialDelay" -> "Wait before the first scheduled message"

        "fadeIn" -> "Time for the Title to appear"

        "stay" -> "Time the Title remains fully visible"

        "fadeOut" -> "Time for the Title to disappear"

        "transition" -> "Time to animate a change in progress"

        "adHocRetention" -> "How long to retain ended ad hoc Countdowns"

        "enabled" -> "Turn this feature or entry on or off."

        in versionHelp -> versionHelp.getValue(key)

        "refreshIntervalsMilliseconds" -> "Refresh each external placeholder every 100 to 86400000 milliseconds. The default is 1000."

        "debug" -> "Enable diagnostic logging."

        "usingConfig" -> "Enable displays configured in YAML."

        "usingBungeeCord" -> "Enable BungeeCord features and placeholders."

        "checkForUpdates" -> "Check for newer TitleManager releases."

        "databaseConnectionString" -> "Database connection setting. Keep credentials private."

        "combatLogX" -> "Enable the CombatLogX integration."

        "worlds" -> worldsHelp(model)

        "header" -> "Text above the Player list."

        "footer" -> "Text below the Player list."

        "firstJoin" -> "Welcome for a player's first visit."

        "onJoin" -> "Welcome when joining in this world."

        "onEnter" -> "Welcome when moving into this world."

        "variants" -> "Name each alternative Welcome."

        "avoidRepeats" -> "Skip the last choice when another is eligible."

        "selection" -> "Choose how to pick the next entry."

        "persistSelection" -> "Keep selection history across restarts."

        "weight" -> "Relative likelihood for weighted selection."

        "title" -> "Main text to display."

        "subtitle" -> "Smaller text below the Title."

        "timings" -> "Control the three phases of the Title."

        "announcements" -> "Legacy rotations by name."

        "titles" -> "Legacy Title messages in rotation order."

        "actionbar" -> if (model == "AnnouncerEntryConfiguration") {
            "Legacy Actionbars in rotation order."
        } else {
            "Use literal text or an object with text or a named Actionbar reference."
        }

        "expiration" -> "Clear a timed Actionbar immediately or let it fade."

        "animationMode" -> "Repeat the animation or hold its final frame."

        "bossBar" -> "Name a Boss bar or supply an inline definition."

        "bars" -> "Reusable Boss bars by name."

        "type" -> "Choose how this Boss bar starts and ends."

        "mandatory" -> "Keep the bar visible even when optional bars are hidden."

        "order" -> "Lower numbers appear first."

        "maxVisibleBars" -> "Limit visible bars. Mandatory bars can exceed the limit."

        "effects" -> "Environmental effects while the bar is visible."

        "darkenSky" -> "Darken the sky."

        "fog" -> "Show fog."

        "playMusic" -> "Play boss music."

        "progress" -> "Use a percentage, source or progress settings."

        "countdown" -> "Name the Countdown that supplies progress."

        "follow" -> "Start and stop a controlled bar with the named Countdown. Omit duration and keep the same link in every world."

        "current" -> "Current amount to compare with max."

        "max" -> "Positive amount for a full bar."

        "inverted" -> "Reverse the progress direction."

        "style" -> "Choose a solid or segmented Boss bar."

        "schedules" -> "Set up automatic Announcement schedules by name."

        "defaults" -> "Settings inherited by messages in this schedule."

        "messages" -> if (model == "AnnouncementSchedule") {
            "List references or inline Announcements."
        } else {
            "Reusable messages by name."
        }

        "reference" -> "Name an existing definition to inherit its settings."

        "id" -> "Stable identifier for this entry."

        "chat" -> "Chat lines in display order."

        "hover" -> "Text shown when hovering over the line."

        "click" -> "Interaction when the player clicks this line."

        "action" -> "Choose the click behaviour."

        "value" -> when (model) {
            "BossBarProgress" -> "Percentage or source used to fill the bar."
            "ChatClick" -> "URL, command suggestion or text to copy."
            else -> "Value to the right of the Sidebar row."
        }

        "countdowns" -> "Countdown definitions by name."

        "deadline" -> "End timestamp with an offset or a separate timezone."

        "startsAt" -> "Origin for measuring progress towards the deadline."

        "timezone" -> "Time zone for local timestamps, such as Europe/Copenhagen."

        "scope" -> "Share one timer or run it separately for each player."

        "start" -> "Start automatically or wait for a manual start."

        "onDisconnect" -> "What happens to a personal timer when the player leaves."

        "persistent" -> if (model == "CountdownSettings") {
            "Restore this timer after shutdown."
        } else {
            "Keep the Actionbar visible until cleared or replaced."
        }

        "inactiveText" -> "Text to show before the timer starts."

        "completedText" -> "Text to show after the timer finishes."

        "milestones" -> "Messages keyed by positive time remaining. Use ticks for a tick timer and elapsed units for elapsed timers or deadlines."

        "onComplete" -> "Announcement when the timer reaches zero."

        "onCancel" -> "Announcement when the timer is cancelled."

        "format" -> if (model == "CountdownSettings") {
            "Use compact, verbose or a duration pattern such as mm:ss."
        } else {
            "Decimal pattern for displaying numbers."
        }

        "aliases" -> "Custom placeholder names and their values or expressions."

        "locale" -> "Language tag for dates and numbers, such as en-US."

        "dateFormat" -> "Date and time pattern for placeholders."

        "numberFormat" -> "Default number formatting for placeholders."

        "formats" -> "Named number formats for placeholder transformations."

        "pattern" -> "Decimal pattern such as #,##0.00."

        "prefix" -> "Text before the formatted number."

        "suffix" -> "Text after the formatted number."

        "gradients" -> "Name each gradient for use in animations."

        "colorSpace" -> "Use the short or long path around the HSL or OKLCH colour wheel."

        "precision" -> "Number of steps in the gradient."

        "colors" -> "At least two quoted hex or OKLCH stops, such as '#ffffff' or 'oklch(80% 0.1 40)'."

        "styles" -> "Reusable text formatting by name."

        "fontFallbacks" -> "Fallback rules keyed by font identifier."

        "font" -> "Font identifier such as minecraft:default."

        "packId" -> "Lowercase UUID of the resource pack."

        "color" -> "Colour to apply."

        "bold", "italic", "underlined", "strikethrough", "obfuscated" -> "Toggle the $key text decoration."

        "shadow" -> "Use false to disable the text shadow or supply its colour and opacity."

        "opacity" -> "Shadow opacity from 0 to 1."

        "icons" -> "Reusable icons by name. Give each a sprite or a player head."

        "sprite" -> "Sprite identifier such as item/diamond."

        "head" -> "Player name, UUID or skin texture key."

        "atlas" -> "Optional texture atlas for a sprite."

        "fallback" -> when (model) {
            "NamedIcon" -> "Alternative text when the icon cannot be shown. An empty string hides it."
            "NamedStyle" -> "Fallback rule for the style's font."
            else -> "Complete replacement row when the value cannot appear separately. Omit to join the label and value."
        }

        "content" -> "Legacy Sidebar text. The first line appears at the bottom."

        "rows" -> "Up to $MAX_SCOREBOARD_LINES Sidebar rows from top to bottom. Blanks and repeats count. Worlds inherit the list unless they replace it."

        "showScore" -> "Override score visibility for this row."

        "showScores" -> sidebarScoreHelp

        "scoreStyle" -> "Formatting only for the numeric score. Use value for visible text."

        "inheritScoreStyle" -> "Use the main Sidebar's score style in this world."

        "text" -> "Text to display."

        else -> error("Missing editor help for $model.$key")
    }
    return when (unit) {
        null -> help
        "ticks or elapsed" -> "$help in server ticks (20 or 20t) or elapsed time (1s or 1m30s)."
        else -> "$help in $unit."
    }
}

private fun worldsHelp(model: String) = when (model) {
    "PlayerListFile" -> "Replace the entire Player list per world. Use worlds: {} to remove the default Nether layout."
    "ActionbarFile" -> "Inherit the background and override individual settings per world."
    else -> "Override settings by world name."
}
