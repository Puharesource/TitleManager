package dev.tarkan.titlemanager.minecraft.formatting

import dev.tarkan.titlemanager.engine.text.RichText
import kotlin.math.roundToInt

internal fun interface Paint {
    fun sample(index: Int, size: Int): Int
}

internal fun Tag.paint(): Paint? = when (name) {
    "gradient" -> gradient(args)
    "rainbow" -> rainbow(args.firstOrNull().orEmpty())
    else -> null
}

private fun gradient(arguments: List<String>): Paint? {
    val phase = arguments.lastOrNull()?.toDoubleOrNull()
    if (phase != null && phase !in -1.0..1.0) return null
    val stops = if (phase == null) arguments else arguments.dropLast(1)
    if (stops.size == 1) return null
    val colors = stops.ifEmpty { listOf("white", "black") }.map { rgb(color(it) ?: return null) }
    val reverse = phase != null && phase < 0
    val ramp = if (reverse) colors.reversed() else colors
    val offset = ((phase ?: 0.0) + if (reverse) 1 else 0) * ramp.lastIndex
    return Paint { index, size ->
        val position = index * (ramp.lastIndex.toDouble() / (size - 1).coerceAtLeast(1)) + offset
        val left = position.toInt()
        val a = ramp[left % ramp.size]
        val b = ramp[(left + 1) % ramp.size]
        val amount = position.toFloat() - left
        fun mix(shift: Int): Int {
            val start = (a shr shift) and 255
            val end = (b shr shift) and 255
            return (start + (end - start) * amount).roundToInt() shl shift
        }
        mix(16) or mix(8) or mix(0)
    }
}

private fun rainbow(argument: String): Paint? {
    val reverse = argument.startsWith('!')
    val phase = argument.removePrefix("!").ifEmpty { "0" }.toIntOrNull() ?: return null
    return Paint { index, size ->
        val pos = if (reverse) size - index - 1 else index
        val hue = ((pos.toFloat() / size + phase / 10.0) % 1).toFloat() * 6
        val sector = hue.toInt()
        val up = ((hue - sector) * 255).toInt()
        val down = ((1 - (hue - sector)) * 255).toInt()
        when (sector) {
            0 -> 0xff0000 or (up shl 8)
            1 -> (down shl 16) or 0xff00
            2 -> 0xff00 or up
            3 -> (down shl 8) or 0xff
            4 -> (up shl 16) or 0xff
            else -> 0xff0000 or down
        }
    }
}

private val namedColors = palette.entries.associate { (name, value) -> value to name }

private fun Paint.color(index: Int, size: Int): String {
    val value = sample(index, size)
    return namedColors[value] ?: "#" + value.toString(16).padStart(6, '0').uppercase()
}

private fun String.nextPoint(offset: Int) = if (this[offset].isHighSurrogate() && getOrNull(offset + 1)?.isLowSurrogate() == true) {
    offset + 2
} else {
    offset + 1
}

private fun RichText.points(): Int {
    if (element != null) return 1
    var offset = 0
    var count = 0
    while (offset < text.length) {
        offset = text.nextPoint(offset)
        count++
    }
    return count
}

// Adventure samples MiniMessage at code points. Reveals still segment the result into graphemes.
internal fun Paint.apply(runs: MutableList<RichText>, start: Int) {
    val body = runs.subList(start, runs.size)
    val size = body.sumOf { it.points() }
    val output = mutableListOf<RichText>()
    var index = 0
    for (run in body) {
        when {
            run.style.color != null -> {
                output.add(run)
                index += run.points()
            }

            run.element != null -> output.add(RichText(style = run.style.withColor(color(index++, size)), element = run.element))

            else -> {
                var offset = 0
                var from = 0
                var current = color(index++, size)
                while (offset < run.text.length) {
                    offset = run.text.nextPoint(offset)
                    if (offset == run.text.length) break
                    val next = color(index++, size)
                    if (current != next) {
                        output.add(RichText(run.text.substring(from, offset), run.style.withColor(current)))
                        from = offset
                        current = next
                    }
                }
                output.add(RichText(run.text.substring(from), run.style.withColor(current)))
            }
        }
    }
    body.clear()
    runs.addAll(output)
}
