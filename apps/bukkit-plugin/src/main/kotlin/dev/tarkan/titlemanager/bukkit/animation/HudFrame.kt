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
    private data class Source(val text: String) : Part
    private data class Value(val component: Component) : Part
    private data class Nested(val frame: HudFrame) : Part
    fun nested() = HudFrame(listOf(Nested(this)))
    constructor(source: String) : this(listOf(Source(source)))
    constructor(value: Component) : this(listOf(Value(value)))

    val source get() = (parts.single() as Source).text
    val hasRequests: Boolean get() = parts.any { part ->
        when (part) {
            is Value -> false
            is Source -> '%' in part.text
            is Nested -> part.frame.hasRequests
        }
    }
    operator fun plus(other: HudFrame) = HudFrame(parts + other.parts)

    fun render(format: TextFormat, context: PlayerContext): Component {
        val values = mutableListOf<Component>()
        fun insert(value: Component): String {
            values.add(value)
            return "<tm_${values.lastIndex}>"
        }
        val markup = buildString {
            for (part in parts) append(when (part) {
                is Source -> if ('%' !in part.text) part.text else externalTokens.replace(part.text) {
                    insert(ComponentSerializer.deserialize(context.expandExternal(it.value)))
                }
                is Value -> insert(part.component)
                is Nested -> insert(part.frame.render(format, context))
            })
        }
        return format.compose(markup, values, context.namedStyles)
    }
}
