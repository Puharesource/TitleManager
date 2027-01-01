import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.update.UpdateClient
import net.kyori.adventure.text.Component
import org.bukkit.event.player.PlayerJoinEvent
import org.mockbukkit.mockbukkit.MockBukkit
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TitleManagerPluginUpdateTest : TitleManagerPluginMockBukkitTestSupport() {

    @Test
    fun `a cancelled check cannot restore alerts during a new check or after disable`() {
        val server = MockBukkit.mock()
        val pending = CountDownLatch(1)
        val replacement = CountDownLatch(1)
        val release = CountDownLatch(1)
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            val requests = AtomicInteger()
            plugin.updateClientFactory = {
                UpdateClient {
                    when (requests.incrementAndGet()) {
                        1 -> {
                            pending.countDown()
                            try {
                                release.await(5, TimeUnit.SECONDS)
                            } catch (_: InterruptedException) {
                                // A transport can finish with an obsolete response despite cancellation.
                            }
                            """[{"version":"9.0.0","track":"stable"}]"""
                        }

                        else -> {
                            replacement.countDown()
                            release.await(5, TimeUnit.SECONDS)
                            """[{"version":"4.0.0","track":"stable"}]"""
                        }
                    }
                }
            }
            val config = plugin.dataFolder.resolve("config.yml")
            config.writeText("schemaVersion: 1\ngeneral: {checkForUpdates: true, updateTrack: beta}")
            server.pluginManager.enablePlugin(plugin)
            val updates = plugin.runtime.updates
            assertTrue(pending.await(2, TimeUnit.SECONDS))
            config.writeText("schemaVersion: 1\ngeneral: {checkForUpdates: true}")
            plugin.reload()
            assertTrue(replacement.await(2, TimeUnit.SECONDS))
            assertNull(updates.latestVersion)
            release.countDown()
            assertEventually { assertEquals("4.0.0", updates.latestVersion) }
            config.writeText("schemaVersion: 1")
            plugin.reload()
            assertFalse(updates.enabled)
            assertNull(updates.latestVersion)
            assertFalse(updates.isUpdateAvailable)
            config.writeText("schemaVersion: 1\ngeneral: {checkForUpdates: true}")
            plugin.reload()
            assertEventually { assertTrue(updates.isUpdateAvailable) }
            server.pluginManager.disablePlugin(plugin)
            assertNull(updates.latestVersion)
            assertFalse(updates.enabled)
        } finally {
            release.countDown()
            MockBukkit.unmock()
        }
    }

    @Test
    fun `a track change rechecks the full index once while joins and unrelated reloads reuse the result`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            val requests = AtomicInteger()
            val snapshots = (105 downTo 1).joinToString { """{"version":"5.0.0-SNAPSHOT","track":"snapshot","sequence":$it}""" }
            plugin.updateClientFactory = {
                UpdateClient {
                    requests.incrementAndGet()
                    """[$snapshots,
                        {"version":"4.0.0-alpha.11","track":"alpha"},
                        {"version":"3.9.0-beta.10","track":"beta"},
                        {"version":"3.9.0-beta.2","track":"beta"},
                        {"version":"3.1.0","track":"stable","notesUrl":"https://example.org/notes"}
                    ]"""
                }
            }
            server.pluginManager.enablePlugin(plugin)
            assertEquals(0, requests.get())
            val expected = mapOf("beta" to "3.9.0-beta.10", "alpha" to "4.0.0-alpha.11", "snapshot" to "5.0.0-SNAPSHOT+105", "stable" to "3.1.0")
            for ((track, version) in expected) {
                plugin.dataFolder.resolve("config.yml").writeText("schemaVersion: 1\ngeneral: {checkForUpdates: true, updateTrack: $track}")
                plugin.reload()
                assertEventually { assertEquals(version, plugin.runtime.updates.latestVersion) }
                assertTrue(plugin.runtime.updates.isUpdateAvailable)
                plugin.reload()
                server.addPlayer(track)
                assertEquals(version, plugin.runtime.updates.latestVersion)
            }
            assertEquals(4, requests.get())
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `version reports only stable updates by default even on a snapshot installation`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            plugin.updateClientFactory = {
                UpdateClient {
                    """[{"version":"4.0.0-beta.2","track":"beta"},{"version":"3.1.0","track":"stable"}]"""
                }
            }
            plugin.dataFolder.resolve("config.yml").writeText("schemaVersion: 1\ngeneral: {checkForUpdates: true}")
            server.pluginManager.enablePlugin(plugin)
            assertEventually { assertEquals("3.1.0", plugin.runtime.updates.latestVersion) }

            server.executeConsole("titlemanager", "version").apply {
                assertTrue(hasSucceeded())
                val messages = generateSequence { sender.nextMessage() }.map { it.replace(Regex("§."), "") }.toList()
                assertTrue(messages.any { it.contains("Running TitleManager v${plugin.pluginVersion}") }, "messages=$messages")
                assertTrue(messages.any { it.contains("An update is available: 3.1.0") }, "messages=$messages")
                assertFalse(messages.any { it.contains("4.0.0-beta") }, "messages=$messages")
            }
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `update notification is sent to permitted players on join`() {
        val server = MockBukkit.mock()

        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            plugin.updateClientFactory = { UpdateClient { """[{"version":"4.0.0","track":"stable"}]""" } }
            plugin.dataFolder.toPath().resolve("advanced.yml").writeText(
                """
                    threadPoolSize: 4
                    checkForUpdates: true
                    preventDuplicatePackets: true
                    databaseConnectionString: "username"
                """.trimIndent(),
            )
            server.pluginManager.enablePlugin(plugin)
            assertEventually { assertTrue(plugin.runtime.updates.isUpdateAvailable) }

            for (permitted in listOf(false, true)) {
                val player = server.addPlayer(if (permitted) "Updater" else "Guest")
                player.addAttachment(plugin, "titlemanager.update.notify", permitted)
                generateSequence { player.nextMessage() }.toList()
                server.pluginManager.callEvent(PlayerJoinEvent(player, Component.empty()))
                val alerts = generateSequence { player.nextMessage() }.count { it.contains("4.0.0") }
                assertEquals(if (permitted) 1 else 0, alerts)
            }
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `player-list update interval throttles animated configuration output`() {
        val server = MockBukkit.mock()

        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            plugin.dataFolder.toPath().resolve("player-list.yml").writeText(
                """
                    enabled: true
                    updateIntervalMilliseconds: 500
                    header: '${'$'}{marquee:[0;1;0][2]ABC}'
                    footer: "Static Footer"
                    worlds: {}
                """.trimIndent(),
            )
            server.pluginManager.enablePlugin(plugin)
            val player = CapturingPlayerMock(server, "Alice")
            server.addPlayer(player)

            awaitNextPlayerList(player, expectedHeader = "AB", expectedFooter = "Static Footer")
            assertNoPlayerListWithin(player, timeoutMilliseconds = 150)
        } finally {
            MockBukkit.unmock()
        }
    }
}
