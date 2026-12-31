package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices
import dev.tarkan.titlemanager.minecraft.hud.sidebar.SidebarDefinition
import org.mockbukkit.mockbukkit.MockBukkit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class ConfiguredDisplayPreferenceTest {
    private val files = mapOf(
        "advanced.yml" to "usingConfig: true",
        "player-list.yml" to "header: Lobby\nfooter: Info",
        "sidebar.yml" to "title: Lobby\ncontent: Info",
    )

    @Test
    fun `toggles, world changes and reload leave both owners in control`() {
        val trace = withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice").apply { isOp = true }
                advanceTo(3)
                val arena = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Arena"))
                val quest = TitleManagerServices.requireFor(MockBukkit.createMockPlugin("Quest"))
                val list = arena.playerLists.show(alice, "Arena", "")
                val board = quest.sidebars.show(alice, SidebarDefinition.builder().heading("Quest").build())
                advanceTo(6)
                repeat(2) {
                    command("tm playerlist toggle", alice)
                    command("tm sidebar toggle", alice)
                    advanceTo(8L + it)
                    assertEquals("Arena", client("Alice").apply { playerListOpen = true }.playerList?.header)
                    assertEquals("Quest", client("Alice").sidebar?.title)
                }
                changeWorld("Alice", "island")
                advanceTo(12)
                reload(files + ("advanced.yml" to "usingConfig: false"))
                reload(files)
                advanceTo(16)
                assertFalse(list.isClosed)
                assertFalse(board.isClosed)
                assertEquals("Arena", client("Alice").apply { playerListOpen = true }.playerList?.header)
                assertEquals("Quest", client("Alice").sidebar?.title)

                list.close()
                board.close()
                changeWorld("Alice", "world")
                advanceTo(19)
                assertEquals("Lobby", client("Alice").apply { playerListOpen = true }.playerList?.header)
                assertEquals("Lobby", client("Alice").sidebar?.title)
            }
        }
        assertEquals(HudWork(), trace.work(6L..15, "Alice", Display.PLAYER_LIST))
        assertEquals(HudWork(), trace.work(6L..15, "Alice", Display.SIDEBAR))
    }

    @Test
    fun `a saved preference cannot start disabled displays until configuration permits them`() {
        val apiOnly = files + ("advanced.yml" to "usingConfig: false")
        val disabled = files + mapOf(
            "player-list.yml" to "enabled: false\nheader: Hidden",
            "sidebar.yml" to "enabled: false\ntitle: Hidden\ncontent: Info",
        )
        val trace = withScenarioFiles(apiOnly) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice").apply { isOp = true }
                advanceTo(2)
                command("tm playerlist toggle", alice)
                command("tm sidebar toggle", alice)
                advanceTo(4)
                disconnect("Alice")
                reload(files)
                val back = join("Alice").apply { isOp = true }
                advanceTo(6)
                reload(apiOnly)
                command("tm playerlist toggle", back)
                command("tm sidebar toggle", back)
                advanceTo(9)
                assertEquals(null, client("Alice").sidebar)
                assertEquals("", client("Alice").apply { playerListOpen = true }.playerList?.header)
                reload(disabled)
                changeWorld("Alice", "island")
                advanceTo(14)
                reload(files)
                advanceTo(17)
                assertEquals("Lobby", client("Alice").apply { playerListOpen = true }.playerList?.header)
                assertEquals("Lobby", client("Alice").sidebar?.title)
            }
        }
        assertEquals(HudWork(), trace.work(0L..13, "Alice", Display.PLAYER_LIST))
        assertEquals(HudWork(), trace.work(0L..13, "Alice", Display.SIDEBAR))
    }
}
