package dev.tarkan.titlemanager.bukkit.api.testing

import dev.tarkan.titlemanager.bukkit.api.TitleManagerSessionType
import dev.tarkan.titlemanager.bukkit.api.TitleSession
import dev.tarkan.titlemanager.bukkit.api.Titles
import dev.tarkan.titlemanager.engine.text.RichText
import dev.tarkan.titlemanager.minecraft.hud.title.Title
import dev.tarkan.titlemanager.minecraft.platform.Support
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel
import dev.tarkan.titlemanager.text.toPortable
import dev.tarkan.titlemanager.time.Timing
import org.bukkit.entity.Player
import java.util.IdentityHashMap

/** Pass [titles] to a consumer to test replacement and closure without sending packets or simulating client time. */
class TitleRecorder {
    private val active = IdentityHashMap<Player, Recording>()
    val titles = Titles(
        deliver = ::record,
        formatted = { player, title, subtitle, timing -> record(player, timing.source(RichText(title), RichText(subtitle))) },
        literal = { player, title, timing -> record(player, timing.source(title.toPortable(), null)) },
    )

    private fun record(player: Player, title: Title) = Recording(player, title).also { active.put(player, it)?.close() }

    // Record source text and requested whole ticks without running animations or applying client overlap.
    private fun Timing.source(text: RichText, subtitle: RichText?) =
        Title(text, subtitle, (fadeInMilliseconds / 50u).toInt(), (stayMilliseconds / 50u).toInt(), (fadeOutMilliseconds / 50u).toInt())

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
