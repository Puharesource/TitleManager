package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.Packet
import net.kyori.adventure.text.Component
import org.bukkit.permissions.PermissionAttachment
import org.bukkit.plugin.Plugin
import org.bukkit.scoreboard.Scoreboard
import org.mockbukkit.mockbukkit.ServerMock
import org.mockbukkit.mockbukkit.entity.PlayerMock
import java.util.UUID

open class SimulatedPlayer(server: ServerMock, name: String, protected val deliver: (Packet) -> Unit) :
    PlayerMock(server, name, UUID.nameUUIDFromBytes("OfflinePlayer:$name".toByteArray())) {
    private var latency = 0
    private var grants: PermissionAttachment? = null

    override fun setScoreboard(board: Scoreboard) {
        if (scoreboard === board) return
        (scoreboard as? DeliveryScoreboard)?.detach(this)
        super.setScoreboard(board)
        (board as? DeliveryScoreboard)?.attach(this) { id, payload ->
            deliver(Packet(server.scheduler.currentTick, name, id, payload))
        }
    }

    override fun getPing() = latency

    internal fun update(plugin: Plugin, displayName: String?, health: Double?, ping: Int?, permissions: Set<String>?) {
        if (displayName != null) displayName(Component.text(displayName))
        if (health != null) {
            require(health in 0.0..20.0) { "Health must be between 0 and 20." }
            this.health = health
        }
        if (ping != null) {
            require(ping >= 0) { "Ping must be non-negative." }
            latency = ping
        }
        if (permissions != null) {
            grants?.remove()
            grants = addAttachment(plugin).apply { permissions.forEach { setPermission(it, true) } }
        }
    }
}
