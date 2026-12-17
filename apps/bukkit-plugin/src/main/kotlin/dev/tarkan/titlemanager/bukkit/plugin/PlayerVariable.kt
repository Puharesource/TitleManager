package dev.tarkan.titlemanager.bukkit.plugin

import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.parser.placeholder.variable.StringDataVariablePlaceholder
import java.math.BigDecimal
import dev.tarkan.titlemanager.bukkit.text.ComponentSerializer
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent

internal enum class Shorthand { PRECISION, CASE }

internal data class PlaceholderValue(
    val display: String,
    val number: BigDecimal? = null,
    val available: Boolean = true,
    val formattedNumber: Boolean = false,
    val component: TextComponent? = null,
    val configuredText: Boolean = false
) {
    companion object {
        // Preserve structured text from an explicit provider. Non-text Adventure
        // content keeps the existing legacy serializer fallback.
        fun styled(component: Component): PlaceholderValue {
            val text = ComponentSerializer.serialize(component)
            return PlaceholderValue(text, component = (component as? TextComponent)?.takeIf { it.isTextTree() })
        }

        private fun Component.isTextTree(): Boolean = this is TextComponent && children().all { it.isTextTree() }
    }

    fun asComponent() = component ?: ComponentSerializer.deserialize(display)
}

internal class PlayerVariable(
    id: String,
    cacheTime: UInt = 1u,
    val shorthand: Shorthand? = null,
    val value: (String?, PlayerContext) -> PlaceholderValue
) : StringDataVariablePlaceholder<PlayerContext>(id, cacheTime) {
    override fun processReplace(data: String?, context: PlayerContext) = value(data, context).display
}
