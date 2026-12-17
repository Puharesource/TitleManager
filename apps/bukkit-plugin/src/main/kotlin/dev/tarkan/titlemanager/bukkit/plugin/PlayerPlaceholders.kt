package dev.tarkan.titlemanager.bukkit.plugin

import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import org.bukkit.Location
import org.bukkit.World.Environment
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.roundToInt

internal val externalPlaceholder = PlayerVariable("papi") { data, context ->
    val token = "%$data%"
    context.playerSnapshot().external(token) { context.expandExternal(token) }
}

internal val playerPlaceholders = listOf(
    externalPlaceholder,
    playerNumber("health") { health },
    playerNumber("max-health") { maximumHealth },
    playerNumber("health-percentage") { percentage(health, maximumHealth) },
    playerNumber("hearts") { health.divide(BigDecimal.TWO) },
    playerNumber("max-hearts") { maximumHealth.divide(BigDecimal.TWO) },
    playerNumber("absorption") { absorption },
    playerNumber("level") { level.toBigDecimal() },
    playerNumber("xp") { xpEarned.toBigDecimal() },
    playerNumber("xp-required") { xpRequired.toBigDecimal() },
    playerNumber("xp-remaining") { (xpRequired - xpEarned).toBigDecimal() },
    playerNumber("xp-percentage") { xpProgress.toBigDecimal().movePointRight(2) },
    playerNumber("total-xp") { totalXp.toBigDecimal() },
    playerNumber("food") { food },
    playerNumber("food-percentage") { percentage(food, 20.toBigDecimal()) },
    playerNumber("saturation") { saturation },
    playerNumber("exhaustion") { exhaustion },
    playerNumber("air") { air },
    playerNumber("max-air") { maximumAir },
    playerNumber("air-percentage") { percentage(air, maximumAir) },
    playerNumber("air-seconds") { air.divide(20.toBigDecimal()) },
    playerText("gamemode") { gameMode },
    PlayerVariable("uuid", shorthand = Shorthand.CASE) { _, context -> PlaceholderValue(context.uuid) },
    playerText("locale") { locale },
    playerText("is-flying") { flying },
    playerText("is-sneaking") { sneaking },
    playerText("is-sprinting") { sprinting },
    playerText("is-swimming") { swimming },
    playerText("is-op") { operator },
    coordinate("x") { location.x },
    coordinate("y") { location.y },
    coordinate("z") { location.z },
    playerText("coordinates") { with(location) { "$blockX, $blockY, $blockZ" } },
    playerNumber("yaw") { location.yaw.toBigDecimal() },
    playerNumber("pitch") { location.pitch.toBigDecimal() },
    playerText("direction") { directions[((location.yaw % 360.0) / 45.0).roundToInt().mod(8)] },
    playerText("biome") { biome },
    playerText("dimension") { dimension }
)

// Minecraft yaw increases clockwise from south.
private val directions = listOf("South", "Southwest", "West", "Northwest", "North", "Northeast", "East", "Southeast")

// Displays refreshing in the same tick share readings without polling unreferenced properties.
internal class PlayerSnapshot(val tick: Int, context: PlayerContext) {
    private var balance: PlaceholderValue? = null

    @Synchronized
    fun balance(resolve: () -> PlaceholderValue): PlaceholderValue =
        balance ?: resolve().also { balance = it }

    private val externalValues by lazy { mutableMapOf<String, PlaceholderValue>() }

    @Synchronized
    fun external(token: String, resolve: () -> String): PlaceholderValue = externalValues.getOrPut(token) {
        val display = resolve()
        PlaceholderValue(display, available = display != token)
    }

    val location by lazy { context.player.location }
    val biome by lazy { context.plugin.playerState.biome(location) }
    val dimension by lazy {
        when (location.world?.environment) {
            Environment.NORMAL -> "Overworld"
            Environment.NETHER -> "Nether"
            Environment.THE_END -> "The End"
            null -> null
            else -> "Custom"
        }
    }

    val locale by lazy { context.plugin.playerState.locale(context.player) }
    val gameMode by lazy { context.player.gameMode.name.lowercase().replaceFirstChar(Char::titlecase) }
    val flying by lazy { context.player.isFlying.toString() }
    val sneaking by lazy { context.player.isSneaking.toString() }
    val sprinting by lazy { context.player.isSprinting.toString() }
    val swimming by lazy { context.plugin.playerState.swimming(context.player)?.toString() }
    val operator by lazy { context.player.isOp.toString() }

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

    val food by lazy { context.player.foodLevel.toBigDecimal() }
    val saturation by lazy { context.player.saturation.toBigDecimal() }
    val exhaustion by lazy { context.player.exhaustion.toBigDecimal() }
    val air by lazy { context.player.remainingAir.coerceAtLeast(0).toBigDecimal() }
    val maximumAir by lazy { context.player.maximumAir.toBigDecimal() }
}

private fun percentage(value: BigDecimal, maximum: BigDecimal): BigDecimal =
    if (maximum.signum() <= 0) BigDecimal.ZERO
    else value.coerceIn(BigDecimal.ZERO, maximum).movePointRight(2).divide(maximum, MathContext.DECIMAL128)

private fun coordinate(id: String, axis: PlayerSnapshot.() -> Double) =
    PlayerVariable(id, shorthand = Shorthand.PRECISION) { _, context ->
        val position = context.playerSnapshot().axis()
        PlaceholderValue(Location.locToBlock(position).toString(), position.toBigDecimal())
    }

private fun playerText(id: String, read: PlayerSnapshot.() -> String?) =
    PlayerVariable(id, shorthand = Shorthand.CASE) { _, context ->
        val text = context.playerSnapshot().read() ?: return@PlayerVariable PlaceholderValue("unavailable", available = false)
        PlaceholderValue(text)
    }

private fun playerNumber(id: String, read: PlayerSnapshot.() -> BigDecimal?) =
    PlayerVariable(id, shorthand = Shorthand.PRECISION) { _, context ->
        val number = context.playerSnapshot().read() ?: return@PlayerVariable PlaceholderValue("unavailable", available = false)
        PlaceholderValue(number.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(), number)
    }
