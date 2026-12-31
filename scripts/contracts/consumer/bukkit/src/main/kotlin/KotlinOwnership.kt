package consumer

import dev.tarkan.titlemanager.bukkit.api.BossBarSession
import dev.tarkan.titlemanager.bukkit.api.HudText
import dev.tarkan.titlemanager.bukkit.api.TitleManager
import dev.tarkan.titlemanager.bukkit.api.TitleManagerSession
import dev.tarkan.titlemanager.bukkit.api.bossBarDisplay
import dev.tarkan.titlemanager.bukkit.api.sidebar
import dev.tarkan.titlemanager.time.CountdownTiming
import dev.tarkan.titlemanager.time.DisconnectPolicy
import dev.tarkan.titlemanager.time.Timing
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.bukkit.plugin.Plugin
import org.mockbukkit.mockbukkit.entity.PlayerMock
import kotlin.time.Duration.Companion.seconds

fun checkReplacement(
    player: PlayerMock,
    guide: Plugin,
    arena: TitleManager,
    previous: List<TitleManagerSession>,
    guideBar: BossBarSession,
) {
    val greeting = arena.titles.show(player, "Welcome", "Arena")
    val current = listOf(
        arena.titles.show(player, HudText.parse("Ready"), Timing.createStatic(2000u)),
        arena.playerLists.show(player, "Players", "Arena"),
        arena.actionbars.send(player, "Fight", 5.seconds),
        arena.sidebars.show(
            player,
            sidebar {
                title("Arena")
                row("First")
                row("Last")
            },
        ),
        arena.bossBars.show(player, bossBarDisplay("Arena", progress = 50.0)),
    )
    check(greeting.isClosed && previous.all { it.isClosed })
    previous.forEach { it.close() }
    check(!guideBar.isClosed)
    player.server.pluginManager.disablePlugin(guide)
    check(guideBar.isClosed && current.none { it.isClosed })
    check(player.disconnect() && current.all { it.isClosed })
    val duration = TitleManagerDuration.seconds(1)
    val old = arena.countdowns.personal(player.uniqueId, "offline", duration)
    arena.countdowns.personal(player.uniqueId, "offline", CountdownTiming.Relative(duration), DisconnectPolicy.CONTINUE).use {
        check(old.isClosed && it.playerUniqueId == player.uniqueId)
    }
}
