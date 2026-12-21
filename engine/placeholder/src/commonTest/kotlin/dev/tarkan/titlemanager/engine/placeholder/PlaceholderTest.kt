package dev.tarkan.titlemanager.engine.placeholder

import dev.tarkan.titlemanager.engine.text.RichStyle
import dev.tarkan.titlemanager.engine.text.RichText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

class PlaceholderTest {
    @Test
    fun aCalculationAndRoundedLabelShareTheSamePreciseBalance() {
        var lookups = 0
        val registry = Placeholders<String>()
            .provider("economy:balance") { recipient, wallet ->
                lookups++
                if (recipient == "Sam" && wallet == ":gold") 125075L else null
            }.alias("funds", placeholder("economy:balance", ":gold"))
        val cents = placeholder("funds").map { it as? Long }
        val rounded = cents.map { (it + 50L) / 100L }.map { "$" + it }
        val frame = registry.evaluate("Sam")
        assertEquals("$1251", frame.value(rounded))
        assertEquals(250150L, frame.value(cents.map { it * 2 }))
        assertEquals(1, lookups)
    }

    @Test
    fun directAndProvidedValuesStayWithTheirRecipientAndFrame() {
        val registry = Placeholders<String>().provider("name") { recipient, _ -> recipient }
        val name = placeholder("name")
        val alice = registry.evaluate("Alice", mapOf("name" to "Champion"))
        val bob = registry.evaluate("Bob")
        assertEquals("Bob", bob.value(name))
        assertEquals("Champion", alice.value(name))
        assertEquals("Alice", registry.evaluate("Alice").value(name))
    }

    @Test
    fun displayKeepsNamesLiteralAndPreservesExplicitRichText() {
        val name = "<red>%{rank}</red>"
        val rank = RichText("Captain", RichStyle().withBold(true))
        val registry = Placeholders<Unit>().alias("badge", constant(rank))
        val frame = registry.evaluate(Unit, mapOf("name" to name, "rank" to "King"))
        assertEquals(RichText(name), frame.display(placeholder("name")))
        assertEquals(rank, frame.display(placeholder("badge")))
    }

    @Test
    fun missingValuesSkipTransformationsUntilAnExplicitFallback() {
        var requests = 0
        val registry = Placeholders<Unit>().provider("permission") { _, _ ->
            requests++
            null
        }
        val allowed = placeholder("permission").map { it as? Boolean }
        val frame = registry.evaluate(Unit)
        assertNull(frame.value(allowed))
        assertNull(frame.display(placeholder("unregistered")))
        assertEquals("Denied", frame.value(allowed.orElse(false).map { if (it) "Granted" else "Denied" }))
        assertEquals(1, requests)
    }

    @Test
    fun cyclicAliasesAreMissingAndNeverSilentlySwitchToProviders() {
        val registry = Placeholders<Unit>()
            .alias("a", placeholder("b"))
            .alias("b", placeholder("a"))
            .provider("a") { _, _ -> "new built-in" }
        val frame = registry.evaluate(Unit)
        assertNull(frame.value(placeholder("a")))
        assertEquals("unavailable", frame.value(placeholder("b").orElse("unavailable")))
    }

    @Test
    fun dependenciesDistinguishArgumentsAndIncludeUnavailableValuesBehindAliases() {
        val registry = Placeholders<Unit>()
            .provider("quest:timer") { _, quest -> if (quest == "raid") 5.seconds else null }
            .alias("remaining", placeholder("quest:timer", "raid"))
        val frame = registry.evaluate(Unit)
        assertEquals(5.seconds, frame.value(placeholder("remaining")))
        assertNull(frame.value(placeholder("quest:timer", "rescue")))
        assertEquals(
            setOf(Request("remaining"), Request("quest:timer", "raid"), Request("quest:timer", "rescue")),
            frame.dependencies(),
        )
    }

    @Test
    fun fallbackOutsideAnAliasCycleWorksEvenWhenEvaluatedFirst() {
        val registry = Placeholders<Unit>()
            .alias("loop", placeholder("loop"))
            .alias("caption", placeholder("loop").orElse("unavailable"))
        val frame = registry.evaluate(Unit)
        assertEquals("unavailable", frame.value(placeholder("caption")))
        assertNull(frame.value(placeholder("loop")))
    }

    @Test
    fun duplicateRegistrationsCannotReplaceAnExistingProviderOrAlias() {
        val registry = Placeholders<Unit>()
            .provider("game:admin") { _, _ -> false }
            .alias("admin", placeholder("game:admin"))
        assertFailsWith<IllegalArgumentException> { registry.provider("game:admin") { _, _ -> true } }
        assertFailsWith<IllegalArgumentException> { registry.alias("admin", constant(true)) }
        assertEquals(false, registry.evaluate(Unit).value(placeholder("admin").orElse(true)))
    }
}
