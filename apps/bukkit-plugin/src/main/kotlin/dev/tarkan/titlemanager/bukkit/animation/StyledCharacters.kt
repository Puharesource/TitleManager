package dev.tarkan.titlemanager.bukkit.animation

import dev.tarkan.titlemanager.animation.TimelineAnimation
import dev.tarkan.titlemanager.animation.graphemeEnds
import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.time.TimedItem
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.format.Style
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow

/** Resolve inherited styles before clipping. A grapheme can cross a span boundary. */
internal fun Component.characters(): List<Component> {
    val text = StringBuilder()
    val styles = mutableListOf<Style>()
    val result = mutableListOf<Component>()
    fun flushText() {
        if (text.isEmpty()) return
        var start = 0
        for (end in graphemeEnds(text.toString())) {
            val character = Component.text()
            while (start < end) {
                val style = styles[start]
                var next = start + 1
                while (next < end && styles[next] == style) next++
                character.append(Component.text(text.substring(start, next), style))
                start = next
            }
            result.add(character.build().compact())
        }
        text.clear()
        styles.clear()
    }
    fun visit(node: Component, parent: Style) {
        val style = parent.merge(node.style())
        if (node is TextComponent) {
            text.append(node.content())
            repeat(node.content().length) { styles.add(style) }
        } else {
            // Inline objects break grapheme clusters. Their arguments and fallback
            // belong to the same unit, while any following children remain separate.
            flushText()
            result.add(node.style(style).children(emptyList<Component>()))
        }
        node.children().forEach { visit(it, style) }
    }
    visit(this, Style.empty())
    flushText()
    return result
}

internal fun List<Component>.window(start: Int, width: Int): Component {
    val result = Component.text()
    repeat(width) { result.append(this[(start + it) % size]) }
    return result.build().compact()
}

/** Build only the frame being displayed, including when a caller samples a timeline. */
internal class CharacterAnimation(
    private val frames: (PlayerContext, Boolean) -> List<TimedItem<() -> HudFrame>>
) : TimelineAnimation<PlayerContext, HudFrame> {
    override fun singleIterationRenderers(context: PlayerContext, loop: Boolean) = frames(context, loop)

    override fun singleIterationFramesWithTimings(context: PlayerContext, isInfinite: Boolean) =
        frames(context, isInfinite).map { TimedItem(it.timing, it.item()) }

    override fun singleIterationFlowWithTimings(context: PlayerContext, isInfinite: Boolean) = flow {
        for (frame in frames(context, isInfinite)) {
            emit(TimedItem(frame.timing, frame.item()))
            delay(frame.timing.totalMilliseconds.toLong())
        }
    }
}
