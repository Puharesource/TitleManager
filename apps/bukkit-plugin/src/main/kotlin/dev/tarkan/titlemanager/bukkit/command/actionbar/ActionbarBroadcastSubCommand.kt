package dev.tarkan.titlemanager.bukkit.command.actionbar

import dev.tarkan.titlemanager.bukkit.command.BroadcastSubCommand
import dev.tarkan.titlemanager.bukkit.command.CommandContext
import dev.tarkan.titlemanager.bukkit.command.CommandParameters
import dev.tarkan.titlemanager.bukkit.command.scopeOptions
import dev.tarkan.titlemanager.bukkit.configuration.ActionbarConfiguration
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.bukkit.extensions.toComponent
import dev.tarkan.titlemanager.bukkit.localization.ActionbarBroadcastCommandMessages
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import org.bukkit.command.CommandSender

class ActionbarBroadcastSubCommand(
    plugin: TitleManagerPlugin,
    private val playerContextManager: PlayerContextManager,
    private val config: ActionbarConfiguration,
) : BroadcastSubCommand(plugin, "broadcast", "bc", description = ActionbarBroadcastCommandMessages.description, permission = "titlemanager.command.actionbar.broadcast") {

    override val acceptsDuration = true

    override fun tabComplete(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext) = args.singleOrNull()?.let { config.completeFlags(it, parameters, scopes = parameters.scopeOptions(sender)) }.orEmpty()

    override suspend fun executeCommand(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext) {
        if (args.isEmpty() && "message" !in parameters) {
            sendInvalidUsage(sender, ActionbarBroadcastCommandMessages.usage, context)
            return
        }

        val message = parameters.resolveActionbar(config, args.joinedMessage())

        for (player in getRecipients(sender, parameters, args)) {
            message.sendTo(playerContextManager.getContext(player))
        }

        sender.sendIfNotSilent(parameters, ActionbarBroadcastCommandMessages.sent.toComponent(message.text, locale = context.locale))
    }
}
