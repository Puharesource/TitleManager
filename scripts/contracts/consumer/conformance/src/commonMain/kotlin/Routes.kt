@file:OptIn(dev.tarkan.titlemanager.ExperimentalTitleManagerApi::class)

import dev.tarkan.titlemanager.minecraft.hud.sidebar.CustomSidebarValues
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarDelivery
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarState
import dev.tarkan.titlemanager.minecraft.hud.sidebar.Sidebars
import dev.tarkan.titlemanager.minecraft.platform.Capabilities
import dev.tarkan.titlemanager.minecraft.platform.MinecraftPlatform
import dev.tarkan.titlemanager.minecraft.platform.PlayerConnection
import dev.tarkan.titlemanager.minecraft.platform.Support
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel
import dev.tarkan.titlemanager.testing.platform.SidebarView
import dev.tarkan.titlemanager.testing.platform.verifySidebar
import dev.tarkan.titlemanager.testing.platform.verifyTitles

private class Scoreboards : SidebarDelivery {
    private val boards = mutableMapOf<PlayerConnection, SidebarState>()

    override fun show(player: PlayerConnection, state: SidebarState) {
        boards[player] = state
    }

    override fun clear(player: PlayerConnection) {
        boards.remove(player)
    }

    fun visible(player: PlayerConnection) = boards[player]?.rows?.single()?.let {
        SidebarView(it.text.plainText(), it.value?.plainText())
    }
}

fun checkRoutes(titles: MemoryTitles) {
    val boards = Scoreboards()
    val modern = PlayerConnection("Alice", "modern")
    val basic = PlayerConnection("Bob", "basic")
    val platform = MinecraftPlatform.builder()
        .provide(Capabilities.titles, titles) { Support(SupportLevel.FULL, "Native Titles") }
        .provide(Sidebars.delivery, boards) { Support(SupportLevel.FULL, "Scoreboard packets") }
        .provide(Sidebars.customValues, CustomSidebarValues) {
            if (it == basic) Support(SupportLevel.DEGRADED, "Numeric scores") else Support(SupportLevel.FULL, "Fixed score")
        }
        .build()
    verifyTitles(platform, modern, "Native Titles", titles::visible)
    verifySidebar(platform, modern, "Scoreboard packets", SupportLevel.FULL, boards::visible)
    verifySidebar(platform, basic, "Scoreboard packets", SupportLevel.DEGRADED, boards::visible)
}
