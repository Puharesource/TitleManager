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
    val world: String,
    val maxHealth: Double,
    val absorption: Double,
    val level: Int,
    val xpProgress: Float,
    val totalXp: Int,
    val food: Int,
    val saturation: Float,
    val exhaustion: Float,
    val air: Int,
    val maxAir: Int,
    val gamemode: String,
    val locale: String,
    val flying: Boolean,
    val sneaking: Boolean,
    val sprinting: Boolean,
    val swimming: Boolean,
    val op: Boolean,
    val x: Double,
    val y: Double,
    val z: Double,
    val yaw: Float,
    val pitch: Float,
    val biome: String,
    val dimension: String,
    val uuid: String,
    val actionbarSuspended: Boolean,
    val pluginBossBar: Boolean,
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
    val disconnectedAt: Map<String, Int>,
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
        val worldTime: Long? = null,
        val maxHealth: Double? = null,
        val absorption: Double? = null,
        val level: Int? = null,
        val xpProgress: Float? = null,
        val totalXp: Int? = null,
        val food: Int? = null,
        val saturation: Float? = null,
        val exhaustion: Float? = null,
        val air: Int? = null,
        val maxAir: Int? = null,
        val gamemode: String? = null,
        val locale: String? = null,
        val flying: Boolean? = null,
        val sneaking: Boolean? = null,
        val sprinting: Boolean? = null,
        val swimming: Boolean? = null,
        val op: Boolean? = null,
        val x: Double? = null,
        val y: Double? = null,
        val z: Double? = null,
        val yaw: Float? = null,
        val pitch: Float? = null,
        val biome: String? = null,
        val dimension: String? = null,
        val uuid: String? = null,
        val actionbarSuspended: Boolean? = null,
        val pluginBossBar: Boolean? = null,
    ) : EnvironmentInput {
        override fun applyTo(scenario: Scenario) {
            scenario.updatePlayer(this)
            val player = scenario.player(name)
            if (worldTime != null) scenario.worldTime(world ?: player.world.name, worldTime)
            val destination = world?.let(scenario::world) ?: player.world
            if (actionbarSuspended == true) scenario.suspendActionbar(player)
            player.move(this, destination)
            pluginBossBar?.let(player::showPluginBossBar)
            if (actionbarSuspended == false) {
                player.actionbarSuspension?.close()
                player.actionbarSuspension = null
            }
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
