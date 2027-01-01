package dev.tarkan.titlemanager.bukkit.command

import dev.tarkan.titlemanager.bukkit.command.actionbar.ActionbarBroadcastSubCommand
import dev.tarkan.titlemanager.bukkit.command.actionbar.ActionbarMessageSubCommand
import dev.tarkan.titlemanager.bukkit.command.actionbar.ActionbarSubCommand
import dev.tarkan.titlemanager.bukkit.command.bossbar.BossBarSubCommand
import dev.tarkan.titlemanager.bukkit.command.playerlist.PlayerListSubCommand
import dev.tarkan.titlemanager.bukkit.command.sidebar.SidebarSubCommand
import dev.tarkan.titlemanager.bukkit.command.subcommands.AnnounceSubCommand
import dev.tarkan.titlemanager.bukkit.command.subcommands.DiagnosticsSubCommand
import dev.tarkan.titlemanager.bukkit.command.subcommands.ListAnimationsSubCommand
import dev.tarkan.titlemanager.bukkit.command.subcommands.ReloadSubCommand
import dev.tarkan.titlemanager.bukkit.command.subcommands.VersionSubCommand
import dev.tarkan.titlemanager.bukkit.command.title.TitleBroadcastSubCommand
import dev.tarkan.titlemanager.bukkit.command.title.TitleMessageSubCommand
import dev.tarkan.titlemanager.bukkit.command.title.TitleSubCommand
import dev.tarkan.titlemanager.bukkit.concurrency.CoroutineScopeManager
import dev.tarkan.titlemanager.bukkit.configuration.PlaceholderConfiguration
import org.bukkit.command.Command
import org.bukkit.command.CommandSender
import org.bukkit.command.TabExecutor

class TitleManagerCommand(
    placeholderConfiguration: PlaceholderConfiguration,
    toggleSubCommand: ToggleSubCommand,
    titleSubCommand: TitleSubCommand,
    announceSubCommand: AnnounceSubCommand,
    actionbarSubCommand: ActionbarSubCommand,
    bossBarSubCommand: BossBarSubCommand,
    countdownSubCommand: CountdownSubCommand,
    sidebarSubCommand: SidebarSubCommand,
    playerListSubCommand: PlayerListSubCommand,
    titleBroadcastSubCommand: TitleBroadcastSubCommand,
    titleMessageSubCommand: TitleMessageSubCommand,
    actionbarBroadcastSubCommand: ActionbarBroadcastSubCommand,
    actionbarMessageSubCommand: ActionbarMessageSubCommand,
    listAnimationsSubCommand: ListAnimationsSubCommand,
    diagnosticsSubCommand: DiagnosticsSubCommand,
    reloadSubCommand: ReloadSubCommand,
    versionSubCommand: VersionSubCommand,
    coroutineScopeManager: CoroutineScopeManager,
) : TabExecutor {
    internal val commands = listOf(
        toggleSubCommand,
        titleSubCommand,
        announceSubCommand,
        actionbarSubCommand,
        bossBarSubCommand,
        countdownSubCommand,
        listAnimationsSubCommand,
        diagnosticsSubCommand,
        reloadSubCommand,
        versionSubCommand,
    )

    private val dispatcher = TitleManagerCommandDispatcher(
        placeholderConfiguration,
        runCommand = { concurrencyType, body ->
            coroutineScopeManager.run(concurrencyType, body)
        },
        subCommands = commands,
        shortcuts = listOf(
            sidebarSubCommand,
            playerListSubCommand,
            AliasedSubCommand("broadcast", "bc", delegate = titleBroadcastSubCommand),
            AliasedSubCommand("message", "msg", delegate = titleMessageSubCommand),
            AliasedSubCommand("abroadcast", "abc", delegate = actionbarBroadcastSubCommand),
            AliasedSubCommand("amessage", "amsg", delegate = actionbarMessageSubCommand),
        ),
    )

    override fun onCommand(sender: CommandSender, command: Command, label: String, args: Array<out String>): Boolean = dispatcher.onCommand(sender, command, label, args)

    override fun onTabComplete(sender: CommandSender, command: Command, alias: String, args: Array<out String>): MutableList<String> = dispatcher.onTabComplete(sender, command, alias, args).toMutableList()

    fun suggestions(sender: CommandSender, alias: String, args: Array<out String>): List<CommandSuggestion> = dispatcher.onSuggestions(sender, alias, args)
}

private class AliasedSubCommand(
    name: String,
    vararg aliases: String,
    private val delegate: TitleManagerSubCommand,
) : TitleManagerSubCommand(
    name,
    *aliases,
    description = delegate.description,
    concurrencyType = delegate.concurrencyType,
    permission = delegate.permission,
    playerOnly = delegate.playerOnly,
) {
    override val acceptsDuration get() = delegate.acceptsDuration

    override suspend fun executeCommand(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext) {
        delegate.executeCommand(sender, args, parameters, context)
    }

    override fun suggest(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext) = delegate.suggest(sender, args, parameters, context)

    override fun tabComplete(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext): List<String> = delegate.tabComplete(sender, args, parameters, context)
}
