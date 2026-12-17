package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.ActionbarPacket
import dev.tarkan.titlemanager.hud.TitlePacket
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.io.TempDir
import org.mockbukkit.mockbukkit.MockBukkit

class WelcomeScenarioTest {
    @Test
    fun `a suspended Actionbar cannot displace an eligible Title`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("welcome.yml").writeText("""
            worlds:
              arena:
                selection: sequential
                variants:
                  hint: {actionbar: Ready}
                  info: {title: Hello}
        """.trimIndent())
        scenario("1.20.4", folder) {
            join("Alice")
            api.suspendActionbar(MockBukkit.createMockPlugin("Guide"), player("Alice"))
            changeWorld("Alice", "arena")
            advanceTo(2)
            assertEquals("Hello", client("Alice").title)
            assertEquals(null, client("Alice").actionbar)
        }
    }

    @Test
    fun `the same identifiers advance independently on join and entry`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("welcome.yml").writeText("""
            selection: sequential
            variants:
              hello: {title: Hello}
              news: {title: News}
            worlds:
              arena:
                onJoin: {selection: sequential}
                onEnter: {selection: sequential}
        """.trimIndent())
        scenario("1.20.4", folder) {
            join("Alice", returning = true, world = "arena")
            advanceTo(2)
            assertEquals("Hello", client("Alice").title)
            changeWorld("Alice", "world")
            changeWorld("Alice", "arena")
            advanceTo(4)
            assertEquals("Hello", client("Alice").title)
            disconnect("Alice")
            join("Alice")
            advanceTo(6)
            assertEquals("Hello", client("Alice").title)
            disconnect("Alice")
            join("Alice", world = "arena")
            advanceTo(8)
            assertEquals("News", client("Alice").title)
            changeWorld("Alice", "world")
            changeWorld("Alice", "arena")
            advanceTo(10)
            assertEquals("News", client("Alice").title)
        }
    }

    @Test
    fun `random and weighted pairs alternate by default and shuffle exhausts each players pool`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("welcome.yml").writeText("""
            variants:
              join: {title: Join, weight: 90}
              shop: {title: Shop, weight: 10}
            worlds:
              arena:
                selection: weighted
              lobby:
                selection: shuffle
                variants:
                  join: {title: Join}
                  shop: {title: Shop}
                  news: {title: News}
        """.trimIndent())
        scenario("1.20.4", folder) {
            val names = listOf("Alice", "Bob")
            var tick = 0L
            for (world in listOf("world", "arena", "lobby")) {
                val draws = names.associateWith { mutableListOf<String>() }
                repeat(6) {
                    for (name in names) join(name, returning = true, world = world)
                    tick += 2
                    advanceTo(tick)
                    for (name in names) {
                        draws.getValue(name).add(checkNotNull(client(name).title))
                        disconnect(name)
                    }
                }
                for (titles in draws.values) {
                    val pool = if (world == "lobby") setOf("Join", "Shop", "News") else setOf("Join", "Shop")
                    titles.chunked(pool.size).forEach { assertEquals(pool, it.toSet()) }
                    titles.zipWithNext().forEach { (previous, next) -> assertTrue(previous != next) }
                }
            }
        }
    }

    @Test
    fun `disabling repeat avoidance preserves 90 to 10 weights across repeated world entries`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("welcome.yml").writeText("""
            worlds:
              arena:
                selection: weighted
                avoidRepeats: false
                variants:
                  join: {actionbar: Join, weight: 90}
                  shop: {actionbar: Shop, weight: 10}
        """.trimIndent())
        scenario("1.20.4", folder) {
            val names = listOf("Alice", "Bob")
            for (name in names) join(name, returning = true)
            repeat(300) { visit ->
                for (name in names) changeWorld(name, "arena")
                advanceTo(2L * visit + 2)
                for (name in names) changeWorld(name, "world")
            }
            for (name in names) {
                val bars = decoded(name).filterIsInstance<ActionbarPacket>()
                assertEquals(300, bars.size)
                // A wide band distinguishes proportional selection from alternation or uniform draws.
                assertTrue(bars.count { it.text == "Join" } in 220..299)
            }
        }
    }

    @Test
    fun `selection excludes disabled and unavailable variants before drawing`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("boss-bars.yml").writeText("enabled: false")
        folder.resolve("welcome.yml").writeText("""
            selection: sequential
            firstJoin: {enabled: false}
            variants:
              old: {title: Old, enabled: false}
              bar: {actionbar: News}
              boss: {bossBar: {text: Offline}}
              intro: {title: Hello}
        """.trimIndent())
        scenario("1.20.4", folder) {
            val alice = join("Alice", returning = false).apply { isOp = true }
            command("tm actionbar toggle welcome", alice)
            disconnect("Alice")
            repeat(2) { visit ->
                val again = join("Alice").apply { isOp = true }
                advanceTo(2L + 2 * visit)
                assertEquals("Hello", client("Alice").title)
                assertEquals(null, client("Alice").actionbar)
                if (visit == 1) command("tm title toggle", again)
                disconnect("Alice")
            }
            join("Alice")
            advanceTo(6)
            assertEquals(null, client("Alice").title)
            assertEquals(null, client("Alice").actionbar)
        }
    }

    @Test
    fun `disconnect before any packet keeps the choice but a partial delivery counts`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("welcome.yml").writeText("""
            selection: sequential
            variants:
              first: {title: Hello, actionbar: {text: Later, delay: 10t}}
              second: {actionbar: Ready}
        """.trimIndent())
        scenario("1.20.4", folder) {
            join("Alice", returning = true)
            disconnect("Alice")
            advanceTo(12)
            assertEquals(emptyList(), packets("Alice"))
            join("Alice")
            advanceTo(14)
            assertEquals("Hello", client("Alice").title)
            disconnect("Alice")
            advanceTo(25)
            join("Alice")
            disconnect("Alice")
            advanceTo(27)
            assertEquals(emptyList(), decoded("Alice").filterIsInstance<ActionbarPacket>())
            join("Alice")
            advanceTo(29)
            assertEquals("Ready", client("Alice").actionbar)
        }
    }

    @Test
    fun `each player resumes the next complete Welcome on reconnect`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("welcome.yml").writeText("""
            selection: sequential
            variants:
              community: {title: Join us, actionbar: Use /discord}
              shop: {title: New items, actionbar: Use /shop}
              help: {title: Questions, actionbar: Use /help}
        """.trimIndent())
        scenario("1.20.4", folder) {
            join("Alice", returning = true)
            advanceTo(2)
            assertEquals("Join us", client("Alice").title)
            assertEquals("Use /discord", client("Alice").actionbar)
            disconnect("Alice")
            join("Alice")
            join("Bob", returning = true)
            advanceTo(4)
            assertEquals("New items", client("Alice").title)
            assertEquals("Use /shop", client("Alice").actionbar)
            assertEquals("Join us", client("Bob").title)
            assertEquals("Use /discord", client("Bob").actionbar)
        }
    }

    @Test
    fun `bundled split files add the default Actionbar only on a Nether reconnect`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true\ntextFormat: minimessage")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        for (file in listOf("welcome-title.yml", "welcome-actionbar.yml")) {
            folder.resolve(file).writeText(checkNotNull(javaClass.getResource("/DefaultConfigs/$file")).readText())
        }
        scenario("1.20.4", folder) {
            join("Alice", returning = true, world = "world_nether")
            join("Bob", returning = true)
            advanceTo(21)
            // Compare each legacy display against the same message on the other visit.
            fun firstTitleDelay(name: String, after: Long = 0) = packets(name).zip(decoded(name)).first { (packet, part) ->
                packet.tick > after && part is TitlePacket.Title && part.text.isNotEmpty()
            }.first.tick - after
            fun actionbarTick(name: String) = packets(name).zip(decoded(name))
                .single { it.second is ActionbarPacket }.first.tick

            assertEquals(actionbarTick("Bob"), actionbarTick("Alice"))
            assertEquals("§cHope you enjoy your stay", client("Alice").subtitle)
            assertEquals("Welcome to My Server", client("Alice").actionbar)
            assertEquals("Welcome to My Server", client("Bob").actionbar)
            advanceTo(130)
            changeWorld("Bob", "world_nether")
            advanceTo(151)
            assertEquals(firstTitleDelay("Alice"), firstTitleDelay("Bob", 130))
            assertEquals("§cHope you enjoy your stay", client("Bob").subtitle)
            assertEquals(null, client("Bob").actionbar)
            assertEquals(1, decoded("Bob").filterIsInstance<ActionbarPacket>().size)
        }
    }

    @Test
    fun `Nether reconnect and entry share the Title and override only the Actionbar`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("welcome.yml").writeText("""
            worlds:
              world_nether:
                title: The Nether
                onJoin: {actionbar: Welcome back}
                onEnter: {actionbar: Watch your step}
              arena:
                actionbar: Ready
        """.trimIndent())
        scenario("1.20.4", folder) {
            join("Alice", returning = true, world = "world_nether")
            join("Bob", returning = true, world = "arena")
            advanceTo(2)
            assertEquals("The Nether", client("Alice").title)
            assertEquals("Welcome back", client("Alice").actionbar)
            assertEquals("Ready", client("Bob").actionbar)
            val reference = checkNotNull(javaClass.getResource("/paper/1.20.4-api.hex")).readText()
                .lineSequence().single { it.startsWith("2 ") }.substringAfter(' ')
            val packet = packets("Bob").single()
            assertEquals(reference, packet.id.toString(16) + packet.payload.toHexString())
            changeWorld("Bob", "world_nether")
            advanceTo(4)
            assertEquals("The Nether", client("Bob").title)
            assertEquals("Watch your step", client("Bob").actionbar)
        }
    }

    @Test
    fun `entry uses only the destination override and reload never repeats a greeting`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("welcome-title.yml").writeText("title: Duplicate\ndelayMilliseconds: 0")
        folder.resolve("welcome-actionbar.yml").writeText("title: Duplicate\ndelayMilliseconds: 0")
        folder.resolve("welcome.yml").writeText("""
            title: Home
            worlds:
              world_nether:
                title: The Nether
                onJoin: {enabled: false}
                onEnter: {subtitle: Watch your step}
              lobby:
                onEnter: {enabled: false}
        """.trimIndent())
        scenario("1.20.4", folder) {
            join("Alice", returning = true)
            join("Bob", returning = true, world = "world_nether")
            advanceTo(2)
            assertEquals("Home", client("Alice").title)
            repeat(2) { command("tm reload") }
            advanceTo(5)
            changeWorld("Alice", "lobby")
            advanceTo(8)
            changeWorld("Alice", "unconfigured")
            advanceTo(11)
            // Reload may clear a visible Title with an empty packet.
            fun greetings(name: String) = decoded(name).filter {
                (it is TitlePacket.Title && it.text.isNotEmpty()) || it is ActionbarPacket
            }
            assertEquals(emptyList(), greetings("Bob"))
            assertEquals(listOf(TitlePacket.Title("Home")), greetings("Alice"))
            changeWorld("Alice", "world_nether")
            advanceTo(14)
            assertEquals("The Nether", client("Alice").title)
            assertEquals("Watch your step", client("Alice").subtitle)
            assertEquals(listOf(TitlePacket.Title("Home"), TitlePacket.Title("The Nether")), greetings("Alice"))
        }
    }

    @Test
    fun `returning joins match the exact world while a first visit still uses the default`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("welcome.yml").writeText("""
            title: Home
            worlds:
              world_nether:
                title: The Nether
                onJoin: {subtitle: Welcome back}
              lobby:
                enabled: false
        """.trimIndent())
        scenario("1.20.4", folder) {
            join("New", returning = false, world = "world_nether")
            join("Returning", returning = true, world = "world_nether")
            join("Elsewhere", returning = true, world = "world_nether_2")
            join("Silent", returning = true, world = "lobby")
            advanceTo(2)
            assertEquals("Home", client("New").title)
            assertEquals("The Nether", client("Returning").title)
            assertEquals("Welcome back", client("Returning").subtitle)
            assertEquals("Home", client("Elsewhere").title)
            assertEquals(emptyList(), packets("Silent"))
        }
    }

    @Test
    fun `a disabled first visit stays silent while returning players share an elapsed delay`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("welcome.yml").writeText("""
            title: Hello %{name}
            delay: 1s
            firstJoin: {enabled: false}
        """.trimIndent())
        scenario("1.20.4", folder) {
            timing(tps = 10)
            capacity(64)
            join("New", returning = false)
            repeat(50) { join("Player$it", returning = true) }
            advanceTo(10)
            repeat(50) { assertEquals(null, client("Player$it").title) }
            advanceTo(11)
            repeat(50) { assertEquals("Hello Player$it", client("Player$it").title) }
            assertEquals(emptyList(), packets("New"))
        }
    }

    @Test
    fun `a first visit inherits the Title and phases and applies the enabled variant's overrides`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("scoreboard.yml").writeText("enabled: false")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("welcome.yml").writeText("""
            title: Hello
            delay: 1s
            timings: {fadeIn: 0t, stay: 2s, fadeOut: 1s}
            firstJoin:
              timings: {fadeOut: 0ms}
              variants:
                old: {enabled: false, title: Old}
                intro:
                  weight: 10
                  delay: 3t
                  timings: {stay: 3500ms}
                  subtitle: One
        """.trimIndent())
        scenario("1.20.4", folder) {
            timing(tps = 10)
            join("Alice", returning = false)
            advanceTo(3)
            assertEquals(null, client("Alice").title)
            advanceTo(4)
            assertEquals("Hello", client("Alice").title)
            assertEquals("One", client("Alice").subtitle)
            val reference = checkNotNull(javaClass.getResource("/paper/1.20.4-api.hex")).readText()
                .lineSequence().filter { it.startsWith("1 ") }.map { it.substringAfter(' ') }.toList()
            assertEquals(reference, packets("Alice").map { it.id.toString(16) + it.payload.toHexString() })
        }
    }
}
