package dev.tarkan.titlemanager.simulation

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.jupiter.api.io.TempDir

class WelcomeScenarioTest {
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
