package dev.tarkan.titlemanager.bukkit.api

import dev.tarkan.titlemanager.minecraft.hud.title.Title
import org.bukkit.entity.Player

/** Complete Titles delivered synchronously to a current Bukkit connection. */
class Titles internal constructor(private val deliver: (Player, Title) -> TitleSession) {
    /** Replace the current Title. Closing the returned session cannot clear a later replacement. */
    fun show(player: Player, title: Title): TitleSession = deliver(player, title)
}
