package dev.tarkan.titlemanager.bukkit.context

import dev.tarkan.titlemanager.bukkit.api.BossBarDisplay
import dev.tarkan.titlemanager.bukkit.api.BossBarSession
import dev.tarkan.titlemanager.bukkit.api.TitleManagerSessionType
import org.bukkit.boss.BarColor
import org.bukkit.boss.BarFlag
import org.bukkit.boss.BarStyle
import org.bukkit.entity.Player

/** Only loaded after the Bukkit capability check. Each session owns one unregistered native bar. */
internal class NativeBossBar(
    private val player: Player,
    initial: BossBarDisplay,
    private val linkedEffects: Boolean,
    private val mainThread: (() -> Unit) -> Unit,
    private val onClose: (BossBarSession) -> Unit,
) : BossBarSession {
    override val playerUniqueId = player.uniqueId
    override val type = TitleManagerSessionType.BOSS_BAR

    @Volatile override var isClosed = false
        private set

    private fun BossBarDisplay.native() = if (linkedEffects && fog) copy(playMusic = true, fog = false) else this

    private var current = initial.native()
    private val bar = player.server.createBossBar(
        current.text,
        BarColor.valueOf(current.color.name),
        BarStyle.valueOf(current.style.name),
        *current.flags(),
    ).apply {
        progress = current.progress / 100
        addPlayer(player)
    }

    override fun update(display: BossBarDisplay) = mainThread {
        val next = display.native()
        if (isClosed || current == next) return@mainThread
        if (current.text != next.text) bar.setTitle(next.text)
        if (current.color != next.color) bar.color = BarColor.valueOf(next.color.name)
        if (current.style != next.style) bar.style = BarStyle.valueOf(next.style.name)
        if (current.progress != next.progress) bar.progress = next.progress / 100
        if (current.darkenSky != next.darkenSky) flag(BarFlag.DARKEN_SKY, next.darkenSky)
        if (current.playMusic != next.playMusic) flag(BarFlag.PLAY_BOSS_MUSIC, next.playMusic)
        if (current.fog != next.fog) flag(BarFlag.CREATE_FOG, next.fog)
        current = next
    }

    // Early CraftBossBar stores flags in a Set. Its setters bypass the notifying server
    // methods and, until 1.12, even reverse add/remove. Use the notifying setters directly.
    private val legacyHandle by lazy {
        val type = bar.javaClass
        if (type.simpleName == "CraftBossBar" && type.declaredFields.any { it.name == "flags" && it.type == Set::class.java }) {
            type.getDeclaredField("handle").apply { isAccessible = true }.get(bar)
        } else {
            null
        }
    }

    private fun flag(flag: BarFlag, enabled: Boolean) {
        legacyHandle?.let { handle ->
            val setter = when (flag) {
                BarFlag.DARKEN_SKY -> "setDarkenSky"
                BarFlag.PLAY_BOSS_MUSIC -> "setPlayMusic"
                BarFlag.CREATE_FOG -> "setCreateFog"
            }
            handle.javaClass.getMethod(setter, Boolean::class.java).invoke(handle, enabled)
            return
        }
        if (enabled) bar.addFlag(flag) else bar.removeFlag(flag)
    }

    override fun close() = mainThread {
        if (isClosed) return@mainThread
        isClosed = true
        bar.removePlayer(player)
        onClose(this)
    }
}

private fun BossBarDisplay.flags() = buildList {
    if (darkenSky) add(BarFlag.DARKEN_SKY)
    if (playMusic) add(BarFlag.PLAY_BOSS_MUSIC)
    if (fog) add(BarFlag.CREATE_FOG)
}.toTypedArray()
