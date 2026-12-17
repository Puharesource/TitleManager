package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationException
import dev.tarkan.titlemanager.hud.SidebarPacket
import dev.tarkan.titlemanager.hud.TitlePacket
import org.bukkit.NamespacedKey
import org.bukkit.attribute.Attribute
import org.bukkit.attribute.AttributeModifier
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class IntegrationScenarioTest {
    @Test
    fun `only referenced health inputs are read once per player per refresh`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText(
            "title: Stats\nrows: ['%{health}/%{max-health}', '%{hearts}/%{max-hearts}', '%{health-percentage}%']"
        )
        folder.resolve("player-list.yml").writeText("header: '%{builtin:health} %{max-hearts}'")
        scenario("1.20.4", folder) {
            val players = listOf(join("Alice"), join("Bob")).filterIsInstance<SimulatedPlayer>()
            assertEquals(2, players.size)
            fun counts() = players.map { listOf(it.healthReads, it.maximumHealthReads, it.absorptionReads) }
            advanceTo(5)
            val initial = counts()
            advanceTo(45)
            assertEquals(initial.map { (points, max, extra) -> listOf(points + 2, max + 2, extra) }, counts())
            reload(mapOf(
                "advanced.yml" to "usingConfig: true",
                "scoreboard.yml" to "title: Stats\nrows: ['%{name}']"
            ))
            advanceTo(50)
            val unused = counts()
            advanceTo(110)
            assertEquals(unused, counts())
        }
    }

    @Test
    fun `servers without Bukkit absorption report and use their living entity getter`() {
        for (version in listOf("1.8", "1.8.3", "1.8.8", "1.9", "1.9.4", "1.10.2", "1.11.2", "1.12.2", "1.13", "1.13.2")) {
            scenario(version) {
                val alice = join("Alice")
                alice.absorptionAmount = 4.5
                command("tm msg Alice %{health} +%{absorption}")
                advanceTo(2)
                assertEquals("20 +4.5", client("Alice").title)
                assertContains(hudWarning.orEmpty(), "absorption")
                alice.absorptionAmount = 1.25
                command("tm msg Alice %{builtin:absorption}")
                advanceTo(4)
                assertEquals("1.25", client("Alice").title)
            }
        }
    }

    @Test
    fun `absorption is independent of points and hearts on Bukkit`() {
        for (version in listOf("1.14.4", "1.20.4")) scenario(version) {
            val alice = join("Alice")
            alice.absorptionAmount = 3.75
            val show = "tm msg Alice %{health} %{hearts} %{health-percentage}% +%{absorption}"
            command(show)
            advanceTo(2)
            assertEquals("20 10 100% +3.75", client("Alice").title)
            alice.absorptionAmount = 0.0
            command(show)
            advanceTo(4)
            assertEquals("20 10 100% +0", client("Alice").title)
            assertEquals(null, hudWarning)
        }
    }

    @Test
    fun `health percentage uses effective maximum without scaling and stays bounded`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: false")
        scenario("1.20.4", folder) {
            val alice = join("Alice")
            val max = alice.getAttribute(Attribute.MAX_HEALTH)!!
            val bonus = AttributeModifier(NamespacedKey.minecraft("bonus"), 12.0, AttributeModifier.Operation.ADD_NUMBER)
            max.addModifier(bonus)
            alice.healthScale = 10.0
            alice.health = 24.5
            fun checkPercentage(tick: Long, expected: String) {
                command("tm msg Alice %{health}/%{max-health} %{health-percentage}%")
                advanceTo(tick)
                assertEquals(expected, client("Alice").title)
            }
            checkPercentage(2, "24.5/32 76.56%")
            max.removeModifier(bonus)
            checkPercentage(4, "24.5/20 100%")
            max.baseValue = 0.0
            checkPercentage(6, "24.5/0 0%")
        }
    }

    @Test
    fun `points and hearts follow each player through damage and healing`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText(
            "title: Stats\nrows: ['%{health}/%{max-health}', '%{hearts}/%{max-hearts}']"
        )
        scenario("1.20.4", folder) {
            val alice = join("Alice")
            alice.maxHealth = 32.5
            alice.health = 24.75
            join("Bob")
            fun lines(name: String) = client(name).sidebar!!.rows.map { it.text }
            advanceTo(5)
            assertEquals(listOf("24.75/32.5", "12.38/16.25"), lines("Alice"))
            assertEquals(listOf("20/20", "10/10"), lines("Bob"))
            alice.health = 5.25
            advanceTo(30)
            assertEquals(listOf("5.25/32.5", "2.63/16.25"), lines("Alice"))
            alice.health = 32.5
            advanceTo(55)
            assertEquals(listOf("32.5/32.5", "16.25/16.25"), lines("Alice"))
            assertEquals(listOf("20/20", "10/10"), lines("Bob"))
        }
    }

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
