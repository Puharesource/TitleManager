package dev.tarkan.titlemanager.bukkit.plugin

import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.bukkit.text.ComponentSerializer
import dev.tarkan.titlemanager.parser.placeholder.variable.StringDataVariablePlaceholder
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import java.math.BigDecimal

internal enum class Shorthand { PRECISION, CASE }

internal data class PlaceholderValue(
    val display: String,
    val number: BigDecimal? = null,
    val available: Boolean = true,
    val formattedNumber: Boolean = false,
    val component: Component? = null,
    val configuredText: Boolean = false,
) {
    companion object {
        // Preserve structured text from an explicit provider. Non-text Adventure
        // content keeps the existing legacy serializer fallback.
        fun styled(component: Component): PlaceholderValue {
            val text = ComponentSerializer.serialize(component)
            return PlaceholderValue(text, component = (component as? TextComponent)?.takeIf { it.isTextTree() })
        }

        // Only authored messages can contain TitleManager's inline markers. Keep
        // their arguments out of string transformations and legacy serializers.
        fun authored(component: Component): PlaceholderValue {
            fun forDisplay(span: Component): Component {
                val text = span as? TextComponent ?: Component.text(OBJECT_CHARACTER, span.style())
                return text.children(span.children().map(::forDisplay))
            }
            val display = if (component.isTextTree()) component else forDisplay(component)
            return PlaceholderValue(ComponentSerializer.serialize(display), component = component)
        }
    }

    fun asComponent() = component ?: ComponentSerializer.deserialize(display)
}

internal const val OBJECT_CHARACTER = "\uFFFC"
internal fun Component.isTextTree(): Boolean = this is TextComponent && children().all { it.isTextTree() }

internal class PlayerVariable(
    id: String,
    cacheTime: UInt = 1u,
    val shorthand: Shorthand? = null,
    override val usesContext: Boolean = true,
    val value: (String?, PlayerContext) -> PlaceholderValue,
) : StringDataVariablePlaceholder<PlayerContext>(id, cacheTime) {
    override fun processReplace(data: String?, context: PlayerContext) = value(data, context).display
}
