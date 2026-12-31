package dev.tarkan.titlemanager.bukkit.command.actionbar

import dev.tarkan.titlemanager.bukkit.command.CommandContext
import dev.tarkan.titlemanager.bukkit.command.CommandParameters
import dev.tarkan.titlemanager.bukkit.command.TitleManagerSubCommand
import dev.tarkan.titlemanager.bukkit.configuration.ActionbarConfiguration
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.bukkit.extensions.sendTitleManagerMessage
import dev.tarkan.titlemanager.bukkit.extensions.toComponent
import dev.tarkan.titlemanager.bukkit.extensions.toErrorComponent
import dev.tarkan.titlemanager.bukkit.localization.ActionbarMessageCommandMessages
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import org.bukkit.command.CommandSender

class ActionbarMessageSubCommand(
    private val plugin: TitleManagerPlugin,
    private val playerContextManager: PlayerContextManager,
    private val config: ActionbarConfiguration,
    private val show: Boolean = false,
) : TitleManagerSubCommand(
    if (show) "show" else "send",
    aliases = if (show) emptyArray() else arrayOf("message", "msg"),
    description = if (show) ActionbarMessageCommandMessages.show else ActionbarMessageCommandMessages.description,
    permission = "titlemanager.command.actionbar.message",
) {

    override val acceptsDuration = true

    override suspend fun executeCommand(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext) {
        if (show && (args.size != 2 || "message" in parameters)) {
            sendInvalidUsage(sender, ActionbarMessageCommandMessages.showUsage, context)
            return
        }
        if (args.isEmpty() || (args.size == 1 && "message" !in parameters)) {
            sendInvalidUsage(sender, ActionbarMessageCommandMessages.usage, context)
            return
        }

        val playerName = args.first()
        val player = plugin.server.getPlayer(playerName)

        if (player == null) {
            sender.sendTitleManagerMessage(ActionbarMessageCommandMessages.invalidPlayer.toErrorComponent(playerName, context.locale))
            return
        }

        val message = if (show) {
            parameters.resolveActionbar(config, "", args[1])
        } else {
            parameters.resolveActionbar(config, args.joinedMessage(startIndex = 1))
        }
        message.sendTo(playerContextManager.getContext(player))
        sender.sendIfNotSilent(parameters, ActionbarMessageCommandMessages.sent.toComponent(message.text, player.name, context.locale))
    }

    override fun tabComplete(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext): List<String> {
        if (show && args.size == 2) {
            return config.messages.keys.filter { it.startsWith(args[1], ignoreCase = true) }.sorted()
        }
        if (args.size == 1 && args[0].startsWith('-')) return config.completeFlags(args[0], parameters, show = show)
        return plugin.server.completePlayerNames(args)
    }
}
