package dev.tarkan.titlemanager.bukkit.context

import dev.tarkan.titlemanager.bukkit.api.BossBarColor
import dev.tarkan.titlemanager.bukkit.api.BossBarDisplay
import dev.tarkan.titlemanager.bukkit.api.BossBarStyle
import dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi.PaperComponents
import dev.tarkan.titlemanager.bukkit.text.ComponentSerializer
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player

internal data class BossFrame(
    val text: Component,
    val progress: Double,
    val color: BossBarColor,
    val style: BossBarStyle,
    val darkenSky: Boolean,
    val playMusic: Boolean,
    val fog: Boolean,
)

internal interface RenderedBossBar : AutoCloseable {
    fun update(frame: BossFrame)
}

internal fun PlayerContext.showBar(frame: BossFrame, modern: Boolean): RenderedBossBar {
    val paper = plugin.paperComponents
    if (modern && paper != null) return PaperBar(paper, player, frame)

    fun BossFrame.legacy() = BossBarDisplay(
        ComponentSerializer.serialize(text),
        progress,
        color,
        style,
        darkenSky,
        playMusic,
        fog,
    )
    val session = showBossBar(frame.legacy())
    return object : RenderedBossBar {
        override fun update(frame: BossFrame) = session.update(frame.legacy())
        override fun close() = session.close()
    }
}

/** Adventure observes changes to the same bar and emits only the fields that changed. */
private class PaperBar(private val paper: PaperComponents, private val player: Player, initial: BossFrame) : RenderedBossBar {
    private val type = paper.adventureType("bossbar.BossBar")
    private val color = paper.adventureType("bossbar.BossBar\$Color")
    private val overlay = paper.adventureType("bossbar.BossBar\$Overlay")
    private val flag = paper.adventureType("bossbar.BossBar\$Flag")
    private val name = type.getMethod("name", paper.type)
    private val progress = type.getMethod("progress", Float::class.java)
    private val updateColor = type.getMethod("color", color)
    private val updateOverlay = type.getMethod("overlay", overlay)
    private val flags = type.getMethod("flags", Set::class.java)
    private val hide = Player::class.java.getMethod("hideBossBar", type)
    private fun BossFrame.flags() = buildSet {
        if (darkenSky) add(flag.getField("DARKEN_SCREEN").get(null))
        if (playMusic) add(flag.getField("PLAY_BOSS_MUSIC").get(null))
        if (fog) add(flag.getField("CREATE_WORLD_FOG").get(null))
    }

    private fun BossFrame.color() = this@PaperBar.color.getField(this.color.name).get(null)
    private fun BossFrame.overlay() = overlay.getField(style.name.replace("SOLID", "PROGRESS").replace("SEGMENTED", "NOTCHED")).get(null)
    private var current = initial
    private val bar = type.getMethod("bossBar", paper.type, Float::class.java, color, overlay, Set::class.java)
        .invoke(null, paper.component(initial.text), (initial.progress / 100).toFloat(), initial.color(), initial.overlay(), initial.flags())

    init {
        Player::class.java.getMethod("showBossBar", type).invoke(player, bar)
    }

    override fun update(frame: BossFrame) {
        if (current.text != frame.text) name.invoke(bar, paper.component(frame.text))
        if (current.progress != frame.progress) progress.invoke(bar, (frame.progress / 100).toFloat())
        if (current.color != frame.color) updateColor.invoke(bar, frame.color())
        if (current.style != frame.style) updateOverlay.invoke(bar, frame.overlay())
        if (current.darkenSky != frame.darkenSky || current.playMusic != frame.playMusic || current.fog != frame.fog) {
            flags.invoke(bar, frame.flags())
        }
        current = frame
    }

    override fun close() {
        hide.invoke(player, bar)
    }
}
