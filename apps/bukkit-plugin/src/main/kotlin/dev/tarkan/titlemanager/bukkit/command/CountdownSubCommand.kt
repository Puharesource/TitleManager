package dev.tarkan.titlemanager.bukkit.command

import de.comahe.i18n4k.messages.MessageBundleLocalizedString
import dev.tarkan.titlemanager.bukkit.concurrency.CoroutineScopeManager
import dev.tarkan.titlemanager.bukkit.configuration.countdownInstant
import dev.tarkan.titlemanager.bukkit.configuration.durationAt
import dev.tarkan.titlemanager.bukkit.countdown.CountdownService
import dev.tarkan.titlemanager.bukkit.extensions.toComponent
import dev.tarkan.titlemanager.bukkit.localization.CountdownCommandMessages as Messages
import dev.tarkan.titlemanager.time.Countdown
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.bukkit.Server
import org.bukkit.command.CommandSender
import java.util.UUID

class CountdownSubCommand(
    scopes: CoroutineScopeManager, service: CountdownService?, onSuccess: () -> Unit = {}
) : RootSubCommand(
    "countdown", "cd",
    description = Messages.description,
    runCommand = { type, body -> scopes.run(type, body) },
    subCommands = Operation.entries.map { CountdownOperation(it, service, onSuccess) }
)

private enum class Operation(
    val description: MessageBundleLocalizedString,
    val syntax: String = "<id>",
    val arity: IntRange = 1..1
) {
    START(Messages.start, "<id> [duration]", 1..2),
    RESTART(Messages.restart),
    PAUSE(Messages.pause),
    RESUME(Messages.resume),
    ADD(Messages.add, "<id> <duration>", 2..2),
    SUBTRACT(Messages.subtract, "<id> <duration>", 2..2),
    SETDEADLINE(Messages.setdeadline, "<id> <timestamp>", 2..2),
    RESET(Messages.reset),
    CANCEL(Messages.cancel),
    STATUS(Messages.status),
    LIST(Messages.list, "", 0..0)
}

private class CountdownOperation(
    private val operation: Operation, private val service: CountdownService?, private val onSuccess: () -> Unit
) :
    TitleManagerSubCommand(
        operation.name.lowercase(), description = operation.description,
        permission = "titlemanager.command.countdown.${operation.name.lowercase()}"
    ) {
    override suspend fun executeCommand(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext) {
        val timers = service ?: throw CommandError("Enable usingConfig in advanced.yml to manage Countdowns.")
        val (flags, rest) = parse(parameters, args.toList())
        val playerId = flags.getValue("player")?.let { sender.server.resolvePlayer(it) }
        if (rest.size !in operation.arity) throw CommandError("Use /tm cd $name ${operation.syntax}.")
        if (operation == Operation.LIST) {
            val names = timers.names(playerId)
            if (playerId != null && names.isEmpty() && sender.server.getPlayer(playerId) == null) {
                throw CommandError("No existing offline Countdowns for $playerId.")
            }
            sender.sendIfNotSilent(flags, Messages.available.toComponent(names.joinToString().ifEmpty { "none" }, context.locale))
            return onSuccess()
        }
        val id = rest.first()
        val timer = try {
            applyOperation(timers, id, playerId, rest.getOrNull(1))
        } catch (failure: IllegalArgumentException) {
            throw CommandError(failure.message.orEmpty())
        } catch (failure: IllegalStateException) {
            throw CommandError(failure.message.orEmpty())
        }
        val reading = timer.snapshot()
        val remaining = reading.remaining
        val time = "${remaining.quantity}" + if (remaining.clock == TitleManagerDuration.Clock.TICKS) "t" else "ms"
        sender.sendIfNotSilent(flags, Messages.reading.toComponent(id, reading.state.name.lowercase(), time, context.locale))
        onSuccess()
    }

    override fun tabComplete(sender: CommandSender, args: Array<out String>, parameters: CommandParameters, context: CommandContext): List<String> {
        val timers = service ?: return emptyList()
        val prefix = args.lastOrNull().orEmpty()
        return try {
            val (flags, rest) = parse(parameters, args.dropLast(1))
            if (rest.isNotEmpty()) return emptyList()
            val playerId = flags.getValue("player")?.let { sender.server.resolvePlayer(it) }
            val options = when {
                prefix.startsWith("-player=", true) && playerId == null ->
                    sender.server.completePlayerNames(arrayOf(prefix.substringAfter('='))).map { "-player=$it" }
                prefix.startsWith('-') -> listOf("-player", "-silent").filter { it.drop(1) !in flags }
                operation == Operation.LIST -> emptyList()
                else -> timers.names(playerId)
            }
            options.filter { it.startsWith(prefix, true) }
        } catch (_: CommandError) {
            emptyList()
        }
    }

    private fun applyOperation(timers: CountdownService, id: String, playerId: UUID?, value: String?): Countdown {
        if (operation == Operation.START && value != null) {
            return timers.startAdHoc(id, value.durationAt("Duration", positive = true), playerId)
        }
        val timer = if (playerId == null) {
            timers.global(id) ?: throw CommandError("Unknown server-wide Countdown '$id'. For a personal Countdown use -player=<name or UUID>.")
        } else {
            val activate = operation == Operation.START || operation == Operation.RESTART
            timers.personal(id, playerId, create = activate)
                ?: throw CommandError("No personal Countdown '$id' for $playerId. Use an online player or an existing offline instance.")
        }
        when (operation) {
            Operation.START -> timer.start()
            Operation.RESTART -> timer.restart()
            Operation.PAUSE -> timer.pause()
            Operation.RESUME -> timer.resume()
            Operation.ADD -> timer.add(checkNotNull(value).durationAt("Duration", positive = true))
            Operation.SUBTRACT -> timer.subtract(checkNotNull(value).durationAt("Duration", positive = true))
            Operation.SETDEADLINE -> timer.setDeadline(parseDeadline(checkNotNull(value)))
            Operation.RESET -> timer.reset()
            Operation.CANCEL -> timer.cancel()
            Operation.STATUS -> Unit
            Operation.LIST -> error("List takes no Countdown id")
        }
        return timer
    }

    private fun parse(parameters: CommandParameters, args: List<String>): Pair<CommandParameters, List<String>> {
        val options = args.takeWhile { it.startsWith('-') }.map {
            CommandParameter(it.drop(1).substringBefore('='), if ('=' in it) it.substringAfter('=') else null)
        }
        val flags = parameters + CommandParameters(options)
        val used = mutableSetOf<String>()
        for ((key, value) in flags.entries) {
            val option = key.lowercase()
            if (!used.add(option)) throw CommandError("Use -$option only once.")
            when (option) {
                "player" -> if (value.isNullOrBlank()) throw CommandError("Use -player=<name or UUID>.")
                "silent" -> if (value != null) throw CommandError("Use -silent without a value.")
                else -> throw CommandError("Unknown option -$key. Use -player=<name or UUID> or -silent.")
            }
        }
        val rest = args.drop(options.size)
        if (rest.any { it.startsWith('-') }) throw CommandError("Place -player and -silent before the Countdown id.")
        return flags to rest
    }

    private fun Server.resolvePlayer(value: String): UUID {
        val uuid = try {
            UUID.fromString(value)
        } catch (_: IllegalArgumentException) {
            null
        }
        if (uuid != null && uuid.toString().equals(value, true)) return uuid
        return onlinePlayers.singleOrNull { it.name.equals(value, true) }?.uniqueId
            ?: throw CommandError("Use an exact online player name or UUID. Received '$value'.")
    }

    private fun parseDeadline(value: String) = try {
        countdownInstant(value, zone = null)
    } catch (failure: RuntimeException) {
        throw CommandError("Use an ISO timestamp with an explicit offset, e.g. 2027-12-24T18:00:00+01:00. ${failure.message}")
    }
}
