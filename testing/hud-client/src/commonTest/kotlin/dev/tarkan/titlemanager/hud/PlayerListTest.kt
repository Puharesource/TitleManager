package dev.tarkan.titlemanager.hud

import kotlin.test.Test
import kotlin.test.assertEquals

class PlayerListTest {
    private fun Client.receive(hex: String) = receive(Packet(0, "Alice", hex.take(2).toInt(16), hex.drop(2).hexToByteArray()))

    @Test
    fun openingAfterAnUpdateShowsTheLatestHeaderAndFooter() {
        val client = Client("1.20.4")
        client.receive("6a08000548656c6c6f080000")
        assertEquals(null, client.playerList)
        client.playerListOpen = true
        assertEquals("Hello", client.playerList?.header)
        client.playerListOpen = false
        client.receive("6a0a080005636f6c6f720005677265656e08000474657874000c48656c6c6f0a0a416c696365000a010004626f6c640108000474657874000342796500")
        client.advanceTo(1200)
        client.playerListOpen = true
        assertEquals("§aHello\n\nAlice", client.playerList?.header)
        assertEquals("§lBye", client.playerList?.footer)
    }

    @Test
    fun changingOrClearingTheHeaderDoesNotDisturbPlayerInfo() {
        for ((version, stream) in listOf(
            "1.8.8" to listOf(
                "380001faa5dca3c3d4354bae1bdde9e5a14b3b03426f6200000000",
                "38000110920508d5d83eed93d292f193afe7d705416c69636500000000",
                "380201faa5dca3c3d4354bae1bdde9e5a14b3bc502",
                "47072248656c6c6f22022222",
                "47022222022222",
                "38040110920508d5d83eed93d292f193afe7d7",
            ),
            "1.20.4" to listOf(
                "3c3f01faa5dca3c3d4354bae1bdde9e5a14b3b03426f62000000010000",
                "3c3f0110920508d5d83eed93d292f193afe7d705416c696365000000010000",
                "3c1001faa5dca3c3d4354bae1bdde9e5a14b3bc502",
                "6a08000548656c6c6f080000",
                "6a080000080000",
                "3b0110920508d5d83eed93d292f193afe7d7",
            ),
        )) {
            val client = Client(version)
            stream.take(4).forEach { client.receive(it) }
            client.playerListOpen = true
            val expected = listOf(ListedPlayer("Alice", 0), ListedPlayer("Bob", 325))
            assertEquals(PlayerList("Hello", "", listOf(expected)), client.playerList)
            client.receive(stream[4])
            assertEquals(PlayerList("", "", listOf(expected)), client.playerList)
            client.playerListOpen = false
            client.receive(stream[5])
            client.playerListOpen = true
            assertEquals(listOf(listOf(ListedPlayer("Bob", 325))), client.playerList?.columns)
        }
    }

    @Test
    fun malformedUpdatesDoNotReplaceThePreviousOverlay() {
        val client = Client("1.20.4")
        client.playerListOpen = true
        client.receive("6a08000548656c6c6f080000")
        val previous = client.playerList
        for (packet in listOf(
            "6a08000008", // missing footer length
            "6a08000008000000", // trailing byte
            "3c100110920508d5d83eed93d292f193afe7d7c5", // incomplete ping
            "3b0110920508", // incomplete UUID
            "38040110920508d5d83eed93d292f193afe7d7", // wrong version
        )) {
            kotlin.test.assertFailsWith<IllegalArgumentException> { client.receive(packet) }
            assertEquals(previous, client.playerList)
        }
    }
}
