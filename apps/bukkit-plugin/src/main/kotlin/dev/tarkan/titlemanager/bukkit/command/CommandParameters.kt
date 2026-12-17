package dev.tarkan.titlemanager.bukkit.command

import dev.tarkan.titlemanager.bukkit.configuration.parseActionbarDuration
import dev.tarkan.titlemanager.bukkit.context.ActionbarAnimationMode
import dev.tarkan.titlemanager.bukkit.context.ActionbarLifetime
import dev.tarkan.titlemanager.time.TitleManagerDuration
import dev.tarkan.titlemanager.time.Timing
import net.kyori.adventure.text.Component
import java.util.TreeMap

class CommandParameters(
    parameters: Collection<CommandParameter>,
    val consumedArgumentCount: Int = parameters.size
) {
    companion object {
        private val PARAMETER_REGEX = """^-(?<parameterName>[\w-]+)(?:=(?<value>[^ ]+))?${'$'}""".toRegex()
        private val PARAMETER_DEFINITIONS = listOf(
            CommandParameterDefinition("silent", tooltip = "Do not send confirmation messages."),
            CommandParameterDefinition("world", tooltip = "Limit a broadcast to one world. Use -world=<name>."),
            CommandParameterDefinition("fadein", aliases = setOf("fade-in"), tooltip = "Title fade-in ticks. Use -fadein=<ticks>."),
            CommandParameterDefinition("stay", tooltip = "Title stay ticks. Use -stay=<ticks>."),
            CommandParameterDefinition("fadeout", aliases = setOf("fade-out"), tooltip = "Title fade-out ticks. Use -fadeout=<ticks>."),
            CommandParameterDefinition("radius", tooltip = "Limit a broadcast by radius. Use -radius=<blocks>.")
        )
        private val PARAMETER_NAMES = PARAMETER_DEFINITIONS.flatMapTo(mutableSetOf()) { it.names }
        private val ACTIONBAR_FLAGS = setOf("duration", "persistent", "expiration", "animationmode")
        private const val TICK_MILLISECONDS = 50u
        private val MAX_LEGACY_TITLE_TICKS = UInt.MAX_VALUE / TICK_MILLISECONDS

        @JvmOverloads
        fun fromArguments(args: Collection<String>, acceptsDuration: Boolean = false): CommandParameters {
            val parameters = mutableListOf<CommandParameter>()

            for (argument in args) {
                val parameter = toParameterOrNull(argument, acceptsDuration) ?: break

                parameters += parameter
            }

            return CommandParameters(parameters, parameters.size)
        }

        fun isParameterArgument(input: String): Boolean {
            return PARAMETER_REGEX.matches(input)
        }

        fun completeParameter(prefix: String): List<String> {
            return completeParameterSuggestions(prefix).map { it.text }
        }

        fun completeParameterSuggestions(prefix: String): List<CommandSuggestion> {
            if (!prefix.startsWith("-")) {
                return emptyList()
            }

            return PARAMETER_DEFINITIONS
                .map { it.suggestion }
                .filter { it.text.startsWith(prefix, ignoreCase = true) }
        }

        private fun toParameterOrNull(input: String, acceptsDuration: Boolean): CommandParameter? {
            if (acceptsDuration && input.startsWith('-')) {
                val name = input.substringBefore('=').drop(1).lowercase()
                if (name in ACTIONBAR_FLAGS) {
                    return CommandParameter(name, if ('=' in input) input.substringAfter('=') else null)
                }
            }
            val matchResult = PARAMETER_REGEX.matchEntire(input) ?: return null

            val parameterName = matchResult.groups["parameterName"]?.value ?: return null
            val value = matchResult.groups["value"]?.value

            return if (parameterName.lowercase() in PARAMETER_NAMES) CommandParameter(parameterName, value) else null
        }
    }

    private val parameters: Map<String, CommandParameter>

    val size: Int
        get() = parameters.size

    init {
        val parameterMap = TreeMap<String, CommandParameter>(String.CASE_INSENSITIVE_ORDER)

        parameterMap.putAll(parameters.associateBy { it.name })

        this.parameters = parameterMap
    }

    operator fun get(parameterName: String) = parameters[parameterName]

    operator fun contains(parameterName: String) = parameters.containsKey(parameterName)

    fun getValue(parameterName: String) = get(parameterName)?.value

    operator fun plus(other: CommandParameters): CommandParameters {
        return CommandParameters(parameters.values + other.parameters.values, consumedArgumentCount + other.consumedArgumentCount)
    }

    val duration: TitleManagerDuration?
        get() {
            val parameter = get("duration") ?: return null
            val input = parameter.value.orEmpty()
            return try {
                parseActionbarDuration(input)
            } catch (failure: IllegalArgumentException) {
                throw CommandError("Invalid -duration=$input. ${failure.message}")
            }
        }

    val actionbarLifetime: ActionbarLifetime
        get() {
            if ("persistent" in this) {
                if (getValue("persistent") != null) throw CommandError("Use -persistent without a value.")
                if ("duration" in this) throw CommandError("Choose either -persistent or -duration.")
                if ("expiration" in this) throw CommandError("Remove -expiration from a persistent Actionbar.")
                return ActionbarLifetime.Persistent
            }
            val duration = duration
            if (duration == null) {
                if ("expiration" in this) throw CommandError("Use -expiration with a positive -duration.")
                return ActionbarLifetime.Native
            }
            if ("expiration" !in this) return ActionbarLifetime.Timed(duration)
            val expiration = when (getValue("expiration")?.lowercase()) {
                "fade" -> ActionbarLifetime.Expiration.FADE
                "clear" -> ActionbarLifetime.Expiration.CLEAR
                else -> throw CommandError("Use -expiration=clear or -expiration=fade.")
            }
            return ActionbarLifetime.Timed(duration, expiration)
        }

    val actionbarAnimationMode: ActionbarAnimationMode
        get() {
            if ("animationMode" !in this) return ActionbarAnimationMode.LOOP
            if ("duration" !in this && "persistent" !in this) {
                throw CommandError("Use -animationMode with -duration or -persistent.")
            }
            return when (getValue("animationMode")?.lowercase()) {
                "loop" -> ActionbarAnimationMode.LOOP
                "hold" -> ActionbarAnimationMode.HOLD
                else -> throw CommandError("Use -animationMode=loop or -animationMode=hold.")
            }
        }

    val isSilent: Boolean
        get() = "silent" in this

    fun toLegacyTitleTiming(): Timing {
        val fadeInMilliseconds = getTickMilliseconds("fadein", "fade-in", default = 20u, invalidFallback = 10u)
        val stayMilliseconds = getTickMilliseconds("stay", default = 20u, invalidFallback = 40u)
        val fadeOutMilliseconds = getTickMilliseconds("fadeout", "fade-out", default = 20u, invalidFallback = 10u)

        return Timing(fadeInMilliseconds, stayMilliseconds, fadeOutMilliseconds)
    }

    private fun getTickMilliseconds(vararg names: String, default: UInt, invalidFallback: UInt): UInt {
        val ticks = getTicks(*names, default = default, invalidFallback = invalidFallback)
        val safeTicks = if (ticks <= MAX_LEGACY_TITLE_TICKS) ticks else invalidFallback

        return safeTicks * TICK_MILLISECONDS
    }

    private fun getTicks(vararg names: String, default: UInt, invalidFallback: UInt): UInt {
        val parameter = names.firstNotNullOfOrNull { name -> get(name) } ?: return default

        return parameter.value?.toUIntOrNull() ?: invalidFallback
    }
}

private data class CommandParameterDefinition(
    val name: String,
    val aliases: Set<String> = emptySet(),
    val tooltip: String
) {
    val names: Set<String> = aliases + name
    val suggestion: CommandSuggestion = CommandSuggestion("-$name", Component.text(tooltip))
}
