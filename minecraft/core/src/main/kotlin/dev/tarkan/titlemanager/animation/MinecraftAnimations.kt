package dev.tarkan.titlemanager.animation

import dev.tarkan.titlemanager.animation.internal.CharacterFrames
import dev.tarkan.titlemanager.animation.internal.GradientArgument
import dev.tarkan.titlemanager.api.NamedGradient
import dev.tarkan.titlemanager.api.TitleManagerCoreApi
import dev.tarkan.titlemanager.engine.animation.AnimationDefinition
import dev.tarkan.titlemanager.engine.animation.AnimationEngine
import dev.tarkan.titlemanager.engine.animation.AnimationFrame
import dev.tarkan.titlemanager.engine.animation.FrameTimes
import dev.tarkan.titlemanager.engine.animation.PreparedAnimation
import dev.tarkan.titlemanager.engine.placeholder.AnimationCall
import dev.tarkan.titlemanager.engine.placeholder.Evaluation
import dev.tarkan.titlemanager.engine.placeholder.Literal
import dev.tarkan.titlemanager.engine.placeholder.Variable
import dev.tarkan.titlemanager.engine.placeholder.placeholder
import dev.tarkan.titlemanager.engine.text.RichStyle
import dev.tarkan.titlemanager.engine.text.RichText
import dev.tarkan.titlemanager.minecraft.expressions.MinecraftGrammar
import dev.tarkan.titlemanager.minecraft.formatting.MinecraftText
import dev.tarkan.titlemanager.minecraft.formatting.TextMode
import dev.tarkan.titlemanager.parser.IntermediaryParsedAnimationLine
import dev.tarkan.titlemanager.parser.IntermediaryParser
import dev.tarkan.titlemanager.parser.animation.serialization.IntAnimationDataSerializer
import dev.tarkan.titlemanager.time.TimedItem
import dev.tarkan.titlemanager.time.Timing

internal const val DEFAULT_MAX_EFFECT_FRAMES = 2_000

/** Prepare a snapshot for elapsed playback or seeking. Limit each countdown or extension separately. */
class MinecraftAnimations(private val mode: TextMode, private val engine: AnimationEngine, private val maxEffectFrames: Int) {
    constructor(mode: TextMode) : this(mode, AnimationEngine())
    constructor(mode: TextMode, engine: AnimationEngine) : this(mode, engine, DEFAULT_MAX_EFFECT_FRAMES)
    constructor(mode: TextMode, maxEffectFrames: Int) : this(mode, AnimationEngine(), maxEffectFrames)

    init {
        require(maxEffectFrames > 0) { "The effect frame limit must be positive." }
    }

    private val files = mutableMapOf<String, List<IntermediaryParsedAnimationLine>>()

    private val gradients = mutableMapOf<String, Pair<NamedGradient, Int>>()

    fun gradient(name: String, colors: NamedGradient, precision: Int) {
        require(precision > 0)
        gradients[name.lowercase()] = colors to precision
    }

    fun file(name: String, source: String) = file(name, source, MinecraftGrammar.LEGACY)

    fun file(name: String, source: String, grammar: MinecraftGrammar) {
        files[name.lowercase()] = IntermediaryParser(50u, grammar).parseText(source)
    }

    fun compile(source: String, loop: Boolean): AnimationDefinition = compile(source, loop, null)

    fun compile(source: String, loop: Boolean, inputs: Evaluation?): AnimationDefinition = compile(source, loop, inputs, MinecraftGrammar.LEGACY)

    fun compile(source: String, loop: Boolean, inputs: Evaluation?, grammar: MinecraftGrammar): AnimationDefinition {
        val frames = compileLine(IntermediaryParser(50u, grammar).parseLine(source), inputs, mutableSetOf(), loop).singleIterationRenderers(Unit, loop)
        require(frames.isNotEmpty()) { "An animation needs at least one frame." }
        if (frames.size == 1) {
            val value = AnimationFrame(frames.single().item(), null)
            return AnimationDefinition {
                PreparedAnimation { elapsed ->
                    require(elapsed >= 0)
                    value
                }
            }
        }
        return AnimationDefinition {
            val times = FrameTimes(LongArray(frames.size) { frames[it].timing.totalMilliseconds.toLong() })
            val repeat = loop && frames.last().timing != Timing.never
            PreparedAnimation { elapsed ->
                val selected = frames[times.indexAt(elapsed, repeat)]
                AnimationFrame(selected.item(), times.remainingMillis(elapsed, repeat))
            }
        }
    }

    private fun compileLine(
        line: IntermediaryParsedAnimationLine,
        inputs: Evaluation?,
        path: MutableSet<String>,
        loop: Boolean,
        argument: Boolean = false,
    ): TimelineAnimation<Unit, RichText> {
        val nodes = if (argument) line.parseVariables() else line.parse()
        val literal = nodes.singleOrNull() as? Literal
        if (literal != null) return StaticAnimation(TimedItem(line.timing, MinecraftText.parse(literal.text, mode)))
        val parts = nodes.map { node ->
            when (node) {
                is Literal -> StaticAnimation<Unit, List<Part>>(TimedItem(line.timing, listOf(Part(node.text))))

                is Variable -> StaticAnimation<Unit, List<Part>>(TimedItem(line.timing, listOf(Part(value = node.read(inputs)))))

                is AnimationCall if node.id.equals("cycle", true) && "cycle" !in files -> {
                    val data = GradientArgument(node.data, cycle = true)
                    val (colors, precision) = palette(data)
                    val codes = colors.sampleColors(precision, loop)
                    val timing = data.timing ?: Timing.createStatic(50u)
                    StaticAnimation<Unit, List<Part>>(codes.map { TimedItem(timing, listOf(Part(it))) })
                }

                is AnimationCall -> effect(node, line, inputs, path, loop).mapFrames { listOf(Part(value = it)) }

                else -> error("Unsupported expression")
            }
        }
        val mode = mode
        return ParallelAnimation(parts, List<Part>::plus).mapFrames { frame ->
            val values = mutableListOf<RichText>()
            val markup = buildString {
                for (part in frame) {
                    if (part.value == null) {
                        append(part.source)
                    } else {
                        append("<tm_${values.size}>")
                        values.add(part.value)
                    }
                }
            }
            MinecraftText.parse(markup, mode, values.toTypedArray())
        }
    }

    private class Part(val source: String = "", val value: RichText? = null)

    private fun palette(data: GradientArgument) = requireNotNull(gradients[data.name.lowercase()]) {
        "No gradient with name '${data.name}' found"
    }

    private fun Variable.read(inputs: Evaluation?) = requireNotNull(inputs?.display(placeholder(id, data))) {
        "Missing value for '$id'."
    }

    private fun effect(
        node: AnimationCall,
        line: IntermediaryParsedAnimationLine,
        inputs: Evaluation?,
        path: MutableSet<String>,
        loop: Boolean,
    ): TimelineAnimation<Unit, RichText> {
        val name = node.id.lowercase()
        files[name]?.let { lines ->
            require(path.add(name)) { "Circular animation reference '$name'." }
            return FrameSequence(lines.map { compileLine(it, inputs, path, loop) }).also { path.remove(name) }
        }
        fun content(source: String) = compileLine(line.copy(text = source), inputs, path, loop, argument = true).firstFrame(Unit) ?: RichText()
        Motion.byId[name]?.let { motion ->
            val spec = MotionSpec(name, node.data ?: motion.example)
            return motionFrames(spec, content(spec.source))
        }
        return when (name) {
            "gradient", "cgradient" -> {
                val data = GradientArgument(node.data, cycle = false)
                gradientFrames(data, content(data.text), name == "cgradient", loop)
            }

            "countdown" -> countdown(node.data)

            "shine" -> {
                val data = ShineAnimation.DataSerializer.deserialize(node.data)
                shineFrames(data, content(data.text))
            }

            "marquee" -> {
                val data = MarqueeAnimation.DataSerializer.deserialize(node.data) { 0 }
                val units = content(data.text).graphemes()
                StaticAnimation<Unit, IntRange>(CharacterFrames.marquee(units.size, data)).mapFrames { range ->
                    RichText(children = range.map { units[it % units.size] })
                }
            }

            "text_write", "text_delete" -> {
                val content = content(node.data.orEmpty())
                val reveal = engine.define("titlemanager:typewriter", content, 1000)
                val order = CharacterFrames.reveal(content.graphemes().size, name == "text_delete")
                StaticAnimation<Unit, Int>(order).mapFrames { reveal.frameAt(it * 1000L).content }
            }

            else -> extension(engine.define(name, content(node.data.orEmpty()), 1000))
        }
    }

    private fun gradientFrames(data: GradientArgument, text: RichText, clamped: Boolean, loop: Boolean): TimelineAnimation<Unit, RichText> {
        val (palette, precision) = palette(data)
        val units = text.graphemes().map {
            if (data.separator.isEmpty()) it else MinecraftText.parse(data.separator + "<tm_0>", mode, arrayOf(it))
        }
        val colors = palette.sampleRgbColors(if (clamped) units.size + 1 else precision, loop)
            .map { RichStyle().withColor("#" + it.toString(16).padStart(6, '0')) }
        val timing = data.timing ?: Timing.createStatic(50u)
        return StaticAnimation<Unit, Int>(colors.indices.map { TimedItem(timing, it) }).mapFrames { index ->
            RichText(
                children = units.mapIndexed { offset, unit ->
                    RichText(style = colors[(index + offset) % colors.size], children = listOf(unit))
                },
            )
        }
    }

    private fun shineFrames(data: ShineAnimation.Data, text: RichText): TimelineAnimation<Unit, RichText> {
        val units = text.graphemes()
        fun style(prefix: String) = MinecraftText.parse(TitleManagerCoreApi.translateLegacyColorCodes(prefix) + "x", mode).runs().last().style
        val primary = style(data.primaryColor)
        val secondary = style(data.secondaryColor)
        return StaticAnimation<Unit, IntRange>(CharacterFrames.shine(units.size, data)).mapFrames { highlight ->
            RichText(
                children = units.mapIndexed { index, unit ->
                    RichText(style = if (index in highlight) secondary else primary, children = listOf(unit))
                },
            )
        }
    }

    private fun countdown(data: String?): TimelineAnimation<Unit, RichText> {
        val count = IntAnimationDataSerializer.deserialize(data) ?: 0
        require(count in 1..maxEffectFrames) { "A countdown needs 1 to $maxEffectFrames steps." }
        return CountdownAnimation<Unit>(count).mapFrames { RichText(it) }
    }

    // A file needs finite boundaries to concatenate effects. Store offsets only, without
    // retaining every expanded frame. Hold the final sample for one step before advancing.
    private fun extension(definition: AnimationDefinition): TimelineAnimation<Unit, RichText> {
        val prepared = definition.prepare()
        val offsets = buildList {
            var elapsed = 0L
            while (true) {
                require(size < maxEffectFrames) { "A file effect must finish within $maxEffectFrames frames." }
                val next = prepared.frameAt(elapsed).remainingMillis
                val duration = next ?: 1000L
                require(duration <= UInt.MAX_VALUE.toLong()) { "Frame exceeds Minecraft timing range." }
                add(TimedItem(Timing.createStatic(duration.toUInt()), elapsed))
                if (next == null) break
                elapsed += duration
            }
        }
        return StaticAnimation<Unit, Long>(offsets).mapFrames { prepared.frameAt(it).content }
    }
}

private fun motionFrames(spec: MotionSpec, content: RichText): TimelineAnimation<Unit, RichText> {
    val units = content.graphemes()
    val glyphs = units.mapIndexed { index, unit ->
        MotionGlyph(if (unit.element == null) unit.plainText() else "<object>", index)
    }
    val plan = MotionPlan(spec, glyphs)
    val frames = plan.frames { line ->
        RichText(
            children = line.map { glyph ->
                val original = units.getOrNull(glyph.source) ?: RichText(glyph.text)
                var style = RichStyle()
                if (original.element == null) glyph.rgb?.let { style = style.withColor("#" + it.toString(16).padStart(6, '0')) }
                if ('l' in spec.style) style = style.withBold(true)
                if ('o' in spec.style) style = style.withItalic(true)
                if ('n' in spec.style) style = style.withUnderlined(true)
                RichText(style = style, children = listOf(original))
            },
        )
    }
    return StaticAnimation<Unit, () -> RichText>(frames).mapFrames { it() }
}
