package dev.tarkan.titlemanager.simulation

import kotlinx.serialization.json.*
import java.io.File

/** A single local session. HttpServer serializes requests on its default executor. */
class ViewerSession(title: String, directory: File) {
    private sealed interface Input
    private data class Join(val name: String) : Input
    private data class Command(val line: String) : Input
    private data class Reload(val files: Map<String, String>) : Input
    private data class TimedInput(val tick: Long, val input: Input)
    private data class Timeline(val trace: Trace, val snapshots: Map<Long, List<String>>)

    private var inputs = listOf(
        TimedInput(0, Join("Alice")),
        TimedInput(0, Command("/tm title msg Alice $title"))
    )
    private var forced: String? = null
    private var position = 2L
    private val files = ViewerFiles(directory)
    private var initialFiles = files.read()
    private var warning: String? = null
    private var timeline = try {
        load(initialFiles)
    } catch (error: Exception) {
        warning = "Using defaults. ${error.message}"
        load(emptyMap())
    }

    fun submit(input: JsonObject): JsonObject {
        val tick = input["tick"]?.jsonPrimitive?.long ?: position
        require(tick in 0..timeline.trace.tick) { "Outside playback range" }
        val version = timeline.trace.version
        when (val action = input.string("action")) {
            "start" -> Unit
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
            "version", "adapter", "replay" -> {
                val target = titleTarget(if (action == "version") input.string("version") else version)
                val adapter = if (action == "adapter") input["adapter"]?.jsonPrimitive?.contentOrNull
                    else forced?.takeIf { it in target.adapters }
                timeline = simulate(target.version, inputs, adapter)
                forced = adapter
                position = tick
            }
            "join" -> {
                val name = input.string("name").trim()
                require(name.matches(Regex("[a-zA-Z0-9_]{1,16}"))) { "Enter a player name of 1–16 letters, numbers or underscores." }
                require(playersAt(tick).none { it.equals(name, true) }) { "$name already joined." }
                append(tick, Join(name))
            }
            "run" -> {
                val command = input.string("command").trim()
                require(command.substringBefore(' ').removePrefix("/").lowercase() in listOf("tm", "titlemanager")) {
                    "Enter a TitleManager command, e.g. /tm title msg Alice Hello"
                }
                append(tick, Command(command))
            }
            else -> error("Unknown viewer action")
        }
        val trace = timeline.trace
        return buildJsonObject {
            warning?.let { put("warning", it) }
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
            put("environment", buildJsonObject {
                timeline.snapshots.forEach { (tick, names) ->
                    put(tick.toString(), buildJsonArray { names.forEach { add(it) } })
                }
            })
            put("command", inputs.last { it.tick <= position && it.input is Command }.let { (it.input as Command).line })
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

    private fun playersAt(tick: Long) = timeline.snapshots.entries.last { it.key <= tick }.value

    private fun append(tick: Long, input: Input, commit: () -> Unit = {}) {
        val edited = inputs.takeWhile { it.tick <= tick } + TimedInput(tick, input)
        val candidate = simulate(timeline.trace.version, edited)
        // A single-line title can schedule timings and text on consecutive ticks.
        val next = if (input is Command) tick + 2 else tick
        if (input is Command) require(candidate.trace.packets.count { it.tick <= next } >
            timeline.trace.packets.count { it.tick <= next }) {
            "No new title packets. Check command syntax and recipient."
        }
        commit()
        timeline = candidate
        inputs = edited
        position = next
    }

    private fun load(configuration: Map<String, String>): Timeline = withViewerFiles(configuration) { folder ->
        val initial = run("1.20.4", inputs, folder)
        val defaults = ViewerFiles(folder).read()
        files.initialize(defaults)
        initialFiles = defaults
        initial
    }

    private fun simulate(version: String, inputs: List<TimedInput>, adapter: String? = forced) =
        withViewerFiles(initialFiles) { folder -> run(version, inputs, folder, adapter) }

    private fun run(version: String, inputs: List<TimedInput>, directory: File, adapter: String? = null): Timeline {
        val snapshots = linkedMapOf<Long, List<String>>()
        val trace = scenario(version, dataDirectory = directory, adapter = adapter) {
            val players = mutableListOf<String>()
            for ((tick, input) in inputs) {
                advanceTo(tick)
                when (input) {
                    is Join -> {
                        join(input.name)
                        players.add(input.name)
                        snapshots[tick] = players.toList()
                    }
                    is Command -> command(input.line)
                    is Reload -> reload(input.files)
                }
            }
            // Precompute ten seconds after the last input for local seeking and frame playback.
            advanceTo(inputs.last().tick + 200)
        }
        return Timeline(trace, snapshots)
    }

    private fun JsonObject.string(key: String) = getValue(key).jsonPrimitive.content
}
