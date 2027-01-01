package dev.tarkan.titlemanager.bukkit.api

import dev.tarkan.titlemanager.bukkit.api.internal.api
import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.engine.placeholder.Request
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarDefinition
import dev.tarkan.titlemanager.minecraft.platform.Support
import org.bukkit.entity.Player

/** One foreground Sidebar per connection across installed plugins. Use on the server thread. */
class Sidebars internal constructor(private val manager: TitleManager) {
    /** Legacy lines start at the bottom, with visible scores. At most 15 lines may be supplied. */
    fun show(player: Player, title: String, lines: List<String>): TitleManagerSession = manager.track(player, manager.api.setSidebar(player, title, lines))

    /** Use the installed Sidebar format and refresh interval. Rows start at the top and hide scores by default. */
    fun show(player: Player, sidebar: Sidebar): TitleManagerSession = manager.track(player, manager.api.setSidebar(player, sidebar))

    fun show(player: Player, definition: SidebarDefinition): SidebarSession = show(player, definition, Placeholders())

    /** Read supplied providers synchronously. Notify the returned session when an input changes. */
    fun show(player: Player, definition: SidebarDefinition, inputs: Placeholders<Player>): SidebarSession = manager.track(player, manager.api.setSidebar(player, definition, inputs))
}

interface SidebarSession : TitleManagerSession {
    /** Route and formatting diagnostics for the last applied Definition. */
    val support: Support

    /** Replace the layout within this session. A stale handle has no effect. */
    fun update(definition: SidebarDefinition)

    /** Refresh one subscribed provider request for this connection. */
    fun changed(request: Request)
}
