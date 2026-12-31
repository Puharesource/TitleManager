package dev.tarkan.titlemanager.testing.platform

import dev.tarkan.titlemanager.ExperimentalTitleManagerApi
import dev.tarkan.titlemanager.engine.text.richText
import dev.tarkan.titlemanager.minecraft.hud.title.Title
import dev.tarkan.titlemanager.minecraft.platform.Capabilities
import dev.tarkan.titlemanager.minecraft.platform.MinecraftPlatform
import dev.tarkan.titlemanager.minecraft.platform.PlayerConnection
import dev.tarkan.titlemanager.minecraft.platform.Support
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel

/** Visible client lines, with a missing or empty subtitle normalized to null. */
@ExperimentalTitleManagerApi
data class TitleView(val text: String, val subtitle: String?)

@ExperimentalTitleManagerApi
fun interface TitleObserver {
    /** Advance the host to [tick]. Return null for an expired or cleared Title. */
    fun read(player: PlayerConnection, tick: Long): TitleView?
}

internal fun expect(context: String, expected: Any?, actual: Any?) {
    check(expected == actual) { "$context expected <$expected>, observed <$actual>" }
}

internal fun Support.verify(context: String, level: SupportLevel, route: String) {
    expect("$context ($reason)", level, this.level)
    check(route.isNotBlank() && route in reason) { "$context expected route or reason '$route', observed '$reason'" }
}

/** On a fresh host at tick zero check both lines, replacement, expiry, explicit repetition and clearing. */
@ExperimentalTitleManagerApi
fun verifyTitles(platform: MinecraftPlatform, player: PlayerConnection, route: String, observer: TitleObserver) {
    fun visible(tick: Long, expected: TitleView?) {
        expect("Title for $player at tick $tick", expected, observer.read(player, tick))
    }
    val titles = platform.titles
    val first = Title(richText("Welcome"), richText("Before"), 0, 4, 0)
    val next = Title(richText("Ready"), null, 0, 4, 0)
    platform.support(Capabilities.titles).verify("Platform Titles", SupportLevel.FULL, route)
    platform.support(Capabilities.titles, player).verify("Titles for $player", SupportLevel.FULL, route)
    titles.show(player, first, 0).verify("Show Title for $player", SupportLevel.FULL, route)
    visible(1, TitleView("Welcome", "Before"))
    titles.show(player, next, 1).verify("Replace Title for $player", SupportLevel.FULL, route)
    visible(4, TitleView("Ready", null))
    visible(5, null)
    titles.show(player, next, 5).verify("Repeat Title for $player", SupportLevel.FULL, route)
    visible(6, TitleView("Ready", null))
    titles.clear(player).verify("Clear Title for $player", SupportLevel.FULL, route)
    visible(6, null)
}

/** Request before discovery. An unknown or unavailable recipient must receive neither line. */
@ExperimentalTitleManagerApi
fun verifyRejectedTitles(
    platform: MinecraftPlatform,
    player: PlayerConnection,
    expected: SupportLevel,
    reason: String,
    observer: TitleObserver,
) {
    require(expected == SupportLevel.UNKNOWN || expected == SupportLevel.UNAVAILABLE)
    val context = "Rejected Title for $player"
    platform.titles.show(player, Title(richText("Unreachable")), 0).verify(context, expected, reason)
    expect(context, null, observer.read(player, 1))
    platform.support(Capabilities.titles, player).verify("Titles for $player", expected, reason)
    platform.titles.clear(player).verify("Rejected clear for $player", expected, reason)
}
