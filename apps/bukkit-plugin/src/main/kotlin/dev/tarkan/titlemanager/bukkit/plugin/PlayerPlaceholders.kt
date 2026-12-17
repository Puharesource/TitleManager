package dev.tarkan.titlemanager.bukkit.plugin

import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.roundToInt

internal val playerPlaceholders = listOf(
    playerNumber("health") { health },
    playerNumber("max-health") { maximumHealth },
    playerNumber("health-percentage") {
        if (maximumHealth.signum() <= 0) BigDecimal.ZERO
        else health.coerceIn(BigDecimal.ZERO, maximumHealth).movePointRight(2).divide(maximumHealth, MathContext.DECIMAL128)
    },
    playerNumber("hearts") { health.divide(BigDecimal.TWO) },
    playerNumber("max-hearts") { maximumHealth.divide(BigDecimal.TWO) },
    playerNumber("absorption") { absorption },
    playerNumber("level") { level.toBigDecimal() },
    playerNumber("xp") { xpEarned.toBigDecimal() },
    playerNumber("xp-required") { xpRequired.toBigDecimal() },
    playerNumber("xp-remaining") { (xpRequired - xpEarned).toBigDecimal() },
    playerNumber("xp-percentage") { xpProgress.toBigDecimal().movePointRight(2) },
    playerNumber("total-xp") { totalXp.toBigDecimal() }
)

// Displays refreshing in the same tick share readings without polling unreferenced properties.
internal class PlayerSnapshot(val tick: Int, context: PlayerContext) {
    val health by lazy { context.player.health.toBigDecimal() }
    @Suppress("DEPRECATION") // getMaxHealth() includes modifiers and predates Bukkit's attribute API.
    val maximumHealth by lazy { context.player.maxHealth.takeIf(Double::isFinite)?.toBigDecimal() ?: BigDecimal.ZERO }
    val absorption by lazy { context.plugin.absorption.read(context.player)?.toBigDecimal() }

    val totalXp by lazy { context.player.totalExperience }
    val level by lazy { context.player.level }
    val xpRequired by lazy { context.player.expToLevel }
    val xpProgress by lazy { context.player.exp.coerceIn(0f, 1f) }
    // A server fraction such as 31f / 112 can multiply back to just under 31 points.
    val xpEarned by lazy { (xpProgress.toDouble() * xpRequired).roundToInt() }
}

private fun playerNumber(id: String, read: PlayerSnapshot.() -> BigDecimal?) =
    PlayerVariable(id, shorthand = Shorthand.PRECISION) { _, context ->
        val number = context.playerSnapshot().read() ?: return@PlayerVariable PlaceholderValue("unavailable", available = false)
        PlaceholderValue(number.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(), number)
    }
