package dev.tarkan.titlemanager.bukkit.command

internal object SafeModeCommandMessages {
    private const val UNKNOWN_CONFIGURATION_ERROR = "Unknown configuration error."

    fun noPermission(permission: String) = "You do not have permission to use this command: $permission"

    fun version(pluginVersion: String): String = "TitleManager v$pluginVersion is running in safe mode."

    const val RELOAD_STARTED = "Reloading TitleManager from safe mode..."
    const val RELOAD_RECOVERED = "Reload finished. TitleManager is now running normally."
    const val RELOAD_FAILED = "Reload failed. TitleManager is still running in safe mode."
    const val CONFIGURATION_FAILED = "TitleManager is running in safe mode because configuration failed to load."

    fun help(commands: List<String>): String = if (commands.isEmpty()) {
        "You do not have permission to use any TitleManager commands."
    } else {
        commands.joinToString(prefix = "Available safe-mode commands: ") { "/tm $it" }
    }

    fun failureMessage(result: SafeModeReloadResult, failure: Throwable): String = result.failureMessage ?: failure.message ?: UNKNOWN_CONFIGURATION_ERROR

    fun failureMessage(failure: Throwable): String = failure.message ?: UNKNOWN_CONFIGURATION_ERROR
}
