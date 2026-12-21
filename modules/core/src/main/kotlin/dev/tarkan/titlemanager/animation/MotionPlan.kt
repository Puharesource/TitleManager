package dev.tarkan.titlemanager.animation

import dev.tarkan.titlemanager.time.TimedItem
import dev.tarkan.titlemanager.time.Timing
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** A source index lets the component renderer reuse the original styled grapheme or object. */
data class MotionGlyph(val text: String, val source: Int = -1, val rgb: Int? = null)
typealias MotionLine = List<MotionGlyph>

class MotionPlan(private val spec: MotionSpec, private val text: MotionLine, private val previous: Int? = null) {
    private val parts = buildList {
        var start = 0
        text.forEachIndexed { index, glyph ->
            if (glyph.text == ";") {
                add(text.subList(start, index))
                start = index + 1
            }
        }
        add(text.subList(start, text.size))
    }
    private val words = text.indices.filter { text[it].text.isBlank() } + text.size
    private val numbers = parts.map { part ->
        part.joinToString("") { it.text }.trim().toIntOrNull()?.coerceIn(-999999999, 999999999) ?: 0
    }
    private val start = if (parts.size == 1) previous ?: 0 else numbers.first()
    private val end = numbers.last()
    private val width = spec.width
    private val longest = parts.maxOf { it.size }

    // Reserve the same number of frames for every message, even at the timeline cap.
    private val tickerPeriod = minOf(longest + 7, 128 / parts.size)
    private val decorated = setOf("split", "scramble", "decode", "enchanting", "glitch", "dissolve", "loot", "flipboard")

    init {
        require(text.size <= 256) { "A motion supports up to 256 visible characters" }
    }

    private fun length(effect: String): Int = when (effect) {
        "words" -> words.size + 1
        "typewriter" -> text.size * 2 + 9
        "bounce" -> (text.size - width).coerceAtLeast(0) * 2 + 9
        "split", "morph" -> longest + 3
        "scramble", "decode", "enchanting", "flipboard" -> text.size + 9
        "transfer", "mining", "projectile" -> width + 5
        "regen" -> end.coerceIn(1, 24) + 1
        "spinner" -> if (parts.size > 1) parts.size else text.size
        "ticker" -> parts.size * tickerPeriod.also { require(it > 0) { "A ticker supports up to 128 messages" } }
        "timer" -> end.coerceIn(1, 120) + 1
        "roulette" -> 24
        else -> 32
    }.coerceIn(2, 128)

    /** Store only timing and coordinates here. Skipped frames never build components. */
    fun <T> frames(render: (MotionLine) -> T): List<TimedItem<() -> T>> {
        val size = spec.phases.sumOf { length(it.first()) } * spec.repeats
        require(size <= 512 && size * maxOf(text.size, width) <= 24576) { "Shorten this motion or reduce repeats" }
        return buildList {
            repeat(spec.repeats) {
                for (phase in spec.phases) {
                    val effect = phase.first()
                    val count = length(effect)
                    repeat(count) { i ->
                        val index = if (spec.reverse && effect !in directional) count - i - 1 else i
                        val step = when (effect) {
                            "timer" -> 20
                            "roulette" -> spec.ticks + (12 * (i.toDouble() / (count - 1)).pow(4)).roundToInt()
                            "words" -> 4 * spec.ticks
                            "spinner" -> 3 * spec.ticks
                            else -> spec.ticks
                        }
                        val delay = if (isEmpty()) spec.delay else 0
                        val hold = if (i == count - 1 && effect !in loops) spec.hold else 0
                        add(
                            TimedItem(Timing.createStatic(((step + hold + delay) * 50).toUInt())) {
                                render(frame(phase, index, count))
                            },
                        )
                    }
                }
            }
        }
    }

    private fun frame(phase: List<String>, index: Int, count: Int): MotionLine {
        val t = index.toDouble() / (count - 1)
        val effect = phase.first()
        // Ease the wipe within a message, so easing can never skip a message.
        val progress = if (effect == "ticker") (index % tickerPeriod).toDouble() / maxOf(1, tickerPeriod - 1) else t
        val p = when (spec.easing) {
            "in" -> progress * progress
            "out" -> 1 - (1 - progress).pow(2)
            "smooth" -> progress * progress * (3 - 2 * progress)
            else -> progress
        }
        val step = if (effect == "ticker") index else (p * (count - 1)).roundToInt()
        val lighting = effect in Motion.lighting
        val base = if (lighting) text else transform(effect, p, step, count)
        val lights = if (lighting) phase else phase.drop(1)
        return base.mapIndexed { i, glyph ->
            val x = i.toDouble() / maxOf(1, base.lastIndex)
            var rgb = glyph.rgb ?: spec.color(x)
            for (light in lights) {
                val wave = p * (count - 1) / count
                val distance = abs(2 * x - 1)
                val seed = noise(i)
                val power = when (light) {
                    "pulse", "cycle" -> {
                        rgb = spec.color(swell(wave))
                        0.0
                    }

                    "gradient", "wave" -> {
                        rgb = spec.color(swell(wave - x * 0.65))
                        0.0
                    }

                    "aurora" -> {
                        rgb = spec.color(swell(wave - distance * 0.55))
                        0.0
                    }

                    "flare" -> bell(distance - (1.7 * p - 0.35), 0.32)

                    "shine" -> bell(x - (1.5 * p - 0.25), 0.23)

                    "sparkle" -> swell(wave + seed).pow(18)

                    "comet" -> {
                        val tail = p * 1.8 - 0.12 - x
                        if (tail < 0) bell(tail, 0.09) else exp(-tail * 6)
                    }

                    "embers" -> {
                        rgb = spec.color(0.1 + 0.65 * swell(wave * 2 + seed) * swell(wave - x))
                        swell(3 * wave + seed).pow(10) * 0.6
                    }

                    "ripple" -> swell(wave * 2 - distance * 1.3).pow(3)

                    "heartbeat" -> bell(p - 0.18, 0.11) + 0.82 * bell(p - 0.4, 0.12)

                    "lightning" -> {
                        val arrival = 0.13 + 0.12 * distance + 0.12 * seed
                        if (p < arrival) 0.0 else exp(-7 * (p - arrival))
                    }

                    else -> 0.0
                }
                rgb = brighten(rgb, power)
            }
            if (effect in decorated && glyph.source >= 0) {
                rgb = brighten(rgb, bell(1.45 * p - 0.2 - x, 0.18))
            }
            glyph.copy(rgb = if (spec.intensity == 1.0) rgb else mix(spec.color(x), rgb, spec.intensity))
        }
    }

    private fun transform(effect: String, p: Double, step: Int, count: Int): MotionLine {
        val n = text.size
        val position = (n * p).roundToInt()
        val last = count - 1
        return when (effect) {
            "typewriter" -> {
                val shown = min(n, (min(step, last - step) * n / max(1, (last - 8) / 2)))
                text.take(shown) + if (spec.cursor) listOf(MotionGlyph(if (step % 8 < 5) "_" else " ")) else emptyList()
            }

            "split" -> {
                val from = (n - position) / 2
                text.subList(from, from + position)
            }

            "words" -> text.take(words.getOrNull(step - 1) ?: if (step == 0) 0 else n)

            "dissolve" -> text.mapIndexed { i, g ->
                val loss = if (spec.phases.size > 1) p else swell(p)
                if (noise(i) >= loss) g else MotionGlyph(" ")
            }

            "bounce" -> {
                val range = (n - width).coerceAtLeast(0)
                text.drop(((min(step, last - step) - 2).coerceAtLeast(0) * range / max(1, last / 2 - 4)).coerceAtMost(range)).take(width)
            }

            "morph" -> {
                val a = parts.first()
                val b = parts.last()
                val split = (p * longest).roundToInt()
                b.take(split) + a.drop(split)
            }

            "scramble", "flipboard", "glitch", "decode", "enchanting" -> text.mapIndexed { i, glyph ->
                val gap = i - (p * (n + 8) - 7)
                when {
                    glyph.text.isBlank() || glyph.text.startsWith("<") -> glyph

                    effect == "glitch" -> if (step in 5..7 || step in 19..20) {
                        if (noise(i + step) < 0.5) {
                            glyph.copy(rgb = 0xff478f)
                        } else {
                            MotionGlyph(symbol(i, step), rgb = 0x71fff2)
                        }
                    } else {
                        glyph
                    }

                    gap <= 0 || (effect == "decode" && gap > 2.0) -> glyph

                    effect == "flipboard" -> {
                        val target = glyph.text.first().uppercaseChar().code - 65
                        MotionGlyph(('A' + (target - ceil(gap).toInt()).mod(26)).toString())
                    }

                    effect == "enchanting" -> MotionGlyph("ϟΔΨΩλΣФЖ"[(i * 3 + step / 2) % 8].toString())

                    else -> MotionGlyph(symbol(i, if (effect == "decode") 0 else step))
                }
            }

            "counter", "odometer" -> {
                val number = (start + (end.toDouble() - start) * p).roundToInt().toString()
                number.mapIndexed { i, c ->
                    val turns = ((number.length - i) * 2 + 5).coerceAtMost(last)
                    if (effect == "odometer" && step in 1 until turns && c.isDigit()) {
                        MotionGlyph(('0' + (step + i * 7) % 10).toString())
                    } else {
                        MotionGlyph(c.toString())
                    }
                }
            }

            "timer" -> {
                val value = last - step
                listOf(
                    MotionGlyph(
                        value.toString(),
                        rgb = when {
                            value <= 3 -> 0xff6868
                            value <= 5 -> 0xffd24b
                            else -> 0x72ffa9
                        },
                    ),
                )
            }

            "progress" -> {
                val maximum = if (parts.size == 1) 100 else max(1, end)
                val target = numbers.first().coerceIn(0, maximum)
                val initial = (previous ?: 0).coerceIn(0, maximum)
                val filled = ((initial + (target - initial) * p) / maximum * width).roundToInt()
                List(width) { i -> MotionGlyph("|", rgb = if (i < filled) spec.color(i.toDouble() / width) else 0x69667f) }
            }

            "equalizer" -> List(width) { i ->
                val level = (swell(p * (2 + i % 2) + noise(i)) * 7).roundToInt()
                MotionGlyph("▁▂▃▄▅▆▇█"[level].toString(), rgb = spec.color(level / 7.0))
            }

            "radar" -> {
                val center = (swell(p) * (width - 1)).roundToInt()
                List(width) { i ->
                    val marked = i in numbers
                    MotionGlyph(
                        if (marked) "+" else "-",
                        rgb = when {
                            i == center -> 0xffffff
                            marked && abs(center - i) < 3 -> 0xffce56
                            else -> if (marked) 0xad658c else 0x427b79
                        },
                    )
                }
            }

            "roulette", "spinner" -> {
                val reel = if (parts.size > 1) parts else text.map { listOf(it) }
                if (reel.isEmpty()) return emptyList()
                val choice = if (effect == "roulette") (step - last - 1).mod(reel.size) else step % reel.size
                val selected = reel[choice]
                if (effect == "roulette") listOf(MotionGlyph("» ")) + selected + MotionGlyph(" «") else selected
            }

            "ticker" -> {
                val part = step / tickerPeriod
                val shift = max(0, (p * (longest + 6)).roundToInt() - 5)
                fun line(i: Int) = parts[i % parts.size].let { it + List(longest - it.size) { MotionGlyph(" ") } }
                line(part).drop(shift) + line(part + 1).take(shift)
            }

            "transfer", "projectile", "mining" -> {
                val at = (p * (width + 2) - 1).roundToInt().coerceIn(0, width)
                val body = buildList {
                    for (i in 0..width) {
                        when {
                            i == at && effect == "projectile" && step >= last - 1 ->
                                add(MotionGlyph(if (step == last) "+" else "*", rgb = 0xffdd66))

                            i == at -> addAll(if (spec.reverse) text.asReversed() else text)

                            effect == "mining" -> add(MotionGlyph(if (i < at) " " else "■", rgb = 0x9ca5c3))

                            else -> add(
                                MotionGlyph(
                                    if (spec.reverse) "«" else "»",
                                    rgb = when (at - i) {
                                        1 -> 0xffffff
                                        2 -> spec.color(0.3)
                                        3 -> spec.color(0.0)
                                        else -> 0x635b7a
                                    },
                                ),
                            )
                        }
                    }
                }
                if (spec.reverse) body.reversed() else body
            }

            "regen" -> List(last) { i ->
                MotionGlyph(
                    "♥",
                    rgb = when {
                        i == step - 1 && step < last -> 0xffffff
                        i < step -> 0xff4358
                        else -> 0x58475e
                    },
                )
            }

            "shuffle" -> {
                val offset = ((last - step) * (last - step) / 64)
                parts.indices.flatMap { parts[(it + offset) % parts.size] }
            }

            "loot" -> when {
                step < 15 -> List(minOf(5, maxOf(n, 1))) { MotionGlyph(symbol(it, step / 3)) }
                step < 18 -> listOf(MotionGlyph("*", rgb = 0xffffff))
                else -> text
            }

            else -> text
        }
    }

    private fun symbol(i: Int, step: Int) = spec.symbols[(i * 17 + step * 3) % spec.symbols.length].toString()
    private fun noise(i: Int) = ((i * 131 + 19) * (i * 7 + 37) % 997) / 997.0
    private fun swell(x: Double) = (1 - cos(2 * PI * x)) / 2
    private fun bell(x: Double, radius: Double) = (1 - abs(x) / radius).coerceAtLeast(0.0).pow(2)
    private fun brighten(color: Int, fraction: Double) = mix(color, 0xffffff, fraction)
    private fun mix(a: Int, b: Int, t: Double): Int {
        fun channel(bit: Int): Int {
            val x = (a shr bit) and 255
            val y = (b shr bit) and 255
            return (x + (y - x) * t).roundToInt() shl bit
        }
        return channel(16) or channel(8) or channel(0)
    }

    companion object {
        private val directional = setOf("mining", "projectile", "transfer")
        private val loops = Motion.lighting + setOf("spinner", "ticker", "equalizer", "radar", "glitch")
    }
}
