package dev.tarkan.titlemanager.minecraft.platform

import dev.tarkan.titlemanager.minecraft.hud.title.ActiveTitle
import dev.tarkan.titlemanager.minecraft.hud.title.Title

/** Host adapter for a complete Title. */
interface TitleDelivery {
    fun show(player: PlayerConnection, title: ActiveTitle)
    fun clear(player: PlayerConnection)
}

class Titles internal constructor(private val platform: MinecraftPlatform) {
    fun clear(player: PlayerConnection): Support = platform.request(Capabilities.titles, player) { it.clear(player) }

    fun show(player: PlayerConnection, title: Title, tick: Long): Support {
        return platform.request(Capabilities.titles, player) { it.show(player, ActiveTitle(title, tick)) }
    }
}
