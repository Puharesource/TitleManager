package consumer

import dev.tarkan.titlemanager.bukkit.api.TitleManager
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.bukkit.entity.Player

fun checkActionbars(manager: TitleManager, player: Player) {
    val bars = manager.actionbars
    val pause = bars.suspendFor(player)
    val warning = bars.send(player, "Combat", TitleManagerDuration.seconds(5))
    warning.text = "Danger"
    check(warning.text == "Danger")
    pause.close()
    bars.showPersistent(player, "Guard").close()
    check(warning.isClosed)
}
