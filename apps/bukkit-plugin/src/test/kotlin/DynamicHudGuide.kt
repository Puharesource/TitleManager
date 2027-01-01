import dev.tarkan.titlemanager.api.TitleManagerCoreApi
import dev.tarkan.titlemanager.bukkit.animation.DefaultAnimationFiles
import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapability
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapabilityStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeServerVersion
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.plugin.diagnostics.BossBarSupport
import dev.tarkan.titlemanager.bukkit.plugin.diagnostics.VersionModuleSelector
import dev.tarkan.titlemanager.bukkit.runtime.RuntimeTextConstants
import dev.tarkan.titlemanager.bukkit.text.HudFormatting
import dev.tarkan.titlemanager.engine.placeholder.AnimationCall
import dev.tarkan.titlemanager.parser.IntermediaryParser
import dev.tarkan.titlemanager.parser.placeholder.animation.AnimationPlaceholderRegistry
import dev.tarkan.titlemanager.parser.placeholder.variable.VariablePlaceholderRegistry
import dev.tarkan.titlemanager.simulation.releases
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.bukkit.Server
import org.mockbukkit.mockbukkit.MockBukkit
import java.io.File

// Boot the shipped registrations against a disposable server, including aliases and animation files.
fun StringBuilder.dynamicHudGuide() {
    val server = MockBukkit.mock()
    try {
        val settings = MockBukkit.load(TitleManagerPlugin::class.java).runtime.settings
        variables(settings.variables)
        animations(settings.animations, settings.intermediaryParser)
        compatibility(server)
    } finally {
        MockBukkit.unmock()
    }
}

private val descriptions = mapOf(
    "name" to "Player username",
    "displayname" to "Formatted display name",
    "strippeddisplayname" to "Plain display name",
    "world" to "Current world name",
    "world-time" to "World time in ticks",
    "12h-world-time" to "World clock in the indicated format",
    "24h-world-time" to "World clock in the indicated format",
    "world-online" to "Players in this world",
    "server-time" to "Server clock formatted by `formatting.dateFormat` in `config.yml`",
    "server-label" to "Example alias from `placeholders.yml`. Change it to your server name.",
    "max-players" to "Local capacity",
    "online-players" to "Local count. With BungeeCord, append a server name as in `%{online:lobby}`. Without it this still counts local players.",
    "safe-online" to "Local players visible to this player",
    "bungeecord-online" to "Network count via BungeeCord",
    "server" to "Local server name via BungeeCord",
    "balance" to "Vault economy service, formatted by `placeholder.yml`",
    "group" to "Vault permissions service with group support",
    "papi" to "PlaceholderAPI value for this player. Check the expansion on the server. Use `%{papi:vault_eco_balance\\|compact\\|default:N/A}` for an optional decimal balance.",
    "health" to "Current health in points, excluding absorption. Displays up to two decimal places.",
    "max-health" to "Effective maximum points, including modifiers. Client health scaling leaves this unchanged.",
    "health-percentage" to "Current points as a percentage of maximum, from 0 to 100. Write `%{health-percentage}%` to include the sign.",
    "hearts" to "Current points divided by two, including fractional hearts.",
    "max-hearts" to "Effective maximum points divided by two.",
    "absorption" to "Extra absorption points. Older servers use the player handle and report this in diagnostics.",
    "level" to "Current experience level.",
    "xp" to "Points earned in the current level. At level 30 with 25% progress this is 28.",
    "xp-required" to "Full cost of advancing one level, such as 112 at level 30.",
    "xp-remaining" to "Points still needed for the next level. At level 30 with 25% progress this is 84.",
    "xp-percentage" to "Level progress from 0 to 100. Write `%{xp-percentage}%` to include the sign.",
    "total-xp" to "Server's accumulated XP counter. A direct level change can leave this unchanged.",
    "food" to "Current food points.",
    "food-percentage" to "Percentage of a full 20-point food bar. At 16 points this is 80.",
    "saturation" to "Current saturation.",
    "exhaustion" to "Current exhaustion.",
    "air" to "Remaining air in ticks, with a minimum of zero.",
    "max-air" to "Player's maximum air in ticks, including changes made by plugins.",
    "air-percentage" to "Remaining air as a percentage of maximum air, from 0 to 100. A zero or negative maximum gives 0.",
    "air-seconds" to "Remaining air in nominal seconds (20 ticks per second). At 240 ticks this is 12.",
    "gamemode" to "Current game mode, such as Survival. Use `%{gamemode:upper}` for SURVIVAL. The `lower` and `title` shorthands also work.",
    "uuid" to "Player UUID with hyphens.",
    "locale" to "Current client locale, such as en_us. Older servers use the legacy Spigot API and report this in diagnostics.",
    "is-flying" to "`true` while flying. Permission to fly alone gives `false`.",
    "is-sneaking" to "Whether the player is sneaking, as `true` or `false`.",
    "is-sprinting" to "Whether the player is sprinting, as `true` or `false`.",
    "is-swimming" to "Swimming state, as `true` or `false`. Standing in water gives `false`. Servers without a swimming API report `unavailable`.",
    "is-op" to "Whether the player is a server operator, as `true` or `false`.",
    "x" to "Block position rounded down. At -0.2 this shows -1. Use `%{x:1}` for -0.2. Calculations use the precise position.",
    "y" to "Block position rounded down. At -0.2 this shows -1. Use `%{y:1}` for -0.2. Calculations use the precise position.",
    "z" to "Block position rounded down. At -0.2 this shows -1. Use `%{z:1}` for -0.2. Calculations use the precise position.",
    "coordinates" to "X, Y and Z block positions rounded down, such as -1, 64, -3.",
    "yaw" to "Horizontal rotation in degrees. South is 0 and West is 90.",
    "pitch" to "Vertical rotation in degrees. Positive values point down.",
    "direction" to "Nearest of eight compass directions, such as Southwest.",
    "biome" to "Biome at the player's feet, such as Dark Forest. Servers with one biome per column ignore height and report this in diagnostics.",
    "dimension" to "Overworld, Nether, The End or Custom. Use `%{world}` for the world's name.",
    "ping" to "Player latency in milliseconds",
    "tps" to "Paper TPS. Use `%{tps:1}`, `%{tps:5}` or `%{tps:15}` for minutes and `%{tps:short}` for all three.",
    "color" to "Colour the following text with hex or OKLCH, e.g. `%{color:oklch(70% 0.2 150)}`",
    "gradient" to "Blend hex or OKLCH stops in RGB by default. Add `oklch` or `oklch long` to choose the hue path.",
)

private fun StringBuilder.variables(registry: VariablePlaceholderRegistry<PlayerContext>) {
    appendLine()
    appendLine("## Registered values")
    appendLine()
    appendLine("Each row lists equivalent spellings. Define literal or computed aliases in `placeholders.yml`.")
    appendLine("Under `aliases`, set `Health: Vitality`, `reading: '%{builtin:health|fixed:2}'` and `status: '%{Health} %{reading}'` to show each player's points with a label.")
    appendLine("Aliases may reference one another in any order. If validation reports a cycle, break the chain at the named key and reload.")
    appendLine("Names ignore case. An alias named `Health` keeps its value in `%{health}`. Use `%{builtin:health}` to read the player's health.")
    appendLine()
    appendLine("The [Player list example](../examples/player-status/player-list.yml) shows all 37 values for the recipient.")
    appendLine("Its [alias](../examples/player-status/placeholder.yml) supplies a label. `%{builtin:health:1}` rounds the actual points to one decimal place.")
    appendLine("With 25% progress at level 30, `%{xp}/%{xp-required}` gives `28/112`. The server can still report 900 accumulated points in `%{total-xp}`.")
    appendLine("Check `/tm diagnostics` for fallback readings and missing APIs. Use `%{is-swimming|default:Unknown}` to distinguish missing support from `false`.")
    appendLine()
    appendLine("| Syntax | Value and requirements |")
    appendLine("| --- | --- |")
    for ((id, keys) in registry.keys.groupBy { registry[it]!!.id }) {
        val data = when (id) {
            "papi" -> ":vault_eco_balance"
            "color" -> ":#ffaa00"
            "gradient" -> ":[#ffaa00,#ffff55]Ravenhold"
            else -> ""
        }
        val value = descriptions[id] ?: error("Describe the registered value $id")
        val syntax = keys.joinToString(", ") { "`%{$it$data}`" }
        appendLine("| $syntax | $value |")
    }
}

private fun StringBuilder.animations(registry: AnimationPlaceholderRegistry<PlayerContext>, parser: IntermediaryParser) {
    appendLine()
    appendLine("## Registered animations")
    appendLine()
    appendLine("| Syntax | Effect |")
    appendLine("| --- | --- |")
    for (key in registry.keys.sorted()) {
        val motion = dev.tarkan.titlemanager.animation.Motion.byId[key]
        val (data, effect) = if (motion != null) {
            ":" + motion.example to motion.description
        } else {
            when (key) {
                "countdown" -> ":10" to "Count down from ten"

                "text_write" -> ":Ravenhold" to "Type the text"

                "text_delete" -> ":Ravenhold" to "Erase the text"

                "marquee" -> ":[0;2;0][8]Ravenhold" to "Scroll through eight characters at a time"

                "shine" -> ":[0;2;0][&6;&e]Ravenhold" to "Sweep yellow across gold"

                "cycle" -> ":sunset" to "Cycle the colour of following text"

                "gradient" -> ":[sunset]Ravenhold" to "Move a named gradient across text"

                "cgradient" -> ":[sunset]Ravenhold" to "Fit a moving gradient to the text length"

                else -> {
                    check("$key.txt" in DefaultAnimationFiles.FILE_NAMES) { "Describe the registered animation $key" }
                    "" to "Shipped file `animations/$key.txt`"
                }
            }
        }
        val example = "\${$key$data}"
        val node = parser.parseLine(example).parse().single() as AnimationCall
        checkNotNull(registry[node.id]).compile(node.data)
        appendLine("| `$example` | $effect |")
    }
    val hold = parser.parseLine("[0;20;0]Ravenhold").timing.stayMilliseconds
    appendLine()
    appendLine("Use tick timings for shine, marquee and file frames. A file line starting with `[0;20;0]` holds for $hold ms.")
    appendLine("`cycle`, `gradient` and `cgradient` require the referenced name in `gradients.yml`. The shipped example uses `sunset`.")
    appendLine()
    appendLine("In `minimessage` and `mixed` mode, place spans and placeholders inside the effect, for example")
    appendLine("`\${text_write:<gold><bold>Hi %{name}!</bold></gold>}` or `\${marquee:[0;4;0][3]<font:hud:heading>🪐 Café</font>}`.")
    appendLine("Each pass measures the resolved text. Emoji and letters with combining marks advance as complete characters.")
    appendLine("A nested colour overrides the moving gradient or shine on that span. Put the colour outside the effect to let it animate.")
}

private fun StringBuilder.compatibility(server: Server) {
    val selector = VersionModuleSelector.fromServiceLoader()
    val gold = TitleManagerCoreApi.legacyColorCode("#ffaa00")
    fun Boolean.answer() = if (this) "yes" else "no"
    val modules = mutableMapOf<String, String>()
    val groups = releases.groupBy { release ->
        val version = RuntimeServerVersion(release.version, release.version, null, release.revision)
        val adapter = selector.select(server, version)
        modules[release.version] = adapter.id
        fun available(feature: String) = adapter.capabilities.any {
            it.name == feature && it.status == RuntimeCapabilityStatus.AVAILABLE
        }
        check(available(RuntimeCapability.TITLES) && available(RuntimeCapability.SIDEBAR))
        val playerList = available(RuntimeCapability.PLAYER_LIST)
        val actionbar = available(RuntimeCapability.ACTIONBAR)
        val colour = if (HudFormatting(version) {}.adapt(gold) == gold) "RGB" else "legacy"
        val timing = if (adapter.supportsTitleTiming) "custom" else "default"
        val bars = BossBarSupport(object : Server by server {
            override fun getBukkitVersion() = release.version
        })
        val support = if (playerList && actionbar && adapter.supportsTitleTiming) "Full" else "Partial"
        "${playerList.answer()} | ${actionbar.answer()} | $colour | $timing | ${bars.available.answer()} | $support"
    }
    appendLine()
    appendLine("## Minecraft compatibility")
    appendLine()
    val first = releases.first().version
    val last = releases.last().version
    check("$first-$last" == System.getProperty("titleManagerSupportedMinecraftVersions"))
    val java = requireNotNull(System.getProperty("titleManagerJava"))
    appendLine("Target Minecraft $first through $last on Java $java or later.")
    appendLine("Full covers the default HUD. Partial means a display or custom Title timing is missing. Unsupported means no maintained route.")
    appendLine("Every listed release offers Titles and a Sidebar. Boss bars are optional. Default timing ignores custom fades and stay.")
    val old = RuntimeServerVersion("1.7.10", "1.7.10", null, "v1_7_R4")
    check(selector.select(server, old).id == "unsupported")
    appendLine("For example, Minecraft ${old.minecraftVersion} is unsupported.")
    appendLine()
    appendLine("Without a matching revision module, 1.8 through 1.11.2 uses default Title timing and lacks Actionbar and Player list.")
    appendLine("On 1.12 through 1.16.1 the API fallback lacks only the Player list.")
    appendLine()
    verifiedBuilds(modules, java.toInt())
    appendLine()
    appendLine("Use a Java version your server accepts. Some older launchers reject newer JVMs before loading any plugin. Other builds and forks remain unverified.")
    appendLine("Check the [live build results](https://github.com/Puharesource/TitleManager/issues/885) before installing. The table describes adapter selection. Confirm the selected route with `/tm diagnostics`.")
    appendLine()
    appendLine("| Server versions | Player list | Actionbar | Colour | Title timing | Boss bar | Support |")
    appendLine("| --- | --- | --- | --- | --- | --- | --- |")
    for ((limits, group) in groups) {
        appendLine("| ${group.joinToString { it.version }} | $limits |")
    }
    appendLine()
    appendLine("A legacy server maps RGB to the nearest of 16 colours. A Client version before 1.16 also needs the legacy palette.")
    appendLine("Through 1.12.2, budget ${RuntimeTextConstants.LEGACY_SCOREBOARD_TITLE_LIMIT} UTF-16 units for a Sidebar heading and two fields of ${RuntimeTextConstants.LEGACY_SCOREBOARD_TEAM_TEXT_LIMIT} for each row, including formatting.")
}

private fun StringBuilder.verifiedBuilds(modules: Map<String, String>, minimumJava: Int) {
    val evidence = Json.parseToJsonElement(File(System.getProperty("titleManagerServerEvidence")).readText()).jsonObject
    val builds = evidence.getValue("servers").jsonArray.map { it.jsonObject }
    val delivered = builds.filter { it.getValue("result").jsonPrimitive.content == "delivered" }
    for (family in listOf("Spigot", "Paper")) {
        val verified = delivered.filter { it.getValue("server").jsonPrimitive.content == family }
        check(verified.isNotEmpty())
        val byJava = verified.groupBy { it.getValue("java").jsonPrimitive.content.toInt() }
        for ((runtime, rows) in byJava.toSortedMap()) {
            val versions = rows.map { it.getValue("version").jsonPrimitive.content }
            check(runtime >= minimumJava && versions.distinct() == versions)
            for (row in rows) {
                val version = row.getValue("version").jsonPrimitive.content
                val observed = row.getValue("module").jsonPrimitive.content
                check(modules[version] == observed) {
                    "$family $version ran $observed, but the selector chose ${modules[version]}"
                }
            }
            for ((launch, group) in rows.groupBy { it["launch"]?.jsonPrimitive?.content }) {
                val names = group.joinToString { it.getValue("version").jsonPrimitive.content }
                append("Verified $family builds on Java $runtime for Minecraft $names.")
                if (launch != null) append(" $launch")
                appendLine()
            }
        }
    }
}
