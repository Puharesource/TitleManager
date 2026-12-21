import dev.tarkan.titlemanager.bukkit.api.TitleManagerApi
import dev.tarkan.titlemanager.bukkit.plugin.HudObserver
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.update.UpdateClient
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.entity.PlayerMock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HudWorkerTest : TitleManagerPluginMockBukkitTestSupport() {
    open class ObservedPlugin : TitleManagerPlugin() {
        fun observe(observer: HudObserver) {
            hudObserver = observer
        }
    }

    private class Stall : HudObserver {
        val workers = ConcurrentHashMap.newKeySet<Thread>()
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)

        override fun session(player: String, capability: String) = EmptyCoroutineContext
        override fun lookup() = Unit
        override fun frame() = Unit
        override fun conversion() = Unit
        override fun render() {
            if (Bukkit.isPrimaryThread()) return
            workers.add(Thread.currentThread())
            started.countDown()
            check(release.await(10, TimeUnit.SECONDS))
        }
    }

    @Test
    fun `players share workers through repeated reloads and disable retires them`() {
        val server = MockBukkit.mock()
        val stall = Stall()
        try {
            val plugin = server.pluginManager.loadPlugin(ObservedPlugin::class.java, emptyArray()) as ObservedPlugin
            plugin.dataFolder.resolve("advanced.yml").writeText("usingConfig: false\ncheckForUpdates: false")
            plugin.observe(stall)
            server.pluginManager.enablePlugin(plugin)
            val api = requireNotNull(server.servicesManager.load(TitleManagerApi::class.java))
            val players = List(12) { CapturingPlayerMock(server, "Player$it").also { server.addPlayer(it) } }
            for (player in players) api.setPlayerListHeaderAndFooter(player, player.name, "footer")
            assertTrue(stall.started.await(2, TimeUnit.SECONDS))
            stall.release.countDown()
            for (player in players) awaitNextPlayerList(player, player.name, "footer")

            assertTrue(stall.workers.size in 1..2, "Render threads: ${stall.workers}")
            repeat(4) { round ->
                plugin.reload()
                for (player in players) api.setPlayerListHeaderAndFooter(player, player.name, "round $round")
                for (player in players) awaitNextPlayerList(player, player.name, "round $round")
                assertTrue(stall.workers.size in 1..2, "Render threads: ${stall.workers}")
            }
            server.pluginManager.disablePlugin(plugin)
            assertEventually { assertTrue(stall.workers.none { it.isAlive }) }
        } finally {
            stall.release.countDown()
            MockBukkit.unmock()
        }
    }

    @Test
    fun `a burst behind stalled renders preserves clears and replacements for each player`() {
        val server = MockBukkit.mock()
        val stall = Stall()
        try {
            val plugin = server.pluginManager.loadPlugin(ObservedPlugin::class.java, emptyArray()) as ObservedPlugin
            plugin.dataFolder.resolve("advanced.yml").writeText("usingConfig: false\ncheckForUpdates: false")
            plugin.observe(stall)
            server.pluginManager.enablePlugin(plugin)
            val api = requireNotNull(server.servicesManager.load(TitleManagerApi::class.java))
            val alice = CapturingPlayerMock(server, "Alice").also { server.addPlayer(it) }
            val bob = CapturingPlayerMock(server, "Bob").also { server.addPlayer(it) }
            val old = api.setPlayerListHeaderAndFooter(alice, "obsolete", "footer")
            api.setPlayerListHeaderAndFooter(bob, "Bob", "footer")
            assertTrue(stall.started.await(2, TimeUnit.SECONDS))

            repeat(4096) { api.sendActionbar(alice, "obsolete $it") }
            // With a single worker, Bob's display also occupies a queue slot.
            // Any message already delivered before the clear was still current.
            alice.actionBars.clear()
            api.clearActionbar(alice)
            api.sendActionbar(alice, "Ready")
            api.sendActionbar(bob, "Wait")
            api.setPlayerListHeaderAndFooter(alice, "Alice", "footer")
            old.close()

            // The main thread can still make progress while every worker is busy.
            assertEventually {
                assertEquals(listOf("", "Ready"), alice.actionBars.toList())
                assertEquals(listOf("Wait"), bob.actionBars.toList())
                assertEquals(listOf("Alice"), alice.playerLists.map { it.header })
            }

            stall.release.countDown()
            awaitNextPlayerList(bob, "Bob", "footer")
            assertEquals(listOf("", "Ready"), alice.actionBars.toList())
            assertEquals(listOf("Alice"), alice.playerLists.map { it.header })
        } finally {
            stall.release.countDown()
            MockBukkit.unmock()
        }
    }

    @Test
    fun `disabling the runtime interrupts a pending network update check`() {
        val server = MockBukkit.mock()
        val previous = TitleManagerPlugin.updateClientFactory
        val started = CountDownLatch(1)
        val stopped = CountDownLatch(1)
        val waiting = CountDownLatch(1)
        try {
            TitleManagerPlugin.updateClientFactory = {
                UpdateClient {
                    started.countDown()
                    try {
                        waiting.await(10, TimeUnit.SECONDS)
                    } catch (_: InterruptedException) {
                        stopped.countDown()
                    }
                    ""
                }
            }
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            plugin.dataFolder.resolve("advanced.yml").writeText("usingConfig: false\ncheckForUpdates: true")
            server.pluginManager.enablePlugin(plugin)
            assertTrue(started.await(2, TimeUnit.SECONDS))
            server.pluginManager.disablePlugin(plugin)
            assertTrue(stopped.await(2, TimeUnit.SECONDS))
        } finally {
            waiting.countDown()
            TitleManagerPlugin.updateClientFactory = previous
            MockBukkit.unmock()
        }
    }

    @Test
    fun `one shot and file animation lookups read the player on the server thread`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            plugin.dataFolder.resolve("advanced.yml").writeText("usingConfig: false")
            plugin.dataFolder.resolve("animations").mkdirs()
            plugin.dataFolder.resolve("animations/greeting.txt").writeText("[0;20;0]Hello %{displayname}")
            server.pluginManager.enablePlugin(plugin)
            val api = requireNotNull(server.servicesManager.load(TitleManagerApi::class.java))
            val threads = java.util.concurrent.ConcurrentLinkedQueue<Thread>()
            val player = object : PlayerMock(server, "Alice") {
                override fun displayName(): Component {
                    threads.add(Thread.currentThread())
                    return Component.text("Alice")
                }
            }
            server.addPlayer(player)
            threads.clear()

            api.sendActionbar(player, "Hello %{displayname}")
            api.setPlayerListHeaderAndFooter(player, "\${greeting}", "footer")
            assertEventually {
                assertTrue(threads.size >= 2)
                assertEquals(Component.text("Hello Alice"), player.playerListHeader())
            }
            assertTrue(threads.all { it == Thread.currentThread() }, "Lookup threads: $threads")
        } finally {
            MockBukkit.unmock()
        }
    }
}
