package dev.tarkan.titlemanager.bukkit.plugin

import dev.tarkan.titlemanager.api.InlineGradient
import dev.tarkan.titlemanager.api.TitleManagerCoreApi
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationLoadException
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.bukkit.context.ServerTime
import dev.tarkan.titlemanager.bukkit.extensions.getFormattedTime
import dev.tarkan.titlemanager.bukkit.integration.BungeeCordService
import dev.tarkan.titlemanager.bukkit.integration.ExternalRefresh
import dev.tarkan.titlemanager.bukkit.integration.VaultIntegration
import dev.tarkan.titlemanager.bukkit.text.HudFormatting
import dev.tarkan.titlemanager.parser.placeholder.variable.VariablePlaceholderRegistry
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import java.time.Clock
import kotlin.math.roundToInt

private fun networkValue(value: String?) = PlaceholderValue(value ?: "unavailable", available = value != null)

/**
 * The standalone validator registers placeholders without Bukkit on its classpath.
 * Lazy providers keep even the integration classes unloaded until a live render.
 */
internal fun variablePlaceholders(
    configurationManager: ConfigurationManager,
    serverTime: ServerTime = ServerTime(Clock.systemUTC(), configurationManager.placeholderConfiguration.simpleDateFormat),
    formatting: () -> HudFormatting = { error("Live formatting unavailable offline") },
    isVaultEconomyAvailable: Boolean = false,
    isVaultPermissionGroupsAvailable: Boolean = false,
    onWarning: (String) -> Unit = {},
    bungee: Lazy<BungeeCordService> = lazy { error("BungeeCord unavailable offline") },
    vault: Lazy<VaultIntegration> = lazy { error("Vault unavailable offline") },
): VariablePlaceholderRegistry<PlayerContext> = VariablePlaceholderRegistry.build {
    addWithContextNoData("max-players", "max") {
        it.plugin.server.maxPlayers.toString()
    }
    add(
        "online-players",
        "online",
        placeholder = PlayerVariable("online-players") { data, context ->
            if (data.isNullOrBlank() || !configurationManager.advancedConfiguration.usingBungeeCord) {
                PlaceholderValue(context.plugin.server.onlinePlayers.size.toString())
            } else {
                networkValue(bungee.value.playerCount(data)?.toString())
            }
        },
    )

    addWithContextNoData("safe-online", "safe-online-players") {
        it.plugin.server.onlinePlayers.count { onlinePlayer -> it.player.canSee(onlinePlayer) }.toString()
    }

    add(
        "bungeecord-online",
        "bungeecord-online-players",
        placeholder = PlayerVariable("bungeecord-online", cacheTime = 5u) { _, _ ->
            networkValue(if (configurationManager.advancedConfiguration.usingBungeeCord) bungee.value.onlinePlayers?.toString() else null)
        },
    )

    add(
        "server",
        "server-name",
        placeholder = PlayerVariable("server") { _, _ ->
            networkValue(if (configurationManager.advancedConfiguration.usingBungeeCord) bungee.value.currentServer else null)
        },
    )

    add(
        "balance",
        "money",
        placeholder = PlayerVariable("balance") { _, context ->
            if (isVaultEconomyAvailable) {
                vault.value.balanceValue(context.player)
            } else {
                PlaceholderValue("no-econ", available = false)
            }
        },
    )

    add(
        "group",
        "group-name",
        placeholder = PlayerVariable("group") { _, context ->
            if (isVaultPermissionGroupsAvailable) {
                vault.value.groupValue(context.player)
            } else {
                PlaceholderValue("no-perms", available = false)
            }
        },
    )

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

    add(
        "displayname",
        "display-name",
        "nickname",
        "nick",
        placeholder = PlayerVariable("displayname") { _, context ->
            PlaceholderValue.styled(context.player.displayName())
        },
    )

    addWithContextNoData("strippeddisplayname", "stripped-displayname", "stripped-nickname", "stripped-nick") {
        PlainTextComponentSerializer.plainText().serialize(it.player.displayName())
    }

    addWithContextNoData("ping") {
        it.player.ping.toString()
    }

    add(
        "tps",
        placeholder = PlayerVariable("tps", cacheTime = 30u) { data, context ->
            context.plugin.server.tps.formatTps(data)
        },
    )

    addSimple("color", "colour", "c") { data ->
        formatting().formatPlaceholder("color", data) {
            TitleManagerCoreApi.legacyColorCode(data.orEmpty())
        }
    }

    addSimple("gradient") { data ->
        val gradient = InlineGradient(data)
        formatting().formatPlaceholder(
            "gradient",
            gradient.options,
            gradient.body.orEmpty(),
            gradient::format,
        )
    }

    val aliases = configurationManager.placeholderConfiguration.aliases
    val aliasNames = aliases.keys.associateBy { it.lowercase() }
    for (variable in playerPlaceholders) {
        val alias = aliasNames[variable.id]
        val qualified = "builtin:${variable.id}"
        if (alias == null) {
            add(variable.id, placeholder = variable)
        } else {
            onWarning("${configurationManager.placeholderFile}: Alias '$alias' keeps its value. Use %{$qualified} for the built-in player value.")
        }
        add(qualified, placeholder = variable)
    }

    val computed = mutableListOf<ComputedAlias>()
    aliases.forEach { (alias, value) ->
        try {
            check(!alias.startsWith("builtin:", ignoreCase = true)) {
                "Alias '$alias' uses the reserved builtin: prefix"
            }
            check(!alias.startsWith("countdown:", ignoreCase = true)) {
                "Alias '$alias' uses the reserved countdown: prefix. Use a bare alias such as countdown."
            }
            if ("%{" in value || ExternalRefresh.token.containsMatchIn(value)) {
                val expression = ComputedAlias(alias, value)
                add(alias, placeholder = expression)
                computed += expression
            } else {
                add(
                    alias,
                    placeholder = PlayerVariable(alias.lowercase(), usesContext = false) { _, _ ->
                        PlaceholderValue(value, configuredText = true)
                    },
                )
            }
        } catch (failure: IllegalStateException) {
            throw ConfigurationLoadException(configurationManager.placeholderFile, failure)
        }
    }
    if (computed.isNotEmpty()) {
        compileAliases(computed, build(), configurationManager.placeholderConfiguration)
    }
}

private const val LEGACY_GOLD = "§6"
private const val LEGACY_GREEN = "§a"
private const val LEGACY_YELLOW = "§e"
private const val LEGACY_RED = "§c"

private fun DoubleArray.formatTps(data: String?): PlaceholderValue {
    val oneMinute = getOrElse(0) { 20.0 }
    val fiveMinute = getOrElse(1) { oneMinute }
    val fifteenMinute = getOrElse(2) { fiveMinute }
    val requestedMinutes = data?.toIntOrNull()

    return when {
        data == null || requestedMinutes == 1 -> oneMinute.tpsValue()
        requestedMinutes == 5 -> fiveMinute.tpsValue()
        requestedMinutes == 15 -> fifteenMinute.tpsValue()
        requestedMinutes != null || data.equals("short", ignoreCase = true) -> PlaceholderValue(formatTpsList(oneMinute, fiveMinute, fifteenMinute))
        else -> PlaceholderValue("$LEGACY_GOLD TPS from last 1m, 5m, 15m: ${formatTpsList(oneMinute, fiveMinute, fifteenMinute)}")
    }
}

private fun Double.tpsValue() = PlaceholderValue(formatTpsNumber(), toBigDecimal())

private fun formatTpsList(oneMinute: Double, fiveMinute: Double, fifteenMinute: Double): String = "${oneMinute.formatTpsNumber(withStar = true)}, ${fiveMinute.formatTpsNumber(withStar = true)}, ${fifteenMinute.formatTpsNumber(withStar = true)}"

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
