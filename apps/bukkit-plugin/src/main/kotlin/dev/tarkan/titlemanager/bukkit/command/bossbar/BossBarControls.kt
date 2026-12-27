package dev.tarkan.titlemanager.bukkit.command.bossbar

import dev.tarkan.titlemanager.bukkit.command.CommandContext
import dev.tarkan.titlemanager.bukkit.command.CommandError
import dev.tarkan.titlemanager.bukkit.command.CommandParameters
import dev.tarkan.titlemanager.bukkit.command.TitleManagerSubCommand
import dev.tarkan.titlemanager.bukkit.configuration.BossBarsConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.configString
import dev.tarkan.titlemanager.bukkit.context.Audience
import dev.tarkan.titlemanager.bukkit.context.BossBarActivations
import dev.tarkan.titlemanager.bukkit.extensions.toComponent
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import org.bukkit.command.CommandSender
import dev.tarkan.titlemanager.bukkit.localization.BossBarCommandMessages as Messages

internal fun CommandParameters.validateControl(plugin: TitleManagerPlugin) {
    plugin.bossBars.requireSupport()
    if (entries.size > 1 || entries.any { !it.name.equals("silent", true) || it.value != null }) {
        throw CommandError("Only -silent is allowed with this operation.")
    }
}

internal class ListBars(private val plugin: TitleManagerPlugin, private val config: BossBarsConfiguration) :
    TitleManagerSubCommand(
        "list",
        description = Messages.list,
        permission = "titlemanager.command.bossbar.list",
    ) {
    override suspend fun executeCommand(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext) {
        parameters.validateControl(plugin)
        if (args.isNotEmpty()) throw CommandError("Use /tm bb list.")
        val ids = config.bars.keys.sorted().joinToString().ifEmpty { "none" }
        sender.sendIfNotSilent(parameters, Messages.available.toComponent(ids, context.locale))
    }
}

internal class ActiveBars(private val plugin: TitleManagerPlugin) :
    TitleManagerSubCommand(
        "active",
        description = Messages.active,
        permission = "titlemanager.command.bossbar.active",
    ) {
    override fun tabComplete(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext) = plugin.server.completePlayerNames(args)

    override suspend fun executeCommand(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext) {
        parameters.validateControl(plugin)
        if (args.size > 1) throw CommandError("Use /tm bb active [player].")
        val player = args.singleOrNull()?.let(plugin::player)
        val status = plugin.bossBars.managed(player).joinToString { activation ->
            val scope = when (val audience = activation.key.audience) {
                Audience.Server -> "server"
                BossBarActivations.Persistent -> "configured"
                is Audience.Targeted -> "targeted"
                is Audience.Personal -> plugin.server.getPlayer(audience.player)?.name ?: audience.player.toString()
            }
            val time = activation.remaining?.let {
                it.configString()
            } ?: activation.type.name.lowercase()
            "${activation.key.id} ($scope, $time)"
        }.ifEmpty { "none" }
        sender.sendIfNotSilent(parameters, Messages.status.toComponent(status, context.locale))
    }
}

internal class HideBar(private val plugin: TitleManagerPlugin) :
    TitleManagerSubCommand(
        "hide",
        description = Messages.hide,
        permission = "titlemanager.command.bossbar.hide",
    ) {
    override fun tabComplete(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext) = when (args.size) {
        2 -> plugin.server.getPlayerExact(args.first())?.let { player ->
            plugin.bossBars.managed(player).filter { it.includes(player.uniqueId) }
                .map { it.key.id }.distinct().filter { it.startsWith(args.last(), true) }
        }.orEmpty()

        else -> plugin.server.completePlayerNames(args)
    }

    override suspend fun executeCommand(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext) {
        parameters.validateControl(plugin)
        if (args.size != 2) throw CommandError("Use /tm bb hide <player> <id>.")
        val player = plugin.player(args.first())
        val id = args.last()
        val bar = plugin.bossBars.current(player, id) ?: throw CommandError("No current Boss bar '$id' for ${player.name}.")
        bar.hide(player)
        sender.sendIfNotSilent(parameters, Messages.hidden.toComponent(id, player.name, context.locale))
    }
}

internal class RemoveBar(private val plugin: TitleManagerPlugin) :
    TitleManagerSubCommand(
        "remove",
        description = Messages.remove,
        permission = "titlemanager.command.bossbar.remove",
    ) {
    override fun tabComplete(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext) = if (args.size > 1) {
        emptyList()
    } else {
        plugin.bossBars.broadcasts().map { it.key.id }
            .distinct().filter { it.startsWith(args.firstOrNull().orEmpty(), true) }
    }

    override suspend fun executeCommand(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext) {
        parameters.validateControl(plugin)
        val id = args.singleOrNull() ?: throw CommandError("Use /tm bb remove <id>.")
        val bar = plugin.bossBars.broadcasts().firstOrNull { it.key.id == id }
            ?: throw CommandError("No active Boss bar broadcast '$id'.")
        bar.close()
        sender.sendIfNotSilent(parameters, Messages.removed.toComponent(id, context.locale))
    }
}

internal class ClearBars(private val plugin: TitleManagerPlugin, private val all: Boolean) :
    TitleManagerSubCommand(
        if (all) "clearall" else "clear",
        description = if (all) Messages.clearall else Messages.clear,
        permission = if (all) "titlemanager.command.bossbar.clearall" else "titlemanager.command.bossbar.clear",
    ) {
    override fun tabComplete(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext) = if (all) emptyList() else plugin.server.completePlayerNames(args)

    override suspend fun executeCommand(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext) {
        parameters.validateControl(plugin)
        if (all) {
            if (args.isNotEmpty()) throw CommandError("Use /tm bb clearall.")
            plugin.bossBars.clearManaged(null)
            sender.sendIfNotSilent(parameters, Messages.clearedAll.toComponent(context.locale))
        } else {
            val name = args.singleOrNull() ?: throw CommandError("Use /tm bb clear <player>.")
            val player = plugin.player(name)
            plugin.bossBars.clearManaged(player)
            sender.sendIfNotSilent(parameters, Messages.cleared.toComponent(player.name, context.locale))
        }
    }
}
