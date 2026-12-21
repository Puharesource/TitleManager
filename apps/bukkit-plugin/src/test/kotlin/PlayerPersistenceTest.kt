import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.storage.schema.PlayerInfo
import dev.tarkan.titlemanager.minecraft.storage.PlayerData
import dev.tarkan.titlemanager.minecraft.storage.PlayerPersistence
import dev.tarkan.titlemanager.minecraft.storage.PlayerStore
import dev.tarkan.titlemanager.selection.SelectionHistory
import org.mockbukkit.mockbukkit.MockBukkit
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlayerPersistenceTest {
    class Store : PlayerStore<PlayerInfo, SelectionHistory> {
        val players = mutableMapOf<String, PlayerInfo>()
        var fail = false
        var closes = 0

        override fun load(player: String): PlayerData<PlayerInfo, SelectionHistory> {
            check(!fail) { "Unavailable player store" }
            return PlayerData(players.getOrPut(player) { PlayerInfo(UUID.fromString(player)) }, emptyMap())
        }

        override fun savePreferences(player: String, preferences: PlayerInfo) {
            players[player] = preferences
        }

        override fun saveWelcome(player: String, context: String, history: SelectionHistory) = Unit

        override fun close() {
            closes++
        }
    }

    open class Host : TitleManagerPlugin() {
        val store = Store()
        var owns = false

        override fun openPersistence(): PlayerPersistence<PlayerInfo, SelectionHistory> = if (owns) {
            PlayerPersistence.owned({ store }) { throw it }
        } else {
            PlayerPersistence.borrowed(store) { throw it }
        }
    }

    @Test
    fun `borrowed storage stays available through reload and shutdown without local SQLite`() {
        val server = MockBukkit.mock()
        try {
            val host = MockBukkit.loadWith(
                Host::class.java,
                """
                name: TitleManager
                main: ${Host::class.java.name}
                version: 3
                commands:
                  titlemanager: {}
                """.trimIndent().byteInputStream(),
            )
            val player = server.addPlayer("Alice")
            player.setOp(true)
            assertTrue(server.execute("titlemanager", player, "sidebar", "toggle").hasSucceeded())
            // Reload must use the active connection's cached preferences, even
            // while the store is unavailable for new reads.
            host.store.fail = true
            repeat(4) {
                host.dataFolder.resolve("welcome.yml").writeText("title: Hello $it")
                host.reload()
            }
            host.store.fail = false
            server.pluginManager.disablePlugin(host)
            assertFalse(host.store.load(player.uniqueId.toString()).preferences.isSidebarEnabled)
            assertEquals(0, host.store.closes)
            assertFalse(host.dataFolder.resolve("playerinfo.sqlite").exists())
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `failed startup closes an owned store and releases a borrowed store`() {
        for (owns in listOf(true, false)) {
            val server = MockBukkit.mock()
            try {
                server.addPlayer("Bob")
                val host = server.pluginManager.loadPlugin(Host::class.java, emptyArray()) as Host
                host.owns = owns
                host.store.fail = true
                val failure = assertFails { server.pluginManager.enablePlugin(host) }
                assertTrue(generateSequence(failure) { it.cause }.any { it.message == "Unavailable player store" }, failure.toString())
                assertEquals(if (owns) 1 else 0, host.store.closes)
                server.pluginManager.disablePlugin(host)
                assertEquals(if (owns) 1 else 0, host.store.closes)
            } finally {
                MockBukkit.unmock()
            }
        }
    }
}
