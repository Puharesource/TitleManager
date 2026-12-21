package dev.tarkan.titlemanager.bukkit.configuration

import kotlinx.serialization.Serializable

@Serializable
internal open class WelcomeVariantFields(
    val enabled: Boolean? = null,
    val weight: Double? = null,
) : MessageFields()

@Serializable
internal open class WelcomeFields(
    val selection: String? = null,
    val avoidRepeats: Boolean? = null,
    val variants: Map<String, WelcomeVariantFields>? = null,
) : WelcomeVariantFields()

@Serializable
internal class WelcomeWorldFields(
    val onJoin: WelcomeFields? = null,
    val onEnter: WelcomeFields? = null,
) : WelcomeFields()

@Serializable
internal class WelcomeConfiguration(
    val textFormat: TextFormat? = null,
    val actionbarTextFormat: TextFormat? = null,
    val firstJoin: WelcomeFields? = null,
    val worlds: Map<String, WelcomeWorldFields> = emptyMap(),
) : WelcomeFields()
