package dev.tarkan.titlemanager.parser

import dev.tarkan.titlemanager.engine.placeholder.AnimationCall
import dev.tarkan.titlemanager.engine.placeholder.Literal
import dev.tarkan.titlemanager.engine.placeholder.Variable
import dev.tarkan.titlemanager.time.Timing
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class IntermediaryParsedAnimationLineTest {
    @Test
    fun `parse with empty input expects correct output`() {
        val expectedText = ""
        val line = IntermediaryParsedAnimationLine(Timing.instant, expectedText)
        val parsedNodes = line.parse()

        assertEquals(1, parsedNodes.size)

        assertEquals(parsedNodes.first(), Literal(expectedText))
    }

    @Test
    fun `parse with only text input expects correct output`() {
        val expectedText = "hello world"
        val line = IntermediaryParsedAnimationLine(Timing.instant, expectedText)
        val parsedNodes = line.parse()

        assertEquals(1, parsedNodes.size)

        assertEquals(parsedNodes.first(), Literal(expectedText))
    }

    @Test
    fun `parse with animation in middle expects correct output`() {
        val line = IntermediaryParsedAnimationLine(Timing.instant, "before animation \${hello:world} after animation")
        val parsedNodes = line.parse()

        assertEquals(3, parsedNodes.size)

        assertIs<Literal>(parsedNodes[0])
        assertEquals("before animation ", (parsedNodes[0] as Literal).text)

        assertIs<AnimationCall>(parsedNodes[1])
        assertEquals("hello", (parsedNodes[1] as AnimationCall).id)
        assertEquals("world", (parsedNodes[1] as AnimationCall).data)

        assertIs<Literal>(parsedNodes[2])
        assertEquals(" after animation", (parsedNodes[2] as Literal).text)
    }

    @Test
    fun `parse with animation at start expects correct output`() {
        val line = IntermediaryParsedAnimationLine(Timing.instant, "\${hello:world} after animation")
        val parsedNodes = line.parse()

        assertEquals(2, parsedNodes.size)

        assertIs<AnimationCall>(parsedNodes[0])
        assertEquals("hello", (parsedNodes[0] as AnimationCall).id)
        assertEquals("world", (parsedNodes[0] as AnimationCall).data)

        assertIs<Literal>(parsedNodes[1])
        assertEquals(" after animation", (parsedNodes[1] as Literal).text)
    }

    @Test
    fun `parse with animation at end expects correct output`() {
        val line = IntermediaryParsedAnimationLine(Timing.instant, "before animation \${hello:world}")
        val parsedNodes = line.parse()

        assertEquals(2, parsedNodes.size)

        assertIs<Literal>(parsedNodes[0])
        assertEquals("before animation ", (parsedNodes[0] as Literal).text)

        assertIs<AnimationCall>(parsedNodes[1])
        assertEquals("hello", (parsedNodes[1] as AnimationCall).id)
        assertEquals("world", (parsedNodes[1] as AnimationCall).data)
    }

    @Test
    fun `parse with animation alone expects correct output`() {
        val line = IntermediaryParsedAnimationLine(Timing.instant, "\${hello:world}")
        val parsedNodes = line.parse()

        assertEquals(1, parsedNodes.size)

        assertIs<AnimationCall>(parsedNodes.first())
        assertEquals("hello", (parsedNodes.first() as AnimationCall).id)
        assertEquals("world", (parsedNodes.first() as AnimationCall).data)
    }

    @Test
    fun `parse with animation alone with no data expects correct output`() {
        val line = IntermediaryParsedAnimationLine(Timing.instant, "\${hello}")
        val parsedNodes = line.parse()

        assertEquals(1, parsedNodes.size)

        assertIs<AnimationCall>(parsedNodes.first())
        assertEquals("hello", (parsedNodes.first() as AnimationCall).id)
        assertNull((parsedNodes.first() as AnimationCall).data)
    }

    @Test
    fun `parse with animation alone with empty data expects correct output`() {
        val line = IntermediaryParsedAnimationLine(Timing.instant, "\${hello:}")
        val parsedNodes = line.parse()

        assertEquals(1, parsedNodes.size)

        assertIs<AnimationCall>(parsedNodes.first())
        assertEquals("hello", (parsedNodes.first() as AnimationCall).id)
        assertEquals("", (parsedNodes.first() as AnimationCall).data)
    }

    @Test
    fun `parse with animation escape } expects correct output`() {
        val line = IntermediaryParsedAnimationLine(Timing.instant, "\${hello:escaped \\}}")
        val parsedNodes = line.parse()

        assertEquals(1, parsedNodes.size)

        assertIs<AnimationCall>(parsedNodes.first())
        assertEquals("hello", (parsedNodes.first() as AnimationCall).id)
        assertEquals("escaped }", (parsedNodes.first() as AnimationCall).data)
    }

    @Test
    fun `parse with variable in middle expects correct output`() {
        val line = IntermediaryParsedAnimationLine(Timing.instant, "before animation %{hello:world} after animation")
        val parsedNodes = line.parse()

        assertEquals(3, parsedNodes.size)

        assertIs<Literal>(parsedNodes[0])
        assertEquals("before animation ", (parsedNodes[0] as Literal).text)

        assertIs<Variable>(parsedNodes[1])
        assertEquals("hello", (parsedNodes[1] as Variable).id)
        assertEquals("world", (parsedNodes[1] as Variable).data)

        assertIs<Literal>(parsedNodes[2])
        assertEquals(" after animation", (parsedNodes[2] as Literal).text)
    }

    @Test
    fun `parse with variable at start expects correct output`() {
        val line = IntermediaryParsedAnimationLine(Timing.instant, "%{hello:world} after animation")
        val parsedNodes = line.parse()

        assertEquals(2, parsedNodes.size)

        assertIs<Variable>(parsedNodes[0])
        assertEquals("hello", (parsedNodes[0] as Variable).id)
        assertEquals("world", (parsedNodes[0] as Variable).data)

        assertIs<Literal>(parsedNodes[1])
        assertEquals(" after animation", (parsedNodes[1] as Literal).text)
    }

    @Test
    fun `parse with variable at end expects correct output`() {
        val line = IntermediaryParsedAnimationLine(Timing.instant, "before animation %{hello:world}")
        val parsedNodes = line.parse()

        assertEquals(2, parsedNodes.size)

        assertIs<Literal>(parsedNodes[0])
        assertEquals("before animation ", (parsedNodes[0] as Literal).text)

        assertIs<Variable>(parsedNodes[1])
        assertEquals("hello", (parsedNodes[1] as Variable).id)
        assertEquals("world", (parsedNodes[1] as Variable).data)
    }

    @Test
    fun `parse with variable alone expects correct output`() {
        val line = IntermediaryParsedAnimationLine(Timing.instant, "%{hello:world}")
        val parsedNodes = line.parse()

        assertEquals(1, parsedNodes.size)

        assertIs<Variable>(parsedNodes.first())
        assertEquals("hello", (parsedNodes.first() as Variable).id)
        assertEquals("world", (parsedNodes.first() as Variable).data)
    }

    @Test
    fun `parse with variable alone with no data expects correct output`() {
        val line = IntermediaryParsedAnimationLine(Timing.instant, "%{hello}")
        val parsedNodes = line.parse()

        assertEquals(1, parsedNodes.size)

        assertIs<Variable>(parsedNodes.first())
        assertEquals("hello", (parsedNodes.first() as Variable).id)
        assertNull((parsedNodes.first() as Variable).data)
    }

    @Test
    fun `parse with variable alone with empty data expects correct output`() {
        val line = IntermediaryParsedAnimationLine(Timing.instant, "%{hello:}")
        val parsedNodes = line.parse()

        assertEquals(1, parsedNodes.size)

        assertIs<Variable>(parsedNodes.first())
        assertEquals("hello", (parsedNodes.first() as Variable).id)
        assertEquals("", (parsedNodes.first() as Variable).data)
    }

    @Test
    fun `parse with variable escape } expects correct output`() {
        val line = IntermediaryParsedAnimationLine(Timing.instant, "%{hello:escaped \\}}")
        val parsedNodes = line.parse()

        assertEquals(1, parsedNodes.size)

        assertIs<Variable>(parsedNodes.first())
        assertEquals("hello", (parsedNodes.first() as Variable).id)
        assertEquals("escaped }", (parsedNodes.first() as Variable).data)
    }

    @Test
    fun `parse with variable and animation expects correct output`() {
        val line = IntermediaryParsedAnimationLine(Timing.instant, "before %{myvariable:my variable data} between \${myanimation:my animation data} after")
        val parsedNodes = line.parse()

        assertEquals(5, parsedNodes.size)

        assertIs<Literal>(parsedNodes[0])
        assertEquals("before ", (parsedNodes[0] as Literal).text)

        assertIs<Variable>(parsedNodes[1])
        assertEquals("myvariable", (parsedNodes[1] as Variable).id)
        assertEquals("my variable data", (parsedNodes[1] as Variable).data)

        assertIs<Literal>(parsedNodes[2])
        assertEquals(" between ", (parsedNodes[2] as Literal).text)

        assertIs<AnimationCall>(parsedNodes[3])
        assertEquals("myanimation", (parsedNodes[3] as AnimationCall).id)
        assertEquals("my animation data", (parsedNodes[3] as AnimationCall).data)

        assertIs<Literal>(parsedNodes[4])
        assertEquals(" after", (parsedNodes[4] as Literal).text)
    }

    @Test
    fun `parse with two variables with no data`() {
        val line = IntermediaryParsedAnimationLine(Timing.instant, "before %{var1} between %{var2} after")
        val parsedNodes = line.parse()

        assertEquals(5, parsedNodes.size)

        assertIs<Literal>(parsedNodes[0])
        assertEquals("before ", (parsedNodes[0] as Literal).text)

        assertIs<Variable>(parsedNodes[1])
        assertEquals("var1", (parsedNodes[1] as Variable).id)
        assertNull((parsedNodes[1] as Variable).data)

        assertIs<Literal>(parsedNodes[2])
        assertEquals(" between ", (parsedNodes[2] as Literal).text)

        assertIs<Variable>(parsedNodes[3])
        assertEquals("var2", (parsedNodes[3] as Variable).id)
        assertNull((parsedNodes[3] as Variable).data)

        assertIs<Literal>(parsedNodes[4])
        assertEquals(" after", (parsedNodes[4] as Literal).text)
    }

    @Test
    fun `parse with two variables with data`() {
        val line = IntermediaryParsedAnimationLine(Timing.instant, "before %{var1:var 1 data} between %{var2:var 2 data} after")
        val parsedNodes = line.parse()

        assertEquals(5, parsedNodes.size)

        assertIs<Literal>(parsedNodes[0])
        assertEquals("before ", (parsedNodes[0] as Literal).text)

        assertIs<Variable>(parsedNodes[1])
        assertEquals("var1", (parsedNodes[1] as Variable).id)
        assertEquals("var 1 data", (parsedNodes[1] as Variable).data)

        assertIs<Literal>(parsedNodes[2])
        assertEquals(" between ", (parsedNodes[2] as Literal).text)

        assertIs<Variable>(parsedNodes[3])
        assertEquals("var2", (parsedNodes[3] as Variable).id)
        assertEquals("var 2 data", (parsedNodes[3] as Variable).data)

        assertIs<Literal>(parsedNodes[4])
        assertEquals(" after", (parsedNodes[4] as Literal).text)
    }

    @Test
    fun `parse with two variables with no data touching`() {
        val line = IntermediaryParsedAnimationLine(Timing.instant, "before %{var1}%{var2} after")
        val parsedNodes = line.parse()

        assertEquals(4, parsedNodes.size)

        assertIs<Literal>(parsedNodes[0])
        assertEquals("before ", (parsedNodes[0] as Literal).text)

        assertIs<Variable>(parsedNodes[1])
        assertEquals("var1", (parsedNodes[1] as Variable).id)
        assertNull((parsedNodes[1] as Variable).data)

        assertIs<Variable>(parsedNodes[2])
        assertEquals("var2", (parsedNodes[2] as Variable).id)
        assertNull((parsedNodes[2] as Variable).data)

        assertIs<Literal>(parsedNodes[3])
        assertEquals(" after", (parsedNodes[3] as Literal).text)
    }

    @Test
    fun `parse with two variables with data touching`() {
        val line = IntermediaryParsedAnimationLine(Timing.instant, "before %{var1:var 1 data}%{var2:var 2 data} after")
        val parsedNodes = line.parse()

        assertEquals(4, parsedNodes.size)

        assertIs<Literal>(parsedNodes[0])
        assertEquals("before ", (parsedNodes[0] as Literal).text)

        assertIs<Variable>(parsedNodes[1])
        assertEquals("var1", (parsedNodes[1] as Variable).id)
        assertEquals("var 1 data", (parsedNodes[1] as Variable).data)

        assertIs<Variable>(parsedNodes[2])
        assertEquals("var2", (parsedNodes[2] as Variable).id)
        assertEquals("var 2 data", (parsedNodes[2] as Variable).data)

        assertIs<Literal>(parsedNodes[3])
        assertEquals(" after", (parsedNodes[3] as Literal).text)
    }
}
