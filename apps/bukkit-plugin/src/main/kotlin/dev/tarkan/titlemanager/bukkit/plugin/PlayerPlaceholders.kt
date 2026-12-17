package dev.tarkan.titlemanager.bukkit.plugin

import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

internal val playerPlaceholders = listOf(
    healthValue("health") { points },
    healthValue("max-health") { maximum },
    healthValue("health-percentage") {
        if (maximum.signum() <= 0) BigDecimal.ZERO
        else points.coerceIn(BigDecimal.ZERO, maximum).movePointRight(2).divide(maximum, MathContext.DECIMAL128)
    },
    healthValue("hearts") { points.divide(BigDecimal.TWO) },
    healthValue("max-hearts") { maximum.divide(BigDecimal.TWO) },
    healthValue("absorption") { absorption }
)

// Displays refreshing in the same tick share readings without polling unreferenced properties.
internal class HealthSnapshot(val tick: Int, context: PlayerContext) {
    val points by lazy { context.player.health.toBigDecimal() }
    @Suppress("DEPRECATION") // getMaxHealth() includes modifiers and predates Bukkit's attribute API.
    val maximum by lazy { context.player.maxHealth.takeIf(Double::isFinite)?.toBigDecimal() ?: BigDecimal.ZERO }
    val absorption by lazy { context.plugin.absorption.read(context.player)?.toBigDecimal() }
}

private fun healthValue(id: String, read: HealthSnapshot.() -> BigDecimal?) =
    PlayerVariable(id, shorthand = Shorthand.PRECISION) { _, context ->
        val number = context.healthSnapshot().read() ?: return@PlayerVariable PlaceholderValue("unavailable", available = false)
        PlaceholderValue(number.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(), number)
    }
