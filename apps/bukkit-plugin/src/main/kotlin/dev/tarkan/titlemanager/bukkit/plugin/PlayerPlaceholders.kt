package dev.tarkan.titlemanager.bukkit.plugin

import java.math.RoundingMode

internal val playerPlaceholders = listOf(
    PlayerVariable("health", shorthand = Shorthand.PRECISION) { _, context ->
        val points = context.player.health.toBigDecimal()
        PlaceholderValue(points.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(), points)
    }
)
