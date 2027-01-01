package dev.tarkan.titlemanager.bukkit.configuration

import kotlinx.serialization.Serializable

@Serializable
abstract class WelcomeTitleConfigurationPart(
    val enabled: Boolean = true,

    @TimeUnit("ticks or elapsed") val delay: String? = null,
    @TimeUnit("milliseconds") val delayMilliseconds: Long = 1000,

    val title: String = "Welcome to My Server",
    val subtitle: String = "Hope you enjoy your stay",

    @TimeUnit("client ticks") val fadeIn: String = "20t",
    @TimeUnit("client ticks") val stay: String = "40t",
    @TimeUnit("client ticks") val fadeOut: String = "20t",
) {
    init {
        require(delayMilliseconds >= 0) { "Welcome title delay must not be negative" }
    }
}

@Serializable
data class WelcomeTitleConfiguration(
    val textFormat: TextFormat? = null,
    val firstJoin: FirstJoinTitleConfiguration = FirstJoinTitleConfiguration(),
    val worlds: Map<String, WorldWelcomeTitleConfiguration> = mapOf("nether-world" to WorldWelcomeTitleConfiguration()),
) : WelcomeTitleConfigurationPart()

@Serializable
class FirstJoinTitleConfiguration : WelcomeTitleConfigurationPart()

@Serializable
class WorldWelcomeTitleConfiguration : WelcomeTitleConfigurationPart()
