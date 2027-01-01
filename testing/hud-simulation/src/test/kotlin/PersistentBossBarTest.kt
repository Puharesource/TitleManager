package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationException
import dev.tarkan.titlemanager.bukkit.configuration.validateOffline
import dev.tarkan.titlemanager.hud.BossBarEffects
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

class PersistentBossBarTest {
    private val inputs = mapOf(
        "advanced.yml" to "usingConfig: true\ntextFormat: minimessage",
        "welcome-title.yml" to "enabled: false\nfirstJoin: {enabled: false}\nworlds: {}",
        "welcome-actionbar.yml" to "enabled: false\nfirstJoin: {enabled: false}\nworlds: {}",
        "player-list.yml" to "enabled: false\nworlds: {}",
        "scoreboard.yml" to "enabled: false\nworlds: {}",
    )

    @Test
    fun `fixed Boss bar aliases and account names need no refresh after delivery`() {
        val settings = inputs + mapOf(
            "placeholder.yml" to "aliases: {brand: Lobby}",
            "boss-bars.yml" to "enabled: true\nbars: {home: {text: '%{brand} %{name}'}}",
        )
        val trace = withScenarioFiles(settings) { folder ->
            scenario("1.20.4", folder) {
                val scheduler = org.bukkit.Bukkit.getScheduler()
                val baseline = scheduler.pendingTasks.map { it.taskId }.toSet()
                join("Alice")
                advanceTo(50)
                assertEquals("Lobby Alice", client("Alice").bossBars.single().text)
                assertEquals(emptyList(), scheduler.pendingTasks.filter { it.taskId !in baseline })
            }
        }
        assertEquals(1, trace.work(display = Display.BOSS_BAR).renders)
        assertEquals(HudWork(), trace.work(3L..50, display = Display.BOSS_BAR))
    }

    @Test
    fun `enabling the bundled greeting shows each joining player their name`(@TempDir folder: File) {
        ScenarioFiles(folder).initialize(inputs)
        scenario("1.20.4", folder) {
            join("Alice")
            advanceTo(10)
            assertEquals(emptyList(), client("Alice").bossBars)
        }
        val file = folder.resolve("boss-bars.yml")
        file.writeText(file.readText().replaceFirst("enabled: false", "enabled: true"))
        scenario("1.20.4", folder) {
            join("Alice")
            join("Bob")
            advanceTo(10)
            for (name in listOf("Alice", "Bob")) {
                val bar = client(name).bossBars.single()
                assertEquals("§bWelcome to Skyhaven,§r §f$name", bar.text)
                assertEquals("BLUE", bar.color)
                assertEquals("SOLID", bar.style)
                assertEquals(1f, bar.progress)
                assertEquals(BossBarEffects(), bar.effects)
            }
        }
    }

    @Test
    fun `bundled capacity animation and timed event validate offline and run together`(@TempDir folder: File) {
        ScenarioFiles(folder).initialize(inputs)
        scenario("1.20.4", folder) { join("Alice") }
        val file = folder.resolve("boss-bars.yml")
        file.writeText(file.readText().replaceFirst("enabled: false", "enabled: true"))
        val report = validateOffline(folder.toPath())
        assertEquals(emptyList(), report.errors)
        assertContains(report.runtimeChecks.joinToString(), "boss-bars.yml")
        scenario("1.20.4", folder) {
            capacity(4)
            join("Alice")
            command("tm bb bc -bar=server-capacity")
            command("tm bb bc -bar=double-xp")
            advanceTo(2)
            val (event, _, capacity) = client("Alice").bossBars
            assertContains(event.text, "Double XP")
            assertEquals("SEGMENTED_10", capacity.style)
            assertContains(capacity.text, "1/4")
            assertEquals(0.25f, capacity.progress)
            advanceTo(8)
            assertNotEquals(capacity.text, client("Alice").bossBars.last().text)
            timing(tps = 1)
            advanceTo(308)
            join("Bob")
            advanceTo(309)
            for (name in listOf("Alice", "Bob")) {
                val bars = client(name).bossBars
                assertEquals(0.5f, bars.first().progress, 0.005f)
                assertEquals(0.5f, bars.last().progress)
                assertContains(bars.last().text, "2/4")
            }
            visibility("Alice", "Bob", false)
            advanceTo(312)
            assertContains(client("Alice").bossBars.last().text, "1/4")
            assertEquals(0.25f, client("Alice").bossBars.last().progress)
            assertEquals(0.5f, client("Bob").bossBars.last().progress)
            advanceTo(609)
            assertEquals(2, client("Alice").bossBars.size)
            command("tm bb remove server-capacity")
            advanceTo(611)
            assertContains(client("Alice").bossBars.single().text, "Welcome")
        }
    }

    @Test
    fun `only enabled persistent definitions appear and static displays stay idle until shutdown`() {
        val bars = """
            enabled: true
            textFormat: legacy
            bars:
              sign: {text: '&eWelcome', color: yellow, style: segmented-10, progress: 37.5}
              off: {enabled: false, text: Hidden}
              notice: {type: controlled, text: Notice}
              xp: {type: timed, duration: 10m, text: Double}
              warning:
                type: persistent
                text: Storm
                effects: {darkenSky: true, playMusic: true, fog: true}
        """.trimIndent()
        withScenarioFiles(inputs + ("boss-bars.yml" to bars)) { folder ->
            scenario("1.20.4", folder) {
                val scheduler = org.bukkit.Bukkit.getScheduler()
                val baseline = scheduler.pendingTasks.map { it.taskId }.toSet()
                val alice = join("Alice")
                val manager = alice.server.pluginManager
                advanceTo(600)
                val visible = client("Alice").bossBars
                assertEquals(listOf("§eWelcome", "Storm"), visible.map { it.text })
                assertEquals("YELLOW", visible.first().color)
                assertEquals("SEGMENTED_10", visible.first().style)
                assertEquals(0.375f, visible.first().progress)
                assertEquals(BossBarEffects(), visible.first().effects)
                assertEquals(BossBarEffects(true, true, true), visible.last().effects)
                assertEquals(2, packets("Alice").size)
                assertEquals(emptyList(), scheduler.pendingTasks.filter { it.taskId !in baseline })
                manager.disablePlugin(requireNotNull(manager.getPlugin("TitleManager")))
                assertEquals(emptyList(), client("Alice").bossBars)
                assertEquals(BossBarEffects(), client("Alice").bossBarEffects)
            }
        }
    }

    @Test
    fun `reload validates before replacing live bars and restores only enabled settings on restart`() {
        fun settings(bars: String) = inputs + ("boss-bars.yml" to "enabled: true\nbars:\n" + bars.prependIndent("  "))
        val initial = settings("a: {text: Hi}\nb: {text: Storm, effects: {fog: true}}")
        val edited = settings("a: {text: Ready, color: green, progress: 50}")
        withScenarioFiles(initial) { folder ->
            scenario("1.9", folder) {
                join("Alice")
                val active = client("Alice").bossBars
                assertEquals(listOf("Hi", "Storm"), active.map { it.text })
                val error = assertFailsWith<ConfigurationException> {
                    reload(settings("a: {text: Broken, progress: 101}"))
                }
                assertContains(error.message.orEmpty(), "bars.a.progress")
                advanceTo(10)
                assertEquals(active, client("Alice").bossBars)
                assertEquals(2, packets("Alice").size)
                reload(edited)
                val updated = client("Alice").bossBars.single()
                assertEquals(active.first().id, updated.id)
                assertEquals("Ready", updated.text)
                assertEquals("GREEN", updated.color)
                assertEquals(0.5f, updated.progress)
                assertEquals(BossBarEffects(), client("Alice").bossBarEffects)
                disconnect("Alice")
                join("Alice")
                assertEquals("Ready", client("Alice").bossBars.single().text)
                reload(inputs + ("boss-bars.yml" to "enabled: false"))
                assertEquals(emptyList(), client("Alice").bossBars)
            }
        }
        withScenarioFiles(edited) { folder ->
            scenario("1.9", folder) {
                join("Alice")
                assertEquals("Ready", client("Alice").bossBars.single().text)
            }
        }
    }

    @Test
    fun `1_8 skips configured bars without losing other HUD displays`() {
        val settings = inputs + mapOf(
            "boss-bars.yml" to "enabled: true\nbars: {info: {text: Hi}}",
            "actionbar.yml" to "enabled: true\ntext: Ready",
        )
        withScenarioFiles(settings) { folder ->
            scenario("1.8.8", folder) {
                val alice = join("Alice").apply { isOp = true }
                advanceTo(5)
                assertEquals(emptyList(), client("Alice").bossBars)
                assertEquals("Ready", client("Alice").actionbar)
                command("tm diagnostics", alice)
                advanceTo(7)
                assertContains(generateSequence { alice.nextMessage() }.joinToString(), "boss-bar=unavailable")
                reload(settings)
                advanceTo(10)
                assertEquals("Ready", client("Alice").actionbar)
            }
        }
    }
}
