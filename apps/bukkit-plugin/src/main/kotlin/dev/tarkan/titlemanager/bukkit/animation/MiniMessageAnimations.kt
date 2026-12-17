package dev.tarkan.titlemanager.bukkit.animation

import dev.tarkan.titlemanager.animation.*
import dev.tarkan.titlemanager.bukkit.api.internal.toRichText
import dev.tarkan.titlemanager.bukkit.configuration.GradientsConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.NamedIcon
import dev.tarkan.titlemanager.bukkit.configuration.NamedStyles
import dev.tarkan.titlemanager.bukkit.configuration.PlaceholderConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.configuration.iconTag
import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.bukkit.extensions.color
import dev.tarkan.titlemanager.bukkit.integration.ExternalRefresh
import dev.tarkan.titlemanager.bukkit.integration.LITERAL_PERCENT
import dev.tarkan.titlemanager.bukkit.plugin.PlaceholderValue
import dev.tarkan.titlemanager.bukkit.plugin.compilePipeline
import dev.tarkan.titlemanager.bukkit.text.compose
import dev.tarkan.titlemanager.bukkit.text.parseComponent
import dev.tarkan.titlemanager.parser.*
import dev.tarkan.titlemanager.parser.placeholder.animation.AnimationPlaceholderRegistry
import dev.tarkan.titlemanager.parser.placeholder.variable.VariablePlaceholderRegistry
import dev.tarkan.titlemanager.text.InlineObject
import dev.tarkan.titlemanager.text.RichText
import dev.tarkan.titlemanager.time.TimedItem
import dev.tarkan.titlemanager.time.Timing
import java.nio.file.Path
import kotlin.io.path.nameWithoutExtension
import kotlin.io.path.readText
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import net.kyori.adventure.text.Component

internal class MiniMessageAnimations(
    private val variables: VariablePlaceholderRegistry<PlayerContext>,
    private val placeholders: PlaceholderConfiguration,
    private val gradients: GradientsConfiguration,
    files: List<Path>,
    private val lines: IntermediaryParser,
    val namedStyles: NamedStyles
) {
    private val liveIcons = namedStyles.icons.filterValues { icon ->
        listOfNotNull(icon.sprite, icon.head, icon.fallback).any { '%' in it }
    }.keys
    private val iconReference = Regex("""(?<!\\)<icon:['"]?([^:'">]+)['"]?>""", RegexOption.IGNORE_CASE)
    fun hasLiveIcon(source: String) =
        liveIcons.isNotEmpty() && iconReference.findAll(source).any { it.groupValues[1] in liveIcons }

    private val icons = namedStyles.icons.mapValues { (name, icon) -> icon.compile(name, variables, placeholders) }
    fun icons(context: PlayerContext) = iconTag { name -> icons[name]?.invoke(context) }

    /** Resolve explicit icon slots only. Literal API text never enters the markup parser. */
    fun resolve(image: InlineObject, context: PlayerContext): RichText? {
        val template = when (image) {
            is InlineObject.NamedIcon -> {
                val definition = requireNotNull(icons[image.name]) { "Unknown icon '${image.name}'. Check icons.yml." }
                return definition(context).toRichText()
            }
            is InlineObject.PlayerHead -> {
                if ('%' !in image.source && '%' !in image.fallback.orEmpty()) return null
                NamedIcon(head = image.source, fallback = image.fallback)
            }
            is InlineObject.Sprite -> {
                if ('%' !in image.source && '%' !in image.fallback.orEmpty()) return null
                NamedIcon(sprite = image.source, atlas = image.atlas, fallback = image.fallback)
            }
        }
        val hat = (image as? InlineObject.PlayerHead)?.hat ?: true
        return template.compile(null, variables, placeholders, hat)(context).toRichText()
    }

    private val animations = AnimationPlaceholderRegistry.build<PlayerContext> {
        addBuiltinAnimations(gradients, String::color)
    }
    private val sources = files.associate { file ->
        file.nameWithoutExtension.lowercase() to lazy { lines.parseText(file.readText()) }
    }

    fun parse(
        line: IntermediaryParsedAnimationLine,
        format: TextFormat,
        requireAvailable: Boolean = false,
        nodes: List<IntermediaryLineNode> = line.parse(),
        persistent: Boolean = false
    ): TimelineAnimation<PlayerContext, HudFrame> {
        fun literal(text: String): TimelineAnimation<PlayerContext, HudFrame> {
            // A named icon can be the only source of live values on an otherwise static line.
            val live = hasLiveIcon(text)
            val frame = StaticAnimation<PlayerContext, HudFrame>(TimedItem(line.timing, HudFrame(text, live)))
            if (!live && !(persistent && ExternalRefresh.token.containsMatchIn(text))) return frame
            return object : TimelineAnimation<PlayerContext, HudFrame> by frame {
                override val refreshWhileVisible = true
            }
        }
        val parts: List<TimelineAnimation<PlayerContext, HudFrame>> = nodes.map { node ->
            when (node) {
                is IntermediaryTextNode -> literal(node.text)
                is IntermediaryVariablePlaceholderNode -> {
                    val pipeline = variables.compilePipeline(node, placeholders, recoverInvalidSteps = !requireAvailable)
                    if (pipeline == null) {
                        if (!requireAvailable) {
                            val unknown = HudFrame(Component.text("Unknown-Variable-Placeholder"), available = false)
                            return@map StaticAnimation(TimedItem(line.timing, unknown))
                        }
                        return@map literal("").mapFrames { error("Unknown placeholder '${node.id}'") }
                    }
                    if (persistent && pipeline.direct && node.data == null &&
                        (pipeline.variable.id == "balance" || pipeline.variable.id == "group")) {
                        return@map literal("%{${pipeline.variable.id}}")
                    }
                    fun resolve(context: PlayerContext): HudFrame {
                        if (persistent && !requireAvailable && pipeline.direct) {
                            context.currentInput(pipeline.variable.id, node.data)?.let {
                                return pipeline.frame(PlaceholderValue(it))
                            }
                        }
                        context.plugin.hudObserver?.lookup()
                        val value = pipeline.resolve(context, format, hasOuterDefault = requireAvailable)
                        if (requireAvailable) require(value.available)
                        return pipeline.frame(value)
                    }
                    object : VariableAnimation<PlayerContext, HudFrame>(pipeline.variable, line.timing, ::resolve) {
                        override fun flowWithTimings(context: PlayerContext, isInfinite: Boolean) = flow {
                            val inputs = if (isInfinite) currentCoroutineContext()[VariableUpdates] else null
                            if (inputs != null && !pipeline.variable.usesContext) {
                                emit(TimedItem(Timing.never, resolve(context)))
                                awaitCancellation()
                            }
                            val bound = if (pipeline.direct) inputs?.updates(pipeline.variable.id, node.data) else null
                            if (bound == null) emitAll(super.flowWithTimings(context, isInfinite))
                            else bound.collect {
                                val value = PlaceholderValue(it.replace(LITERAL_PERCENT, '%'))
                                emit(TimedItem(Timing.never, pipeline.frame(value)))
                            }
                        }
                    }
                }
                is IntermediaryAnimationPlaceholderNode -> {
                    val source = sources[node.id.lowercase()]
                    if (source != null) {
                        FrameSequence(source.value.map { parse(it, format, requireAvailable, persistent = persistent) })
                            .mapFrames(HudFrame::nested)
                    } else characterAnimation(node, format, requireAvailable) ?: animations[node.id]?.compile(node.data)?.mapFrames {
                        if (node.id.equals("cycle", true)) HudFrame(it) else HudFrame(format.parseComponent(it, namedStyles))
                    } ?: literal("Unknown-Animation-Placeholder")
                }
                else -> error("Unknown animation node")
            }
        }
        return ParallelAnimation(parts, HudFrame::plus)
    }

    private fun characterAnimation(
        node: IntermediaryAnimationPlaceholderNode,
        format: TextFormat,
        requireAvailable: Boolean
    ): CharacterAnimation? {
        // Resolve insertions as components before measuring the text. A variable can
        // change its length between iterations, so each pass takes its own snapshot.
        fun animate(
            source: String,
            frames: (List<Component>, Boolean) -> List<TimedItem<() -> HudFrame>>
        ): CharacterAnimation {
            if ('%' !in source && !iconReference.containsMatchIn(source)) {
                val text = format.parseComponent(source, namedStyles).characters()
                return CharacterAnimation { _, loop -> frames(text, loop) }
            }
            val line = IntermediaryParsedAnimationLine(Timing.default, source)
            val template = parse(line, format, requireAvailable, line.parseVariables())
            return CharacterAnimation(readsPlayer = true) { context, loop ->
                val value = checkNotNull(template.firstFrame(context)).render(format, context)
                frames(value.characters(), loop)
            }
        }

        return when (node.id.lowercase()) {
            "text_write", "text_delete" -> animate(node.data.orEmpty()) { text, _ ->
                val counts = if (node.id.equals("text_write", true)) 0..text.size else text.size downTo 0
                counts.map { count -> TimedItem(Timing.createStatic(1000u)) { HudFrame(text.window(0, count)) } }
            }
            "marquee" -> {
                val data = MarqueeAnimation.DataSerializer.deserialize(node.data) { 0 }
                animate(data.text) { text, _ ->
                    val width = if (text.isEmpty() || data.width == 0) text.size else data.width
                    (0 until text.size.coerceAtLeast(1)).map { index ->
                        TimedItem(data.timing) { HudFrame(text.window(index, width)) }
                    }
                }
            }
            "shine" -> {
                val data = ShineAnimation.DataSerializer.deserialize(node.data)
                // Legacy codes attach to the next visible character.
                fun style(prefix: String) = format.parseComponent(prefix.color() + "x", namedStyles).compact().style()
                val primary = style(data.primaryColor)
                val secondary = style(data.secondaryColor)
                animate(data.text) { text, _ ->
                    val last = text.size + 3
                    (0..last).map { index ->
                        val timing = when (index) {
                            0 -> data.startTiming
                            last -> data.endTiming
                            else -> null
                        } ?: data.intermediaryTiming
                        TimedItem(timing) {
                            val result = Component.text()
                            text.forEachIndexed { offset, character ->
                                val base = if (offset in index - 3 until index) secondary else primary
                                result.append(character.style(base.merge(character.style())))
                            }
                            HudFrame(result.build().compact())
                        }
                    }
                }
            }
            "gradient", "cgradient" -> {
                val data = ColorGradientAnimation.DataSerializer(gradients).deserialize(node.data)
                val clamped = node.id.equals("cgradient", true)
                val timing = data.timing ?: Timing.createStatic(50u)
                animate(data.text) { text, loop ->
                    val colors = when {
                        clamped -> data.gradient.textColors(loop, text.size + 1)
                        loop -> data.gradient.radialTextColors
                        else -> data.gradient.textColors
                    }
                    val values = if (data.separator.isEmpty()) text else text.map {
                        format.compose(data.separator + "<tm_0>", listOf(it), namedStyles)
                    }
                    colors.indices.map { index ->
                        TimedItem(timing) {
                            val result = Component.text()
                            values.forEachIndexed { offset, character ->
                                result.append(character.colorIfAbsent(colors[(index + offset) % colors.size]))
                            }
                            HudFrame(result.build().compact())
                        }
                    }
                }
            }
            else -> null
        }
    }
}
