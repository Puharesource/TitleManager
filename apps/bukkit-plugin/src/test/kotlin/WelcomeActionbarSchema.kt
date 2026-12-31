package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlinx.serialization.Serializable

@Serializable
abstract class WelcomeActionbarConfigurationPart(
    val enabled: Boolean = true,

    @TimeUnit("ticks or elapsed") val delay: String? = null,
    @TimeUnit("milliseconds") val delayMilliseconds: Long = 1000,

    val title: String = "Welcome to My Server",
) {
    @TimeUnit("ticks or elapsed")
    @Serializable(with = ActionbarDurationSerializer::class)
    val duration: TitleManagerDuration? = null

    init {
        require(delayMilliseconds >= 0) { "Welcome actionbar delay must not be negative" }
    }
}

@Serializable
data class WelcomeActionbarConfiguration(
    val textFormat: TextFormat? = null,
    val firstJoin: FirstJoinActionbarConfiguration = FirstJoinActionbarConfiguration(),
    val worlds: Map<String, WorldWelcomeActionbarConfiguration> = mapOf("nether-world" to WorldWelcomeActionbarConfiguration()),
) : WelcomeActionbarConfigurationPart()

@Serializable
class FirstJoinActionbarConfiguration : WelcomeActionbarConfigurationPart()

@Serializable
class WorldWelcomeActionbarConfiguration : WelcomeActionbarConfigurationPart()
