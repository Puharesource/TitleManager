package dev.tarkan.titlemanager.bukkit.integration

import dev.tarkan.titlemanager.bukkit.diagnostics.DiagnosticsStatus
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.HandlerList
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.plugin.messaging.PluginMessageListener
import org.bukkit.scheduler.BukkitTask
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.TreeMap
import java.util.TreeSet

class BungeeCordService(private val plugin: TitleManagerPlugin) : Listener {
    private companion object {
        private const val CHANNEL = "BungeeCord"
        private const val GET_SERVER = "GetServer"
        private const val GET_SERVERS = "GetServers"
        private const val PLAYER_COUNT = "PlayerCount"
        private const val POLL_TICKS = 200L
    }

    @Volatile
    private var connection: Connection? = null
    private var task: BukkitTask? = null

    val currentServer get() = connection?.name
    val onlinePlayers get() = connection?.total
    fun playerCount(serverNames: String) = connection?.playerCount(serverNames)
    fun diagnostics() = connection?.diagnostics() ?: DiagnosticsStatus("BungeeCord", "idle", "no online player")

    fun start() {
        plugin.server.messenger.registerOutgoingPluginChannel(plugin, CHANNEL)
        plugin.server.pluginManager.registerEvents(this, plugin)
        plugin.server.onlinePlayers.firstOrNull()?.let(::connect)
    }

    @EventHandler
    fun join(event: PlayerJoinEvent) {
        if (connection == null) connect(event.player)
    }

    @EventHandler
    fun quit(event: PlayerQuitEvent) {
        if (connection?.player !== event.player) return
        disconnect()
        plugin.server.onlinePlayers.firstOrNull { it !== event.player }?.let(::connect)
    }

    private fun connect(player: Player) {
        val next = Connection(player)
        connection = next
        plugin.server.messenger.registerIncomingPluginChannel(plugin, CHANNEL, next)
        task = plugin.server.scheduler.runTaskTimer(plugin, Runnable { connection?.poll() }, POLL_TICKS, POLL_TICKS)
        next.poll()
    }

    private fun disconnect() {
        val previous = connection ?: return
        connection = null
        task?.cancel()
        task = null
        plugin.server.messenger.unregisterIncomingPluginChannel(plugin, CHANNEL, previous)
    }

    fun close() {
        disconnect()
        HandlerList.unregisterAll(this)
        plugin.server.messenger.unregisterOutgoingPluginChannel(plugin, CHANNEL)
    }

    // One player carries all requests. A reconnect or a new activation owns a fresh listener and cache.
    private inner class Connection(val player: Player) : PluginMessageListener {
        private val counts = TreeMap<String, Int>(String.CASE_INSENSITIVE_ORDER)
        private val pending = TreeSet<String>(String.CASE_INSENSITIVE_ORDER)
        private var awaitingName = false
        private var awaitingList = false
        private var stale = false

        @Volatile
        var name: String? = null

        @Volatile
        var total: Long? = null

        @Synchronized
        fun playerCount(serverNames: String): Long? {
            var count: Long? = null
            for (item in serverNames.split(',')) {
                val server = item.trim()
                if (server.isNotEmpty()) count = (count ?: 0L) + (counts[server] ?: return null)
            }
            return count
        }

        fun diagnostics(): DiagnosticsStatus = when {
            total != null && name != null -> DiagnosticsStatus("BungeeCord", "active", "online=$total")
            stale -> DiagnosticsStatus("BungeeCord", "stale", "proxy refresh missed")
            name != null || !awaitingList -> DiagnosticsStatus("BungeeCord", "partial", "online=${total ?: "unknown"}")
            else -> DiagnosticsStatus("BungeeCord", "waiting", "no proxy reply")
        }

        @Synchronized
        fun poll() {
            // Keep confirmed values during a refresh. Expire each unanswered part at the next poll.
            if (awaitingName && name != null) {
                name = null
                stale = true
            }
            if (awaitingList || pending.isNotEmpty()) {
                if (counts.isNotEmpty()) stale = true
                if (awaitingList) counts.clear() else pending.forEach(counts::remove)
                pending.clear()
                total = null
            }
            awaitingName = true
            awaitingList = true
            send(GET_SERVERS)
            send(GET_SERVER)
        }

        private fun send(vararg args: String) {
            val bytes = ByteArrayOutputStream()
            DataOutputStream(bytes).use { output -> args.forEach(output::writeUTF) }
            player.sendPluginMessage(plugin, CHANNEL, bytes.toByteArray())
        }

        @Synchronized
        override fun onPluginMessageReceived(channel: String, player: Player, message: ByteArray) {
            if (connection !== this || player !== this.player || channel != CHANNEL) return
            DataInputStream(ByteArrayInputStream(message)).use { input ->
                when (input.readUTF()) {
                    GET_SERVERS -> if (awaitingList) onGetServers(input.readUTF())

                    GET_SERVER -> if (awaitingName) {
                        name = input.readUTF().takeIf { it.isNotBlank() }
                        awaitingName = false
                    }

                    PLAYER_COUNT -> if (!recordCount(input.readUTF(), input.readInt())) return
                }
            }
            if (total != null && name != null) stale = false
        }

        private fun recordCount(server: String, count: Int): Boolean {
            if (count < 0 || !pending.remove(server)) return false
            counts[server] = count
            if (pending.isEmpty()) total = counts.values.sumOf { it.toLong() }
            return true
        }

        private fun onGetServers(serverNames: String) {
            awaitingList = false
            for (entry in serverNames.split(',')) {
                val server = entry.trim()
                if (server.isNotEmpty() && !server.equals("ALL", ignoreCase = true)) pending.add(server)
            }
            if (counts.keys.retainAll(pending) || counts.size != pending.size) total = null
            // A synchronous proxy can reply while sending, consuming entries in pending.
            pending.toList().forEach { send(PLAYER_COUNT, it) }
        }
    }
}
