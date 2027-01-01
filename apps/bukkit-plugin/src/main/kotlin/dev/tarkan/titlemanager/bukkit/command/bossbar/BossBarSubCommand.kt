package dev.tarkan.titlemanager.bukkit.command.bossbar

import dev.tarkan.titlemanager.bukkit.api.BossBarColor
import dev.tarkan.titlemanager.bukkit.command.CommandContext
import dev.tarkan.titlemanager.bukkit.command.CommandError
import dev.tarkan.titlemanager.bukkit.command.CommandParameter
import dev.tarkan.titlemanager.bukkit.command.looksLikeOption
import de.comahe.i18n4k.messages.MessageBundleLocalizedString
import dev.tarkan.titlemanager.bukkit.command.CommandParameters
import dev.tarkan.titlemanager.bukkit.command.scopeOptions
import dev.tarkan.titlemanager.bukkit.command.RootSubCommand
import dev.tarkan.titlemanager.bukkit.command.TitleManagerSubCommand
import dev.tarkan.titlemanager.bukkit.command.checkBroadcastMessage
import dev.tarkan.titlemanager.bukkit.command.targets
import dev.tarkan.titlemanager.bukkit.concurrency.CoroutineScopeManager
import dev.tarkan.titlemanager.bukkit.configuration.BossBarDefinition
import dev.tarkan.titlemanager.bukkit.configuration.BossBarType
import dev.tarkan.titlemanager.bukkit.configuration.BossBarsConfiguration
import dev.tarkan.titlemanager.bukkit.context.Audience
import dev.tarkan.titlemanager.bukkit.context.BossBarActivations.Key
import dev.tarkan.titlemanager.bukkit.context.BossBarActivations.Reference
import dev.tarkan.titlemanager.bukkit.extensions.toComponent
import dev.tarkan.titlemanager.bukkit.extensions.toggleText
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.storage.PlayerStorage
import dev.tarkan.titlemanager.minecraft.authoring.BossBarProgress
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import java.util.UUID
import dev.tarkan.titlemanager.bukkit.localization.BossBarCommandMessages as Messages

class BossBarSubCommand(plugin: TitleManagerPlugin, scopes: CoroutineScopeManager, toggle: TitleManagerSubCommand, config: BossBarsConfiguration) :
    RootSubCommand(
        "bossbar",
        "bb",
        description = Messages.description,
        runCommand = { type, body -> scopes.run(type, body) },
        shortcuts = listOf(toggle),
        subCommands = listOf(
            SendBar(plugin, config, Operation.SHOW),
            SendBar(plugin, config, Operation.SEND, "message", "msg"),
            SendBar(plugin, config, Operation.BROADCAST, "bc"),
            ListBars(plugin, config),
            ActiveBars(plugin),
            HideBar(plugin),
            RemoveBar(plugin),
            ClearBars(plugin, all = false),
            ClearBars(plugin, all = true),
        ),
    )

private enum class Operation(val description: MessageBundleLocalizedString, val permission: String) {
    SHOW(Messages.show, "show"),
    SEND(Messages.message, "message"),
    BROADCAST(Messages.broadcast, "broadcast"),
    ;

    val broadcast get() = this == BROADCAST
    val show get() = this == SHOW
}

private class SendBar(
    private val plugin: TitleManagerPlugin,
    private val config: BossBarsConfiguration,
    private val operation: Operation,
    vararg aliases: String,
) : TitleManagerSubCommand(
    operation.name.lowercase(),
    *aliases,
    description = operation.description,
    permission = "titlemanager.command.bossbar.${operation.permission}",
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
            return if (operation.show && rest.size == 1) names.filter { it.startsWith(prefix, true) } else emptyList()
        }
        if (!prefix.startsWith('-')) {
            return if (operation.broadcast) emptyList() else plugin.server.completePlayerNames(arrayOf(prefix))
        }
        return candidates(prefix, sender, flags).filter { it.startsWith(prefix, true) && it.substringBefore('=').drop(1) !in flags }
    }

    private fun candidates(prefix: String, sender: CommandSender, flags: CommandParameters) = when (prefix.substringBefore('=').lowercase()) {
            "-bar" if !operation.show && '=' in prefix -> names.map { "-bar=$it" }

            "-world" if operation.broadcast && '=' in prefix && "radius" !in flags -> plugin.server.worlds.map { "-world=${it.name}" }

            "-color" if '=' in prefix -> BossBarColor.entries.map { "-color=${it.name.lowercase()}" }

            "-progress" if '=' in prefix -> listOf("-progress=remaining", "-progress=elapsed")

            else -> buildList {
                addAll(listOf("-silent", "-duration", "-id", "-mandatory", "-color", "-progress"))
                if (!operation.show) add("-bar")
                if (operation.broadcast) addAll(flags.scopeOptions(sender))
            }
        }

    override suspend fun executeCommand(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext) {
        val (flags, rest) = parseFlags(parameters, args)
        if (!operation.broadcast && ("world" in flags || "radius" in flags)) {
            throw CommandError("Use -world or -radius only with broadcast.")
        }
        checkBroadcastMessage(rest)
        val player = if (operation.broadcast) null else plugin.player(rest.firstOrNull())
        val text = rest.drop(if (player == null) 0 else 1).joinToString(" ")
        val named = namedBar(rest, flags, text)
        val id = flags.getValue("id") ?: named ?: if (flags.duration != null) {
            UUID.randomUUID().toString()
        } else {
            throw CommandError("Use -id=<id> for a controlled Boss bar.")
        }
        val key = Key(id, plugin, audience(player, flags, sender))
        try {
            activate(key, named, text, flags)
        } catch (failure: IllegalArgumentException) {
            throw CommandError(failure.message.orEmpty(), failure)
        }
        sender.sendIfNotSilent(flags, Messages.started.toComponent(id, context.locale))
    }

    private fun namedBar(rest: List<String>, flags: CommandParameters, text: String): String? {
        val named = if (operation.show) {
            if (rest.size != 2) throw CommandError("Use /tm bossbar show <player> <id>.")
            rest.last()
        } else {
            flags.getValue("bar")
        }
        if (named != null && !operation.show && text.isNotEmpty()) throw CommandError("Choose -bar=<id> or text.")
        return named
    }

    private fun audience(player: Player?, flags: CommandParameters, sender: CommandSender): Audience {
        if (player != null) return Audience.Personal(player.uniqueId)
        val targets = flags.targets(sender) ?: return Audience.Server
        return Audience.Targeted(targets.mapTo(mutableSetOf()) { it.uniqueId })
    }

    private fun activate(key: Key, named: String?, text: String, flags: CommandParameters) {
        val duration = flags.duration
        val color = flags.getValue("color")
        val mandatory = "mandatory" in flags
        val progress = flags.progress()
        var reference: Reference? = null
        val definition = when {
            named == null -> BossBarDefinition(
                text = text,
                type = if (duration == null) BossBarType.CONTROLLED else BossBarType.TIMED,
                duration = duration,
                color = color ?: "white",
                mandatory = mandatory,
                progress = progress,
            )

            named == key.id && !flags.hasOverrides() -> null

            else -> {
                val bar = config.bars[named]?.takeIf { it.enabledAnywhere && it.type != BossBarType.PERSISTENT }
                    ?: throw CommandError("Expected an enabled timed or controlled Boss bar '$named'.")
                reference = Reference(named, bar.type) { base ->
                    base.copy(
                        type = if (duration == null) base.type else BossBarType.TIMED,
                        duration = duration ?: base.duration,
                        color = color ?: base.color,
                        mandatory = mandatory || base.mandatory,
                        progress = progress ?: base.progress,
                    )
                }
                reference.apply(bar)
            }
        }
        plugin.bossBars.activate(key, definition, reference)
    }

    private fun CommandParameters.progress() = getValue("progress")?.let { BossBarProgress(value = it) }

    private fun CommandParameters.hasOverrides() = "duration" in this || "color" in this || "progress" in this || "mandatory" in this
}

internal fun TitleManagerPlugin.player(name: String?) = name?.let(server::getPlayerExact) ?: throw CommandError("Expected an online player. Received '${name.orEmpty()}'.")

private fun parseFlags(parameters: CommandParameters, args: Array<out String>): Pair<CommandParameters, List<String>> {
    val extra = args.takeWhile { it.looksLikeOption() }.map {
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

internal class ToggleBars(private val plugin: TitleManagerPlugin, private val storage: PlayerStorage) :
    TitleManagerSubCommand(
        "toggle",
        description = Messages.toggle,
        permission = "titlemanager.command.bossbar.toggle",
        playerOnly = true,
    ) {
    private val supported = plugin.bossBars.supportFor(null).level != SupportLevel.UNAVAILABLE

    override fun isVisibleTo(sender: CommandSender): Boolean = supported && super.isVisibleTo(sender)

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
