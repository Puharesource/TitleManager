package dev.tarkan.titlemanager.bukkit.command.actionbar

import dev.tarkan.titlemanager.bukkit.command.CommandContext
import dev.tarkan.titlemanager.bukkit.command.CommandParameters
import dev.tarkan.titlemanager.bukkit.command.TitleManagerSubCommand
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.bukkit.extensions.toComponent
import dev.tarkan.titlemanager.bukkit.extensions.toggleText
import dev.tarkan.titlemanager.bukkit.localization.ActionbarWelcomeToggleSubCommandMessages
import dev.tarkan.titlemanager.bukkit.storage.PlayerStorage
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

class WelcomeActionbarToggleSubCommand(
    private val playerStorage: PlayerStorage,
    private val playerContextManager: PlayerContextManager,
) : TitleManagerSubCommand(
    "toggle",
    description = ActionbarWelcomeToggleSubCommandMessages.description,
    permission = "titlemanager.command.actionbar.toggle",
    playerOnly = true,
) {
    private val targets = listOf("welcome", "persistent")

    override fun tabComplete(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext): List<String> {
        if (args.size > 1) return emptyList()
        return targets.filter { it.startsWith(args.firstOrNull().orEmpty(), ignoreCase = true) }
    }

    override suspend fun executeCommand(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext) {
        val target = args.firstOrNull()?.lowercase() ?: "welcome"
        if (args.size > 1 || target !in targets) {
            sendInvalidUsage(sender, ActionbarWelcomeToggleSubCommandMessages.usage, context)
            return
        }
        val playerInfo = playerStorage.get(sender as Player)

        if (target == "persistent") {
            val enabled = !playerInfo.isBackgroundActionbarEnabled
            playerStorage.setBackgroundActionbarEnabled(sender.uniqueId, enabled)
            playerContextManager.getContext(sender).refreshBackgroundActionbar()
            sender.sendIfNotSilent(parameters, ActionbarWelcomeToggleSubCommandMessages.background.toComponent(enabled.toggleText, context.locale))
        } else {
            val enabled = !playerInfo.isWelcomeActionbarEnabled
            playerStorage.setWelcomeActionbarEnabled(sender.uniqueId, enabled)
            if (!enabled) playerContextManager.getContext(sender).cancelWelcomeActionbar()
            sender.sendIfNotSilent(parameters, ActionbarWelcomeToggleSubCommandMessages.toggle.toComponent(enabled.toggleText, context.locale))
        }
    }
}
