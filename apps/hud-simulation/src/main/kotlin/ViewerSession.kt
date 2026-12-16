package dev.tarkan.titlemanager.simulation

import kotlinx.serialization.json.*
import java.io.File

/** A single local session. HttpServer serializes requests on its default executor. */
class ViewerSession(title: String, directory: File) {
    private sealed interface Input
    private data class Join(val name: String) : Input
    private data class Command(val line: String) : Input

    private val inputs = mutableListOf<Input>(Join("Alice"), Command("/tm title msg Alice $title"))
    private val files = ViewerFiles(directory)
    private var active = files.read()
    private var warning: String? = null
    private var trace = try {
        load("1.20.4", active)
    } catch (error: Exception) {
        warning = "Using defaults. ${error.message}"
        active = emptyMap()
        load("1.20.4", active)
    }

    fun submit(input: JsonObject): JsonObject {
        when (input.string("action")) {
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
                val candidate = simulate(trace.version, inputs, draft)
                if (name != null) files.save(name, draft.getValue(name))
                active = draft
                trace = candidate
                warning = null
            }
            "version" -> trace = simulate(input.string("version"), inputs)
            "join" -> {
                val name = input.string("name").trim()
                require(name.matches(Regex("[a-zA-Z0-9_]{1,16}"))) { "Enter a player name of 1–16 letters, numbers or underscores." }
                require(inputs.none { it is Join && it.name.equals(name, true) }) { "$name already joined." }
                append(Join(name))
            }
            "run" -> {
                val command = input.string("command").trim()
                require(command.substringBefore(' ').removePrefix("/").lowercase() in listOf("tm", "titlemanager")) {
                    "Enter a TitleManager command, e.g. /tm title msg Alice Hello"
                }
                append(Command(command))
            }
            else -> error("Unknown viewer action")
        }
        return buildJsonObject {
            warning?.let { put("warning", it) }
            put("version", trace.version)
            put("versions", buildJsonArray { titleTargets.forEach { add(it.version) } })
            put("adapter", trace.adapter)
            put("tick", trace.tick)
            put("players", buildJsonArray { inputs.filterIsInstance<Join>().forEach { add(it.name) } })
            put("command", inputs.filterIsInstance<Command>().last().line)
            put("packets", buildJsonArray {
                for (packet in trace.packets) add(buildJsonObject {
                    put("tick", packet.tick)
                    put("recipient", packet.recipient)
                    put("id", packet.id)
                    put("payload", packet.payload.toHexString())
                })
            })
        }
    }

    private fun append(input: Input) {
        val candidate = simulate(trace.version, inputs + input)
        if (input is Command) require(candidate.packets.size > trace.packets.size) {
            "No new title packets. Check command syntax and recipient."
        }
        trace = candidate
        inputs.add(input)
    }

    private fun load(version: String, configuration: Map<String, String>): Trace = withViewerFiles(configuration) { folder ->
        val initial = run(version, inputs, folder)
        val defaults = ViewerFiles(folder).read()
        files.initialize(defaults)
        active = defaults
        initial
    }

    private fun simulate(version: String, inputs: List<Input>, configuration: Map<String, String> = active) =
        withViewerFiles(configuration) { folder -> run(version, inputs, folder) }

    private fun run(version: String, inputs: List<Input>, directory: File) = scenario(version, dataDirectory = directory) {
        var tick = 0L
        for (input in inputs) when (input) {
            is Join -> join(input.name)
            is Command -> {
                command(input.line)
                // Single-line titles can schedule timings and text on consecutive ticks.
                tick += 2
                advanceTo(tick)
            }
        }
    }

    private fun JsonObject.string(key: String) = getValue(key).jsonPrimitive.content
}
