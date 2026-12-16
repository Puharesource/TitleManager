package dev.tarkan.titlemanager.simulation

import kotlin.test.Test
import kotlin.test.assertEquals

class EnvironmentTest {
    @Test
    fun `a player with permission sees the updated player details and roster`() {
        scenario("1.20.4") {
            val alice = join("Alice")
            val bob = join("Bob")
            val message = "tm title msg Alice %{name} %{nick} %{ping}<nl>%{online}/%{max}"
            command(message, bob)
            advanceTo(2)
            assertEquals(emptyList(), packets("Alice"))
            updatePlayer("Bob", permissions = setOf("titlemanager.command.title.message"))
            updatePlayer("Alice", displayName = "Ace", health = 8.5, ping = 75)
            capacity(80)
            command(message, bob)
            advanceTo(4)
            assertEquals("Alice Ace 75", client("Alice").title)
            assertEquals("2/80", client("Alice").subtitle)
            assertEquals(8.5, alice.health)
            assertEquals(emptyList(), packets("Bob"))
        }
    }
}
