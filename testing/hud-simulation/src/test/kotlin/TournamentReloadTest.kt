package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationException
import dev.tarkan.titlemanager.engine.text.richText
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarDefinition
import dev.tarkan.titlemanager.minecraft.hud.title.Title
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.mockbukkit.mockbukkit.MockBukkit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TournamentReloadTest {
    private val files = mapOf(
        "advanced.yml" to "usingConfig: true",
        "welcome.yml" to "title: Hello",
        "player-list.yml" to "header: Tournament\nfooter: Lobby",
        "sidebar.yml" to "title: Lobby\ncontent: Info",
    )

    @Test
    fun `Welcome edits leave a tournament on its original deadline without refreshing unrelated displays`() {
        val trace = withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice", returning = true)
                advanceTo(5)
                val arena = MockBukkit.createMockPlugin("Arena")
                val manager = TitleManagerServices.requireFor(arena)
                val board = manager.sidebars.show(alice, SidebarDefinition.builder().heading("Round").build())
                val timer = manager.countdowns.serverWide("round", TitleManagerDuration.ticks(20))
                timer.onComplete { manager.titles.show(alice, Title(richText("Finish"), null, 0, 40, 0)) }
                timer.start()
                advanceTo(8)
                val tasks = pendingPluginTasks()
                assertFailsWith<ConfigurationException> { reload(files + ("welcome.yml" to "title: '\${missing}'")) }
                repeat(6) {
                    reload(files + ("welcome.yml" to "title: Hello $it"))
                    assertFalse(board.isClosed)
                    advanceTo(10L + it)
                    assertEquals(tasks, pendingPluginTasks())
                }
                advanceTo(24)
                assertEquals("Hello", client("Alice").title)
                assertEquals("Round", client("Alice").sidebar?.title)
                advanceTo(25)
                assertEquals("Finish", client("Alice").title)
                val replacement = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Quest")).sidebars
                replacement.show(alice, SidebarDefinition.builder().heading("Quest").build())
                assertTrue(board.isClosed)
                arena.server.pluginManager.disablePlugin(arena)
                advanceTo(30)
                assertEquals("Quest", client("Alice").sidebar?.title)
                join("Bob", returning = true)
                advanceTo(33)
                assertEquals("Hello 5", client("Bob").title)
            }
        }
        assertEquals(HudWork(), trace.work(9L..24))
    }

    @Test
    fun `a player joining after rejection sees the original animation even when its file was edited`() {
        val settings = files + mapOf(
            "player-list.yml" to "header: '\${round}'\nfooter: Lobby",
            "animations/round.txt" to "[5]Tournament",
        )
        withScenarioFiles(settings) { folder ->
            scenario("1.20.4", folder) {
                val invalid = settings + mapOf(
                    "welcome.yml" to "title: '\${missing}'",
                    "animations/round.txt" to "[5]Rejected",
                )
                assertFailsWith<ConfigurationException> { reload(invalid) }
                join("Alice", returning = true)
                advanceTo(4)
                assertEquals("Tournament", client("Alice").apply { playerListOpen = true }.playerList?.header)
            }
        }
    }

    @Test
    fun `a late viewer shares active frames across edits and the last disconnect releases the cycle`() {
        val settings = mapOf(
            "advanced.yml" to "usingConfig: false",
            "animations/round.txt" to "[4]Blue\n[4]Gold",
        )
        val trace = withScenarioFiles(settings) { folder ->
            scenario("1.20.4", folder) {
                val arena = MockBukkit.createMockPlugin("Arena")
                val lists = TitleManagerServices.requireFor(arena).playerLists
                val frame = "\${round}"
                val alice = lists.show(join("Alice"), frame, "%{online}")
                advanceTo(3)
                repeat(5) { index ->
                    reload(settings + ("welcome.yml" to "title: Hello $index"))
                    val bob = lists.show(join("Bob"), frame, "%{online}")
                    advanceTo(6L + index * 6)
                    val display = client("Alice").apply { playerListOpen = true }.playerList!!
                    assertEquals("2", display.footer)
                    if (index == 0) {
                        assertEquals("Gold", display.header)
                        assertEquals("Blue", client("Bob").apply { playerListOpen = true }.playerList!!.header)
                    }
                    disconnect("Bob")
                    assertTrue(bob.isClosed)
                    advanceTo(9L + index * 6)
                    assertEquals("1", client("Alice").apply { playerListOpen = true }.playerList!!.footer)
                }
                disconnect("Alice")
                assertTrue(alice.isClosed)
                advanceTo(40)
                val fresh = lists.show(join("Alice"), frame, "")
                advanceTo(43)
                arena.server.pluginManager.disablePlugin(arena)
                assertTrue(fresh.isClosed)
                advanceTo(80)
            }
        }
        assertEquals(2, trace.work(0L..39).preparedFrames)
        assertEquals(2, trace.work(40L..43).preparedFrames)
        assertEquals(HudWork(), trace.work(45L..80))
    }

    @Test
    fun `a delayed split Welcome cannot clear its replacement at expiry`() {
        val settings = mapOf(
            "advanced.yml" to "usingConfig: true",
            "welcome-title.yml" to "enabled: false",
            "welcome-actionbar.yml" to "title: Hello\ndelayMilliseconds: 500\nduration: 5t",
            "actionbar.yml" to "enabled: true\ntext: Lobby",
            "player-list.yml" to "enabled: false",
            "sidebar.yml" to "enabled: false",
        )
        withScenarioFiles(settings) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice", returning = true)
                advanceTo(3)
                reload(settings + ("actionbar.yml" to "enabled: true\ntext: Plaza"))
                advanceTo(11)
                assertEquals("Hello", client("Alice").actionbar)
                val combat = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Combat"))
                val warning = combat.actionbars.showPersistent(alice, "Warning")
                advanceTo(12)
                assertEquals("Warning", client("Alice").actionbar)
                advanceTo(18)
                assertFalse(warning.isClosed)
                assertEquals("Warning", client("Alice").actionbar)
                warning.close()
                assertEquals("Plaza", client("Alice").actionbar)
                assertEquals(listOf(1L, 4L, 11L, 12L, 18L), packets("Alice").map { it.tick })
            }
        }
    }

    @Test
    fun `a delayed completion keeps its original send tick through edits to a different display`() {
        val countdown = """
            countdowns:
              round:
                duration: 4t
                start: automatic
                onComplete: {chat: [Finish], delay: 6t}
        """.trimIndent()
        val settings = files + ("countdowns.yml" to countdown)
        withScenarioFiles(settings) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice", returning = true)
                advanceTo(5)
                reload(settings + ("actionbar.yml" to "enabled: true\ntext: Plaza"))
                advanceTo(9)
                assertEquals(null, alice.nextMessage())
                advanceTo(10)
                assertEquals("Finish", alice.nextMessage())
                advanceTo(16)
                assertEquals(null, alice.nextMessage())
            }
        }
    }

    @Test
    fun `a replacement transformation rebinds configured expressions even with unchanged YAML`() {
        val settings = files + ("player-list.yml" to "header: '%{name|rank}'\nfooter: Lobby")
        scenario("1.20.4") {
            val owner = MockBukkit.createMockPlugin("Ranks")
            val registry = TitleManagerServices.requireFor(owner).transformations
            val old = registry.register("rank", {}) { name, _ -> "Member $name" }
            reload(settings)
            join("Alice", returning = true)
            advanceTo(4)
            fun header() = client("Alice").apply { playerListOpen = true }.playerList?.header
            assertEquals("Member Alice", header())
            old.close()
            registry.register("rank", {}) { name, _ -> "Admin $name" }
            reload(settings)
            advanceTo(8)
            assertEquals("Admin Alice", header())
        }
    }
}
