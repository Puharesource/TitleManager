package dev.tarkan.titlemanager.bukkit.command.actionbar

import dev.tarkan.titlemanager.bukkit.command.CommandContext
import dev.tarkan.titlemanager.bukkit.command.CommandParameters
import dev.tarkan.titlemanager.bukkit.command.TitleManagerSubCommand
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.bukkit.extensions.sendTitleManagerMessage
import dev.tarkan.titlemanager.bukkit.extensions.toComponent
import dev.tarkan.titlemanager.bukkit.extensions.toErrorComponent
import dev.tarkan.titlemanager.bukkit.localization.ActionbarCommandMessages
import dev.tarkan.titlemanager.bukkit.localization.ActionbarMessageCommandMessages
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.configuration.ActionbarConfiguration
import dev.tarkan.titlemanager.bukkit.context.ActionbarLifetime
import dev.tarkan.titlemanager.time.TitleManagerDuration
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.command.CommandSender

internal class ActionbarClearSubCommand(
    private val plugin: TitleManagerPlugin,
    private val contexts: PlayerContextManager,
    private val all: Boolean
) : TitleManagerSubCommand(
    if (all) "clearall" else "clear",
    description = if (all) ActionbarCommandMessages.clearAll else ActionbarCommandMessages.clear,
    permission = if (all) "titlemanager.command.actionbar.broadcast" else "titlemanager.command.actionbar.message"
) {
    override suspend fun executeCommand(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext) {
        if (all) {
            if (args.isNotEmpty()) return sendInvalidUsage(sender, ActionbarCommandMessages.clearAllUsage, context)
            for (player in plugin.server.onlinePlayers) contexts.getContext(player).cancelActionbarJob()
            sender.sendIfNotSilent(parameters, ActionbarCommandMessages.clearedAll.toComponent(context.locale))
            return
        }
        val name = args.singleOrNull() ?: return sendInvalidUsage(sender, ActionbarCommandMessages.clearUsage, context)
        val player = plugin.server.getPlayer(name)
        if (player == null) {
            sender.sendTitleManagerMessage(ActionbarMessageCommandMessages.invalidPlayer.toErrorComponent(name, context.locale))
            return
        }
        contexts.getContext(player).cancelActionbarJob()
        sender.sendIfNotSilent(parameters, ActionbarCommandMessages.cleared.toComponent(player.name, context.locale))
    }

    override fun tabComplete(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext) =
        if (all) emptyList() else plugin.server.completePlayerNames(args)
}

internal class ActionbarListSubCommand(private val config: ActionbarConfiguration) : TitleManagerSubCommand(
    "list",
    description = ActionbarCommandMessages.list,
    permission = "titlemanager.command.actionbar.message"
) {
    override suspend fun executeCommand(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext) {
        if (args.isNotEmpty()) return sendInvalidUsage(sender, ActionbarCommandMessages.listUsage, context)
        val names = config.messages.keys.sorted().joinToString().ifEmpty { "none" }
        sender.sendIfNotSilent(parameters, ActionbarCommandMessages.available.toComponent(names, context.locale))
    }
}

internal class ActionbarActiveSubCommand(
    private val plugin: TitleManagerPlugin,
    private val contexts: PlayerContextManager
) : TitleManagerSubCommand(
    "active",
    description = ActionbarCommandMessages.active,
    permission = "titlemanager.command.actionbar.message"
) {
    override suspend fun executeCommand(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext) {
        val name = args.singleOrNull() ?: return sendInvalidUsage(sender, ActionbarCommandMessages.activeUsage, context)
        val player = plugin.server.getPlayer(name)
        if (player == null) {
            sender.sendTitleManagerMessage(ActionbarMessageCommandMessages.invalidPlayer.toErrorComponent(name, context.locale))
            return
        }
        val state = contexts.getContext(player).actionbarStatus()
        val frame = state.frame?.let { PlainTextComponentSerializer.plainText().serialize(it) }
        val message = listOfNotNull(state.id, frame).joinToString(" — ").ifEmpty { "none" }
        val remaining = state.remaining?.let { "${it.quantity}" + if (it.clock == TitleManagerDuration.Clock.TICKS) "t" else "ms" }
        val timing = when (state.lifetime) {
            ActionbarLifetime.Persistent -> "persistent"
            ActionbarLifetime.Native -> "native, " + (remaining ?: "pending")
            is ActionbarLifetime.Timed -> remaining ?: "pending"
            null -> "none"
        }
        val background = when {
            state.suspended -> "hidden (output suspended)"
            state.backgroundVisible -> "visible"
            else -> "hidden"
        }
        sender.sendIfNotSilent(parameters, ActionbarCommandMessages.status.toComponent(player.name, message, timing, background, context.locale))
    }

    override fun tabComplete(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext) =
        plugin.server.completePlayerNames(args)
}
