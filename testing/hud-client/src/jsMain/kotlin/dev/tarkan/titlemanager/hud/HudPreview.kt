@file:OptIn(ExperimentalJsExport::class)

package dev.tarkan.titlemanager.hud

import dev.tarkan.titlemanager.api.TitleManagerCoreApi
import dev.tarkan.titlemanager.engine.animation.internal.EffectFrames
import dev.tarkan.titlemanager.engine.color.Gradient
import dev.tarkan.titlemanager.engine.text.graphemeEnds
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt

/** One illustrative frame. The caller supplies sample values, never a server or a replay. */
@JsExport
class HudPreview {
    private val client = Client("1.21.11")

    fun welcome(title: String, subtitle: String) {
        client.applyHud(TitlePacket.Subtitle(subtitle))
        client.applyHud(TitlePacket.Title(title))
    }

    fun actionbar(text: String) = client.applyHud(ActionbarPacket(text, null))

    fun sidebar(title: String, rows: Array<String>, values: Array<String>? = null) {
        require(values == null || rows.size == values.size)
        client.applyHud(SidebarPacket.Objective("preview", 0, title, ScoreFormat.Blank))
        rows.forEachIndexed { index, text ->
            val format = values?.get(index)?.takeIf { it.isNotEmpty() }?.let { ScoreFormat.Fixed(it) }
            client.applyHud(SidebarPacket.Score("row$index", "preview", rows.size - index, text, format))
        }
        client.applyHud(SidebarPacket.Display(1, "preview"))
    }

    fun bossBar(text: String, progress: Double, color: String, style: String = "solid") {
        val bar = BossBar(
            "preview",
            text,
            progress.coerceIn(0.0, 1.0).toFloat(),
            color.uppercase(),
            style.uppercase().replace('-', '_'),
            BossBarEffects(),
        )
        client.applyHud(BossBarPacket.Add(bar))
    }

    fun playerList(header: String, footer: String, names: Array<String>, latency: IntArray) {
        require(names.size == latency.size)
        client.playerListOpen = true
        client.applyHud(PlayerListPacket.HeaderFooter(header, footer))
        client.applyHud(
            PlayerListPacket.Add(
                names.indices.associate {
                    names[it] to ListedPlayer(names[it], latency[it])
                },
            ),
        )
    }

    val title get() = client.title
    val subtitle get() = client.subtitle
    val action get() = client.actionbar
    val boardTitle get() = client.sidebar?.title
    val rows get() = client.sidebar?.rows?.map { it.text }?.toTypedArray()
    val rowValues get() = client.sidebar?.rows?.map { it.value }?.toTypedArray()
    val barText: String? get() = client.bossBars.firstOrNull()?.text
    val barColor: String? get() = client.bossBars.firstOrNull()?.color
    val barSegments get() = client.bossBars.firstOrNull()?.segments
    val progress: Float? get() = client.bossBars.firstOrNull()?.progress
    val header get() = client.playerList?.header
    val footer get() = client.playerList?.footer
    val players get() = client.playerList?.columns?.flatten()?.map { it.name }?.toTypedArray()
    val ping get() = client.playerList?.columns?.flatten()?.map { it.ping }?.toIntArray()
}

private const val SWEEP_FRAMES = 30
private const val LIGHT_RADIUS = 3.5
private const val FILE_CHARACTERS = 10_000

// Ease the edges into each letter's own colour. Never replace a neighbouring letter with yellow.
private fun shineColor(rgb: Int, distance: Double, radius: Double): String {
    val light = (1 + cos(PI * (distance / radius).coerceIn(-1.0, 1.0))) / 2
    return TitleManagerCoreApi.legacyRgbIntColorCode(EffectFrames.brighten(rgb, light))
}

// Swap only letters with the same advance as the cipher alphabet in the bundled Minecraft font.
private fun cipherGlyph(glyph: String, index: Int): String {
    val letter = glyph.singleOrNull() ?: return glyph
    if (letter !in 'a'..'z' && letter !in 'A'..'Z' && letter !in '0'..'9') return glyph
    if (letter in "ilftkI") return glyph
    val alphabet = "AK7N3VM9X5"
    return alphabet[(index * 3 + letter.code) % alphabet.length].toString()
}

private fun previewSteps(motion: String, size: Int) = when (motion) {
        "Still" -> 1
        "Type" -> size * 2 + 8
        "Wave" -> 32
        "Aurora" -> 40
        "Shine" -> SWEEP_FRAMES + 2
        "Flare" -> 36
        "Decode" -> size + 14
        "Pulse" -> 32
        else -> error("Unknown motion")
    }

private class GlyphPreview(
    private val text: String,
    colors: Array<String>,
    space: String,
    private val motion: String,
    private val format: String,
    private val splitAt: Int,
) {
    private val ends = graphemeEnds(text)
    private val glyphs = ends.mapIndexed { i, end -> text.substring(if (i == 0) 0 else ends[i - 1], end) }
    private val sampler = Gradient(colors, space)
    // Two pairs of stops can colour adjacent words independently under one highlight.
    private val split = splitAt in 1..glyphs.lastIndex && colors.size == 4
    private val rgb = IntArray(glyphs.size) { i ->
        val position = when {
            !split -> i.toDouble() / maxOf(1, glyphs.lastIndex)
            i < splitAt -> i.toDouble() / maxOf(1, splitAt - 1) / 3
            else -> (2 + (i - splitAt).toDouble() / maxOf(1, glyphs.lastIndex - splitAt)) / 3
        }
        sampler.sampleRgb(position)
    }
    private val stops = rgb.map(TitleManagerCoreApi::legacyRgbIntColorCode)
    val steps = previewSteps(motion, glyphs.size)

    // Budget one RGB code and formatting per grapheme plus timing and newline. For longer
    // names sample fewer positions across the whole loop, keeping its duration and endpoints.
    private val perLine = text.length + (14 + format.length) * if (motion == "Pulse") 1 else glyphs.size
    val count = minOf(steps, FILE_CHARACTERS / (perLine + 12))
    // On a sparsely sampled long name, keep adjacent highlights overlapping.
    private val radius = maxOf(if (motion == "Decode") 4.0 else LIGHT_RADIUS, glyphs.size * 2.0 / count)
    private fun sample(t: Double) = TitleManagerCoreApi.legacyRgbIntColorCode(sampler.sampleRgb(t))

    fun line(phase: Double, progress: Double, step: Double): String {
        return if (motion == "Pulse") {
            sample((1 - cos(2 * PI * phase)) / 2) + format + text
        } else {
            buildString {
                // Type holds the complete title at the seam and erases by whole graphemes.
                val visible = if (motion == "Type") {
                    EffectFrames.reveal(abs(step - (steps - 1) / 2.0).toLong() + 1, glyphs.size)
                } else {
                    glyphs.size
                }
                for (i in 0 until visible) {
                    val glyph = glyphs[i]
                    var letter = glyph
                    val color = when (motion) {
                        "Shine" -> {
                            val center = EffectFrames.sweepCenter(progress, glyphs.lastIndex.toDouble(), radius)
                            shineColor(rgb[i], i - center, radius)
                        }

                        "Flare" -> {
                            // The light opens out from the middle, with four still steps at each end.
                            val travel = ((step - 4) / (steps - 9)).coerceIn(0.0, 1.0)
                            val middle = if (split) splitAt - 0.5 else glyphs.lastIndex / 2.0
                            val reach = maxOf(middle, glyphs.lastIndex - middle)
                            val front = EffectFrames.sweepCenter(travel, reach, radius)
                            shineColor(rgb[i], abs(i - middle) - front, radius)
                        }

                        "Aurora" -> {
                            val distance = abs(i - glyphs.lastIndex / 2.0) / glyphs.size
                            sample((1 - cos(2 * PI * (distance - phase))) / 2)
                        }

                        "Wave" -> {
                            val position = i.toDouble() / maxOf(1, glyphs.lastIndex) + 2 * phase
                            sample(1 - abs(position % 2 - 1))
                        }

                        "Decode" -> {
                            // One substitution per letter, then a soft reveal and time to read.
                            val travel = (step / (steps - 7)).coerceAtMost(1.0)
                            val distance = EffectFrames.sweepCenter(travel, glyphs.lastIndex.toDouble(), radius) - i
                            if (distance in -2.0..<0.0) letter = cipherGlyph(glyph, i)
                            shineColor(rgb[i], distance, radius)
                        }

                        else -> stops[i]
                    }
                    append(color).append(format).append(letter)
                }
            }
        }
    }
}

/** Emit the actual animation file, so downloads and browser timelines use identical input. */
@JsExport
fun previewAnimation(
    text: String,
    colors: Array<String>,
    space: String,
    motion: String,
    ticks: Int,
    format: String,
    splitAt: Int = 0,
): String {
    require(text.length in 1..48 && colors.size in 2..6 && ticks in 1..100)
    val preview = GlyphPreview(text, colors, space, motion, format, splitAt)
    val steps = preview.steps
    val count = preview.count
    fun boundary(i: Int) = (i.toDouble() * steps / count).roundToInt()
    return (0 until count).joinToString("\n") { frame ->
        val phase = frame.toDouble() / count
        val progress = frame.toDouble() / maxOf(1, count - 1)
        val step = progress * (steps - 1)
        val line = preview.line(phase, progress, step)
        // Split the rest around the sweep so the three compass messages have equal time.
        val stay = if (motion == "Shine") {
            when (frame) {
                0, count - 1 -> SWEEP_FRAMES
                else -> frame * SWEEP_FRAMES / (count - 2) - (frame - 1) * SWEEP_FRAMES / (count - 2)
            }
        } else {
            boundary(frame + 1) - boundary(frame)
        }
        "[0;${stay * ticks};0]" + line.replace('§', '&')
    }
}
