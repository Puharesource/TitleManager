package dev.tarkan.titlemanager.bukkit.command.bossbar

import com.charleskorn.kaml.YamlPath
import com.charleskorn.kaml.YamlScalar
import dev.tarkan.titlemanager.bukkit.api.BossBarColor
import dev.tarkan.titlemanager.bukkit.command.CommandContext
import dev.tarkan.titlemanager.bukkit.command.CommandError
import dev.tarkan.titlemanager.bukkit.command.CommandParameter
import dev.tarkan.titlemanager.bukkit.command.CommandParameters
import dev.tarkan.titlemanager.bukkit.command.RootSubCommand
import dev.tarkan.titlemanager.bukkit.command.TitleManagerSubCommand
import dev.tarkan.titlemanager.bukkit.concurrency.CoroutineScopeManager
import dev.tarkan.titlemanager.bukkit.configuration.BossBarDefinition
import dev.tarkan.titlemanager.bukkit.configuration.BossBarType
import dev.tarkan.titlemanager.bukkit.configuration.BossBarsConfiguration
import dev.tarkan.titlemanager.bukkit.context.BossBarActivations.Audience
import dev.tarkan.titlemanager.bukkit.context.BossBarActivations.Key
import dev.tarkan.titlemanager.bukkit.context.BossBarActivations.Reference
import dev.tarkan.titlemanager.bukkit.extensions.toComponent
import dev.tarkan.titlemanager.bukkit.extensions.toggleText
import dev.tarkan.titlemanager.bukkit.localization.BossBarCommandMessages as Messages
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.storage.PlayerStorage
import java.util.UUID
import org.bukkit.command.BlockCommandSender
import org.bukkit.command.CommandSender
import org.bukkit.entity.Entity
import org.bukkit.entity.Player

class BossBarSubCommand(plugin: TitleManagerPlugin, scopes: CoroutineScopeManager, storage: PlayerStorage, config: BossBarsConfiguration) : RootSubCommand(
    "bossbar", "bb",
    description = Messages.description,
    runCommand = { type, body -> scopes.run(type, body) },
    subCommands = listOf(
        SendBar(plugin, config, "show"),
        SendBar(plugin, config, "message", "msg"),
        SendBar(plugin, config, "broadcast", "bc"),
        ToggleBars(plugin, storage),
        ListBars(plugin, config),
        ActiveBars(plugin),
        HideBar(plugin),
        RemoveBar(plugin),
        ClearBars(plugin, all = false),
        ClearBars(plugin, all = true)
    )
)

private class SendBar(
    private val plugin: TitleManagerPlugin,
    private val config: BossBarsConfiguration,
    name: String,
    vararg aliases: String
) :
    TitleManagerSubCommand(name, *aliases,
        description = when (name) {
            "show" -> Messages.show
            "message" -> Messages.message
            else -> Messages.broadcast
        },
        permission = "titlemanager.command.bossbar.$name"
    ) {
    override val acceptsDuration = true

    private val names = config.bars.filterValues { it.enabledAnywhere && it.type != BossBarType.PERSISTENT }.keys.sorted()

    override fun tabComplete(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext): List<String> {
        val prefix = args.lastOrNull().orEmpty()
        val (flags, rest) = try {
            parseFlags(parameters, args.dropLast(1).toTypedArray())
        } catch (_: CommandError) {
            return emptyList()
        }
        if (rest.isNotEmpty()) {
            return if (name == "show" && rest.size == 1) names.filter { it.startsWith(prefix, true) } else emptyList()
        }
        if (!prefix.startsWith('-')) {
            return if (name == "broadcast") emptyList() else plugin.server.completePlayerNames(arrayOf(prefix))
        }
        val candidates = when (prefix.substringBefore('=').lowercase()) {
            "-bar" if name != "show" && '=' in prefix -> names.map { "-bar=$it" }
            "-world" if name == "broadcast" && '=' in prefix -> plugin.server.worlds.map { "-world=${it.name}" }
            "-color" if '=' in prefix -> BossBarColor.entries.map { "-color=${it.name.lowercase()}" }
            "-progress" if '=' in prefix -> listOf("-progress=remaining", "-progress=elapsed")
            else -> buildList {
                addAll(listOf("-silent", "-duration", "-id", "-mandatory", "-color", "-progress"))
                if (name != "show") add("-bar")
                if (name == "broadcast" && "radius" !in flags && "world" !in flags) addAll(listOf("-world", "-radius"))
            }
        }
        return candidates.filter { it.startsWith(prefix, true) && it.substringBefore('=').drop(1) !in flags }
    }

    override suspend fun executeCommand(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext) {
        val (flags, rest) = parseFlags(parameters, args)
        if (name != "broadcast" && ("world" in flags || "radius" in flags)) {
            throw CommandError("Use -world or -radius only with broadcast.")
        }
        if (rest.any { it.substringBefore('=').lowercase() in setOf("-world", "-radius") }) {
            throw CommandError("Place targeting options before the message.")
        }
        val player = if (name == "broadcast") null else plugin.player(rest.firstOrNull())
        val text = rest.drop(if (player == null) 0 else 1).joinToString(" ")
        val named = if (name == "show") {
            if (rest.size != 2) throw CommandError("Use /tm bb show <player> <id>.")
            rest.last()
        } else flags.getValue("bar")
        if (named != null && name != "show" && text.isNotEmpty()) throw CommandError("Choose -bar=<id> or text.")
        val duration = flags.duration
        val id = flags.getValue("id") ?: named ?: if (duration != null) UUID.randomUUID().toString()
            else throw CommandError("Use -id=<id> for a controlled Boss bar.")
        val targets = flags.targets(sender)
        val audience = when {
            player != null -> Audience.Personal(player.uniqueId)
            targets != null -> Audience.Targeted(targets.mapTo(mutableSetOf()) { it.uniqueId })
            else -> Audience.Server
        }
        val color = flags.getValue("color")
        val mandatory = "mandatory" in flags
        val progress = flags.getValue("progress")?.let { YamlScalar(it, YamlPath.root) }
        var reference: Reference? = null
        val definition = when {
            named == null -> BossBarDefinition(
                text = text,
                type = if (duration == null) BossBarType.CONTROLLED else BossBarType.TIMED,
                duration = duration,
                color = color ?: "white",
                mandatory = mandatory,
                progress = progress
            )
            named == id && duration == null && color == null && progress == null && !mandatory -> null
            else -> {
                val bar = config.bars[named]?.takeIf { it.enabledAnywhere && it.type != BossBarType.PERSISTENT }
                    ?: throw CommandError("Expected an enabled timed or controlled Boss bar '$named'.")
                reference = Reference(named, bar.type) { base ->
                    base.copy(
                        type = if (duration == null) base.type else BossBarType.TIMED,
                        duration = duration ?: base.duration,
                        color = color ?: base.color,
                        mandatory = mandatory || base.mandatory,
                        progress = progress ?: base.progress
                    )
                }
                reference.apply(bar)
            }
        }
        try {
            plugin.bossBars.activate(Key(id, plugin, audience), definition, reference)
        } catch (failure: IllegalArgumentException) {
            throw CommandError(failure.message.orEmpty())
        }
        sender.sendIfNotSilent(flags, Messages.started.toComponent(id, context.locale))
    }
}

internal fun TitleManagerPlugin.player(name: String?) =
    name?.let(server::getPlayerExact) ?: throw CommandError("Expected an online player. Received '${name.orEmpty()}'.")

private fun parseFlags(parameters: CommandParameters, args: Array<out String>): Pair<CommandParameters, List<String>> {
    val extra = args.takeWhile { it.startsWith('-') }.map {
        CommandParameter(it.drop(1).substringBefore('=').lowercase(), if ('=' in it) it.substringAfter('=') else null)
    }
    val flags = parameters + CommandParameters(extra)
    val used = mutableSetOf<String>()
    for ((key, value) in flags.entries) {
        val name = key.lowercase()
        if (!used.add(name)) throw CommandError("Use -$name only once.")
        when (name) {
            "mandatory", "silent" -> if (value != null) throw CommandError("Use -$name without a value.")
            "world", "radius", "bar", "id", "duration", "progress", "color" -> if (value.isNullOrBlank()) throw CommandError("Use -$name=<value>.")
            else -> throw CommandError("Unknown option -$name.")
        }
    }
    return flags to args.drop(extra.size)
}

private fun CommandParameters.targets(sender: CommandSender): Collection<Player>? {
    val world = getValue("world")
    val radius = getValue("radius")
    if (world == null && radius == null) return null
    if (world != null && radius != null) throw CommandError("Choose -world or -radius.")
    val targets = if (world != null) {
        sender.server.getWorld(world)?.players ?: throw CommandError("Unknown world '$world'.")
    } else {
        val range = radius?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }
            ?: throw CommandError("Use a positive radius in blocks.")
        val origin = when (sender) {
            is Entity -> sender.location
            is BlockCommandSender -> sender.block.location
            else -> throw CommandError("A radius requires a sender with a location.")
        }
        origin.world.players.filter { it.location.distance(origin) <= range }
    }
    if (targets.isEmpty()) throw CommandError("No online players in the selected area.")
    return targets
}

private class ToggleBars(private val plugin: TitleManagerPlugin, private val storage: PlayerStorage) :
    TitleManagerSubCommand("toggle", description = Messages.toggle,
        permission = "titlemanager.command.bossbar.toggle", playerOnly = true) {
    override suspend fun executeCommand(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext) {
        parameters.validateControl(plugin)
        if (args.isNotEmpty()) throw CommandError("Use /tm bb toggle.")
        val player = sender as Player
        val visible = !storage.get(player).isBossBarEnabled
        storage.setBossBarEnabled(player.uniqueId, visible)
        plugin.bossBars.setOptionalVisible(player, visible)
        sender.sendIfNotSilent(parameters, Messages.toggled.toComponent(visible.toggleText, context.locale))
    }
}
