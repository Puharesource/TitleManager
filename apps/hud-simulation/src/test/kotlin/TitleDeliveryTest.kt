package dev.tarkan.titlemanager.simulation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class TitleDeliveryTest {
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
