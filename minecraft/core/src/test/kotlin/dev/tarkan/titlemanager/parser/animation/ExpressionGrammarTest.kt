package dev.tarkan.titlemanager.parser.animation

import dev.tarkan.titlemanager.animation.StaticAnimation
import dev.tarkan.titlemanager.animation.firstFrame
import dev.tarkan.titlemanager.engine.placeholder.AnimationCall
import dev.tarkan.titlemanager.engine.placeholder.Expression
import dev.tarkan.titlemanager.engine.placeholder.ExpressionParser
import dev.tarkan.titlemanager.engine.placeholder.Literal
import dev.tarkan.titlemanager.engine.placeholder.Variable
import dev.tarkan.titlemanager.minecraft.expressions.MinecraftGrammar
import dev.tarkan.titlemanager.parser.IntermediaryParser
import dev.tarkan.titlemanager.parser.animation.serialization.StringAnimationDataSerializer
import dev.tarkan.titlemanager.parser.placeholder.animation.AnimationPlaceholderRegistry
import dev.tarkan.titlemanager.parser.placeholder.variable.VariablePlaceholderRegistry
import dev.tarkan.titlemanager.time.TimedItem
import dev.tarkan.titlemanager.time.Timing
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ExpressionGrammarTest {
    private fun compiler(extensions: Boolean): AnimationParser<Unit> {
        val variables = VariablePlaceholderRegistry.build<Unit> {
            addSimple("wallet", "bank") { "alias($it)" }
            if (extensions) addSimple("bank:balance") { "coins($it)" }
        }
        val effects = AnimationPlaceholderRegistry.build<Unit> {
            addSimple("show", "fx", dataSerializer = StringAnimationDataSerializer) {
                StaticAnimation(TimedItem(Timing.default, "show($it)"))
            }
            if (extensions) {
                addSimple("fx:wave", dataSerializer = StringAnimationDataSerializer) {
                    StaticAnimation(TimedItem(Timing.default, "wave($it)"))
                }
            }
        }
        return AnimationParser(variables, effects)
    }

    @Test
    fun `standalone animation text uses the chosen grammar regardless of installed extensions`() {
        val source = "[10]\${fx::wave:Hi} %{bank::balance} \${fx:wave} %{bank:balance}\r\n"
        val legacy = IntermediaryParser().parseText(source)
        val qualified = IntermediaryParser(grammar = MinecraftGrammar.QUALIFIED).parseText(source)
        for (installed in listOf(false, true, false)) {
            val compiler = compiler(installed)
            assertEquals("show(:wave:Hi) alias(:balance) show(wave) alias(balance)", compiler.parseAnimation(legacy).firstFrame(Unit))
            val first = if (installed) "wave(Hi) coins(null)" else "Unknown-Animation-Placeholder Unknown-Variable-Placeholder"
            assertEquals("$first show(wave) alias(balance)", compiler.parseAnimation(qualified).firstFrame(Unit))
        }
    }

    @Test
    fun `another parser and programmatic construction compile to the same visible frame`() {
        val alternate = ExpressionParser { text ->
            val (effect, argument, variable) = text.split(' ')
            listOf(AnimationCall(effect, argument), Literal(" "), Variable(variable, null))
        }
        val compiler = compiler(true)
        val lines = listOf(
            MinecraftGrammar.QUALIFIED.parse("\${fx::wave:Hi} %{bank::balance}"),
            alternate.parse("fx:wave Hi bank:balance"),
            listOf(AnimationCall("fx:wave", "Hi"), Literal(" "), Variable("bank:balance", null)),
        )
        for (line in lines) {
            assertEquals("wave(Hi) coins(null)", compiler.compile(line, Timing.default).firstFrame(Unit))
        }
    }

    @Test
    fun `a host can supply other expressions and Core rejects unsupported ones`() {
        class Icon(val asset: String) : Expression
        val icons = ExpressionParser { listOf(Icon(it)) }
        val nodes = icons.parse("coin")
        assertEquals("coin", (nodes.single() as Icon).asset)
        assertFailsWith<IllegalArgumentException> { compiler(false).compile(nodes, Timing.default) }
    }
}
