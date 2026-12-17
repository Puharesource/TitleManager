package dev.tarkan.titlemanager.bukkit.command.subcommands

import dev.tarkan.titlemanager.bukkit.command.*
import dev.tarkan.titlemanager.bukkit.concurrency.CoroutineScopeManager
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.context.PlayerContextManager
import dev.tarkan.titlemanager.bukkit.localization.AnnounceCommandMessages
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

class AnnounceSubCommand(
    scope: CoroutineScopeManager,
    configuration: ConfigurationManager,
    contexts: PlayerContextManager
) : RootSubCommand(
    "announce", "ann",
    description = AnnounceCommandMessages.description,
    runCommand = { type, body -> scope.run(type, body) },
    subCommands = listOf(Preview(configuration, contexts))
)

private class Preview(
    private val configuration: ConfigurationManager,
    private val contexts: PlayerContextManager
) : TitleManagerSubCommand(
    "preview", description = AnnounceCommandMessages.preview,
    permission = "titlemanager.command.announce.preview", playerOnly = true
) {
    override suspend fun executeCommand(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext) {
        val schedule = args.firstOrNull()?.takeIf { it.startsWith("-schedule=") }?.substringAfter('=')
        val id = args.drop(if (schedule == null) 0 else 1).singleOrNull()
            ?: return sendInvalidUsage(sender, AnnounceCommandMessages.usage, context)
        val catalog = configuration.announcements
        val message = if (schedule == null) {
            catalog.messages[id] ?: throw CommandError("Unknown Announcement '$id'.")
        } else {
            val entries = catalog.schedules[schedule] ?: throw CommandError("Unknown schedule '$schedule'.")
            val entry = if (id.startsWith('#')) id.drop(1).toIntOrNull()?.let { entries.getOrNull(it - 1) }
                else entries.singleOrNull { it.reference == id }
            entry?.message ?: throw CommandError("No unique entry '$id' on '$schedule'. Use #<position>.")
        }
        val player = contexts.getContext(sender as Player)
        val timing = message.timings.clientTiming()
        val format = configuration.announcerConfiguration.textFormat
        when {
            message.title != null && message.subtitle != null ->
                player.sendTitleAndSubtitle(message.title, message.subtitle, timing, exactTiming = true, format = format)
            message.title != null -> player.sendTitle(message.title, timing, exactTiming = true, format = format)
            message.subtitle != null -> player.sendSubtitle(message.subtitle, timing, exactTiming = true, format = format)
            else -> throw CommandError("Announcement '$id' has no Title to preview.")
        }
    }
}
