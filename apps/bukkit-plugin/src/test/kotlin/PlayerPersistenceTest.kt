import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.storage.schema.PlayerInfo
import dev.tarkan.titlemanager.minecraft.storage.PlayerData
import dev.tarkan.titlemanager.minecraft.storage.PlayerPersistence
import dev.tarkan.titlemanager.minecraft.storage.PlayerStore
import dev.tarkan.titlemanager.selection.SelectionHistory
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.mockbukkit.mockbukkit.MockBukkit
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlayerPersistenceTest : TitleManagerPluginMockBukkitTestSupport() {
    class Store : PlayerStore<PlayerInfo, SelectionHistory> {
        val players = mutableMapOf<String, PlayerInfo>()
        val reading = CountDownLatch(1)
        var release = CountDownLatch(0)
        var fail = false
        var closes = 0

        override fun load(player: String): PlayerData<PlayerInfo, SelectionHistory> {
            reading.countDown()
            check(release.await(5, TimeUnit.SECONDS)) { "Player read blocked" }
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
    fun `an existing player can keep ticking and reload while startup storage is blocked`() {
        val server = MockBukkit.mock()
        val host = server.pluginManager.loadPlugin(Host::class.java, emptyArray()) as Host
        host.store.release = CountDownLatch(1)
        try {
            val alice = CapturingPlayerMock(server, "Alice")
            server.addPlayer(alice)
            val bob = server.addPlayer("Bob")
            host.dataFolder.mkdirs()
            val list = host.dataFolder.resolve("player-list.yml")
            list.writeText("header: Old")
            server.pluginManager.enablePlugin(host)
            assertTrue(host.store.reading.await(5, TimeUnit.SECONDS))
            performMockBukkitTick()
            assertTrue(bob.disconnect())
            list.writeText("header: Current")
            host.reload()
            assertTrue(alice.playerLists.isEmpty())
            host.store.release.countDown()
            assertEquals("Current", awaitNextPlayerList(alice).header)
            val storage = host.runtime.storage
            runBlocking { storage.load(UUID.randomUUID()) }
            assertFails { storage.get(bob) }
        } finally {
            host.store.release.countDown()
            MockBukkit.unmock()
        }
    }

    @Test
    fun `a pending read cannot repopulate preferences after the connection closes`() {
        val server = MockBukkit.mock()
        try {
            val host = server.pluginManager.loadPlugin(Host::class.java, emptyArray()) as Host
            server.pluginManager.enablePlugin(host)
            val storage = host.runtime.storage
            val player = UUID.randomUUID()
            host.store.release = CountDownLatch(1)
            runBlocking {
                val read = async(start = CoroutineStart.UNDISPATCHED) { storage.load(player) }
                assertTrue(host.store.reading.await(5, TimeUnit.SECONDS))
                storage.unload(player)
                host.store.release.countDown()
                read.await()
            }
            assertFails { storage.get(player) }
            host.store.players[player.toString()] = PlayerInfo(player, isSidebarEnabled = false)
            runBlocking { storage.load(player) }
            assertFalse(storage.get(player).isSidebarEnabled)
        } finally {
            MockBukkit.unmock()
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
            assertFalse(host.dataFolder.resolve("data/titlemanager.sqlite").exists())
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
                server.pluginManager.enablePlugin(host)
                assertEventually { assertFalse(host.isEnabled) }
                assertEquals(if (owns) 1 else 0, host.store.closes)
                server.pluginManager.disablePlugin(host)
                assertEquals(if (owns) 1 else 0, host.store.closes)
            } finally {
                MockBukkit.unmock()
            }
        }
    }
}
