package dev.tarkan.titlemanager.simulation

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFailsWith

class TitleReferenceTest {
    @Test
    @Suppress("DEPRECATION")
    fun `timed Bukkit titles reproduce the server captures without loading TitleManager`() {
        for (reference in helloReferences.filter { it.protocol >= 335 && !it.adapter.startsWith("nms-") }) {
            val trace = serverScenario(reference.version) {
                val alice = join("Alice")
                advanceTo(1)
                alice.sendTitle("Hello", "", 0, 70, 0)
            }
            trace.assertHello(listOf(reference.copy(adapter = "server")))
        }
    }

    @Test
    fun `a missing reference fails the required action`() {
        val trace = runTitle("1.8.8", "Hello")
        val failure = assertFailsWith<AssertionError> { trace.assertHello(emptyList()) }
        for (detail in listOf("1.8.8", "legacy-direct-nms-v1_8_R3", "showTitle(Hello)", "tick 1", "missing reference")) {
            assertContains(failure.message.orEmpty(), detail)
        }
    }

    @Test
    fun `a different title identifies the first unexpected packet`() {
        val trace = runTitle("1.8.8", "World")
        val failure = assertFailsWith<AssertionError> { trace.assertHello() }
        for (detail in listOf(
            "1.8.8",
            "legacy-direct-nms-v1_8_R3",
            "showTitle(Hello)",
            "tick 1",
            "Alice",
            "packet #2",
            "expected tick 1 Alice 0x45 00072248656c6c6f22",
            "got tick 1 Alice 0x45 000722576f726c6422",
        )) {
            assertContains(failure.message.orEmpty(), detail)
        }
    }
}
