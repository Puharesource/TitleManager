package dev.tarkan.titlemanager.bukkit.api

import dev.tarkan.titlemanager.minecraft.platform.DisplayOwner
import org.bukkit.entity.Player
import java.util.EnumMap
import java.util.IdentityHashMap

/** Per-connection resources shared across all installed integrations. */
internal class SessionSlots {
    private class Entry {
        lateinit var cleanup: AutoCloseable
    }

    private val connections = IdentityHashMap<Player, EnumMap<TitleManagerSessionType, Entry>>()

    fun <T : TitleManagerSession> track(owner: DisplayOwner, player: Player, session: T): T {
        val slots = connections.getOrPut(player) { EnumMap(TitleManagerSessionType::class.java) }
        val entry = Entry()
        entry.cleanup = owner.own {
            if (slots.remove(session.type, entry) && slots.isEmpty()) connections.remove(player)
            session.close()
        }
        // Delivery already claimed the slot. The previous session's ID makes its close harmless.
        slots.put(session.type, entry)?.cleanup?.close()
        return session
    }

    // Native bars have independent lifetimes, even for the same owner and connection.
    private val bars = IdentityHashMap<Player, MutableSet<Bar>>()

    private class Bar(session: BossBarSession) : BossBarSession {
        override val type = session.type
        override val playerUniqueId = session.playerUniqueId
        var native: BossBarSession? = session
        var cleanup: AutoCloseable? = null
        override val isClosed get() = native?.isClosed != false
        override fun update(display: BossBarDisplay) {
            native?.update(display)
        }
        override fun close() {
            cleanup?.close()
        }
    }

    fun trackBar(owner: DisplayOwner, player: Player, session: BossBarSession): BossBarSession {
        val active = bars.getOrPut(player) { mutableSetOf() }
        val bar = Bar(session)
        active.add(bar)
        bar.cleanup = owner.own {
            if (active.remove(bar) && active.isEmpty()) bars.remove(player)
            // A retained handle must release the native bar, its connection and the owner.
            bar.cleanup = null
            bar.native = null
            session.close()
        }
        return bar
    }

    fun disconnect(player: Player) {
        bars.remove(player)?.toList()?.forEach { it.close() }
        connections.remove(player)?.values?.toList()?.forEach { it.cleanup.close() }
    }
}
