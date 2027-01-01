package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.minecraft.authoring.ResolvedPlayerList
import dev.tarkan.titlemanager.minecraft.authoring.ResolvedPlayerLists

open class PlayerListConfigurationPart internal constructor(list: ResolvedPlayerList) {
    val enabled = list.enabled
    val updateInterval = list.updateInterval
    val updateIntervalMilliseconds get() = updateInterval.toElapsed(50).quantity
    val header = list.header.value
    val footer = list.footer.value
}

class PlayerListConfiguration internal constructor(internal val design: ResolvedPlayerLists) : PlayerListConfigurationPart(design.main) {
    val textFormat = TextFormat.valueOf(design.mode.name)
    val worlds = design.worlds.mapValues { PlayerListConfigurationPart(it.value) }
}
