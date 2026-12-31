package dev.tarkan.titlemanager.bukkit.titles

import dev.tarkan.titlemanager.ExperimentalTitleManagerApi
import dev.tarkan.titlemanager.minecraft.hud.title.ActiveTitle
import dev.tarkan.titlemanager.minecraft.hud.title.Title
import dev.tarkan.titlemanager.minecraft.platform.Capabilities
import dev.tarkan.titlemanager.minecraft.platform.MinecraftPlatform
import dev.tarkan.titlemanager.minecraft.platform.PlayerConnection
import dev.tarkan.titlemanager.minecraft.platform.Support
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel
import dev.tarkan.titlemanager.minecraft.platform.TitleDelivery
import org.bukkit.entity.Player
import java.util.UUID

/** Implement only Title transport. Calls run synchronously on the connection owner. */
@ExperimentalTitleManagerApi
interface BukkitTitleRoute {
    fun support(player: Player): Support
    fun show(player: Player, title: ActiveTitle)
    fun clear(player: Player)
}

/** Bind once per connection. Call on the player's execution owner and close on disconnect. */
@ExperimentalTitleManagerApi
class BukkitTitles(player: Player, route: BukkitTitleRoute) : AutoCloseable {
    /** The timed Bukkit API. Use a specialized route for old servers or component-only styles. */
    constructor(player: Player) : this(player, NativeTitles(player.server.bukkitVersion))

    private var recipient: Player? = player
    private var writer: BukkitTitleRoute? = route
    val connection = PlayerConnection(player.uniqueId.toString(), UUID.randomUUID().toString())

    private val delivery = object : TitleDelivery {
        override fun show(player: PlayerConnection, title: ActiveTitle) {
            require(player == connection) { "Wrong Bukkit connection" }
            checkNotNull(writer).show(checkNotNull(recipient), title)
        }

        override fun clear(player: PlayerConnection) {
            require(player == connection) { "Wrong Bukkit connection" }
            checkNotNull(writer).clear(checkNotNull(recipient))
        }
    }

    val platform = MinecraftPlatform.builder()
        .provide(Capabilities.titles, delivery, ::probe)
        .build()

    private fun probe(current: PlayerConnection?): Support {
        val player = recipient
        if ((current != null && current != connection) || player == null || !player.isOnline || player.server.getPlayer(player.uniqueId) !== player) {
            return Support(SupportLevel.UNAVAILABLE, "Stale Bukkit player connection")
        }
        return checkNotNull(writer).support(player)
    }

    fun show(title: Title, tick: Long): Support = platform.titles.show(connection, title, tick)
    fun clear(): Support = platform.titles.clear(connection)

    /** Invalidate pending calls and release the native player without touching the HUD. */
    override fun close() {
        recipient = null
        writer = null
    }
}
