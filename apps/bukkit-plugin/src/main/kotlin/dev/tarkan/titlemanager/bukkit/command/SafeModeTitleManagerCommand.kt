package dev.tarkan.titlemanager.bukkit.command

import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationException
import dev.tarkan.titlemanager.bukkit.plugin.diagnostics.DiagnosticsRenderer
import dev.tarkan.titlemanager.bukkit.plugin.diagnostics.DiagnosticsSnapshot
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender

class SafeModeTitleManagerCommand(
    private val pluginVersion: String,
    private val failure: ConfigurationException,
    private val reload: () -> SafeModeReloadResult,
    private val diagnosticsSnapshot: () -> DiagnosticsSnapshot,
) : CommandExecutor {
    private enum class Operation(val alias: String? = null) {
        VERSION("v"),
        DIAGNOSTICS("diag"),
        RELOAD,
        ;

        val label = name.lowercase()
        val permission = "titlemanager.command.$label"
    }

    override fun onCommand(sender: CommandSender, command: Command, label: String, args: Array<out String>): Boolean {
        val operation = args.firstOrNull()?.lowercase()?.let { argument ->
            Operation.entries.firstOrNull { it.label == argument || it.alias == argument }
        }
        if (operation != null && !sender.hasPermission(operation.permission)) {
            sender.sendMessage(SafeModeCommandMessages.noPermission(operation.permission))
            return true
        }

        when (operation) {
            Operation.VERSION -> sender.sendMessage(SafeModeCommandMessages.version(pluginVersion))

            Operation.DIAGNOSTICS -> DiagnosticsRenderer.render(diagnosticsSnapshot()).forEach(sender::sendMessage)

            Operation.RELOAD -> {
                sender.sendMessage(SafeModeCommandMessages.RELOAD_STARTED)
                val result = reload()

                if (result.recovered) {
                    sender.sendMessage(SafeModeCommandMessages.RELOAD_RECOVERED)
                } else {
                    sender.sendMessage(SafeModeCommandMessages.RELOAD_FAILED)
                    if (sender.hasPermission(Operation.DIAGNOSTICS.permission)) {
                        sender.sendMessage(SafeModeCommandMessages.failureMessage(result, failure))
                    }
                }
            }

            null -> sendHelp(sender)
        }

        return true
    }

    private fun sendHelp(sender: CommandSender) {
        val available = Operation.entries.filter { sender.hasPermission(it.permission) }
        if (Operation.DIAGNOSTICS in available) {
            sender.sendMessage(SafeModeCommandMessages.CONFIGURATION_FAILED)
            sender.sendMessage(SafeModeCommandMessages.failureMessage(failure))
        }
        sender.sendMessage(SafeModeCommandMessages.help(available.map { it.label }))
    }
}

data class SafeModeReloadResult(
    val recovered: Boolean,
    val failureMessage: String? = null,
)
