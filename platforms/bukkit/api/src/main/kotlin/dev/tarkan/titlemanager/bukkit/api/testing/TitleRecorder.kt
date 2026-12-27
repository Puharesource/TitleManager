package dev.tarkan.titlemanager.bukkit.api.testing

import dev.tarkan.titlemanager.bukkit.api.TitleManagerSessionType
import dev.tarkan.titlemanager.bukkit.api.TitleSession
import dev.tarkan.titlemanager.bukkit.api.Titles
import dev.tarkan.titlemanager.minecraft.hud.title.Title
import dev.tarkan.titlemanager.minecraft.platform.Support
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel
import org.bukkit.entity.Player
import java.util.IdentityHashMap

/** Pass [titles] to a consumer to test replacement and closure without sending packets or simulating client time. */
class TitleRecorder {
    private val active = IdentityHashMap<Player, Recording>()
    val titles = Titles { player, title ->
        Recording(player, title).also { active.put(player, it)?.close() }
    }

    fun current(player: Player): Title? = active[player]?.title

    private inner class Recording(private val player: Player, val title: Title) : TitleSession {
        override val type = TitleManagerSessionType.TITLE
        override val playerUniqueId = player.uniqueId
        override val support = Support(SupportLevel.FULL, "Recorded Title")
        override var isClosed = false
            private set

        override fun close() {
            active.remove(player, this)
            isClosed = true
        }
    }
}
