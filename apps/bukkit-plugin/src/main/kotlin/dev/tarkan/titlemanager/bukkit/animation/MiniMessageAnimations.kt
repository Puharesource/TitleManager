package dev.tarkan.titlemanager.bukkit.animation

import dev.tarkan.titlemanager.animation.Animation
import dev.tarkan.titlemanager.animation.FrameSequence
import dev.tarkan.titlemanager.animation.MarqueeAnimation
import dev.tarkan.titlemanager.animation.Motion
import dev.tarkan.titlemanager.animation.MotionGlyph
import dev.tarkan.titlemanager.animation.MotionLine
import dev.tarkan.titlemanager.animation.MotionPlan
import dev.tarkan.titlemanager.animation.MotionSpec
import dev.tarkan.titlemanager.animation.ParallelAnimation
import dev.tarkan.titlemanager.animation.ShineAnimation
import dev.tarkan.titlemanager.animation.StaticAnimation
import dev.tarkan.titlemanager.animation.TimelineAnimation
import dev.tarkan.titlemanager.animation.VariableAnimation
import dev.tarkan.titlemanager.animation.VariableUpdates
import dev.tarkan.titlemanager.animation.firstFrame
import dev.tarkan.titlemanager.animation.internal.CharacterFrames
import dev.tarkan.titlemanager.animation.mapFrames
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
import dev.tarkan.titlemanager.bukkit.integration.restoreInsertions
import dev.tarkan.titlemanager.bukkit.plugin.PlaceholderPipeline
import dev.tarkan.titlemanager.bukkit.plugin.PlaceholderValue
import dev.tarkan.titlemanager.bukkit.plugin.compilePipeline
import dev.tarkan.titlemanager.bukkit.text.compose
import dev.tarkan.titlemanager.bukkit.text.parseComponent
import dev.tarkan.titlemanager.engine.animation.internal.EffectFrames
import dev.tarkan.titlemanager.engine.placeholder.AnimationCall
import dev.tarkan.titlemanager.engine.placeholder.Expression
import dev.tarkan.titlemanager.engine.placeholder.Literal
import dev.tarkan.titlemanager.engine.placeholder.Variable
import dev.tarkan.titlemanager.parser.IntermediaryParsedAnimationLine
import dev.tarkan.titlemanager.parser.IntermediaryParser
import dev.tarkan.titlemanager.parser.placeholder.animation.AnimationPlaceholderRegistry
import dev.tarkan.titlemanager.parser.placeholder.variable.VariablePlaceholderRegistry
import dev.tarkan.titlemanager.text.InlineObject
import dev.tarkan.titlemanager.text.RichText
import dev.tarkan.titlemanager.time.TimedItem
import dev.tarkan.titlemanager.time.Timing
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration

internal class MiniMessageAnimations(
    private val variables: VariablePlaceholderRegistry<PlayerContext>,
    private val placeholders: PlaceholderConfiguration,
    private val gradients: GradientsConfiguration,
    files: Map<String, String>,
    private val lines: IntermediaryParser,
    val namedStyles: NamedStyles,
) {
    private val liveIcons = namedStyles.icons.filterValues { icon ->
        listOfNotNull(icon.sprite, icon.head, icon.fallback).any { '%' in it }
    }.keys
    private val iconReference = Regex("""(?<!\\)<icon:['"]?([^:'">]+)['"]?>""", RegexOption.IGNORE_CASE)
    fun hasLiveIcon(source: String) = liveIcons.isNotEmpty() && iconReference.findAll(source).any { it.groupValues[1] in liveIcons }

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
    private val sources = files.entries.associate { (name, source) ->
        name.lowercase() to lazy { lines.parseText(source) }
    }

    fun parse(
        line: IntermediaryParsedAnimationLine,
        format: TextFormat,
        requireAvailable: Boolean = false,
        nodes: List<Expression> = line.parse(),
        persistent: Boolean = false,
    ): TimelineAnimation<PlayerContext, HudFrame> {
        val parts: List<TimelineAnimation<PlayerContext, HudFrame>> = nodes.map { node ->
            when (node) {
                is Literal -> literal(node.text, line.timing, persistent)

                is Variable -> variable(node, format, line.timing, requireAvailable, persistent)

                is AnimationCall -> {
                    val source = sources[node.id.lowercase()]
                    if (source != null) {
                        FrameSequence(source.value.map { parse(it, format, requireAvailable, persistent = persistent) })
                            .mapFrames(HudFrame::nested)
                    } else {
                        characterAnimation(node, format, requireAvailable, persistent, line.timing) ?: animations[node.id]?.compile(node.data)?.mapFrames {
                            if (node.id.equals("cycle", true)) HudFrame(it) else HudFrame(format.parseComponent(it, namedStyles))
                        } ?: literal("Unknown-Animation-Placeholder", line.timing, persistent)
                    }
                }

                else -> error("Unknown animation node")
            }
        }
        return ParallelAnimation(parts, HudFrame::plus)
    }

    private fun literal(text: String, timing: Timing, persistent: Boolean): TimelineAnimation<PlayerContext, HudFrame> {
        // A named icon can be the only source of live values on an otherwise static line.
        val live = hasLiveIcon(text)
        val frame = StaticAnimation<PlayerContext, HudFrame>(TimedItem(timing, HudFrame(text, live)))
        if (!live && !(persistent && ExternalRefresh.token.containsMatchIn(text))) return frame
        return object : TimelineAnimation<PlayerContext, HudFrame> by frame {
            override val refreshWhileVisible = true
        }
    }

    private fun variable(
        node: Variable,
        format: TextFormat,
        timing: Timing,
        requireAvailable: Boolean,
        persistent: Boolean,
    ): TimelineAnimation<PlayerContext, HudFrame> {
        val pipeline = variables.compilePipeline(node, placeholders, recoverInvalidSteps = !requireAvailable)
        if (pipeline == null) {
            if (!requireAvailable) {
                val unknown = HudFrame(Component.text("Unknown-Variable-Placeholder"), available = false)
                return StaticAnimation(TimedItem(timing, unknown))
            }
            return literal("", timing, persistent).mapFrames { error("Unknown placeholder '${node.id}'") }
        }
        if (persistent && pipeline.direct && node.data == null &&
            (pipeline.variable.id == "balance" || pipeline.variable.id == "group")
        ) {
            return literal("%{${pipeline.variable.id}}", timing, persistent)
        }
        return variableAnimation(pipeline, node, format, timing, requireAvailable, persistent)
    }

    private fun variableAnimation(
        pipeline: PlaceholderPipeline,
        node: Variable,
        format: TextFormat,
        timing: Timing,
        requireAvailable: Boolean,
        persistent: Boolean,
    ): TimelineAnimation<PlayerContext, HudFrame> {
        fun resolve(context: PlayerContext): HudFrame {
            if (persistent && !requireAvailable && pipeline.direct) {
                context.currentInput(pipeline.variable.id, node.data)?.let {
                    return pipeline.frame(PlaceholderValue(it))
                }
            }
            if (!pipeline.external) context.plugin.hudObserver?.lookup()
            val value = pipeline.resolve(context, format, hasOuterDefault = requireAvailable)
            if (requireAvailable) require(value.available)
            return pipeline.frame(value)
        }
        return object : VariableAnimation<PlayerContext, HudFrame>(pipeline.variable, timing, ::resolve) {
            override val refreshWhileVisible = super.refreshWhileVisible || (persistent && pipeline.external)

            override fun flowWithTimings(context: PlayerContext, isInfinite: Boolean) = flow {
                val inputs = if (isInfinite) currentCoroutineContext()[VariableUpdates] else null
                if (inputs != null && !pipeline.variable.usesContext) {
                    emit(TimedItem(Timing.never, resolve(context)))
                    awaitCancellation()
                }
                val bound = if (pipeline.direct) inputs?.updates(pipeline.variable.id, node.data) else null
                if (bound == null) {
                    emitAll(super.flowWithTimings(context, isInfinite))
                } else {
                    bound.collect {
                        val value = PlaceholderValue(it.restoreInsertions())
                        emit(TimedItem(Timing.never, pipeline.frame(value)))
                    }
                }
            }
        }
    }

    private fun characterAnimation(
        node: AnimationCall,
        format: TextFormat,
        requireAvailable: Boolean,
        persistent: Boolean,
        timing: Timing,
    ): TimelineAnimation<PlayerContext, HudFrame>? {
        val motion = Motion.byId[node.id.lowercase()]
        if (motion != null) return motionAnimation(motion, node.data, format, requireAvailable, persistent, timing)
        return when (node.id.lowercase()) {
            "text_write", "text_delete" -> animate(format, requireAvailable, node.data.orEmpty()) { text, _ ->
                CharacterFrames.reveal(text.size, node.id.equals("text_delete", true)).map { (duration, count) ->
                    TimedItem(duration) { HudFrame(text.window(0, count)) }
                }
            }

            "marquee" -> {
                val data = MarqueeAnimation.DataSerializer.deserialize(node.data) { 0 }
                animate(format, requireAvailable, data.text) { text, _ ->
                    CharacterFrames.marquee(text.size, data).map { (duration, range) ->
                        TimedItem(duration) { HudFrame(text.window(range.first, range.last - range.first + 1)) }
                    }
                }
            }

            "shine" -> {
                val data = ShineAnimation.DataSerializer.deserialize(node.data)

                // Legacy codes attach to the next visible character.
                fun style(prefix: String) = format.parseComponent(prefix.color() + "x", namedStyles).compact().style()
                val primary = style(data.primaryColor)
                val secondary = style(data.secondaryColor)
                animate(format, requireAvailable, data.text) { text, _ ->
                    CharacterFrames.shine(text.size, data, EffectFrames::shine).map { (duration, highlight) ->
                        TimedItem(duration) {
                            val result = Component.text()
                            text.forEachIndexed { offset, character ->
                                val base = if (offset in highlight) secondary else primary
                                result.append(character.style(base.merge(character.style())))
                            }
                            HudFrame(result.asComponent().compact())
                        }
                    }
                }
            }

            "gradient", "cgradient" -> {
                val data = ColorGradientAnimation.DataSerializer(gradients).deserialize(node.data)
                val clamped = node.id.equals("cgradient", true)
                val timing = data.timing ?: Timing.createStatic(50u)
                animate(format, requireAvailable, data.text) { text, loop ->
                    gradientFrames(data, clamped, timing, format, text, loop)
                }
            }

            else -> null
        }
    }

    // Resolve insertions as components before measuring the text. A variable can
    // change its length between iterations, so each pass takes its own snapshot.
    private fun animate(
        format: TextFormat,
        requireAvailable: Boolean,
        source: String,
        frames: (List<Component>, Boolean) -> List<TimedItem<() -> HudFrame>>,
    ): CharacterAnimation {
        if ('%' !in source && !iconReference.containsMatchIn(source)) {
            val text = format.parseComponent(source, namedStyles).characters()
            val cycle by lazy { SharedCharacterCycle(frames(text, true)) }
            return CharacterAnimation { _, loop -> if (loop) cycle.frames else frames(text, false) }
        }
        val line = IntermediaryParsedAnimationLine(Timing.default, source)
        val template = parse(line, format, requireAvailable, line.parseVariables())
        return CharacterAnimation(readsPlayer = true) { context, loop ->
            val value = checkNotNull(template.firstFrame(context)).render(format, context)
            frames(value.characters(), loop)
        }
    }

    private fun motionAnimation(
        motion: Motion,
        data: String?,
        format: TextFormat,
        requireAvailable: Boolean,
        persistent: Boolean,
        timing: Timing,
    ): TimelineAnimation<PlayerContext, HudFrame> {
        val spec = MotionSpec(motion.id, data ?: motion.example)
        val renderer = MotionRenderer(spec)
        if (motion == Motion.SPINNER) renderer.spinner(format, requireAvailable)?.let { return it }
        val base = animate(format, requireAvailable, spec.source) { text, _ -> renderer.render(text) }
        if (!persistent || motion !in setOf(Motion.COUNTER, Motion.ODOMETER, Motion.PROGRESS)) return base
        return renderer.liveNumber(motion, base, timing, format, requireAvailable)
    }

    private fun gradientFrames(
        data: ColorGradientAnimation.Data,
        clamped: Boolean,
        timing: Timing,
        format: TextFormat,
        text: List<Component>,
        loop: Boolean,
    ): List<TimedItem<() -> HudFrame>> {
        val colors = when {
            clamped -> data.gradient.textColors(loop, text.size + 1)
            loop -> data.gradient.radialTextColors
            else -> data.gradient.textColors
        }
        val values = if (data.separator.isEmpty()) {
            text
        } else {
            text.map {
                format.compose(data.separator + "<tm_0>", listOf(it), namedStyles)
            }
        }
        return colors.indices.map { index ->
            TimedItem(timing) {
                val result = Component.text()
                values.forEachIndexed { offset, character ->
                    result.append(character.colorIfAbsent(colors[EffectFrames.gradient(index, offset, colors.size)]))
                }
                HudFrame(result.asComponent().compact())
            }
        }
    }

    private inner class MotionRenderer(private val spec: MotionSpec) {
        private fun styledFrame(text: List<Component>, frame: MotionLine): HudFrame {
            val result = Component.text()
            for (glyph in frame) {
                val original = text.getOrNull(glyph.source) ?: Component.text(glyph.text)
                val color = glyph.rgb
                var styled = if (color == null || original !is TextComponent) {
                    original
                } else {
                    original.colorIfAbsent(TextColor.color(color))
                }
                if ('l' in spec.style) styled = styled.decorate(TextDecoration.BOLD)
                if ('o' in spec.style) styled = styled.decorate(TextDecoration.ITALIC)
                if ('n' in spec.style) styled = styled.decorate(TextDecoration.UNDERLINED)
                result.append(styled)
            }
            return HudFrame(result.asComponent().compact())
        }

        fun render(text: List<Component>, previous: Int? = null): List<TimedItem<() -> HudFrame>> {
            val glyphs = text.mapIndexed { index, component ->
                MotionGlyph((component as? TextComponent)?.content() ?: "<object>", index)
            }
            return MotionPlan(spec, glyphs, previous).frames { styledFrame(text, it) }
        }

        fun spinner(format: TextFormat, requireAvailable: Boolean): CharacterAnimation? {
            if ('%' !in spec.source || ';' !in spec.source) return null
            // Compile entries once. Separators inside placeholder arguments belong to the variable.
            val line = IntermediaryParsedAnimationLine(Timing.default, spec.source)
            val entries = mutableListOf(mutableListOf<Expression>())
            for (part in line.parseVariables()) {
                if (part !is Literal) {
                    entries.last().add(part)
                } else {
                    part.text.split(';').forEachIndexed { index, text ->
                        if (index > 0) entries.add(mutableListOf())
                        entries.last().add(Literal(text))
                    }
                }
            }
            if (entries.size > 1) {
                val templates = entries.map { parse(line, format, requireAvailable, it) }
                val plan = MotionPlan(spec, entries.indices.map { MotionGlyph("#", it) })
                val choices = plan.frames { it.single().source }.map { TimedItem(it.timing, it.item()) }
                return CharacterAnimation(readsFrame = true) { context, _ ->
                    var last = -1
                    var expires = Long.MIN_VALUE
                    var cached = HudFrame("")
                    choices.map { choice ->
                        TimedItem(choice.timing) {
                            val now = context.elapsedMilliseconds()
                            if (last != choice.item || now >= expires) {
                                val value = checkNotNull(templates[choice.item].firstFrame(context))
                                val text = value.render(format, context).characters()
                                cached = styledFrame(
                                    text,
                                    text.indices.map { i ->
                                        MotionGlyph("", i, spec.color(i.toDouble() / maxOf(1, text.lastIndex)))
                                    },
                                )
                                last = choice.item
                                expires = now + choice.timing.totalMilliseconds.toLong()
                            }
                            cached
                        }
                    }
                }
            }
            return null
        }

        fun liveNumber(
            motion: Motion,
            base: CharacterAnimation,
            timing: Timing,
            format: TextFormat,
            requireAvailable: Boolean,
        ): TimelineAnimation<PlayerContext, HudFrame> {
            val line = IntermediaryParsedAnimationLine(Timing.default, spec.source)
            val nodes = line.parseVariables()
            val variable = nodes.firstOrNull() as? Variable ?: return base
            if (nodes.size > 1 && (
                    motion != Motion.PROGRESS || nodes.size != 2 ||
                        (nodes[1] as? Literal)?.text?.matches(Regex(";[0-9]+")) != true
                    )
            ) {
                return base
            }
            val pipeline = variables.compilePipeline(variable, placeholders, recoverInvalidSteps = !requireAvailable) ?: return base
            val bound = pipeline.takeIf { it.direct }?.variable?.id
            fun number(context: PlayerContext): Int? {
                if (!pipeline.external) context.plugin.hudObserver?.lookup()
                val value = pipeline.resolve(context, format, hasOuterDefault = requireAvailable)
                if (requireAvailable) require(value.available)
                return value.number?.stripTrailingZeros()?.toPlainString()?.toIntOrNull() ?: value.display.trim().toIntOrNull()
            }
            val interval = pipeline.refreshKey?.let(placeholders.intervals::get) ?: TitleManagerDuration.seconds(1)
            return LiveNumberAnimation(base, timing, ::number, interval, bound, variable.data, spec.source.substringAfter('}', ""), ::render)
        }
    }
}
