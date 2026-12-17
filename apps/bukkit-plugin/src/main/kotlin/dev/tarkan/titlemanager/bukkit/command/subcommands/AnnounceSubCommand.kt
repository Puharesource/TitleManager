package dev.tarkan.titlemanager.bukkit.command.subcommands

import dev.tarkan.titlemanager.bukkit.command.*
import dev.tarkan.titlemanager.bukkit.concurrency.CoroutineScopeManager
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.announcer.AnnouncerService
import dev.tarkan.titlemanager.bukkit.localization.AnnounceCommandMessages
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

class AnnounceSubCommand(
    scope: CoroutineScopeManager,
    configuration: ConfigurationManager,
    announcer: AnnouncerService
) : RootSubCommand(
    "announce", "ann",
    description = AnnounceCommandMessages.description,
    runCommand = { type, body -> scope.run(type, body) },
    subCommands = listOf(Preview(configuration, announcer))
)

private class Preview(
    private val configuration: ConfigurationManager,
    private val announcer: AnnouncerService
) : TitleManagerSubCommand(
    "preview", description = AnnounceCommandMessages.preview,
    permission = "titlemanager.command.announce.preview", playerOnly = true
) {
    override suspend fun executeCommand(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext) {
        val schedule = args.firstOrNull()?.takeIf { it.startsWith("-schedule=") }?.substringAfter('=')
        val id = args.drop(if (schedule == null) 0 else 1).singleOrNull()
            ?: return sendInvalidUsage(sender, AnnounceCommandMessages.usage, context)
        val catalog = configuration.announcements
        val announcement = if (schedule == null) {
            catalog.messages[id] ?: throw CommandError("Unknown Announcement '$id'.")
        } else {
            val entries = catalog.schedules[schedule]?.messages ?: throw CommandError("Unknown schedule '$schedule'.")
            val entry = if (id.startsWith('#')) id.drop(1).toIntOrNull()?.let { entries.getOrNull(it - 1) }
                else entries.singleOrNull { it.id == id }
            entry ?: throw CommandError("No unique entry '$id' on '$schedule'. Use #<position>.")
        }
        val message = announcement.message
        if (message.title == null && message.subtitle == null) throw CommandError("Announcement '$id' has no Title to preview.")
        announcer.preview(sender as Player, message)
    }
}
