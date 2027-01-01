package dev.tarkan.titlemanager.bukkit.api

import dev.tarkan.titlemanager.bukkit.api.internal.api
import dev.tarkan.titlemanager.time.CountdownTiming
import dev.tarkan.titlemanager.time.DisconnectPolicy
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.bukkit.entity.Player
import java.util.UUID

/** Owner-scoped, initially idle Countdowns. Creating the same name and audience again closes the old handle. */
class Countdowns internal constructor(private val manager: TitleManager) {
    /** One timeline for every viewer, including players who join after it starts. */
    fun serverWide(id: String, duration: TitleManagerDuration): TitleManagerCountdown = manager.api.createCountdown(manager.owner, id, duration, null)

    /** An absolute Countdown follows Unix milliseconds even if the wall clock changes. */
    fun serverWide(id: String, timing: CountdownTiming): TitleManagerCountdown = manager.api.createCountdown(manager.owner, id, timing, null, DisconnectPolicy.CONTINUE)

    /** Address a player by UUID even while offline. The Countdown continues across disconnects. */
    fun personal(playerUniqueId: UUID, id: String, duration: TitleManagerDuration): TitleManagerCountdown = manager.api.createCountdown(manager.owner, id, duration, playerUniqueId)

    /** Use a UUID for a personal timeline independent of the current connection. Absolute deadlines cannot pause. */
    fun personal(playerUniqueId: UUID, id: String, timing: CountdownTiming, onDisconnect: DisconnectPolicy): TitleManagerCountdown = manager.api.createCountdown(manager.owner, id, timing, playerUniqueId, onDisconnect)

    fun personal(player: Player, id: String, duration: TitleManagerDuration, onDisconnect: DisconnectPolicy): TitleManagerCountdown = personal(player, id, CountdownTiming.Relative(duration), onDisconnect)

    /** The timeline belongs to the player UUID across connections. Absolute deadlines cannot pause. */
    fun personal(player: Player, id: String, timing: CountdownTiming, onDisconnect: DisconnectPolicy): TitleManagerCountdown {
        val api = manager.api
        require(manager.owner.server.getPlayer(player.uniqueId) === player) { "Expected a current player connection" }
        return api.createCountdown(manager.owner, id, timing, player.uniqueId, onDisconnect)
    }
}
