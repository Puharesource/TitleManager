package dev.tarkan.titlemanager.bukkit.api

import dev.tarkan.titlemanager.minecraft.hud.title.Title
import dev.tarkan.titlemanager.text.RichText
import dev.tarkan.titlemanager.time.Timing
import org.bukkit.entity.Player

/** Replace both Title lines for one connection. Closing a session cannot clear a later replacement. */
class Titles internal constructor(
    private val deliver: (Player, Title) -> TitleSession,
    private val formatted: (Player, String, String, Timing) -> TitleManagerSession,
    private val literal: (Player, RichText, Timing) -> TitleManagerSession,
) {
    /** Deliver synchronously with exact client timings in ticks. */
    fun show(player: Player, title: Title): TitleSession = deliver(player, title)

    /** Use legacy formatting, placeholders and animations with frame timings in milliseconds. */
    @JvmOverloads
    fun show(player: Player, title: String, subtitle: String, timing: Timing = Timing.default): TitleManagerSession = formatted(player, title, subtitle, timing)

    /** Resolve icons once for the player, keeping text literal and the subtitle empty. */
    @JvmOverloads
    fun show(player: Player, title: RichText, timing: Timing = Timing.default): TitleManagerSession = literal(player, title, timing)
}
