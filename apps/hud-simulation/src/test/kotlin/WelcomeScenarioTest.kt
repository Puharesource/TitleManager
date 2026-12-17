package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.ActionbarPacket
import dev.tarkan.titlemanager.hud.TitlePacket
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.io.TempDir

class WelcomeScenarioTest {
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
