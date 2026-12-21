package consumer

import dev.tarkan.titlemanager.bukkit.api.TitleManager
import dev.tarkan.titlemanager.bukkit.api.TitleManagerSessionType
import org.bukkit.entity.Player

fun checkPlayerLists(manager: TitleManager, player: Player) {
    val session = manager.playerLists.show(player, header = "Arena", footer = "%{online}")
    check(session.type == TitleManagerSessionType.PLAYER_LIST)
    check(session.playerUniqueId == player.uniqueId)
    session.close()
    check(session.isClosed)
}
