package dev.tarkan.titlemanager.bukkit.api

import dev.tarkan.titlemanager.bukkit.api.internal.api
import dev.tarkan.titlemanager.time.TitleManagerDuration
import dev.tarkan.titlemanager.time.toTitleManagerDuration
import org.bukkit.entity.Player
import kotlin.time.Duration

/** One foreground per connection across the installed runtime. Use on the server thread. */
class Actionbars internal constructor(private val manager: TitleManager) {
    /** Send once, allowing Minecraft to fade the final frame naturally. */
    fun send(player: Player, message: String): TitleManagerSession = manager.track(player, manager.api.sendActionbar(player, message))

    /** Replace the foreground until a positive tick or elapsed duration expires. Edits keep that deadline. */
    fun send(player: Player, message: String, duration: TitleManagerDuration): ActionbarSession = manager.track(player, manager.api.sendActionbar(player, message, duration))

    /** Use a positive, finite elapsed duration in whole milliseconds. */
    fun send(player: Player, message: String, duration: Duration): ActionbarSession = send(player, message, duration.toTitleManagerDuration())

    /** Keep refreshing this foreground until replaced, closed or its owner is disabled. */
    fun showPersistent(player: Player, message: String): ActionbarSession = manager.track(player, manager.api.showPersistentActionbar(player, message))

    /** Show a named message from actionbar.yml. Unknown names fail before replacing the foreground. */
    fun show(player: Player, id: String): ActionbarSession = manager.track(player, manager.api.showActionbar(player, id))

    /** Pause all Actionbar writes for this connection. Deadlines advance until every suspension is released. */
    fun suspendFor(player: Player): ActionbarSuspension = manager.api.suspendActionbar(manager.owner, player)
}
