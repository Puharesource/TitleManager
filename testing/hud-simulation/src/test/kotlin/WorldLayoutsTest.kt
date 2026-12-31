package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.configuration.convertSidebarOffline
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WorldLayoutsTest {
    @Test
    fun `a header change inherits the main footer and a disabled override clears the list`(@TempDir folder: File) {
        folder.resolve("config.yml").writeText("schemaVersion: 1\nmode: standard")
        folder.resolve("player-list.yml").writeText(
            """
            header: Lobby
            footer: Info
            updateIntervalMilliseconds: 500
            worlds:
              shop: {header: Shop}
              quiet: {enabled: false}
            """.trimIndent(),
        )
        val trace = scenario("1.20.4", folder) {
            join("Alice")
            advanceTo(5)
            fun list() = client("Alice").apply { playerListOpen = true }.playerList!!.run { header to footer }
            assertEquals("Lobby" to "Info", list())
            changeWorld("Alice", "shop")
            advanceTo(10)
            assertEquals("Shop" to "Info", list())
            advanceTo(60)
            changeWorld("Alice", "quiet")
            advanceTo(65)
            assertEquals("" to "", list())
            changeWorld("Alice", "world_nether")
            advanceTo(70)
            assertEquals("Lobby" to "Info", list())
        }
        assertEquals(1, trace.work(6L..10, "Alice", Display.PLAYER_LIST).packets)
        assertEquals(HudWork(), trace.work(11L..59, "Alice", Display.PLAYER_LIST))
    }

    @Test
    fun `disabled layouts without overrides stay off in the Nether after restart`(@TempDir folder: File) {
        folder.resolve("config.yml").writeText("schemaVersion: 1")
        folder.resolve("player-list.yml").writeText("enabled: false")
        folder.resolve("sidebar.yml").writeText("enabled: false")
        repeat(2) {
            val trace = scenario("1.20.4", folder) {
                join("Alice")
                advanceTo(5)
                changeWorld("Alice", "world_nether")
                advanceTo(20)
                assertEquals("", client("Alice").apply { playerListOpen = true }.playerList?.header)
                assertNull(client("Alice").sidebar)
            }
            assertEquals(HudWork(), trace.work(0L..20, "Alice", Display.PLAYER_LIST))
            assertEquals(HudWork(), trace.work(0L..20, "Alice", Display.SIDEBAR))
        }
    }

    @Test
    fun `legacy replacements and implicit worlds survive Sidebar conversion and restart`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        val list = folder.resolve("player-list.yml")
        val main = "header: Home\nfooter: Info\n"
        list.writeText(main)
        val sidebar = folder.resolve("scoreboard.yml")
        sidebar.writeText("title: Home\ncontent: |-\n  Bottom\n\n  Top")

        repeat(2) { run ->
            scenario("1.20.4", folder) {
                join("Alice")
                advanceTo(5)
                assertEquals(listOf("Top", "", "Bottom"), client("Alice").sidebar?.rows?.map { it.text })
                changeWorld("Alice", "world_nether")
                advanceTo(10)
                assertEquals(10, client("Alice").sidebar?.rows?.size)
                val view = client("Alice").apply { playerListOpen = true }.playerList!!
                assertContains(view.header, "My Server")
                assertContains(view.footer, "Online Players")
                reload(mapOf("player-list.yml" to main + "worlds: {shop: {header: Shop}}"))
                changeWorld("Alice", "shop")
                advanceTo(15)
                val shop = client("Alice").apply { playerListOpen = true }.playerList!!
                assertEquals("Shop", shop.header)
                assertContains(shop.footer, "Online Players")
            }
            if (run == 0) {
                list.writeText(main)
                val result = convertSidebarOffline(folder.toPath(), apply = true)
                assertEquals(0, result.exitCode, result.errors.toString())
                assertContains(sidebar.readText(), "world_nether")
            }
        }
    }
}
