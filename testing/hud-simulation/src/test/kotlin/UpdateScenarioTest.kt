package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.update.UpdateClient
import java.net.http.HttpTimeoutException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UpdateScenarioTest {
    @Test
    fun `a timed out update check stays off the server thread and leaves a static HUD idle`() {
        val files = mapOf(
            "config.yml" to "schemaVersion: 1",
            "welcome.yml" to "enabled: false",
            "player-list.yml" to "header: Ready\nfooter: Lobby",
            "sidebar.yml" to "enabled: false",
        )
        val enabled = files + ("config.yml" to "schemaVersion: 1\ngeneral: {checkForUpdates: true}")
        val requests = AtomicInteger()
        val trace = withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                val started = CountDownLatch(1)
                val release = CountDownLatch(1)
                val serverThread = Thread.currentThread()
                simulation.integrations.updateClient = UpdateClient {
                    check(Thread.currentThread() !== serverThread)
                    requests.incrementAndGet()
                    started.countDown()
                    release.await(3, TimeUnit.SECONDS)
                    throw HttpTimeoutException("Controlled timeout")
                }
                join("Alice")
                advanceTo(5)
                try {
                    reload(enabled)
                    assertTrue(started.await(2, TimeUnit.SECONDS))
                    advanceTo(55)
                    repeat(3) { reload(enabled) }
                } finally {
                    release.countDown()
                }
                advanceTo(105)
                val version = commandWithFeedback("tm version", null).message.orEmpty()
                assertContains(version, "Running TitleManager")
                assertFalse("An update is available" in version)
                assertEquals("Ready", client("Alice").apply { playerListOpen = true }.playerList?.header)
                assertEquals(1, requests.get())
            }
        }
        assertEquals(HudWork(), trace.work(6L..105))
    }
}
