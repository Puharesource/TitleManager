package dev.tarkan.titlemanager.simulation

import kotlin.test.Test
import kotlin.test.assertEquals

class DynamicBossBarTest {
    private fun settings(bars: String) = mapOf(
        "advanced.yml" to "usingConfig: true",
        "welcome-title.yml" to "enabled: false\nfirstJoin: {enabled: false}\nworlds: {}",
        "welcome-actionbar.yml" to "enabled: false\nfirstJoin: {enabled: false}\nworlds: {}",
        "player-list.yml" to "enabled: false\nworlds: {}",
        "scoreboard.yml" to "enabled: false\nworlds: {}",
        "boss-bars.yml" to "enabled: true\nbars:\n" + bars.prependIndent("  ")
    )

    @Test
    fun `capacity updates only the fill and clamps live ratios`() {
        val bars = "slots: {text: Capacity, progress: {current: '%{online}', max: '%{max}', inverted: true}}"
        withViewerFiles(settings(bars)) { folder ->
            scenario("1.9", folder) {
                capacity(4)
                join("Alice")
                advanceTo(2)
                val first = client("Alice").bossBars.single()
                assertEquals(0.75f, first.progress)
                join("Bob")
                advanceTo(4)
                assertEquals(first.copy(progress = 0.5f), client("Alice").bossBars.single())
                assertEquals(2, packets("Alice").size)
                capacity(1)
                advanceTo(20)
                assertEquals(0f, client("Alice").bossBars.single().progress)
                assertEquals(3, packets("Alice").size)
            }
        }
    }

    @Test
    fun `elapsed progress respects the activation clock and inversion`() {
        val bars = """
            ticks: {type: timed, text: Game, duration: 20t, progress: elapsed}
            time: {type: timed, text: Real, duration: 1s, progress: {value: remaining, inverted: true}}
        """.trimIndent()
        withViewerFiles(settings(bars)) { folder ->
            scenario("1.20.4", folder) {
                timing(tps = 10)
                join("Alice")
                bossBars.broadcast("ticks")
                bossBars.broadcast("time")
                advanceTo(5)
                join("Bob")
                for (name in listOf("Alice", "Bob")) {
                    assertEquals(listOf(0.25f, 0.5f), client(name).bossBars.map { it.progress })
                }
            }
        }
    }

    @Test
    fun `raw health drives personal percentages and ratios without display rounding`() {
        val bars = """
            health: {text: Health, progress: '%{health}'}
            hearts: {text: Hearts, progress: {current: '%{health}', max: '%{max-health}'}}
        """.trimIndent()
        withViewerFiles(settings(bars)) { folder ->
            scenario("1.20.4", folder) {
                join("Alice")
                join("Bob")
                updatePlayer("Alice", health = 8.5123)
                advanceTo(2)
                assertEquals(listOf(0.085123f, 0.425615f), client("Alice").bossBars.map { it.progress })
                assertEquals(listOf(0.2f, 1f), client("Bob").bossBars.map { it.progress })
            }
        }
    }

    @Test
    fun `invalid animated properties recover independently and warn once per property`() {
        val bars = "event: {text: '\${label}', color: '\${colors}', style: '\${styles}', progress: '\${fill}'}"
        val files = settings(bars) + mapOf(
            "animations/label.txt" to "[2]%{world|round:0}\n[2]Hi %{name}\n[2]%{world|round:0}\n[2]Go",
            "animations/colors.txt" to "[2]%{world}\n[2]green\n[2]red\n[2]yellow",
            "animations/styles.txt" to "[2]%{world}\n[2]segmented-6\n[2]%{world}\n[2]segmented-10",
            "animations/fill.txt" to "[2]%{world}\n[2]75\n[2]%{world}\n[2]20"
        )
        withViewerFiles(files) { folder ->
            scenario("1.20.4", folder) {
                join("Alice")
                val first = client("Alice").bossBars.single()
                assertEquals("", first.text)
                assertEquals("WHITE", first.color)
                assertEquals("SOLID", first.style)
                assertEquals(0f, first.progress)
                val warnings = hudWarning.orEmpty()
                for (field in listOf("text", "color", "style", "progress")) {
                    kotlin.test.assertContains(warnings, "bars.event.$field")
                }
                advanceTo(2)
                val valid = first.copy(text = "Hi Alice", color = "GREEN", style = "SEGMENTED_6", progress = 0.75f)
                assertEquals(valid, client("Alice").bossBars.single())
                val count = packets("Alice").size
                advanceTo(5)
                assertEquals(valid.copy(color = "RED"), client("Alice").bossBars.single())
                assertEquals(count + 1, packets("Alice").size)
                advanceTo(6)
                assertEquals(first.copy(text = "Go", color = "YELLOW", style = "SEGMENTED_10", progress = 0.2f),
                    client("Alice").bossBars.single())
                advanceTo(160)
                assertEquals(warnings, hudWarning)
            }
        }
    }

    @Test
    fun `a 300ms transition retargets from the current fill and freezes on a zero maximum`() {
        val bars = "load: {type: controlled, text: Load, progress: {current: 20, max: '%{ping}', transition: 300ms}}"
        withViewerFiles(settings(bars)) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                updatePlayer("Alice", ping = 100)
                bossBars.show("load", alice)
                fun assertFill(tick: Long, expected: Float) {
                    advanceTo(tick)
                    assertEquals(expected, client("Alice").bossBars.single().progress, "tick $tick")
                }
                assertFill(0, 0.2f)
                updatePlayer("Alice", ping = 20)
                assertFill(1, 0.2f)
                assertFill(3, 0.46666667f)
                updatePlayer("Alice", ping = 50)
                assertFill(4, 0.6f)
                assertFill(7, 0.5f)
                updatePlayer("Alice", ping = 0)
                assertFill(12, 0.5f)
                kotlin.test.assertContains(hudWarning.orEmpty(), "bars.load.progress")
                updatePlayer("Alice", ping = 100)
                assertFill(13, 0.5f)
                assertFill(16, 0.35f)
                assertFill(19, 0.2f)
            }
        }
    }

    @Test
    fun `players share capacity calculations and hidden animations resume on the current frame after lag`() {
        withViewerFiles(settings("initial: {type: controlled, text: Initial}")) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                join("Bob")
                val registry = checkNotNull(alice.server.servicesManager.load(
                    dev.tarkan.titlemanager.bukkit.api.PlaceholderTransformationRegistry::class.java))
                val owner = org.mockbukkit.mockbukkit.MockBukkit.createMockPlugin("Capacity")
                var reads = 0
                registry.register(owner, "loadfactor", {}) { value, _ ->
                    reads++
                    (value.toInt() * 10).toString()
                }
                val bars = "load: {type: controlled, text: '\${status}', progress: '%{online|loadfactor}'}"
                reload(settings(bars) + ("animations/status.txt" to "[2]Ready\n[2]Wait\n[2]Go"))
                bossBars.broadcast("load")
                assertEquals(1, reads)
                advanceTo(1)
                assertEquals(2, reads)
                assertEquals(0.2f, client("Bob").bossBars.single().progress)
                disconnect("Alice")
                disconnect("Bob")
                advanceTo(100)
                assertEquals(2, reads)
                join("Alice")
                assertEquals("Go", client("Alice").bossBars.single().text)
                assertEquals(3, reads)
                timing(lagMillis = 1650)
                advanceTo(101)
                assertEquals("Wait", client("Alice").bossBars.single().text)
                assertEquals(4, reads)
                assertEquals(0.1f, client("Alice").bossBars.single().progress)
            }
        }
    }

    @Test
    fun `refresh interval samples current frames without extending lifetime`() {
        val inputs = settings("a: {type: timed, duration: 7t, text: '\${labels}', progress: remaining}") +
            ("animations/labels.txt" to "[2]First\n[2]Skip\n[2]Last")
        val bars = "updateIntervalMilliseconds: 200\n" + inputs.getValue("boss-bars.yml")
        withViewerFiles(inputs + ("boss-bars.yml" to bars)) { folder ->
            scenario("1.20.4", folder) {
                join("Alice")
                bossBars.broadcast("a")
                advanceTo(3)
                assertEquals(1, packets("Alice").size)
                advanceTo(4)
                val updated = client("Alice").bossBars.single()
                assertEquals("Last", updated.text)
                assertEquals(3f / 7f, updated.progress)
                advanceTo(7)
                assertEquals(emptyList(), client("Alice").bossBars)
            }
        }
    }

    @Test
    fun `missing label placeholders affect only their own frames`() {
        val bars = "load: {text: '\${status}', progress: {value: 25, inverted: true}}"
        withViewerFiles(settings(bars) + ("animations/status.txt" to "[2]%{unknown}\n[2]Ready")) { folder ->
            scenario("1.20.4", folder) {
                join("Alice")
                val first = client("Alice").bossBars.single()
                assertEquals("", first.text)
                assertEquals(0.75f, first.progress)
                advanceTo(2)
                assertEquals(first.copy(text = "Ready"), client("Alice").bossBars.single())
                advanceTo(4)
                assertEquals(first.copy(text = "Ready"), client("Alice").bossBars.single())
            }
        }
    }
}
