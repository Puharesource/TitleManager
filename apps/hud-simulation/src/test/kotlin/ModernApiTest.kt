package dev.tarkan.titlemanager.simulation

import kotlin.test.Test
import kotlin.test.assertEquals

class ModernApiTest {
    @Test
    fun `automatic selection on both packaged Paper releases delivers the API title conversion`() {
        for (version in listOf("1.20.2", "1.20.4")) {
            val trace = runTitle(version, "Hello")
            assertEquals("bukkit-api", trace.adapter)
            trace.assertHello()
        }
    }

    @Test
    fun `Paper JSON player list and actionbar reach only their recipient`() {
        scenario("1.20.2", roster = true) {
            val alice = join("Alice")
            join("Bob")
            val before = packets("Bob")
            api.sendActionbar(alice, "Hello")
            advanceTo(1)
            api.setPlayerListHeaderAndFooter(alice, "Hello", "")
            advanceTo(2)
            assertEquals(before, packets("Bob"))
            assertEquals(listOf(
                "3c3f0110920508d5d83eed93d292f193afe7d705416c696365000000010000",
                "3c3f01faa5dca3c3d4354bae1bdde9e5a14b3b03426f62000000010000",
                "48267b226578747261223a5b7b2274657874223a2248656c6c6f227d5d2c2274657874223a22227d",
                "68107b2274657874223a2248656c6c6f227d0b7b2274657874223a22227d"
            ), packets("Alice").map { it.id.toString(16) + it.payload.toHexString() })
            val client = client("Alice")
            assertEquals("Hello", client.actionbar)
            client.playerListOpen = true
            assertEquals("Hello", client.playerList!!.header)
        }
    }
}
