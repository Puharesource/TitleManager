import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationResourceProvider
import dev.tarkan.titlemanager.bukkit.countdown.CountdownStore
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.time.Countdown
import dev.tarkan.titlemanager.time.CountdownClock
import dev.tarkan.titlemanager.time.CountdownState
import dev.tarkan.titlemanager.time.TitleManagerDuration
import org.junit.jupiter.api.io.TempDir
import org.mockbukkit.mockbukkit.MockBukkit
import java.nio.file.Path
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import java.util.logging.Logger
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class CountdownRecoveryTest {
    @TempDir lateinit var folder: Path
    private val clock = object : CountdownClock {
        override var serverTicks = 0L
        override var elapsedMillis = 0L
        override var epochMillis = 1_000L
    }

    private fun configuration(settings: String) = run {
        folder.resolve("countdowns.yml").writeText("countdowns:\n" + settings.trimIndent().prependIndent("  "))
        val resources = ConfigurationResourceProvider { javaClass.classLoader.getResourceAsStream(it) }
        ConfigurationManager(resources, folder).countdownsConfiguration
    }

    private val legacy = """{"id":"gate","player":null,"state":"RUNNING","clock":"TICKS","total":100,"remaining":49,"savedAtMillis":0,"pausedByDisconnect":false,"deadlineMillis":null,"originMillis":null}"""

    @Test
    fun `legacy import backs up the source once and never revives a stale run`() {
        val config = configuration(
            """
            gate: {duration: 100t, persistent: true}
            temporary: {duration: 100t}
            """,
        )
        val source = folder.resolve("countdown-state.json")
        val content = "[$legacy,${legacy.replace("gate", "temporary")}]"
        source.writeText(content)
        fun restore(store: CountdownStore) = mutableMapOf<String, Countdown>().also { timers ->
            store.load(config, clock) { id, _, timer -> timers[id] = timer }
        }
        val store = CountdownStore(folder, Logger.getAnonymousLogger())
        val timers = restore(store)
        assertEquals(setOf("gate"), timers.keys)
        assertEquals(TitleManagerDuration.ticks(49), timers.getValue("gate").snapshot().remaining)
        assertEquals(content, folder.resolve("data/backups/countdown-state.json").readText())
        clock.serverTicks = 7
        store.checkpoint("gate", null, timers.getValue("gate"))
        store.close()
        assertEquals(content, source.readText())
        val next = CountdownStore(folder, Logger.getAnonymousLogger()).use(::restore)
        assertEquals(TitleManagerDuration.ticks(42), next.getValue("gate").snapshot().remaining)
    }

    @Test
    fun `a bad second run rolls back the first and a corrected file can be retried`() {
        val source = folder.resolve("countdown-state.json")
        val broken = "[$legacy,${legacy.replace("gate", "bad").replace("49", "-1")}]"
        source.writeText(broken)
        assertFailsWith<IllegalArgumentException> { CountdownStore(folder, Logger.getAnonymousLogger()).close() }
        assertEquals(broken, folder.resolve("data/backups/countdown-state.json").readText())

        val corrected = "[${legacy.replace("49", "33")}]"
        source.writeText(corrected)
        val config = configuration("gate: {duration: 100t, persistent: true}")
        val restored = mutableListOf<Long>()
        CountdownStore(folder, Logger.getAnonymousLogger()).use { store ->
            store.load(config, clock) { _, _, timer -> restored += timer.snapshot().remaining.quantity }
        }
        assertEquals(listOf(33L), restored)
        assertEquals(corrected, folder.resolve("data/backups/countdown-state.json.1").readText())
    }

    open class Host : TitleManagerPlugin() {
        var time = 0L
        override fun nanoTime() = time * 1_000_000L
        override fun serverClock(): Clock = Clock.fixed(Instant.ofEpochMilli(1_000L), ZoneOffset.UTC)
    }

    @Test
    fun `a cold reader before shutdown sees controls and the last periodic tick balance`() {
        val settings = """
            gate: {duration: 500t, persistent: true, start: automatic}
            run: {duration: 10s, persistent: true, start: automatic}
            wait: {duration: 20s, persistent: true, start: automatic}
            event: {deadline: '1970-01-01T00:01:00Z'}
        """
        val config = configuration(settings)
        val server = MockBukkit.mock()
        try {
            val host = server.pluginManager.loadPlugin(Host::class.java, emptyArray()) as Host
            host.dataFolder.mkdirs()
            folder.resolve("countdowns.yml").toFile().copyTo(host.dataFolder.resolve("countdowns.yml"))
            server.pluginManager.enablePlugin(host)
            val path = host.dataFolder.toPath()
            fun read() = mutableMapOf<String, Countdown>().also { timers ->
                CountdownStore(path, Logger.getAnonymousLogger()).use { store ->
                    store.load(config, clock) { id, _, timer -> timers[id] = timer }
                }
            }

            host.time = 2_000
            host.countdowns.global("wait")!!.pause()
            host.countdowns.global("event")!!.setDeadline(17_000)
            server.scheduler.performTicks(250)
            clock.epochMillis = 5_000
            // No save or disable. A fresh reader only sees commits made during normal play.
            val start = System.nanoTime()
            var recovered = read()
            while (recovered["gate"]?.snapshot()?.remaining?.quantity != 300L && System.nanoTime() - start < 3_000_000_000L) {
                Thread.sleep(10)
                recovered = read()
            }
            assertEquals(TitleManagerDuration.ticks(300), recovered["gate"]?.snapshot()?.remaining)
            assertEquals(TitleManagerDuration.seconds(6), recovered["run"]?.snapshot()?.remaining)
            assertEquals(CountdownState.PAUSED, recovered["wait"]?.snapshot()?.state)
            assertEquals(TitleManagerDuration.seconds(18), recovered["wait"]?.snapshot()?.remaining)
            assertEquals(TitleManagerDuration.seconds(12), recovered["event"]?.snapshot()?.remaining)
            assertEquals(TitleManagerDuration.seconds(16), recovered["event"]?.snapshot()?.total)

            server.pluginManager.disablePlugin(host)
            assertEquals(TitleManagerDuration.ticks(250), read()["gate"]?.snapshot()?.remaining)
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `personal crash recovery applies disconnect policy and respects manual pauses`() {
        val config = configuration(
            """
            quest: {duration: 30s, persistent: true, scope: player, onDisconnect: pause}
            sprint: {duration: 300t, persistent: true, scope: player, onDisconnect: cancel}
            race: {duration: 30s, persistent: true, scope: player, onDisconnect: continue}
            """,
        )
        val alice = UUID.randomUUID()
        val bob = UUID.randomUUID()
        val carol = UUID.randomUUID()
        CountdownStore(folder, Logger.getAnonymousLogger()).use { store ->
            for ((id, definition) in config.definitions) {
                val timer = definition.timing.create(clock)
                timer.start()
                store.checkpoint(id, alice, timer)
                if (id == "quest") {
                    timer.pause()
                    store.checkpoint(id, bob, timer)
                    timer.resume()
                    timer.disconnect(definition.onDisconnect)
                    store.checkpoint(id, carol, timer)
                }
            }
        }
        clock.epochMillis += 15_000
        val restored = mutableMapOf<Pair<String, UUID?>, Countdown>()
        CountdownStore(folder, Logger.getAnonymousLogger()).use { store ->
            store.load(config, clock) { id, player, timer -> restored[id to player] = timer }
        }
        assertEquals(CountdownState.CANCELLED, restored.getValue("sprint" to alice).snapshot().state)
        assertEquals(TitleManagerDuration.seconds(15), restored.getValue("race" to alice).snapshot().remaining)
        for (player in listOf(alice, bob, carol)) {
            val quest = restored.getValue("quest" to player)
            assertEquals(CountdownState.PAUSED, quest.snapshot().state)
            assertEquals(TitleManagerDuration.seconds(30), quest.snapshot().remaining)
            quest.reconnect()
            assertEquals(if (player == bob) CountdownState.PAUSED else CountdownState.RUNNING, quest.snapshot().state)
        }
    }

    @Test
    fun `reload drops removed runs and saves a newly persistent timer without restarting it`() {
        configuration(
            """
            gate: {duration: 500t, persistent: true, start: automatic}
            quest: {duration: 200t, start: automatic}
            """,
        )
        val server = MockBukkit.mock()
        try {
            val host = server.pluginManager.loadPlugin(Host::class.java, emptyArray()) as Host
            host.dataFolder.mkdirs()
            val file = host.dataFolder.resolve("countdowns.yml")
            folder.resolve("countdowns.yml").toFile().copyTo(file)
            server.pluginManager.enablePlugin(host)
            server.scheduler.performTicks(28)
            val quest = host.countdowns.global("quest")!!
            quest.pause()
            file.writeText("countdowns:\n  quest: {duration: 100t, persistent: true}")
            host.reload()
            assertEquals(TitleManagerDuration.ticks(172), host.countdowns.global("quest")!!.snapshot().remaining)
            server.pluginManager.disablePlugin(host)
            val restored = mutableMapOf<String, Long>()
            val configAfterRestart = configuration(
                """
                gate: {duration: 500t, persistent: true}
                quest: {duration: 100t, persistent: true}
                """,
            )
            CountdownStore(host.dataFolder.toPath(), Logger.getAnonymousLogger()).use { store ->
                store.load(configAfterRestart, clock) { id, _, timer -> restored[id] = timer.snapshot().remaining.quantity }
            }
            assertEquals(mapOf("quest" to 172L), restored)
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `a legacy file discovered late cannot replace a newer SQLite run`() {
        val config = configuration("gate: {duration: 100t, persistent: true}")
        val timer = config.definitions.getValue("gate").timing.create(clock)
        timer.start()
        clock.serverTicks = 5
        CountdownStore(folder, Logger.getAnonymousLogger()).use { it.checkpoint("gate", null, timer) }
        folder.resolve("countdown-state.json").writeText("[$legacy]")
        val balances = mutableListOf<Long>()
        CountdownStore(folder, Logger.getAnonymousLogger()).use { store ->
            store.load(config, clock) { _, _, run -> balances += run.snapshot().remaining.quantity }
        }
        assertEquals(listOf(95L), balances)
    }
}
