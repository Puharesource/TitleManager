package dev.tarkan.titlemanager.simulation

import kotlin.test.Test
import kotlin.test.assertEquals

class PlayerListDeliveryTest {
    @Test
    fun `the roster reaches existing and new connections through the target player info writers`() {
        for ((version, reference) in listOf(
            "1.8.8" to listOf(
                "38000110920508d5d83eed93d292f193afe7d705416c69636500000000",
                "380001faa5dca3c3d4354bae1bdde9e5a14b3b03426f6200000000",
                "380201faa5dca3c3d4354bae1bdde9e5a14b3bc502",
                "380401faa5dca3c3d4354bae1bdde9e5a14b3b"
            ),
            "1.20.4" to listOf(
                "3c3f0110920508d5d83eed93d292f193afe7d705416c696365000000010000",
                "3c3f01faa5dca3c3d4354bae1bdde9e5a14b3b03426f62000000010000",
                "3c1001faa5dca3c3d4354bae1bdde9e5a14b3bc502",
                "3b01faa5dca3c3d4354bae1bdde9e5a14b3b"
            )
        )) scenario(version, roster = true) {
            join("Alice")
            advanceTo(1)
            join("Bob")
            advanceTo(2)
            updatePlayer("Bob", ping = 325)
            advanceTo(3)
            disconnect("Bob")
            fun bytes(name: String) = packets(name).map { it.id.toString(16) + it.payload.toHexString() }
            assertEquals(reference, bytes("Alice"))
            assertEquals(listOf(0L, 1L, 2L, 3L), packets("Alice").map { it.tick })
            assertEquals(reference.take(3), bytes("Bob"))
            assertEquals(listOf(1L, 1L, 2L), packets("Bob").map { it.tick })
        }
    }

    @Test
    fun `automatic and forced sends match the header and footer references with unchanged updates suppressed`() {
        for ((version, adapter) in listOf("1.8.8" to null, "1.20.4" to null, "1.20.4" to "nms-v1_20_R3")) {
            scenario(version, adapter = adapter) {
                val alice = join("Alice")
                join("Bob")
                api.setPlayerListHeaderAndFooter(alice, "Hello", "")
                advanceTo(100)
                api.clearPlayerListHeaderAndFooter(alice)
                advanceTo(102)
                val expected = if (version == "1.8.8") listOf("47072248656c6c6f22022222", "47022222022222")
                    else listOf("6a08000548656c6c6f080000", "6a080000080000")
                assertEquals(expected, packets("Alice").map { it.id.toString(16) + it.payload.toHexString() })
                assertEquals(emptyList(), packets("Bob"))
            }
        }
    }
}
