package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationException
import dev.tarkan.titlemanager.hud.SidebarPacket
import dev.tarkan.titlemanager.hud.TitlePacket
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class IntegrationScenarioTest {
    @Test
    fun `a failed reload preserves both the alias and the live built-in`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: false")
        folder.resolve("placeholder.yml").writeText("aliases: {Health: Vitality}")
        scenario("1.20.4", folder) {
            join("Alice")
            val failure = assertFailsWith<ConfigurationException> {
                reload(mapOf(
                    "placeholder.yml" to "aliases: {Health: Changed, NaMe: Hero}",
                    "advanced.yml" to "usingConfig: false"
                ))
            }
            assertContains(failure.message.orEmpty(), "NaMe")
            val unknown = assertFailsWith<ConfigurationException> {
                reload(mapOf(
                    "placeholder.yml" to "aliases: {Health: Changed}",
                    "player-list.yml" to "header: '%{builtin:heath}'",
                    "advanced.yml" to "usingConfig: true"
                ))
            }
            assertContains(unknown.message.orEmpty(), "builtin:heath")
            updatePlayer("Alice", health = 11.5)
            command("tm msg Alice %{health} %{builtin:health}")
            advanceTo(2)
            assertEquals("Vitality 11.5", client("Alice").title)
        }
    }

    @Test
    fun `health without a collision refreshes a Sidebar only when the text changes`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true\ntextFormat: minimessage")
        folder.resolve("scoreboard.yml").writeText("title: Stats\nrows: ['%{HEALTH} / %{builtin:health}']")
        for (version in listOf("1.8.8", "1.20.4")) scenario(version, folder) {
            join("Alice")
            advanceTo(5)
            assertEquals("20 / 20", client("Alice").sidebar!!.rows.single().text)
            val initial = decoded("Alice").filterIsInstance<SidebarPacket>()
            advanceTo(45)
            assertEquals(initial, decoded("Alice").filterIsInstance<SidebarPacket>())
            updatePlayer("Alice", health = 15.375)
            advanceTo(70)
            assertEquals("15.38 / 15.38", client("Alice").sidebar!!.rows.single().text)
        }
    }

    @Test
    fun `a mixed case alias wins while explicit health follows each recipient`() {
        val folder = kotlin.io.path.createTempDirectory().toFile()
        try {
            folder.resolve("advanced.yml").writeText("usingConfig: false\nusingBungeeCord: true")
            folder.resolve("placeholder.yml").writeText("aliases:\n  HeAlTh: Vitality\n  unit: points")
            scenario("1.20.4", folder, integrations = IntegrationResponses(lobbyCount = 37)) {
                join("Alice")
                join("Bob")
                updatePlayer("Alice", health = 8.5)
                for (player in listOf("Alice", "Bob")) {
                    command("tm msg $player %{HEALTH} %{BuIlTiN:hEaLtH} %{Unit}<nl>%{online:lobby}")
                }
                advanceTo(2)
                assertEquals("Vitality 8.5 points", client("Alice").title)
                assertEquals("Vitality 20 points", client("Bob").title)
                assertEquals("37", client("Alice").subtitle)
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `a response change affects subsequent messages and repeats byte for byte`() {
        val folder = kotlin.io.path.createTempDirectory().toFile()
        try {
            folder.resolve("advanced.yml").writeText("usingConfig: false\nusingBungeeCord: true")
            val initial = IntegrationResponses(mapOf("Alice" to 10.0), mapOf("Alice" to "Guest"), 21)
            fun run() = scenario("1.20.4", folder, integrations = initial) {
                join("Alice")
                val line = "tm msg Alice %hud_rank% %{balance}<nl>%{online:lobby}"
                command(line)
                advanceTo(2)
                assertEquals("Guest 10", client("Alice").title)
                assertEquals("21", client("Alice").subtitle)
                at(9, IntegrationResponses(mapOf("Alice" to 20.0), mapOf("Alice" to "Guide"), 14))
                command(line)
                advanceTo(10)
                assertEquals("Guide 20", client("Alice").title)
                assertEquals("14", client("Alice").subtitle)
            }
            run().assertMatches(run())
            scenario("1.20.4", folder) {
                join("Alice")
                command("tm msg Alice %hud_rank% %{balance}<nl>%{online:lobby}")
                advanceTo(1)
                assertEquals("%hud_rank% no-econ", client("Alice").title)
                assertEquals("0", client("Alice").subtitle)
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `BungeeCord supplies a network count while missing servers have zero players`() {
        val folder = kotlin.io.path.createTempDirectory().toFile()
        try {
            folder.resolve("advanced.yml").writeText("usingConfig: false\nusingBungeeCord: true")
            scenario("1.20.4", folder, integrations = IntegrationResponses(lobbyCount = 37)) {
                join("Alice")
                join("Bob")
                advanceTo(2)
                for (name in listOf("Alice", "Bob")) {
                    command("tm msg $name %{online:lobby} %{online:missing}<nl>%{bungeecord-online}")
                }
                advanceTo(3)
                for (name in listOf("Alice", "Bob")) {
                    assertEquals(TitlePacket.Title("37 0"), decoded(name).filterIsInstance<TitlePacket.Title>().single())
                    assertEquals("37 0", client(name).title)
                    assertEquals("37", client(name).subtitle)
                }
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `PlaceholderAPI expands a rank for its owner and preserves unresolved requests`() {
        val responses = IntegrationResponses(ranks = mapOf("Alice" to "Guide", "Bob" to "Builder"))
        scenario("1.8.8", integrations = responses) {
            for ((player, rank) in listOf("Alice" to "Guide", "Bob" to "Builder", "Cal" to "%hud_rank%")) {
                join(player)
                command("tm msg $player %hud_rank%<nl>%hud_missing%")
                advanceTo(environment().tick + 1)
                assertEquals(TitlePacket.Title(rank), decoded(player).filterIsInstance<TitlePacket.Title>().single())
                assertEquals(rank, client(player).title)
                assertEquals("%hud_missing%", client(player).subtitle)
            }
        }
        scenario("1.8.8") {
            join("Alice")
            command("tm msg Alice %hud_rank%<nl>%{balance}")
            advanceTo(1)
            assertEquals("%hud_rank%", client("Alice").title)
            assertEquals("no-econ", client("Alice").subtitle)
        }
    }

    @Test
    fun `Vault balances use the plugin number format for each recipient`() {
        val responses = IntegrationResponses(balances = mapOf("Alice" to 1234.5, "Bob" to 75.0))
        scenario("1.20.4", integrations = responses) {
            join("Alice")
            join("Bob")
            command("tm msg Alice %{balance}")
            command("tm msg Bob %{balance}")
            advanceTo(2)
            assertEquals(TitlePacket.Title("1,234.5"), decoded("Alice").filterIsInstance<TitlePacket.Title>().last())
            assertEquals("1,234.5", client("Alice").title)
            assertEquals(TitlePacket.Title("75"), decoded("Bob").filterIsInstance<TitlePacket.Title>().last())
            assertEquals("75", client("Bob").title)
        }
    }
}
