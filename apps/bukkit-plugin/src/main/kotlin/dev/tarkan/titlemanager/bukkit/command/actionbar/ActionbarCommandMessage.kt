package dev.tarkan.titlemanager.bukkit.command.actionbar

import dev.tarkan.titlemanager.bukkit.command.CommandError
import dev.tarkan.titlemanager.bukkit.command.CommandParameters
import dev.tarkan.titlemanager.bukkit.configuration.ActionbarConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.context.ActionbarAnimationMode
import dev.tarkan.titlemanager.bukkit.context.ActionbarLifetime
import dev.tarkan.titlemanager.bukkit.context.PlayerContext

internal class ActionbarCommandMessage(
    val text: String,
    private val id: String?,
    private val format: TextFormat?,
    private val lifetime: ActionbarLifetime,
    private val animationMode: ActionbarAnimationMode,
) {
    fun sendTo(player: PlayerContext) {
        player.sendActionbar(text, format = format, lifetime = lifetime, animationMode = animationMode, messageId = id)
    }
}

internal fun CommandParameters.resolveActionbar(
    config: ActionbarConfiguration,
    text: String,
    id: String? = getValue("message"),
): ActionbarCommandMessage {
    validateActionbarFlags()
    if ("message" in this && id.isNullOrBlank()) throw CommandError("Use -message=<id>.")
    if (id != null && text.isNotEmpty()) throw CommandError("Choose -message=<id> or literal text.")
    if (id == null && text.isBlank()) throw CommandError("Actionbar text must not be blank.")
    val named = id?.let { config.messages[it] ?: throw CommandError("Unknown Actionbar message '$it'.") }
    val lifetime = resolveLifetime(named?.lifetime ?: ActionbarLifetime.Native)
    val mode = if ("animationMode" !in this) {
        named?.animationMode ?: ActionbarAnimationMode.LOOP
    } else {
        if (lifetime == ActionbarLifetime.Native) throw CommandError("Use -animationMode with -duration or -persistent.")
        when (getValue("animationMode")?.lowercase()) {
            "loop" -> ActionbarAnimationMode.LOOP
            "hold" -> ActionbarAnimationMode.HOLD
            else -> throw CommandError("Use -animationMode=loop or -animationMode=hold.")
        }
    }
    return ActionbarCommandMessage(named?.text ?: text, id, if (named != null) config.textFormat else TextFormat.LEGACY, lifetime, mode)
}

private fun CommandParameters.resolveLifetime(default: ActionbarLifetime): ActionbarLifetime {
    if ("persistent" in this) {
        if (getValue("persistent") != null) throw CommandError("Use -persistent without a value.")
        if ("duration" in this) throw CommandError("Choose either -persistent or -duration.")
        if ("expiration" in this) throw CommandError("Remove -expiration from a persistent Actionbar.")
        return ActionbarLifetime.Persistent
    }
    val timed = default as? ActionbarLifetime.Timed
    val duration = duration ?: timed?.duration
    if (duration == null) {
        if ("expiration" in this) throw CommandError("Use -expiration with a positive -duration.")
        return default
    }
    val expiration = if ("expiration" !in this) {
        timed?.expiration ?: ActionbarLifetime.Expiration.CLEAR
    } else {
        when (getValue("expiration")?.lowercase()) {
            "fade" -> ActionbarLifetime.Expiration.FADE
            "clear" -> ActionbarLifetime.Expiration.CLEAR
            else -> throw CommandError("Use -expiration=clear or -expiration=fade.")
        }
    }
    return ActionbarLifetime.Timed(duration, expiration)
}

internal fun ActionbarConfiguration.completeFlags(
    prefix: String,
    parameters: CommandParameters,
    broadcast: Boolean = false,
    show: Boolean = false,
): List<String> {
    if (!prefix.startsWith('-')) return emptyList()
    val candidates = when (prefix.substringBefore('=').lowercase()) {
        "-message" if !show && '=' in prefix -> messages.keys.sorted().map { "-message=$it" }

        "-animationmode" if '=' in prefix -> listOf("-animationMode=loop", "-animationMode=hold")

        "-expiration" if '=' in prefix -> listOf("-expiration=clear", "-expiration=fade")

        else -> buildList {
            add("-silent")
            if (broadcast) addAll(listOf("-world", "-radius"))
            if (!show) add("-message")
            if ("persistent" !in parameters) addAll(listOf("-duration", "-expiration"))
            if ("duration" !in parameters && "expiration" !in parameters) add("-persistent")
            add("-animationMode")
        }
    }
    return candidates.filter {
        it.startsWith(prefix, ignoreCase = true) && it.substringBefore('=').drop(1) !in parameters
    }
}
