package dev.tarkan.titlemanager.bukkit.plugin

import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import java.math.RoundingMode

internal val playerPlaceholders = listOf(
    healthValue("health") { points },
    healthValue("max-health") { maximum },
    healthValue("health-percentage") {
        if (maximum > 0) (points * 100 / maximum).coerceIn(0.0, 100.0) else 0.0
    },
    healthValue("hearts") { points / 2 },
    healthValue("max-hearts") { maximum / 2 },
    healthValue("absorption") { absorption }
)

// Displays refreshing in the same tick share readings without polling unreferenced properties.
internal class HealthSnapshot(val tick: Int, context: PlayerContext) {
    val points by lazy { context.player.health }
    @Suppress("DEPRECATION") // getMaxHealth() includes modifiers and predates Bukkit's attribute API.
    val maximum by lazy { context.player.maxHealth }
    val absorption by lazy { context.plugin.absorption.read(context.player) }
}

private fun healthValue(id: String, read: HealthSnapshot.() -> Double?) =
    PlayerVariable(id, shorthand = Shorthand.PRECISION) { _, context ->
        val value = context.healthSnapshot().read() ?: return@PlayerVariable PlaceholderValue("unavailable", available = false)
        val number = value.toBigDecimal()
        PlaceholderValue(number.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(), number)
    }
