package dev.tarkan.titlemanager.simulation

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant

@Serializable
data class PlayerState(
    val name: String,
    val displayName: String,
    val health: Double,
    val ping: Int,
    val permissions: Set<String>,
    val world: String
)

@Serializable
data class Environment(
    val tick: Long,
    val online: List<PlayerState>,
    val capacity: Int,
    val worlds: Map<String, Long>,
    val serverTime: Long,
    val tps: Int,
    val lagMillis: Long,
    val integrations: IntegrationResponses,
    // Preserve historical packets in the inspector but start a fresh client after each disconnect.
    val disconnectedAt: Map<String, Int>
)

/** Same inputs for Kotlin scenarios and the viewer's timed replay. */
@Serializable
sealed interface EnvironmentInput {
    fun applyTo(scenario: Scenario)

    @Serializable
    @SerialName("join")
    data class Join(val name: String, val returning: Boolean? = null, val world: String = "world") : EnvironmentInput {
        override fun applyTo(scenario: Scenario) {
            require(name.matches(Regex("[a-zA-Z0-9_]{1,16}"))) { "Enter a player name of 1–16 letters, numbers or underscores." }
            scenario.join(name, returning, world)
        }
    }

    @Serializable
    @SerialName("disconnect")
    data class Disconnect(val name: String) : EnvironmentInput {
        override fun applyTo(scenario: Scenario) = scenario.disconnect(name)
    }

    @Serializable
    @SerialName("player")
    data class Player(
        val name: String,
        val displayName: String? = null,
        val health: Double? = null,
        val ping: Int? = null,
        val permissions: Set<String>? = null,
        val world: String? = null,
        val worldTime: Long? = null
    ) : EnvironmentInput {
        override fun applyTo(scenario: Scenario) {
            scenario.updatePlayer(name, displayName, health, ping, permissions)
            val current = scenario.player(name).world.name
            if (worldTime != null) scenario.worldTime(world ?: current, worldTime)
            if (world != null && world != current) scenario.changeWorld(name, world)
        }
    }

    @Serializable
    @SerialName("server")
    data class Server(val capacity: Int, val tps: Int, val lagMillis: Long, val serverTime: Long) : EnvironmentInput {
        override fun applyTo(scenario: Scenario) {
            scenario.capacity(capacity)
            scenario.timing(tps, lagMillis)
            scenario.serverTime(Instant.ofEpochMilli(serverTime))
        }
    }
}
