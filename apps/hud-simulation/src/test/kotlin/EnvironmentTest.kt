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

    @Test
    fun `join and world events deliver the matching welcome only to the changing player`() {
        val folder = kotlin.io.path.createTempDirectory().toFile()
        try {
            folder.resolve("advanced.yml").writeText("usingConfig: true")
            for (file in listOf("scoreboard", "player-list", "welcome-actionbar")) {
                folder.resolve("$file.yml").writeText("enabled: false")
            }
            folder.resolve("welcome-title.yml").writeText("""
                title: 'Back %{name}'
                subtitle: '%{online} online'
                delayMilliseconds: 0
                firstJoin:
                  title: 'First %{name}'
                  subtitle: '%{world}'
                  delayMilliseconds: 0
                worlds:
                  island:
                    title: '%{nick} in %{world}'
                    subtitle: '%{ping} ms'
                    delayMilliseconds: 0
            """.trimIndent())
            fun run() = scenario("1.20.4", folder) {
                join("Alice")
                join("Bob", returning = true)
                advanceTo(2)
                assertEquals("First Alice", client("Alice").title)
                assertEquals("Back Bob", client("Bob").title)
                val bobPackets = packets("Bob")
                updatePlayer("Alice", displayName = "Ace", ping = 33)
                changeWorld("Alice", "island")
                advanceTo(4)
                assertEquals("Ace in island", client("Alice").title)
                assertEquals("33 ms", client("Alice").subtitle)
                disconnect("Alice")
                assertEquals(null, client("Alice").title)
                join("Alice")
                advanceTo(6)
                assertEquals("Back Alice", client("Alice").title)
                assertEquals("2 online", client("Alice").subtitle)
                assertEquals(bobPackets, packets("Bob"))
            }
            run().assertMatches(run())
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `lag advances UTC and plugin work while each world advances once per server tick`() {
        val folder = kotlin.io.path.createTempDirectory().toFile()
        try {
            folder.resolve("placeholder.yml").writeText("dateFormat: 'HH:mm:ss.SSS z'")
            scenario("1.8.8", folder) {
                join("Alice")
                worldTime("world", 23998)
                serverTime(java.time.Instant.parse("2024-06-01T23:59:59Z"))
                timing(tps = 10, lagMillis = 25)
                advanceTo(8)
                command("tm msg Alice %{server-time}<nl>%{world-time}")
                advanceTo(9)
                assertEquals("00:00:00.000 UTC", client("Alice").title)
                assertEquals("6", client("Alice").subtitle)
                command("tm msg Alice Rate<nl>%{tps}")
                advanceTo(10)
                kotlin.test.assertContains(packets("Alice").last().payload.decodeToString(), "\"text\":\"10.0\"")
            }
        } finally {
            folder.deleteRecursively()
        }
    }
}
