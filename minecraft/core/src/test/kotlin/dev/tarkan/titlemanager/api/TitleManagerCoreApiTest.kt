package dev.tarkan.titlemanager.api

import dev.tarkan.titlemanager.color.OklchColor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TitleManagerCoreApiTest {
    @Test
    fun `standalone JS parsing opts into qualification across timed and inherited lines`() {
        val source = "[2]\${fx::wave:%{bank::coins|round:2} \\}}\n%{bank::coins::main}"
        val legacy = TitleManagerCoreApi.parseAnimationText(source).lines
        val qualified = TitleManagerCoreApi.parseQualifiedAnimationText(source, 50).lines
        assertEquals(":wave:%{bank::coins|round:2} }", legacy.first().nodes.single().data)
        assertEquals(":coins::main", legacy.last().nodes.single().data)
        assertEquals("fx:wave", qualified.first().nodes.single().id)
        assertEquals("%{bank::coins|round:2} }", qualified.first().nodes.single().data)
        assertEquals("bank:coins", qualified.last().nodes.single().id)
        assertEquals(":main", qualified.last().nodes.single().data)
        assertEquals(100.0, qualified.last().stayMilliseconds)
    }

    @Test
    fun `parseAnimationText exposes JS-friendly line and node data`() {
        val result = TitleManagerCoreApi.parseAnimationText("[0;5;0]Hello ${'$'}{shine:World} %{player}")

        assertTrue(result.isSuccess)
        assertEquals(1, result.lines.size)
        assertEquals(1, result.lines[0].lineNumber)
        assertEquals(0.0, result.lines[0].fadeInMilliseconds)
        assertEquals(5.0, result.lines[0].stayMilliseconds)
        assertEquals(0.0, result.lines[0].fadeOutMilliseconds)
        assertEquals(5.0, result.lines[0].totalMilliseconds)
        assertEquals("Hello ${'$'}{shine:World} %{player}", result.lines[0].text)

        assertEquals("text", result.lines[0].nodes[0].type)
        assertEquals("Hello ", result.lines[0].nodes[0].text)
        assertEquals("", result.lines[0].nodes[0].id)
        assertNull(result.lines[0].nodes[0].data)

        assertEquals("animation", result.lines[0].nodes[1].type)
        assertEquals("", result.lines[0].nodes[1].text)
        assertEquals("shine", result.lines[0].nodes[1].id)
        assertEquals("World", result.lines[0].nodes[1].data)

        assertEquals("text", result.lines[0].nodes[2].type)
        assertEquals(" ", result.lines[0].nodes[2].text)

        assertEquals("variable", result.lines[0].nodes[3].type)
        assertEquals("player", result.lines[0].nodes[3].id)
    }

    @Test
    fun `parseAnimationText reports invalid timing without throwing`() {
        val result = TitleManagerCoreApi.parseAnimationText("[999999999999999999999]Too large")

        assertFalse(result.isSuccess)
        assertEquals(0, result.lines.size)
        assertEquals(1, result.errors.size)
        assertEquals(1, result.errors[0].lineNumber)
        assertEquals("[999999999999999999999]Too large", result.errors[0].line)
    }

    @Test
    fun `parseAnimationTextWithTimingScale validates timing scale`() {
        val result = TitleManagerCoreApi.parseAnimationTextWithTimingScale("[5]Hello", 0)

        assertFalse(result.isSuccess)
        assertEquals(0, result.lines.size)
        assertEquals(1, result.errors.size)
        assertEquals("timingScale must be at least 1", result.errors[0].message)
    }

    @Test
    fun `parseAnimationTextWithTimingScale keeps scaled timings for inherited lines`() {
        val result = TitleManagerCoreApi.parseAnimationTextWithTimingScale("[1]first\nsecond", 50)

        assertTrue(result.isSuccess)
        assertEquals(2, result.lines.size)
        assertEquals(50.0, result.lines[0].stayMilliseconds)
        assertEquals(50.0, result.lines[1].stayMilliseconds)
        assertEquals("second", result.lines[1].text)
    }

    @Test
    fun `parseAnimationTextWithTimingScale reports timing overflow without throwing`() {
        val result = TitleManagerCoreApi.parseAnimationTextWithTimingScale("[100000000]Too large", 50)

        assertFalse(result.isSuccess)
        assertEquals(0, result.lines.size)
        assertEquals(1, result.errors.size)
        assertEquals("Timing multiplication exceeds unsigned 32-bit range", result.errors.single().message)
    }

    @Test
    fun `createAnimationTimeline exposes scheduler-free frames`() {
        val result = TitleManagerCoreApi.createAnimationTimeline("[100]Hello\n[200]Bye")

        assertTrue(result.isSuccess)
        assertFalse(result.isInfinite)
        assertEquals(300.0, result.totalMilliseconds)
        assertEquals(2, result.frames.size)
        assertEquals(1, result.frames[0].frameNumber)
        assertEquals(0.0, result.frames[0].startMilliseconds)
        assertEquals(100.0, result.frames[0].endMilliseconds)
        assertEquals(100.0, result.frames[0].stayMilliseconds)
        assertEquals("Hello", result.frames[0].text)
        assertEquals(100.0, result.frames[1].startMilliseconds)
        assertEquals(300.0, result.frames[1].endMilliseconds)
        assertEquals("Bye", result.frames[1].text)
    }

    @Test
    fun `createAnimationTimeline expands core animation placeholders`() {
        val result = TitleManagerCoreApi.createAnimationTimeline("${'$'}{text_write:Hi}")

        assertTrue(result.isSuccess)
        assertEquals(listOf("", "H", "Hi"), result.frames.map { it.text })
        assertEquals(listOf(0.0, 1000.0, 2000.0), result.frames.map { it.startMilliseconds })
        assertEquals(3000.0, result.totalMilliseconds)
    }

    @Test
    fun `createAnimationTimeline expands marquee animation placeholders`() {
        val result = TitleManagerCoreApi.createAnimationTimeline("${'$'}{marquee:[0;1;0][2]ABC}")

        assertTrue(result.isSuccess)
        assertEquals(listOf("AB", "BC", "CA"), result.frames.map { it.text })
        assertEquals(listOf(0.0, 50.0, 100.0), result.frames.map { it.startMilliseconds })
        assertEquals(150.0, result.totalMilliseconds)
    }

    @Test
    fun `createAnimationTimeline expands shine animation placeholders`() {
        val result = TitleManagerCoreApi.createAnimationTimeline("${'$'}{shine:[0;1;0][&3;&b]Hi}")

        assertTrue(result.isSuccess)
        assertEquals("&3Hi", result.frames.first().text)
        assertEquals("&3Hi", result.frames.last().text)
        assertEquals(6, result.frames.size)
        assertEquals(300.0, result.totalMilliseconds)
    }

    @Test
    fun `createAnimationTimelineWithTimingScale applies inherited timing scale`() {
        val result = TitleManagerCoreApi.createAnimationTimelineWithTimingScale("[1]first\nsecond", 50)

        assertTrue(result.isSuccess)
        assertEquals(2, result.frames.size)
        assertEquals(listOf(0.0, 50.0), result.frames.map { it.startMilliseconds })
        assertEquals(50.0, result.frames[0].stayMilliseconds)
        assertEquals(50.0, result.frames[1].stayMilliseconds)
        assertEquals(100.0, result.totalMilliseconds)
    }

    @Test
    fun `createAnimationTimeline preserves unresolved variable placeholders for preview`() {
        val result = TitleManagerCoreApi.createAnimationTimeline("[100]Hello %{player}")

        assertTrue(result.isSuccess)
        assertEquals(1, result.frames.size)
        assertEquals("Hello %{player}", result.frames[0].text)
        assertEquals(100.0, result.totalMilliseconds)
    }

    @Test
    fun `createAnimationTimeline reports parse errors without throwing`() {
        val result = TitleManagerCoreApi.createAnimationTimeline("[999999999999999999999]Too large")

        assertFalse(result.isSuccess)
        assertEquals(0, result.frames.size)
        assertEquals(1, result.errors.size)
        assertEquals(0.0, result.totalMilliseconds)
    }

    @Test
    fun `createAnimationTimeline reports nested animation timing errors without throwing`() {
        val result = TitleManagerCoreApi.createAnimationTimeline("${'$'}{marquee:[999999999999999999999;1;0][2]ABC}")

        assertFalse(result.isSuccess)
        assertEquals(0, result.frames.size)
        assertEquals(1, result.errors.size)
        assertEquals("Timing values must be unsigned 32-bit integers", result.errors.single().message)
    }

    @Test
    fun `createAnimationTimelineWithSafetyLimits reports input limits before parsing`() {
        val result = TitleManagerCoreApi.createAnimationTimelineWithSafetyLimits(
            text = "[100]Hello\n[100]Bye",
            timingScale = 1,
            maxInputCharacters = 100,
            maxLines = 1,
            maxFrames = 10,
            maxOutputCharacters = 100,
        )

        assertFalse(result.isSuccess)
        assertEquals(0, result.frames.size)
        assertEquals("Input has 2 lines, exceeding maxLines 1", result.errors.single().message)
    }

    @Test
    fun `createAnimationTimelineWithSafetyLimits reports generated frame limits`() {
        val result = TitleManagerCoreApi.createAnimationTimelineWithSafetyLimits(
            text = "${'$'}{text_write:Hi}",
            timingScale = 1,
            maxInputCharacters = 100,
            maxLines = 10,
            maxFrames = 2,
            maxOutputCharacters = 100,
        )

        assertFalse(result.isSuccess)
        assertEquals(0, result.frames.size)
        assertEquals("Generated timeline has 3 frames, exceeding maxFrames 2", result.errors.single().message)
    }

    @Test
    fun `createAnimationTimelineWithSafetyLimits reports generated output character limits`() {
        val result = TitleManagerCoreApi.createAnimationTimelineWithSafetyLimits(
            text = "${'$'}{text_write:Hello}",
            timingScale = 1,
            maxInputCharacters = 100,
            maxLines = 10,
            maxFrames = 10,
            maxOutputCharacters = 5,
        )

        assertFalse(result.isSuccess)
        assertEquals(0, result.frames.size)
        assertEquals("Generated timeline has 15 output characters, exceeding maxOutputCharacters 5", result.errors.single().message)
    }

    @Test
    fun `createAnimationTimelineWithSafetyLimits validates limit values`() {
        val result = TitleManagerCoreApi.createAnimationTimelineWithSafetyLimits(
            text = "[100]Hello",
            timingScale = 1,
            maxInputCharacters = 0,
            maxLines = 10,
            maxFrames = 10,
            maxOutputCharacters = 100,
        )

        assertFalse(result.isSuccess)
        assertEquals("maxInputCharacters must be at least 1", result.errors.single().message)
    }

    @Test
    fun `renderLegacyText exposes colored segments for web previews`() {
        val result = TitleManagerCoreApi.renderLegacyText("&aGreen &lbold &rplain")

        assertEquals(3, result.size)
        assertEquals("Green ", result[0].text)
        assertEquals("#55ff55", result[0].color)
        assertFalse(result[0].bold)

        assertEquals("bold ", result[1].text)
        assertEquals("#55ff55", result[1].color)
        assertTrue(result[1].bold)

        assertEquals("plain", result[2].text)
        assertNull(result[2].color)
        assertFalse(result[2].bold)
    }

    @Test
    fun `renderLegacyText supports modern hex color sequences`() {
        val result = TitleManagerCoreApi.renderLegacyText("§x§1§2§3§a§b§cHex")

        assertEquals(1, result.size)
        assertEquals("Hex", result[0].text)
        assertEquals("#123abc", result[0].color)
    }

    @Test
    fun `renderLegacyText resets formats when a new color starts`() {
        val result = TitleManagerCoreApi.renderLegacyText("&lBold &aGreen")

        assertEquals(2, result.size)
        assertEquals("Bold ", result[0].text)
        assertTrue(result[0].bold)
        assertNull(result[0].color)
        assertEquals("Green", result[1].text)
        assertEquals("#55ff55", result[1].color)
        assertFalse(result[1].bold)
    }

    @Test
    fun `renderLegacyText leaves invalid color codes literal`() {
        val result = TitleManagerCoreApi.renderLegacyText("&zNot a color")

        assertEquals(1, result.size)
        assertEquals("&zNot a color", result[0].text)
        assertNull(result[0].color)
    }

    @Test
    fun `translateLegacyColorCodes converts ampersand color and format codes`() {
        val result = TitleManagerCoreApi.translateLegacyColorCodes("&aGreen &lbold &zliteral")

        assertEquals("§aGreen §lbold &zliteral", result)
    }

    @Test
    fun `translateLegacyColorCodes converts ampersand hex colors`() {
        val result = TitleManagerCoreApi.translateLegacyColorCodes("&x&1&2&3&a&b&cHex")

        assertEquals("§x§1§2§3§a§b§cHex", result)
    }

    @Test
    fun `legacyColorCode encodes hex colors without Bukkit dependencies`() {
        val result = TitleManagerCoreApi.legacyColorCode("#ff00aa")

        assertEquals("§x§f§f§0§0§a§a", result)
    }

    @Test
    fun `legacy RGB helpers encode colors without Bukkit dependencies`() {
        assertEquals(0xff00aa, TitleManagerCoreApi.parseLegacyHexColorRgb("#ff00aa"))
        assertEquals("§x§f§f§0§0§a§a", TitleManagerCoreApi.legacyRgbColorCode(255, 0, 170))
        assertEquals("§x§f§f§0§0§a§a", TitleManagerCoreApi.legacyRgbIntColorCode(0xff00aa))
    }

    @Test
    fun `text colors preserve OKLCH channels until display conversion`() {
        val color = TitleManagerCoreApi.parseColor("oklch(0.65 0.18 25)")
        assertEquals(0.65, color.lightness)
        assertEquals(0.18, color.chroma)
        assertEquals(25.0, color.hue)
        // Reference conversions from Color.js 0.7.1.
        assertEquals(0xe85854, color.rgb)
        assertEquals(0xe85854, TitleManagerCoreApi.parseColorRgb("oklch(0.65 0.18 25)"))
        assertEquals("§x§e§8§5§8§5§4", TitleManagerCoreApi.legacyColorCode("oklch(0.65 0.18 25)"))
    }

    @Test
    fun `CSS percentages exponents and angle units normalize to the same OKLCH channels`() {
        for (hue in listOf("90", "-270deg", "500GraD", "1.5707963267948966rad", "+.25TURN")) {
            val color = TitleManagerCoreApi.parseColor("OkLcH( 7e1%\t25%   $hue )")
            assertEquals(0.7, color.lightness)
            assertEquals(0.1, color.chroma)
            assertEquals(90.0, color.hue, 1e-10)
            assertEquals(0xb79c51, color.rgb)
        }
        val clamped = TitleManagerCoreApi.parseColor("oklch(120% -1 -450)")
        assertEquals(1.0, clamped.lightness)
        assertEquals(0.0, clamped.chroma)
        assertEquals(270.0, clamped.hue)
        assertEquals(0.0, TitleManagerCoreApi.parseColor("oklch(-.5 .2 0)").lightness)
    }

    @Test
    fun `text colors reject unsupported syntax and non-finite channels and hex parsing stays strict`() {
        val invalid = listOf(
            "", "#+100ff", "#fff", "#000000ff", "rgb(0 0 0)", "oklch(1, .2, 0)",
            "oklch(1 .1)", "oklch(1 0 none)", "oklch(1 .2 0 / 1)", "oklch(1 .2 0%)",
            "oklch(calc(1) .2 0)", "oklch(from red l c h)", "oklch(1. .2 0)",
            "oklch(NaN .2 0)", "oklch(.5 Infinity 0)", "oklch(1e999 0 0)",
            "oklch(.5 -1e999 0)", "oklch(.5 0 1e999)", "oklch(.5 0 1e308turn)",
        )
        for (value in invalid) {
            assertFailsWith<IllegalArgumentException>(value) { TitleManagerCoreApi.parseColorRgb(value) }
        }
        assertFailsWith<IllegalArgumentException> { TitleManagerCoreApi.parseLegacyHexColorRgb("oklch(1 0 0)") }
    }

    @Test
    fun `display mapping reduces chroma at fixed hue and lightness without changing the stop`() {
        // Color.js reference, decreasing chroma by 0.000001 until in sRGB.
        val orange = TitleManagerCoreApi.parseColor("oklch(70% 100% 35)")
        assertEquals(0xff6741, orange.rgb)
        assertEquals(0.4, orange.chroma)
        assertEquals(0x006a9d, TitleManagerCoreApi.parseColorRgb("oklch(.5 .4 240)"))
        assertEquals(0x006a9d, TitleManagerCoreApi.parseColorRgb("oklch(.5 1e308 240)"))
        assertEquals(0xffffff, TitleManagerCoreApi.parseColorRgb("oklch(101% .2 80)"))
        assertEquals(0x000000, TitleManagerCoreApi.parseColorRgb("oklch(-.5 .2 0)"))
    }

    @Test
    fun `hexadecimal colors convert to OKLCH for interpolation and back to the original RGB`() {
        val red = TitleManagerCoreApi.parseColor("#fF0000")
        assertEquals(0.6279553639214311, red.lightness, 1e-12)
        assertEquals(0.2576833038053608, red.chroma, 1e-12)
        assertEquals(29.23388027962784, red.hue, 1e-10)
        assertEquals(0.0, TitleManagerCoreApi.parseColor("#888888").chroma)
        for (hex in listOf("#ff0000", "#00ff00", "#0000ff", "#123456", "#ffffff", "#000000")) {
            assertEquals(hex.drop(1).toInt(16), TitleManagerCoreApi.parseColor(hex).rgb)
        }
    }

    @Test
    fun `public OKLCH conversion normalizes channels and rejects non-finite numbers`() {
        val color = OklchColor(1.5, -0.5, -450.0)
        assertEquals(1.0, color.lightness)
        assertEquals(0.0, color.chroma)
        assertEquals(270.0, color.hue)
        assertFailsWith<IllegalArgumentException> { OklchColor(Double.NaN, 0.1, 25.0) }
        assertFailsWith<IllegalArgumentException> { OklchColor(0.5, Double.POSITIVE_INFINITY, 25.0) }
        assertFailsWith<IllegalArgumentException> { OklchColor(0.5, 0.1, Double.NEGATIVE_INFINITY) }
    }

    @Test
    fun `legacyColorCode rejects invalid hex colors`() {
        assertFailsWith<IllegalArgumentException> {
            TitleManagerCoreApi.legacyColorCode("not-a-color")
        }
    }

    @Test
    fun `formatLegacyGradient encodes old RGB gradient placeholders`() {
        val result = TitleManagerCoreApi.formatLegacyGradient("[#ff0000,#00ff00,bold]Go")

        assertEquals("§x§f§f§0§0§0§0§lG§x§7§f§7§f§0§0§lo", result)
    }

    @Test
    fun `inline gradients map OKLCH stops before sampling RGB including with no hex stops`() {
        for (end in listOf("#000000", "oklch(0 0 0)")) {
            val result = TitleManagerCoreApi.formatLegacyGradient("[oklch(70% 100% 35),bold,$end]Go")

            // Mapped orange #ff6741 halfway to black truncates to #7f3320.
            assertEquals("§x§f§f§6§7§4§1§lG§x§7§f§3§3§2§0§lo", result)
        }
    }

    @Test
    fun `inline OKLCH samples the original mixed stops and reapplies every flag at each color`() {
        val label = TitleManagerCoreApi.formatLegacyGradient(
            "[bold,#ff0000,magic,OkLcH,oklch(.6 .5 30),underline,#bbbbbb,strikethrough]Hello",
        )
        val runs = TitleManagerCoreApi.renderLegacyText(label)

        // Color.js reference samples at 0, 25, 50, 75 and 100 percent.
        assertEquals(listOf("#ff0000", "#f60c00", "#ee1300", "#ff624e", "#bbbbbb"), runs.map { it.color })
        assertTrue(runs.all { it.bold && it.underlined && it.strikethrough && it.obfuscated })
    }

    @Test
    fun `inline OKLCH assigns each code point a color from the first to the last stop`() {
        val options = "[oklch,#000000,#ffffff]"
        val black = "§x§0§0§0§0§0§0"
        val gray = "§x§6§3§6§3§6§3"
        val white = "§x§f§f§f§f§f§f"
        assertEquals("$black🚀", TitleManagerCoreApi.formatLegacyGradient("$options🚀"))
        assertEquals("${black}G${white}o", TitleManagerCoreApi.formatLegacyGradient("${options}Go"))
        assertEquals("${black}A$gray🚀${white}B", TitleManagerCoreApi.formatLegacyGradient("${options}A🚀B"))
        assertEquals("${black}A", TitleManagerCoreApi.formatLegacyGradient("${options}A"))
    }

    @Test
    fun `inline OKLCH Long makes a full turn between equal colored stops`() {
        val color = "oklch(.7 .1 0)"
        val label = TitleManagerCoreApi.formatLegacyGradient("[$color,underline,$color,OKLch LoNg]Fly")
        val runs = TitleManagerCoreApi.renderLegacyText(label)

        assertEquals(listOf("#d2849c", "#4bb3a1", "#d2849c"), runs.map { it.color })
        assertTrue(runs.all { it.underlined })
    }

    @Test
    fun `inline gradients reject conflicting interpolation selectors in either order`() {
        for (options in listOf("oklch,bold,OKLCH Long", "oklch long,magic,OKLCH")) {
            assertFailsWith<IllegalArgumentException> {
                TitleManagerCoreApi.formatLegacyGradient("[#ffffff,$options,#000000]Go")
            }
        }
    }

    @Test
    fun `a single OKLCH stop formats the entire inline label including brackets`() {
        val result = TitleManagerCoreApi.formatLegacyGradient("[underline,oklch(1 0 0)][A]!")

        val white = "§x§f§f§f§f§f§f§n"
        assertEquals("$white[${white}A$white]$white!", result)
    }

    @Test
    fun `formatLegacyGradient defaults missing gradient data to red green`() {
        val result = TitleManagerCoreApi.formatLegacyGradient("Go")

        assertEquals("§x§f§f§0§0§0§0G§x§7§f§7§f§0§0o", result)
    }

    @Test
    fun `splitTypedLineBreak drops trailing empty segments without an explicit limit`() {
        val result = TitleManagerCoreApi.splitTypedLineBreak("Title<nl>", 0)

        assertEquals(listOf("Title"), result.toList())
    }

    @Test
    fun `splitTypedLineBreak supports all legacy title separators`() {
        val result = TitleManagerCoreApi.splitTypedLineBreak("Title<nl>Subtitle{nl}Ignored%nl%Tail", 2)

        assertEquals(listOf("Title", "Subtitle{nl}Ignored%nl%Tail"), result.toList())
    }

    @Test
    fun `splitTypedLineBreak without limit returns every segment`() {
        val result = TitleManagerCoreApi.splitTypedLineBreak("Title<nl>Subtitle{nl}Footer", 0)

        assertEquals(listOf("Title", "Subtitle", "Footer"), result.toList())
    }

    @Test
    fun `splitTypedLineBreak supports old literal newline separators`() {
        assertEquals(listOf("Title", "Subtitle"), TitleManagerCoreApi.splitTypedLineBreak("Title\\nSubtitle", 2).toList())
        assertEquals(listOf("Title", "Subtitle"), TitleManagerCoreApi.splitTypedLineBreak("Title\nSubtitle", 2).toList())
    }
}
