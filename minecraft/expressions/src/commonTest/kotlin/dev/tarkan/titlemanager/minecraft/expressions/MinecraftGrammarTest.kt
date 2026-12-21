package dev.tarkan.titlemanager.minecraft.expressions

import dev.tarkan.titlemanager.engine.placeholder.AnimationCall
import dev.tarkan.titlemanager.engine.placeholder.Literal
import dev.tarkan.titlemanager.engine.placeholder.Variable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class MinecraftGrammarTest {
    @Test
    fun `a qualified effect can parse its nested Placeholder without losing escaped argument text`() {
        val grammar = MinecraftGrammar.QUALIFIED
        val line = "\${fx::wave:Hi %{bank::coins:p\\}q|round:2} \\}}"
        val call = assertIs<AnimationCall>(grammar.parse(line).single())
        assertEquals("fx:wave", call.id)
        assertEquals(
            listOf(Literal("Hi "), Variable("bank:coins", "p}q|round:2"), Literal(" }")),
            grammar.parseVariables(requireNotNull(call.data)),
        )
    }

    @Test
    fun `alias definitions preserve builtin transformations and literal animations`() {
        val text = "%{BUILTIN:name|upper}%{rank|default::member}%{badge|gold}%{papi:foo_bar\\|one|lower}\${fx::wave}"
        for (grammar in MinecraftGrammar.entries) {
            assertEquals(
                listOf(
                    Variable("BUILTIN:name|upper", null),
                    Variable("rank|default", ":member"),
                    Variable("badge|gold", null),
                    Variable("papi", "foo_bar\\|one|lower"),
                    Literal("\${fx::wave}"),
                ),
                grammar.parseVariables(text),
            )
        }
    }

    @Test
    fun `only the initial double colon qualifies a name`() {
        val text = "%{bank::coins|round:2}%{bank::coins:}%{bank::coins::pocket}%{rank:top::bottom}"
        assertEquals(
            listOf(
                Variable("bank:coins|round", "2"),
                Variable("bank:coins", ""),
                Variable("bank:coins", ":pocket"),
                Variable("rank", "top::bottom"),
            ),
            MinecraftGrammar.QUALIFIED.parse(text),
        )
        assertEquals(
            listOf(
                Variable("bank", ":coins|round:2"),
                Variable("bank", ":coins:"),
                Variable("bank", ":coins::pocket"),
                Variable("rank", "top::bottom"),
            ),
            MinecraftGrammar.LEGACY.parse(text),
        )
    }
}
