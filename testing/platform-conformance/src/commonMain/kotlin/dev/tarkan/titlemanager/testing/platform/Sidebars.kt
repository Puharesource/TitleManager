package dev.tarkan.titlemanager.testing.platform

import dev.tarkan.titlemanager.ExperimentalTitleManagerApi
import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarDefinition
import dev.tarkan.titlemanager.minecraft.hud.sidebar.Sidebars
import dev.tarkan.titlemanager.minecraft.platform.MinecraftPlatform
import dev.tarkan.titlemanager.minecraft.platform.PlayerConnection
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel

/** The single visible row and its right-hand score or custom value. */
@ExperimentalTitleManagerApi
data class SidebarView(val text: String, val value: String?)

@ExperimentalTitleManagerApi
fun interface SidebarObserver {
    /** Read the delivered row, or null if the Sidebar was removed. */
    fun read(player: PlayerConnection): SidebarView?
}

/** Check explicit rejection without providing a Sidebar adapter or observer. */
@ExperimentalTitleManagerApi
fun verifyMissingSidebar(platform: MinecraftPlatform, player: PlayerConnection) {
    val capability = Sidebars.delivery
    val result = Sidebars(platform).clear(player)
    result.verify("Unclaimed Sidebar for $player", SupportLevel.UNAVAILABLE, capability.name)
    platform.support(capability, player).verify("Sidebar for $player", SupportLevel.UNAVAILABLE, capability.name)
}

/** Verify support, the chosen delivery mechanism and the custom value or its inline fallback. */
@ExperimentalTitleManagerApi
fun verifySidebar(
    platform: MinecraftPlatform,
    player: PlayerConnection,
    route: String,
    customValues: SupportLevel,
    observer: SidebarObserver,
) {
    val service = Sidebars(platform)
    val board = SidebarDefinition.builder().row("Coins", "25").build()
    val result = service.show(player, board, 0, Placeholders<PlayerConnection>().evaluate(player))
    platform.support(Sidebars.delivery, player).verify("Sidebar for $player", SupportLevel.FULL, route)
    val values = platform.support(Sidebars.customValues, player)
    expect("Custom Sidebar values for $player", customValues, values.level)
    val expected = if (customValues == SupportLevel.FULL) {
        result.verify("Custom Sidebar for $player", SupportLevel.FULL, route)
        SidebarView("Coins", "25")
    } else {
        result.verify("Sidebar fallback for $player", SupportLevel.DEGRADED, route)
        result.verify("Sidebar fallback cause for $player", SupportLevel.DEGRADED, values.reason)
        SidebarView("Coins 25", "0")
    }
    expect("Sidebar for $player", expected, observer.read(player))
    service.clear(player).verify("Clear Sidebar for $player", SupportLevel.FULL, route)
    expect("Cleared Sidebar for $player", null, observer.read(player))
}
