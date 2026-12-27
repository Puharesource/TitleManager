package dev.tarkan.titlemanager.simulation

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import java.io.File

@Serializable
data class TimedPlayerEdit(
    val tick: Long,
    val player: EnvironmentInput.Player? = null,
    val integrations: IntegrationResponses? = null,
) {
    init {
        require((player == null) != (integrations == null)) { "Edit a player or the integration responses at each step." }
    }

    val change: EnvironmentInput get() = player ?: requireNotNull(integrations)
}

internal fun JsonObject.welcomePreview(defaultSeed: Long = 0) = WelcomePreview(
    this["welcomeSeed"]?.let {
        requireNotNull(it.jsonPrimitive.content.toLongOrNull()) { "Welcome seed must be a signed 64-bit integer." }
    } ?: defaultSeed,
    this["welcomeVariant"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
)

/** A single local session. HttpServer serializes requests on its default executor. */
class ViewerSession(
    title: String?,
    directory: File,
    initialEnvironment: List<EnvironmentInput> = listOf(EnvironmentInput.Join("Alice")),
    private val integrations: IntegrationResponses = IntegrationResponses(),
    private val initialVersion: String = "1.20.4",
    private val strict: Boolean = false,
    private val playbackTicks: Long? = null,
    playerEdits: List<TimedPlayerEdit> = emptyList(),
    initialWelcome: WelcomePreview = WelcomePreview(),
) {
    private sealed interface Input
    private data class Change(val edits: List<EnvironmentInput>) : Input
    private data class Command(val line: String, val sender: String? = null) : Input
    private data class Reload(val files: Map<String, String>) : Input
    private data class TimedInput(val tick: Long, val input: Input)
    private data class Timeline(
        val trace: Trace,
        val snapshots: Map<Long, Environment>,
        val hudWarning: String?,
        val commandFeedback: String?,
        val acceptedWithoutPackets: Boolean,
        val feedback: Map<TimedInput, String>,
    )

    private var inputs = buildList {
        add(TimedInput(0, Change(initialEnvironment)))
        if (title != null) add(TimedInput(0, Command("/tm title msg Alice $title")))
        for (edit in playerEdits) add(TimedInput(edit.tick, Change(listOf(edit.change))))
    }
    private var welcome = initialWelcome
    private var forced: String? = null
    private var position = 2L
    private val files = ViewerFiles(directory)
    private var initialFiles = files.read()
    private var warning: String? = null
    private var timeline = try {
        load(initialFiles)
    } catch (error: Exception) {
        if (strict) throw error
        warning = "Using defaults. ${error.message}"
        load(emptyMap(), initialize = false)
    }

    fun submit(input: JsonObject): JsonObject {
        val tick = input["tick"]?.jsonPrimitive?.long ?: position
        require(tick in 0..timeline.trace.tick) { "Outside playback range" }
        val version = timeline.trace.version
        when (val action = input.string("action")) {
            "start" -> position = tick

            "files" -> return buildJsonObject {
                put("directory", files.directory.absolutePath)
                put("files", buildJsonObject { files.read().forEach { (name, value) -> put(name, value) } })
            }

            "reload" -> {
                val draft = files.read().toMutableMap()
                val name = input["name"]?.jsonPrimitive?.content
                if (name != null) {
                    require(draft[name] == input.string("original")) { "File changed on disk. Reopen the editor." }
                    draft[name] = input.string("text")
                }
                append(tick, Reload(draft)) {
                    if (name != null) files.save(name, draft.getValue(name))
                }
                warning = null
            }

            "version", "adapter", "replay", "welcome" -> {
                val preview = if (action == "welcome") input.welcomePreview(welcome.seed) else welcome
                val target = titleTarget(if (action == "version") input.string("version") else version)
                val adapter = if (action == "adapter") {
                    input["adapter"]?.jsonPrimitive?.contentOrNull
                } else {
                    forced?.takeIf { it in target.adapters }
                }
                timeline = simulate(target.version, inputs, adapter, preview)
                welcome = preview
                forced = adapter
                position = tick
            }

            "join" -> append(
                tick,
                Change(
                    listOf(
                        EnvironmentInput.Join(
                            input.string("name").trim(),
                            input["returning"]?.jsonPrimitive?.booleanOrNull,
                            input["world"]?.jsonPrimitive?.content ?: "world",
                        ),
                    ),
                ),
            )

            "environment" -> append(tick, Change(Json.decodeFromJsonElement(input.getValue("changes"))))

            "run" -> {
                val command = input.string("command").trim()
                require(command.substringBefore(' ').removePrefix("/").lowercase() in listOf("tm", "titlemanager")) {
                    "Enter a TitleManager command, e.g. /tm title msg Alice Hello"
                }
                append(tick, Command(command, input["sender"]?.jsonPrimitive?.contentOrNull))
            }

            else -> error("Unknown viewer action")
        }
        val trace = timeline.trace
        return buildJsonObject {
            val warnings = listOfNotNull(warning, timeline.hudWarning)
            if (warnings.isNotEmpty()) put("warning", warnings.joinToString("\n"))
            // Keep signed 64-bit seeds intact across JavaScript and JSON.
            put("welcomeSeed", welcome.seed.toString())
            put("welcomeVariant", welcome.variant)
            put("version", trace.version)
            put("versions", buildJsonArray { titleTargets.forEach { add(it.version) } })
            val target = titleTarget(trace.version)
            put("automatic", target.automatic)
            put("adapters", buildJsonArray { target.adapters.forEach { add(it) } })
            put("override", forced)
            put("adapter", trace.adapter)
            put("tick", position)
            put("endTick", trace.tick)
            put("players", buildJsonArray { playersAt(position).forEach { add(it) } })
            put("environment", Json.encodeToJsonElement(timeline.snapshots))
            put("tickDurations", Json.encodeToJsonElement(trace.tickDurations))
            val lastCommand = inputs.lastOrNull { it.tick <= position && it.input is Command }
            put("command", (lastCommand?.input as? Command)?.line.orEmpty())
            timeline.feedback[lastCommand]?.let { put("commandFeedback", it) }
            val packets = trace.packets.map { packet ->
                buildJsonObject {
                    put("tick", packet.tick)
                    put("recipient", packet.recipient)
                    put("id", packet.id)
                    put("payload", packet.payload.toHexString())
                }
            }
            val delivered = trace.packets.count { it.tick <= position }
            put("packets", JsonArray(packets.take(delivered)))
            put("upcoming", JsonArray(packets.drop(delivered)))
        }
    }

    private fun playersAt(tick: Long) = timeline.snapshots.entries.last { it.key <= tick }.value.online.map { it.name }

    private fun append(tick: Long, input: Input, commit: () -> Unit = {}) {
        val retained = inputs.takeWhile { it.tick <= tick }
        val edited = retained + TimedInput(tick, input)
        val candidate = simulate(timeline.trace.version, edited)
        // A single-line title can schedule timings and text on consecutive ticks.
        val next = if (input is Command) tick + 2 else tick
        if (input is Command) {
            // Exclude commands discarded by a rewind from the comparison too.
            val baseline = if (retained.size == inputs.size && next <= timeline.trace.tick) {
                timeline
            } else {
                withViewerFiles(initialFiles) { run(timeline.trace.version, retained, it, forced, next) }
            }
            // Replacing a timed Actionbar can swap its pending clear for a new frame.
            val original = baseline.trace.packets
            val changed = candidate.trace.packets.withIndex().any { (index, packet) ->
                if (packet.tick !in tick..next) return@any false
                val old = original.getOrNull(index)
                old == null || packet.tick != old.tick || packet.recipient != old.recipient ||
                    packet.id != old.id || !packet.payload.contentEquals(old.payload)
            }
            require(changed || candidate.acceptedWithoutPackets) {
                candidate.commandFeedback ?: "No new HUD packets. Check command syntax, recipient and sender permissions."
            }
        }
        commit()
        timeline = candidate
        inputs = edited
        position = next
    }

    private fun load(configuration: Map<String, String>, initialize: Boolean = true): Timeline = withViewerFiles(configuration) { folder ->
        val initial = run(initialVersion, inputs, folder)
        val defaults = ViewerFiles(folder).read()
        if (initialize) files.initialize(defaults)
        initialFiles = defaults
        initial
    }

    private fun simulate(
        version: String,
        inputs: List<TimedInput>,
        adapter: String? = forced,
        preview: WelcomePreview = welcome,
    ) = withViewerFiles(initialFiles) { folder -> run(version, inputs, folder, adapter, preview = preview) }

    private fun run(
        version: String,
        inputs: List<TimedInput>,
        directory: File,
        adapter: String? = null,
        endTick: Long = playbackTicks ?: (inputs.last().tick + 200),
        preview: WelcomePreview = welcome,
    ): Timeline {
        val snapshots = linkedMapOf<Long, Environment>()
        var warning: String? = null
        var commandFeedback: String? = null
        var acceptedWithoutPackets = false
        val feedback = mutableMapOf<TimedInput, String>()
        val trace = scenario(
            version,
            dataDirectory = directory,
            adapter = adapter,
            roster = true,
            integrations = integrations,
            welcome = preview,
        ) {
            for (step in inputs) {
                val (tick, input) = step
                advanceTo(tick)
                when (input) {
                    is Change -> {
                        input.edits.forEach { it.applyTo(this) }
                        snapshots[tick] = environment()
                    }

                    is Command -> {
                        // Suspended output has no packet to compare. Query the public status at the same tick
                        // on both sides of the submitted command so the clock cannot produce a false change.
                        val suspended = snapshots.values.last().online.filter { it.actionbarSuspended }
                        fun status() = suspended.map { commandWithFeedback("tm actionbar active ${it.name}", null) }
                        val before = status()
                        val result = commandWithFeedback(input.line, input.sender)
                        commandFeedback = result.message
                        if (result.accepted && result.message != null) {
                            val plain = result.message.replace(Regex("(?i)§[0-9a-fk-orx]"), "")
                            feedback[step] = "Tick $tick · $plain"
                        }
                        acceptedWithoutPackets = result.accepted || before != status()
                    }

                    is Reload -> reload(input.files)
                }
            }
            advanceTo(endTick)
            warning = hudWarning
        }
        return Timeline(trace, snapshots, warning, commandFeedback, acceptedWithoutPackets, feedback)
    }

    private fun JsonObject.string(key: String) = getValue(key).jsonPrimitive.content
}
