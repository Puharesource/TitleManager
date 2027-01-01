package dev.tarkan.titlemanager.bukkit.api

import dev.tarkan.titlemanager.bukkit.api.internal.api
import org.bukkit.entity.Player

/** One header and footer per connection across installed plugins. Use on the server thread. */
class PlayerLists internal constructor(private val manager: TitleManager) {
    /**
     * Replace the pair using legacy text, placeholders and animations. An empty field clears that line.
     * Author requests in the template or a configured alias. A token in a nickname or provider result
     * displays literally, even if an earlier release expanded it as a second PlaceholderAPI request.
     */
    fun show(player: Player, header: String, footer: String): TitleManagerSession = manager.track(player, manager.api.setPlayerListHeaderAndFooter(player, header, footer))
}
