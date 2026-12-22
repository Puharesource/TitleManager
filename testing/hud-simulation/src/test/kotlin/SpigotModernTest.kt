package dev.tarkan.titlemanager.simulation

import kotlin.test.Test
import kotlin.test.assertEquals

class SpigotModernTest {
    @Test
    fun `Spigot sends split titles and an empty subtitle through the string API`() {
        runTitle("1.17.1", "Hello").assertHello()
    }

    @Test
    fun `Spigot without the Paper actionbar method delivers styled chat above the hotbar`() {
        scenario("1.17.1") {
            val session = api.sendActionbar(join("Alice"), "&a&lHello")
            advanceTo(1)
            assertEquals("§a§lHello", client("Alice").actionbar)
            session.close()
            assertEquals(null, client("Alice").actionbar)
            assertEquals(
                listOf(
                    "2c7b22626f6c64223a747275652c22636f6c6f72223a22677265656e222c2274657874223a2248656c6c6f227d0200000000000000000000000000000000",
                    "0b7b2274657874223a22227d0200000000000000000000000000000000",
                ),
                packets("Alice").map { packet ->
                    assertEquals(0x0f, packet.id)
                    packet.payload.toHexString()
                },
            )
        }
    }

    @Test
    fun `Spigot before the Criteria API can display and remove a sidebar`() {
        scenario("1.17.1") {
            val alice = join("Alice")
            val session = api.setSidebar(alice, "Hello", listOf("row"))
            advanceTo(2)
            assertEquals("Hello", client("Alice").sidebar!!.title)
            assertEquals("row", client("Alice").sidebar!!.rows.single().text)
            session.close()
            assertEquals(null, client("Alice").sidebar)
        }
    }

    @Test
    fun `Spigot retains the converted header when opening the list`() {
        scenario("1.17.1", roster = true) {
            api.setPlayerListHeaderAndFooter(join("Alice"), "Hello", "")
            advanceTo(1)
            assertEquals(
                listOf(
                    "36000110920508d5d83eed93d292f193afe7d705416c69636500000000",
                    "5e267b226578747261223a5b7b2274657874223a2248656c6c6f227d5d2c2274657874223a22227d0b7b2274657874223a22227d",
                ),
                packets("Alice").map { it.id.toString(16) + it.payload.toHexString() },
            )
            val client = client("Alice")
            client.playerListOpen = true
            assertEquals("Hello", client.playerList!!.header)
        }
    }
}
