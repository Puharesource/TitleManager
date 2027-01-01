package dev.tarkan.titlemanager.simulation

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class TitleDeliveryTest {
    @Test
    fun `a packet writer failure in a plugin job fails the scenario without a client assertion`() {
        val error = assertFailsWith<AssertionError> {
            scenario("1.8.8") {
                api.actionbars.send(join("Alice"), "Q".repeat(33000))
                advanceTo(3)
            }
        }
        assertContains(error.message.orEmpty(), "1.8.8 (legacy-direct-nms-v1_8_R3) tick 1")
        assertContains(error.message.orEmpty(), "advanceTo(3)")
        assertContains(error.message.orEmpty(), "32767")
    }

    @Test
    fun `a different title changes Alice's bytes and both matching client displays`() {
        for (target in titleTargets) {
            val version = target.version
            val first = runTitle(version, "Hello")
            val second = runTitle(version, "World")
            assertEquals("Hello", first.client("Alice").title, version)
            assertEquals("World", second.client("Alice").title, version)
            assertEquals(listOf(1L, 1L, 1L), second.packets.map { it.tick }, version)
            assertFalse(first.packets[1].payload.contentEquals(second.packets[1].payload), version)
        }
    }
}
