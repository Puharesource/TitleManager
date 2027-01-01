package dev.tarkan.titlemanager.bukkit.command.actionbar

import dev.tarkan.titlemanager.bukkit.command.RootSubCommand
import dev.tarkan.titlemanager.bukkit.concurrency.CoroutineScopeManager
import dev.tarkan.titlemanager.bukkit.configuration.ActionbarConfiguration
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.bukkit.localization.ActionbarCommandMessages
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin

class ActionbarSubCommand(
    coroutineScopeManager: CoroutineScopeManager,
    broadcastCommand: ActionbarBroadcastSubCommand,
    messageCommand: ActionbarMessageSubCommand,
    welcomeToggleCommand: WelcomeActionbarToggleSubCommand,
    plugin: TitleManagerPlugin,
    contexts: PlayerContextManager,
    config: ActionbarConfiguration,
) : RootSubCommand(
    "actionbar",
    "a",
    description = ActionbarCommandMessages.description,
    runCommand = { concurrencyType, body -> coroutineScopeManager.run(concurrencyType, body) },
    shortcuts = listOf(welcomeToggleCommand),
    subCommands = listOf(
        broadcastCommand,
        messageCommand,
        ActionbarMessageSubCommand(plugin, contexts, config, show = true),
        ActionbarClearSubCommand(plugin, contexts, all = false),
        ActionbarClearSubCommand(plugin, contexts, all = true),
        ActionbarListSubCommand(config),
        ActionbarActiveSubCommand(plugin, contexts),
    ),
)
