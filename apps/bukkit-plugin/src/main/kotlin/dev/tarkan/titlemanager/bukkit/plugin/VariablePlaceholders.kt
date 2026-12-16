package dev.tarkan.titlemanager.bukkit.plugin

import dev.tarkan.titlemanager.api.InlineGradient
import dev.tarkan.titlemanager.api.TitleManagerCoreApi
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationLoadException
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.bukkit.extensions.getFormattedTime
import dev.tarkan.titlemanager.bukkit.integration.BungeeCordService
import dev.tarkan.titlemanager.bukkit.integration.VaultIntegration
import dev.tarkan.titlemanager.bukkit.text.ComponentSerializer
import dev.tarkan.titlemanager.parser.placeholder.variable.VariablePlaceholderRegistry
import dev.tarkan.titlemanager.bukkit.context.ServerTime
import dev.tarkan.titlemanager.bukkit.text.HudFormatting
import java.time.Clock
import kotlin.math.roundToInt
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.koin.core.Koin

/** Registration is also used offline. Player and integration lookups only run during rendering. */
internal fun variablePlaceholders(
    configurationManager: ConfigurationManager,
    serverTime: ServerTime = ServerTime(Clock.systemUTC(), configurationManager.placeholderConfiguration.simpleDateFormat),
    formatting: () -> HudFormatting = { error("Live formatting unavailable offline") },
    isVaultEconomyAvailable: Boolean = false,
    isVaultPermissionGroupsAvailable: Boolean = false,
    services: () -> Koin = { error("Live services unavailable offline") }
): VariablePlaceholderRegistry<PlayerContext> = VariablePlaceholderRegistry.build {
    addWithContextNoData("max-players", "max") {
        it.plugin.server.maxPlayers.toString()
    }
    addWithContext("online-players", "online") { data, context ->
        if (data.isNullOrBlank() || !configurationManager.advancedConfiguration.usingBungeeCord) {
            context.plugin.server.onlinePlayers.size.toString()
        } else {
            services().get<BungeeCordService>().playerCount(data)
        }
    }

    addWithContextNoData("safe-online", "safe-online-players") {
        it.plugin.server.onlinePlayers.count { onlinePlayer -> it.player.canSee(onlinePlayer) }.toString()
    }

    addWithContextNoData("bungeecord-online", "bungeecord-online-players", cacheTime = 5u) {
        services().get<BungeeCordService>().onlinePlayers.toString()
    }

    addWithContextNoData("server", "server-name") {
        services().get<BungeeCordService>().currentServer.orEmpty()
    }

    addWithContextNoData("balance", "money") {
        if (isVaultEconomyAvailable) {
            services().get<VaultIntegration>().balance(it.player)
        } else {
            "no-econ"
        }
    }

    addWithContextNoData("group", "group-name") {
        if (isVaultPermissionGroupsAvailable) {
            services().get<VaultIntegration>().group(it.player)
        } else {
            "no-perms"
        }
    }

    addWithContextNoData("world-online", "world-players") {
        it.player.world.playerCount.toString()
    }

    addWithContextNoData("world", "world-name") {
        it.player.world.name
    }

    addWithContextNoData("world-time") {
        it.player.world.time.toString()
    }

    addWithContextNoData("server-time") {
        serverTime.render()
    }

    addWithContextNoData("24h-world-time") {
        it.player.world.getFormattedTime(true)
    }

    addWithContextNoData("12h-world-time") {
        it.player.world.getFormattedTime(false)
    }

    addWithContextNoData("name", "player", "username") {
        it.player.name
    }

    addWithContextNoData("displayname", "display-name", "nickname", "nick") {
        ComponentSerializer.serialize(it.player.displayName())
    }

    addWithContextNoData("strippeddisplayname", "stripped-displayname", "stripped-nickname", "stripped-nick") {
        PlainTextComponentSerializer.plainText().serialize(it.player.displayName())
    }

    addWithContextNoData("ping") {
        it.player.ping.toString()
    }

    addWithContext("tps", cacheTime = 30u) { data, context ->
        context.plugin.server.tps.formatTps(data)
    }

    addSimple("color", "colour", "c") { data ->
        formatting().formatPlaceholder("color", data) {
            TitleManagerCoreApi.legacyColorCode(data.orEmpty())
        }
    }

    addSimple("gradient") { data ->
        val gradient = InlineGradient(data)
        formatting().formatPlaceholder(
            "gradient", gradient.options, gradient.body.orEmpty(), gradient::format
        )
    }

    configurationManager.placeholderConfiguration.aliases.forEach { (alias, value) ->
        try {
            addSimple(alias) { value }
        } catch (failure: IllegalStateException) {
            throw ConfigurationLoadException(ConfigurationManager.PLACEHOLDER_CONFIGURATION_FILE_NAME, failure)
        }
    }
}

private const val LEGACY_GOLD = "§6"
private const val LEGACY_GREEN = "§a"
private const val LEGACY_YELLOW = "§e"
private const val LEGACY_RED = "§c"

private fun DoubleArray.formatTps(data: String?): String {
    val oneMinute = getOrElse(0) { 20.0 }
    val fiveMinute = getOrElse(1) { oneMinute }
    val fifteenMinute = getOrElse(2) { fiveMinute }
    val requestedMinutes = data?.toIntOrNull()

    return when {
        data == null || requestedMinutes == 1 -> oneMinute.formatTpsNumber()
        requestedMinutes == 5 -> fiveMinute.formatTpsNumber()
        requestedMinutes == 15 -> fifteenMinute.formatTpsNumber()
        requestedMinutes != null || data.equals("short", ignoreCase = true) -> formatTpsList(oneMinute, fiveMinute, fifteenMinute)
        else -> "$LEGACY_GOLD TPS from last 1m, 5m, 15m: ${formatTpsList(oneMinute, fiveMinute, fifteenMinute)}"
    }
}

private fun formatTpsList(oneMinute: Double, fiveMinute: Double, fifteenMinute: Double): String {
    return "${oneMinute.formatTpsNumber(withStar = true)}, ${fiveMinute.formatTpsNumber(withStar = true)}, ${fifteenMinute.formatTpsNumber(withStar = true)}"
}

private fun Double.formatTpsNumber(withStar: Boolean = false): String {
    val color = when {
        this > 18.0 -> LEGACY_GREEN
        this > 16.0 -> LEGACY_YELLOW
        else -> LEGACY_RED
    }
    val star = if (withStar && this > 20.0) "*" else ""
    val roundedTps = ((this * 100.0).roundToInt() / 100.0).coerceAtMost(20.0)

    return "$color$star$roundedTps"
}
