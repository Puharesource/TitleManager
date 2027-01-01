package dev.tarkan.titlemanager.bukkit.command.subcommands

import de.comahe.i18n4k.messages.MessageBundleLocalizedString
import de.comahe.i18n4k.strings.LocalizedStringFactory1
import dev.tarkan.titlemanager.bukkit.announcer.AnnouncerService
import dev.tarkan.titlemanager.bukkit.command.CommandContext
import dev.tarkan.titlemanager.bukkit.command.CommandError
import dev.tarkan.titlemanager.bukkit.command.CommandParameters
import dev.tarkan.titlemanager.bukkit.command.scopeOptions
import dev.tarkan.titlemanager.bukkit.command.RootSubCommand
import dev.tarkan.titlemanager.bukkit.command.TitleManagerSubCommand
import dev.tarkan.titlemanager.bukkit.command.targets
import dev.tarkan.titlemanager.bukkit.concurrency.CoroutineScopeManager
import dev.tarkan.titlemanager.bukkit.configuration.AnnouncementCatalog
import dev.tarkan.titlemanager.bukkit.configuration.AnnouncementEntry
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.configString
import dev.tarkan.titlemanager.bukkit.extensions.toComponent
import net.kyori.adventure.text.Component
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import dev.tarkan.titlemanager.bukkit.localization.AnnounceCommandMessages as Messages

class AnnounceSubCommand(
    scope: CoroutineScopeManager,
    configuration: ConfigurationManager,
    announcer: AnnouncerService,
    succeeded: () -> Unit,
) : RootSubCommand(
    "announce",
    "ann",
    description = Messages.description,
    runCommand = { type, body -> scope.run(type, body) },
    subCommands = Operation.entries.map { AnnouncementOperation(it, configuration.announcements, announcer, succeeded) },
)

private enum class Operation(
    val description: MessageBundleLocalizedString,
    val syntax: String = "<schedule>",
    val arity: Int = 1,
) {
    PAUSE(Messages.pause),
    RESUME(Messages.resume),
    NEXT(Messages.next),
    RESET(Messages.reset),
    CANCEL(Messages.cancel),
    LIST(Messages.list, "", 0),
    SCHEDULES(Messages.schedules, "", 0),
    SEND(Messages.send, "<player> <id>", 2),
    BROADCAST(Messages.broadcast, "[-world=<name> | -radius=<blocks>] <id>", 1),
    PREVIEW(Messages.preview, "[-schedule=<name>] <id>", 1),
}

private class AnnouncementOperation(
    private val operation: Operation,
    private val catalog: AnnouncementCatalog,
    private val announcer: AnnouncerService,
    private val succeeded: () -> Unit,
) : TitleManagerSubCommand(
    operation.name.lowercase(),
    description = operation.description,
    permission = "titlemanager.command.announce.${operation.name.lowercase()}",
    playerOnly = operation == Operation.PREVIEW,
) {
    override suspend fun executeCommand(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext) {
        val (flags, rest) = parse(parameters, args.toList())
        if (rest.size != operation.arity) throw CommandError("Use /tm ann $name [-silent] ${operation.syntax}.")
        val response = when (operation) {
            Operation.LIST -> Messages.definitions.toComponent(catalog.messages.keys.joinToString().ifEmpty { "none" }, context.locale)

            Operation.SCHEDULES -> Messages.report.toComponent(scheduleReport(), context.locale)

            Operation.SEND -> {
                val (target, id) = rest
                val player = sender.server.getPlayerExact(target) ?: throw CommandError("Unknown online player '$target'.")
                announcer.send(resolve(id), player)
                Messages.sent.toComponent(id, player.name, context.locale)
            }

            Operation.BROADCAST -> {
                val id = rest.single()
                val entry = resolve(id)
                val targets = flags.targets(sender)
                if (targets == null) announcer.broadcast(entry) else announcer.broadcast(entry, targets)
                Messages.broadcasted.toComponent(id, context.locale)
            }

            Operation.PREVIEW -> {
                announcer.send(resolve(rest.single(), flags.getValue("schedule")), sender as Player)
                null
            }

            Operation.PAUSE -> control(rest.single(), Messages.paused, context, announcer::pause)

            Operation.RESUME -> control(rest.single(), Messages.resumed, context, announcer::resume)

            Operation.NEXT -> control(rest.single(), Messages.advanced, context, announcer::next)

            Operation.RESET -> control(rest.single(), Messages.restarted, context, announcer::reset)

            Operation.CANCEL -> control(rest.single(), Messages.cancelled, context, announcer::cancel)
        }
        if (response != null) sender.sendIfNotSilent(flags, response)
        succeeded()
    }

    private fun control(
        id: String,
        confirmation: LocalizedStringFactory1,
        context: CommandContext,
        apply: (String) -> Boolean,
    ): Component {
        if (id !in catalog.schedules) throw CommandError("Unknown schedule '$id'.")
        if (!apply(id)) {
            if (operation == Operation.CANCEL) throw CommandError("No active delivery for schedule '$id'.")
            throw CommandError("Cannot $name schedule '$id'. Check /tm ann schedules.")
        }
        return confirmation.toComponent(id, context.locale)
    }

    private fun scheduleReport(): String {
        val readings = announcer.scheduleReadings()
        return catalog.schedules.keys.joinToString { id ->
            val state = readings[id] ?: return@joinToString "$id (disabled)"
            val time = state.remaining.configString()
            if (state.paused) "$id (paused, $time remaining)" else "$id (next in $time)"
        }.ifEmpty { "none" }
    }

    override fun tabComplete(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext): List<String> {
        val prefix = args.lastOrNull().orEmpty()
        val (flags, rest) = try {
            parse(parameters, args.dropLast(1))
        } catch (_: CommandError) {
            return emptyList()
        }
        val candidates = when {
            prefix.startsWith('-') && rest.isEmpty() -> options(sender, flags, prefix)

            rest.size >= operation.arity -> return emptyList()

            operation == Operation.SEND && rest.isEmpty() -> return sender.server.completePlayerNames(arrayOf(prefix))

            operation == Operation.PREVIEW && "schedule" in flags -> {
                val entries = catalog.schedules[flags.getValue("schedule")]?.messages ?: return emptyList()
                if (prefix.startsWith('#')) {
                    entries.indices.map { "#${it + 1}" }
                } else {
                    entries.mapNotNull { it.id }.groupingBy { it }.eachCount().filterValues { it == 1 }.keys
                }
            }

            operation == Operation.SEND || operation == Operation.BROADCAST || operation == Operation.PREVIEW ->
                catalog.messages.keys

            else -> catalog.schedules.keys
        }
        return candidates.filter { it.startsWith(prefix, true) }
    }

    private fun options(sender: CommandSender, flags: CommandParameters, prefix: String) = buildList {
        if (!flags.isSilent) add("-silent")
        if (operation == Operation.PREVIEW && "schedule" !in flags) {
            if ('=' in prefix) {
                catalog.schedules.keys.forEach { add("-schedule=$it") }
            } else {
                add("-schedule")
            }
        }
        if (operation == Operation.BROADCAST && "world" !in flags && "radius" !in flags) {
            if ('=' in prefix) {
                sender.server.worlds.forEach { add("-world=${it.name}") }
            } else {
                addAll(flags.scopeOptions(sender))
            }
        }
    }

    private fun resolve(id: String, schedule: String? = null): AnnouncementEntry {
        if (schedule == null) return catalog.messages[id] ?: throw CommandError("Unknown Announcement '$id'.")
        val entries = catalog.schedules[schedule]?.messages ?: throw CommandError("Unknown schedule '$schedule'.")
        val entry = if (id.startsWith('#')) {
            id.drop(1).toIntOrNull()?.let { entries.getOrNull(it - 1) }
        } else {
            entries.singleOrNull { it.id == id }
        }
        return entry ?: throw CommandError("No unique entry '$id' on '$schedule'. Use #<position>.")
    }

    private fun parse(parameters: CommandParameters, args: List<String>): Pair<CommandParameters, List<String>> {
        val (flags, rest) = parameters.leadingOptions(args) { option, value ->
            when (option) {
                "silent" -> if (value != null) throw CommandError("Use -silent without a value.")

                "world", "radius" -> {
                    if (operation != Operation.BROADCAST) throw CommandError("Use -$option only with broadcast.")
                    if (value.isNullOrBlank()) throw CommandError("Use -$option=<value>.")
                }

                "schedule" if operation == Operation.PREVIEW ->
                    if (value.isNullOrBlank()) throw CommandError("Use -schedule=<name>.")

                else -> throw CommandError("Unknown option -$option for /tm ann $name.")
            }
        }
        if (rest.any { it.startsWith('-') }) throw CommandError("Place options before the arguments.")
        return flags to rest
    }
}
