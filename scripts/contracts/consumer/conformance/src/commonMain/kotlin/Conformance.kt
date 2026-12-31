@file:OptIn(dev.tarkan.titlemanager.ExperimentalTitleManagerApi::class)

import dev.tarkan.titlemanager.minecraft.hud.title.ActiveTitle
import dev.tarkan.titlemanager.minecraft.platform.Capabilities
import dev.tarkan.titlemanager.minecraft.platform.MinecraftPlatform
import dev.tarkan.titlemanager.minecraft.platform.PlayerConnection
import dev.tarkan.titlemanager.minecraft.platform.Support
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel
import dev.tarkan.titlemanager.minecraft.platform.TitleDelivery
import dev.tarkan.titlemanager.testing.platform.TitleView
import dev.tarkan.titlemanager.testing.platform.verifyMissingSidebar
import dev.tarkan.titlemanager.testing.platform.verifyRejectedTitles
import dev.tarkan.titlemanager.testing.platform.verifyTitles

class MemoryTitles : TitleDelivery {
    private val active = mutableMapOf<PlayerConnection, ActiveTitle>()

    override fun show(player: PlayerConnection, title: ActiveTitle) {
        active[player] = title
    }

    override fun clear(player: PlayerConnection) {
        active.remove(player)
    }

    fun visible(player: PlayerConnection, tick: Long) = active[player]?.at(tick)?.let {
        TitleView(it.text.plainText(), it.subtitle?.plainText())
    }
}

fun main() {
    val player = PlayerConnection("Alice", "first")
    val titles = MemoryTitles()
    val platform = MinecraftPlatform.builder()
        .provide(Capabilities.titles, titles) {
            when (it?.connectionId) {
                "pending" -> Support(SupportLevel.UNKNOWN, "Client not identified")
                "closed" -> Support(SupportLevel.UNAVAILABLE, "Disconnected")
                else -> Support(SupportLevel.FULL, "Native Titles")
            }
        }
        .build()
    verifyTitles(platform, player, "Native Titles", titles::visible)
    verifyMissingSidebar(platform, player)
    verifyRejectedTitles(platform, PlayerConnection("Bob", "pending"), SupportLevel.UNKNOWN, "Client not identified", titles::visible)
    verifyRejectedTitles(platform, PlayerConnection("Alice", "closed"), SupportLevel.UNAVAILABLE, "Disconnected", titles::visible)
    checkRoutes(titles)
    checkQueue()
}
