package dev.tarkan.titlemanager.simulation

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlin.test.Test
import kotlin.test.assertEquals

class EnvironmentTest {
    @Test
    fun `unordered duration changes replay the current connection at the same elapsed time`() {
        val trace = scenario("1.20.4") {
            val alice = join("Alice")
            api.actionbars.send(alice, "Previous")
            advanceTo(2)
            disconnect("Alice")
            join("Alice")
            command("tm msg -fadein=4 -stay=2 -fadeout=6 Alice Hello<nl>Hi")
            advanceTo(3)
            timing(lagMillis = 25)
            advanceTo(5)
        }
        val replay = trace.copy(tickDurations = mapOf(3L to 75L, 0L to 50L)).client("Alice")
        assertEquals(0.75, replay.opacity)
        assertEquals(null, replay.actionbar)
    }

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
            folder.resolve("welcome-title.yml").writeText(
                """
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
                """.trimIndent(),
            )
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

    @Test
    fun `the viewer replays timed edits to player and world settings on a fresh server`() {
        val folder = kotlin.io.path.createTempDirectory().toFile()
        try {
            val viewer = ReplaySession("Hello", folder)
            fun send(json: String) = viewer.submit(kotlinx.serialization.json.Json.parseToJsonElement(json).jsonObject)
            send("""{"action":"environment","changes":[{"type":"server","capacity":55,"tps":10,"lagMillis":20,"serverTime":1200}]}""")
            send("""{"action":"environment","changes":[{"type":"player","name":"Alice","health":5,"ping":42,"displayName":"Ace","world":"reef","worldTime":6000,"permissions":["titlemanager.command.title.message"]}]}""")
            val result = send("""{"action":"run","command":"tm msg Alice %{nick} %{ping}<nl>%{world} %{world-time} %{max}","sender":"Alice"}""")
            val environment = result.getValue("environment").jsonObject.getValue("2").jsonObject
            assertEquals(5.0, environment.getValue("online").jsonArray.single().jsonObject.getValue("health").jsonPrimitive.double)
            assertEquals(120, result.getValue("tickDurations").jsonObject.getValue("2").jsonPrimitive.int)
            send("""{"action":"version","version":"1.8.8"}""")
            val replay = send("""{"action":"version","version":"1.20.4"}""")
            assertEquals(result["packets"], replay["packets"])
            val client = dev.tarkan.titlemanager.hud.Client("1.20.4")
            for (packet in replay.getValue("packets").jsonArray) {
                val data = packet.jsonObject
                client.receive(
                    dev.tarkan.titlemanager.hud.Packet(
                        data.getValue("tick").jsonPrimitive.long,
                        "Alice",
                        data.getValue("id").jsonPrimitive.int,
                        data.getValue("payload").jsonPrimitive.content.hexToByteArray(),
                    ),
                )
            }
            assertEquals("Ace 42", client.title)
            assertEquals("reef 6000 55", client.subtitle)
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `a client keeps fading as the server slows down`() {
        val trace = scenario("1.8.8") {
            join("Alice")
            command("tm msg -fadein=4 -stay=2 -fadeout=6 Alice Hello<nl>Hi")
            at(1, EnvironmentInput.Server(20, 20, 25, 50))
            advanceTo(3)
            assertEquals(0.75, client("Alice").opacity)
        }
        assertEquals(0.75, trace.client("Alice").opacity)
    }

    @Test
    fun `a pending title cannot leak from a disconnected player into a new session`() {
        for (version in listOf("1.20.4", "1.8.8")) {
            scenario(version) {
                join("Alice")
                command("tm msg Alice Late<nl>First")
                advanceTo(0)
                disconnect("Alice")
                join("Alice")
                advanceTo(2)
                assertEquals(emptyList(), packets("Alice"))
                assertEquals(null, client("Alice").title)
            }
        }
    }

    @Test
    fun `a player joining an existing world sees only its online roster and default capacity`() {
        scenario("1.20.4") {
            join("Alice")
            join("Bob", world = "island")
            join("Chris", world = "island")
            disconnect("Chris")
            command("tm msg Bob %{world-online} in %{world}<nl>%{online}/%{max}")
            advanceTo(1)
            assertEquals("1 in island", client("Bob").title)
            assertEquals("2/20", client("Bob").subtitle)
        }
    }
}
