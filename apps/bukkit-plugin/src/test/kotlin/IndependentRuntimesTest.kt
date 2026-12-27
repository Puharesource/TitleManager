import dev.tarkan.titlemanager.bukkit.api.PlaceholderTransformationRegistry
import dev.tarkan.titlemanager.bukkit.api.TitleManagerApi
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.time.units.seconds
import org.mockbukkit.mockbukkit.MockBukkit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.TestTimeSource
import kotlin.time.Duration.Companion.seconds as elapsedSeconds

class IndependentRuntimesTest {
    open class Host : TitleManagerPlugin() {
        val elapsedTimeSource = TestTimeSource()
        private val epoch = elapsedTimeSource.markNow()
        override fun nanoTime() = epoch.elapsedNow().inWholeNanoseconds
    }

    private fun start(name: String): Host {
        val descriptor = "name: $name\nversion: 1.0\nmain: ${Host::class.java.name}\n"
        return MockBukkit.loadWith(Host::class.java, descriptor.byteInputStream())
    }

    @Test
    fun `two installed providers share Bukkit and shut down independently`() {
        val server = MockBukkit.mock()
        try {
            val owner = MockBukkit.createMockPlugin("Quest")
            fun provider(host: Host) = server.servicesManager.getRegistrations(TitleManagerApi::class.java)
                .single { it.plugin === host }.provider
            val first = start("First")
            val second = start("Second")
            val left = provider(first).createCountdown(owner, "gate", 2.seconds)
            val right = provider(second).createCountdown(owner, "gate", 2.seconds)
            left.start()
            right.start()
            var completed = false
            right.onComplete { completed = true }
            server.pluginManager.disablePlugin(first)
            assertTrue(left.isClosed)
            assertFalse(right.isClosed)
            second.reload()
            second.elapsedTimeSource += 2.elapsedSeconds
            server.scheduler.performOneTick()
            assertTrue(completed)
            provider(second).createCountdown(owner, "next", 2.seconds).close()
            server.pluginManager.disablePlugin(second)
            assertTrue(right.isClosed)
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `startup failure after opening storage withdraws only the failed host's services`() {
        val server = MockBukkit.mock()
        try {
            val healthy = start("Healthy")
            val broken = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            broken.updateClientFactory = { error("Unavailable client") }
            val failure = assertFailsWith<IllegalStateException> { server.pluginManager.enablePlugin(broken) }
            assertEquals("Unavailable client", failure.message)
            val registrations = server.servicesManager.getRegistrations(PlaceholderTransformationRegistry::class.java)
            assertEquals(listOf(healthy), registrations.map { it.plugin })
            healthy.reload()
            val provider = server.servicesManager.getRegistrations(TitleManagerApi::class.java).single().provider
            provider.createCountdown(healthy, "gate", 1.seconds).close()
        } finally {
            MockBukkit.unmock()
        }
    }
}
