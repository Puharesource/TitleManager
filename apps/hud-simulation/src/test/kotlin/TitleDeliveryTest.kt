package dev.tarkan.titlemanager.simulation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class TitleDeliveryTest {
    @Test
    fun `1_8_8 delivers the complete title through automatically selected direct NMS`() {
        val trace = runTitle("1.8.8", "Hello")
        assertEquals("legacy-direct-nms-v1_8_R3", trace.adapter)
        assertEquals(
            listOf(
                "4502000000000000004600000000",
                "4500072248656c6c6f22",
                "4501022222"
            ),
            trace.packets.map { it.id.toString(16) + it.payload.toHexString() }
        )
    }

    @Test
    fun `1_20_4 converts the Bukkit API call to the expected title packets`() {
        val trace = runTitle("1.20.4", "Hello")
        assertEquals("bukkit-api", trace.adapter)
        assertEquals(
            listOf(
                "64000000000000004600000000",
                "630a09000565787472610800000001000548656c6c6f08000474657874000000",
                "61080000"
            ),
            trace.packets.map { it.id.toString(16) + it.payload.toHexString() }
        )
    }

    @Test
    fun `a different title changes Alice's bytes and both matching client displays`() {
        for (version in listOf("1.8.8", "1.20.4")) {
            val first = runTitle(version, "Hello")
            val second = runTitle(version, "World")
            assertEquals("Hello", first.client("Alice").title, version)
            assertEquals("World", second.client("Alice").title, version)
            assertEquals(listOf(1L, 1L, 1L), second.packets.map { it.tick }, version)
            assertFalse(first.packets[1].payload.contentEquals(second.packets[1].payload), version)
        }
    }
}
