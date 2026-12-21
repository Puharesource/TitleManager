package dev.tarkan.titlemanager.hud

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TitleTimingTest {
    @Test
    fun clientFadesFromTheArrivalTimeEvenBetweenServerTicks() {
        val client = Client("1.8.8")
        client.receive(Packet(1, "Alex", 0x45, "00072248656c6c6f22".hexToByteArray()), clientTick = 2.5)
        client.advanceTo(7.5)
        assertEquals(0.5, client.opacity)
    }

    @Test
    fun bothLinesFadeTogetherStayAndExpire() {
        val client = Client("1.8.8")
        client.receive(Packet(5, "Alex", 0x45, "02000000040000000200000006".hexToByteArray()))
        client.receive(Packet(5, "Alex", 0x45, "00072248656c6c6f22".hexToByteArray()))
        client.receive(Packet(5, "Alex", 0x45, "010422486922".hexToByteArray()))
        assertEquals(0.0, client.opacity)
        client.advanceTo(6.5)
        assertEquals(0.375, client.opacity)
        client.advanceTo(7)
        assertEquals(0.5, client.opacity)
        client.advanceTo(9)
        assertEquals(1.0, client.opacity)
        client.advanceTo(11)
        assertEquals(1.0, client.opacity)
        client.advanceTo(14)
        assertEquals(0.5, client.opacity)
        assertEquals("Hi", client.subtitle)
        client.advanceTo(17)
        assertEquals(0.0, client.opacity)
        assertNull(client.title)
        assertNull(client.subtitle)
    }

    @Test
    fun clearKeepsTimingsWhileResetRestoresTheDefaultFade() {
        for (version in listOf("1.8.8", "1.20.4")) {
            val client = Client(version)
            fun receive(tick: Long, legacy: String, modern: String) {
                val bytes = (if (version == "1.8.8") legacy else modern).hexToByteArray()
                client.receive(Packet(tick, "Alex", bytes.first().toInt(), bytes.drop(1).toByteArray()))
            }
            fun show(tick: Long) = receive(tick, "4500072248656c6c6f22", "6308000548656c6c6f")
            receive(0, "4502000000040000000200000006", "64000000040000000200000006")
            show(0)
            receive(1, "4503", "0f00")
            assertNull(client.title)
            show(2)
            client.advanceTo(4)
            assertEquals(0.5, client.opacity)
            receive(4, "4504", "0f01")
            assertNull(client.title)
            show(5)
            client.advanceTo(10)
            assertEquals(0.5, client.opacity)
            client.advanceTo(95)
            assertEquals(0.5, client.opacity)
            client.advanceTo(105)
            assertNull(client.title)
        }
    }
}
