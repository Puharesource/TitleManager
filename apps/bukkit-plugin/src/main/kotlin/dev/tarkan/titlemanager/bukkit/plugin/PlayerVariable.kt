package dev.tarkan.titlemanager.bukkit.plugin

import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.parser.placeholder.variable.StringDataVariablePlaceholder
import java.math.BigDecimal
import net.kyori.adventure.text.TextComponent

internal enum class Shorthand { PRECISION, CASE }

internal data class PlaceholderValue(
    val display: String,
    val number: BigDecimal? = null,
    val available: Boolean = true,
    val formattedNumber: Boolean = false,
    val component: TextComponent? = null,
    val configuredText: Boolean = false
)

internal class PlayerVariable(
    id: String,
    cacheTime: UInt = 1u,
    val shorthand: Shorthand? = null,
    val value: (String?, PlayerContext) -> PlaceholderValue
) : StringDataVariablePlaceholder<PlayerContext>(id, cacheTime) {
    override fun processReplace(data: String?, context: PlayerContext) = value(data, context).display
}
