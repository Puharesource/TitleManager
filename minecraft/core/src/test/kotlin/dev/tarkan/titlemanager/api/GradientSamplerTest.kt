package dev.tarkan.titlemanager.api

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class GradientSamplerTest {
    @Test
    fun `mapping near blue keeps the highest chroma that fits in sRGB`() {
        // Red leaves and re-enters gamut before green reaches zero at C = 0.3116701768.
        assertEquals(0x0100fd, TitleManagerCoreApi.parseColorRgb("oklch(.45 .312 264.1)"))
    }

    @Test
    fun `RGB rounds each operation to single precision before truncating channels`() {
        val green = "#00ff00"
        for (red in listOf("#ff0000", "oklch(62.795536% .2576833 29.23388)")) {
            val gradient = TitleManagerCoreApi.createGradient(arrayOf(red, green), "RGB")
            assertEquals(0xa95500, gradient.sampleRgb(1.0 / 3))
            val text = TitleManagerCoreApi.formatLegacyGradient("[$red,$green]ABC")
            assertEquals("§x§f§f§0§0§0§0A§x§a§9§5§5§0§0B§x§5§4§a§a§0§0C", text)
        }
    }

    @Test
    fun `angle conversion preserves equal hue and half turn ties`() {
        fun sample(mode: String, from: String, to: String, position: Double) = TitleManagerCoreApi.createGradient(
            arrayOf("oklch(.7 .1 $from)", "oklch(.7 .1 $to)"),
            mode,
        ).sampleRgb(position)
        for (mode in listOf("OKLCH", "OKLCH Long")) {
            assertEquals(0xa4a356, sample(mode, ".05turn", ".55turn", .5))
            assertEquals(0xa4a356, sample(mode, ".55turn", ".05turn", .5))
        }
        assertEquals(sample("OKLCH Long", "252", "252", .25), sample("OKLCH Long", ".7turn", "252", .25))
        assertEquals(0xb79c51, sample("OKLCH Long", "-1e-13", "0", .25))
    }

    @Test
    fun `named gradients mirror stops and sample one open loop per animation`() {
        val fade = NamedGradient(arrayOf("#000000", "#ffffff"), "oKlCh LoNg")
        val black = "§x§0§0§0§0§0§0"
        val gray = "§x§6§3§6§3§6§3"
        val white = "§x§f§f§f§f§f§f"
        assertEquals(listOf(black, gray), fade.sampleColors(2, false).toList())
        val loop = fade.sampleColors(fade.clampedPrecision("A🚀B"), true)
        assertEquals(listOf(black, gray, white, gray), loop.toList())
        assertEquals("${gray}A$black🚀${gray}B", fade.renderFrame("A🚀B", "", loop, 3))
    }

    // Reference samples from Color.js 0.7.1 with chroma reduced to the sRGB boundary at fixed L and h.
    @Test
    fun `OKLCH maps samples after interpolating across mixed stops`() {
        val gradient = TitleManagerCoreApi.createGradient(arrayOf("#ff0000", "oklch(.6 .5 30)", "#bbbbbb"), "OKLCH")
        // Mapping the middle stop to #ee1300 before interpolation would give #de7f70 at 75%.
        assertEquals(
            listOf(0xff0000, 0xf60c00, 0xee1300, 0xff624e, 0xbbbbbb),
            (0..4).map { gradient.sampleRgb(it / 4.0) },
        )
    }

    @Test
    fun `shorter and longer OKLCH paths wrap at zero and handle equal hues and half turns`() {
        fun sample(mode: String, from: Int, to: Int, position: Double) = TitleManagerCoreApi.createGradient(
            arrayOf("oklch(.7 .1 $from)", "oklch(.7 .1 $to)"),
            mode,
        ).sampleRgb(position)

        for ((from, to) in listOf(350 to 10, 10 to 350)) {
            assertEquals(0xd2849c, sample("OKLCH", from, to, .5))
            assertEquals(0x4bb3a1, sample("oklch long", from, to, .5))
        }
        for (mode in listOf("OKLCH", "OKLCH Long")) {
            assertEquals(0x83ad6d, sample(mode, 90, 270, .25))
            assertEquals(0x4fabcd, sample(mode, 270, 90, .25))
        }
        assertEquals(0xd2849c, sample("OKLCH", 0, 0, .25))
        assertEquals(0xb79c51, sample("OKLCH Long", 0, 0, .25))
        assertEquals(0x869bdd, sample("OKLCH Long", 0, 0, .75))
    }

    @Test
    fun `each neutral fade holds the adjacent colored hue even on the longer path`() {
        for (mode in listOf("OKLCH", "OKLCH Long")) {
            val gradient = TitleManagerCoreApi.createGradient(
                arrayOf("oklch(.5 0 90)", "oklch(.7 .1 0)", "#808080"),
                mode,
            )
            assertEquals(0x9a747f, gradient.sampleRgb(.25))
            assertEquals(0xaa838e, gradient.sampleRgb(.75))
            val grayscale = TitleManagerCoreApi.createGradient(arrayOf("#000000", "#ffffff"), mode)
            assertEquals(0x636363, grayscale.sampleRgb(.5))
        }
    }

    @Test
    fun `sampling includes the exact last stop even after an extreme out-of-gamut stop`() {
        val gradient = TitleManagerCoreApi.createGradient(arrayOf("oklch(.5 1e308 200)", "#0000ff"), "OKLCH")
        assertEquals(0x0000ff, gradient.sampleRgb(1.0))
    }

    @Test
    fun `RGB and HSL comparisons use the existing rounding and hue rules with either notation`() {
        val stops = arrayOf("oklch(62.795536% .2576833 29.23388)", "#0000ff", "#00ff00")
        val rgb = TitleManagerCoreApi.createGradient(stops, "RGB")
        assertEquals(0x7f007f, rgb.sampleRgb(.25))
        assertEquals(0x00ff00, rgb.sampleRgb(1.0))
        assertEquals(0xff00ff, TitleManagerCoreApi.createGradient(stops, "HSL").sampleRgb(.25))
        assertEquals(0x00ff00, TitleManagerCoreApi.createGradient(stops, "HSL Long").sampleRgb(.25))
    }

    @Test
    fun `sampler clamps finite positions and rejects non-finite ones in every color space`() {
        for (mode in listOf("RGB", "HSL", "HSL Long", "OKLCH", "OKLCH Long")) {
            val gradient = TitleManagerCoreApi.createGradient(arrayOf("#ff0000", "#0000ff"), mode)
            assertEquals(0xff0000, gradient.sampleRgb(-1.0))
            assertEquals(0x0000ff, gradient.sampleRgb(2.0))
            assertFailsWith<IllegalArgumentException> { gradient.sampleRgb(Double.NaN) }
            assertFailsWith<IllegalArgumentException> { gradient.sampleRgb(Double.POSITIVE_INFINITY) }
        }
    }
}
