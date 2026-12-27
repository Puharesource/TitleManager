package dev.tarkan.titlemanager.bukkit.api

import org.bukkit.entity.Player

/** One managed activation. Use this handle on the Bukkit main thread. */
interface BossBarHandle : AutoCloseable {
    /** True until closed, replaced, expired or removed, even while hidden. */
    val isActive: Boolean

    /** Whether this activation currently appears for [player]. */
    fun isVisible(player: Player): Boolean

    /** Exclude this player from just this activation, including after reconnect. */
    fun hide(player: Player)

    /** Override a single property for this activation without changing its deadline. */
    fun setText(text: String)
    fun setColor(color: BossBarColor)

    /** Replace the configured progress source with a percentage from 0 to 100. */
    fun setProgress(percent: Double)

    override fun close()
}
