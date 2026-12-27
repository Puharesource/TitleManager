import dev.tarkan.titlemanager.engine.placeholder.ExpressionParser
import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.engine.placeholder.Variable
import dev.tarkan.titlemanager.engine.placeholder.placeholder
import dev.tarkan.titlemanager.minecraft.expressions.MinecraftGrammar

fun main() {
    val braces = ExpressionParser { text ->
        val (id, argument) = text.removeSurrounding("{{", "}}").trim().split(' ')
        listOf(Variable(id, argument))
    }
    val requests = listOf(
        MinecraftGrammar.QUALIFIED.parse("%{bank::coins:main}").single() as Variable,
        braces.parse("{{ bank:coins main }}").single() as Variable,
        Variable("bank:coins", "main"),
    )
    var calls = 0
    val registry = Placeholders<Int>().provider("bank:coins") { coins, pocket ->
        calls++
        if (pocket == "main") coins else null
    }
    for (coins in listOf(42, 16)) {
        val frame = registry.evaluate(coins)
        for (request in requests) {
            val value = placeholder(request.id, request.data).map { it as Int }
            check(frame.display(value)?.plainText() == coins.toString())
        }
    }
    check(calls == 2)
}
