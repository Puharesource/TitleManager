package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.toJson
import dev.tarkan.titlemanager.bukkit.configuration.validateOffline
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.io.File
import java.nio.file.Files

@Serializable
private data class CaptureScenario(
    val steps: List<Step>,
    val integrations: IntegrationResponses = IntegrationResponses(),
    val playerListOpen: Boolean = false,
    val welcomeSeed: Long = 0,
    val welcomeVariant: String? = null,
) {
    init {
        var previous = 0L
        for (step in steps) {
            require(step.tick >= previous) { "Steps must be in ascending tick order." }
            previous = step.tick
        }
    }
}

@Serializable
private data class Step(val tick: Long, val change: EnvironmentInput? = null, val command: String? = null, val sender: String? = null) {
    init {
        require((change == null) != (command == null)) { "Supply one change or command at tick $tick." }
        require(sender == null || command != null) { "Only commands take a sender." }
        if (command != null) {
            require(command.substringBefore(' ').removePrefix("/").lowercase() in listOf("tm", "titlemanager")) {
                "Only TitleManager commands are supported."
            }
        }
    }
}

fun main(args: Array<String>) {
    captureHud(File(args[0]), File(args[1]), args[2], args[3], args[4], args[5].toLong(), File(args[6]))
}

internal fun captureHud(design: File, script: File, recipient: String, server: String, client: String, tick: Long, output: File): Trace {
    require(tick >= 0) { "Tick must be non-negative." }
    require(server == client) { "Select matching server and client versions. Protocol translation is not simulated." }
    titleTarget(server)
    val input = Json.decodeFromString<CaptureScenario>(script.readText())
    Files.createDirectory(output.toPath())
    val validation = validateOffline(design.toPath(), mapOf("server-version" to server))
    val diagnostics = output.resolve("diagnostics.json")
    diagnostics.writeText(validation.toJson().toString())
    require(validation.exitCode == 0) { "Invalid design. See $diagnostics" }

    val feedback = mutableListOf<String>()
    val trace = withScenarioFiles(ScenarioFiles(design).read()) { folder ->
        // Generate the same missing files as an installation, never in the supplied directory.
        ConfigurationManager({ ConfigurationManager::class.java.classLoader.getResourceAsStream(it) }, folder.toPath())
        scenario(
            server,
            folder,
            roster = true,
            integrations = input.integrations,
            welcome = WelcomePreview(input.welcomeSeed, input.welcomeVariant),
        ) {
            for (step in input.steps) {
                if (step.tick > tick) break
                advanceTo(step.tick)
                if (step.change != null) {
                    step.change.applyTo(this)
                } else {
                    val result = commandWithFeedback(checkNotNull(step.command), step.sender)
                    result.message?.let { feedback.add("Tick ${step.tick}: $it") }
                }
            }
            advanceTo(tick)
            hudWarning?.let { validation.warnings.add(it) }
        }
    }
    diagnostics.writeText(validation.toJson().toString())
    val environment = checkNotNull(trace.environment)
    require(environment.online.any { it.name == recipient }) { "$recipient is offline at tick $tick." }
    val stream = buildJsonObject {
        put("server", server)
        put("client", client)
        put("adapter", trace.adapter)
        put("recipient", recipient)
        put("tick", tick)
        put("commandFeedback", Json.encodeToJsonElement(feedback))
        put("tickDurations", Json.encodeToJsonElement(trace.tickDurations))
        put("disconnectedAt", Json.encodeToJsonElement(environment.disconnectedAt))
        putJsonArray("packets") {
            for (packet in trace.packets) {
                addJsonObject {
                    put("tick", packet.tick)
                    put("recipient", packet.recipient)
                    put("id", packet.id)
                    put("payload", packet.payload.toHexString())
                }
            }
        }
    }
    output.resolve("packets.json").writeText(stream.toString())
    val state = trace.client(recipient)
    state.playerListOpen = input.playerListOpen
    output.resolve("frame.json").writeText(state.websiteFrame().toString())
    return trace
}
