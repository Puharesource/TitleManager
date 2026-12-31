package dev.tarkan.titlemanager.bukkit.command

import dev.tarkan.titlemanager.bukkit.command.actionbar.WelcomeActionbarToggleSubCommand
import dev.tarkan.titlemanager.bukkit.command.bossbar.ToggleBars
import dev.tarkan.titlemanager.bukkit.command.playerlist.PlayerListToggleSubCommand
import dev.tarkan.titlemanager.bukkit.command.sidebar.SidebarToggleSubCommand
import dev.tarkan.titlemanager.bukkit.command.title.WelcomeTitleToggleSubCommand
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.bukkit.extensions.sendTitleManagerMessage
import dev.tarkan.titlemanager.bukkit.extensions.toComponent
import dev.tarkan.titlemanager.bukkit.extensions.toErrorComponent
import dev.tarkan.titlemanager.bukkit.extensions.toggleText
import dev.tarkan.titlemanager.bukkit.localization.ToggleCommandMessages
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.storage.PlayerStorage
import dev.tarkan.titlemanager.bukkit.storage.schema.PlayerInfo
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

class ToggleSubCommand(
    plugin: TitleManagerPlugin,
    private val storage: PlayerStorage,
    contexts: PlayerContextManager,
) : TitleManagerSubCommand("toggle", description = ToggleCommandMessages.description, playerOnly = true) {
    internal val sidebar = SidebarToggleSubCommand(contexts, storage)
    internal val playerList = PlayerListToggleSubCommand(contexts, storage)
    internal val title = WelcomeTitleToggleSubCommand(storage)
    internal val actionbar = WelcomeActionbarToggleSubCommand(storage, contexts)
    internal val bossBar = ToggleBars(plugin, storage)

    internal class Choice(
        val name: String,
        val enabled: (PlayerInfo) -> Boolean,
        val command: TitleManagerSubCommand,
        vararg val arguments: String,
    )

    internal val choices = listOf(
        Choice("sidebar", PlayerInfo::isSidebarEnabled, sidebar),
        Choice("playerlist", PlayerInfo::isPlayerListEnabled, playerList),
        Choice("welcome-title", PlayerInfo::isWelcomeTitleEnabled, title),
        Choice("welcome-actionbar", PlayerInfo::isWelcomeActionbarEnabled, actionbar, "welcome"),
        Choice("background-actionbar", PlayerInfo::isBackgroundActionbarEnabled, actionbar, "persistent"),
        Choice("bossbar", PlayerInfo::isBossBarEnabled, bossBar),
    )

    override fun isVisibleTo(sender: CommandSender): Boolean = choices.any { it.command.isVisibleTo(sender) }

    override fun tabComplete(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext): List<String> {
        if (args.size > 1) return emptyList()
        val prefix = args.firstOrNull().orEmpty()
        return choices.filter { it.name.startsWith(prefix, ignoreCase = true) && it.command.isVisibleTo(sender) }.map { it.name }
    }

    override suspend fun executeCommand(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext) {
        if (args.isEmpty()) {
            val available = choices.filter { it.command.isVisibleTo(sender) }
            if (available.isEmpty()) {
                sender.sendTitleManagerMessage(ToggleCommandMessages.denied.toErrorComponent(context.locale))
                return
            }
            val info = storage.get(sender as Player)
            for (choice in available) {
                sender.sendTitleManagerMessage(ToggleCommandMessages.choice.toComponent(choice.name, choice.enabled(info).toggleText, context.locale))
            }
            return
        }

        val choice = choices.find { it.name.equals(args.singleOrNull(), ignoreCase = true) }
        if (choice == null) {
            sendInvalidUsage(sender, ToggleCommandMessages.usage, context)
        } else if (choice.command.canExecute(sender, context)) {
            choice.command.executeCommand(sender, choice.arguments, parameters, context)
        }
    }
}
