package dev.tarkan.titlemanager.bukkit.api

import dev.tarkan.titlemanager.minecraft.platform.DisplayOwner
import org.bukkit.entity.Player
import java.util.EnumMap
import java.util.IdentityHashMap

/** One cleanup per connection and single-slot display across all installed integrations. */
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

    fun disconnect(player: Player) {
        connections.remove(player)?.values?.toList()?.forEach { it.cleanup.close() }
    }
}
