package dev.tarkan.titlemanager.bukkit.animation

import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.bukkit.integration.externalTokens
import dev.tarkan.titlemanager.bukkit.text.ComponentSerializer
import dev.tarkan.titlemanager.bukkit.text.compose
import net.kyori.adventure.text.Component

/** Only authored fragments participate in parsing. Insertions retain their own style scope. */
@ConsistentCopyVisibility
internal data class HudFrame private constructor(private val parts: List<Part>) {
    private sealed interface Part
    private data class Source(val text: String, val liveIcon: Boolean) : Part
    private data class Value(val component: Component, val available: Boolean) : Part
    private data class Nested(val frame: HudFrame) : Part
    fun nested() = HudFrame(listOf(Nested(this)))
    constructor(source: String) : this(source, false)
    constructor(source: String, liveIcon: Boolean) : this(listOf(Source(source, liveIcon)))
    constructor(value: Component, available: Boolean = true) : this(listOf(Value(value, available)))

    val source get() = (parts.single() as Source).text
    val hasRequests: Boolean get() = parts.any { part ->
        when (part) {
            is Value -> false
            is Source -> part.liveIcon || '%' in part.text
            is Nested -> part.frame.hasRequests
        }
    }
    operator fun plus(other: HudFrame) = HudFrame(parts + other.parts)

    fun render(format: TextFormat, context: PlayerContext): Component {
        val values = mutableListOf<Component>()
        var unavailable: MutableSet<Int>? = null
        fun insert(value: Component, available: Boolean = true): String {
            if (!available) {
                if (unavailable == null) unavailable = mutableSetOf()
                unavailable.add(values.size)
            }
            values.add(value)
            return "<tm_${values.lastIndex}>"
        }
        val markup = buildString {
            for (part in parts) append(when (part) {
                is Source -> if ('%' !in part.text) part.text else externalTokens.replace(part.text) {
                    val expanded = context.expandExternal(it.value)
                    insert(ComponentSerializer.deserialize(expanded), expanded != it.value)
                }
                is Value -> insert(part.component, part.available)
                is Nested -> insert(part.frame.render(format, context))
            })
        }
        return format.compose(markup, values, context.namedStyles, unavailable.orEmpty(), context.plugin.hudFormatting,
            if (markup.contains("<icon:", ignoreCase = true)) context.icons() else null)
    }
}
