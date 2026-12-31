import com.destroystokyo.paper.event.player.PlayerConnectionCloseEvent
import dev.tarkan.titlemanager.bukkit.animation.DefaultAnimationFiles
import dev.tarkan.titlemanager.bukkit.api.CountdownMilestoneEvent
import dev.tarkan.titlemanager.bukkit.api.TitleManagerServices
import dev.tarkan.titlemanager.bukkit.api.TitleManagerSessionType
import dev.tarkan.titlemanager.bukkit.configuration.AnnouncerConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationLoadException
import dev.tarkan.titlemanager.bukkit.countdown.CountdownService
import dev.tarkan.titlemanager.bukkit.diagnostics.DiagnosticsStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapability
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeCapabilityStatus
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeServerVersion
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeSidebar
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeThreadingMode
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeThreadingPolicy
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeVersionModuleFactory
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.bukkit.plugin.diagnostics.VersionModuleSelector
import dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi.LegacySpigotRuntimeAdapter
import dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi.LegacySpigotTitleOnlyRuntimeAdapter
import dev.tarkan.titlemanager.bukkit.update.UpdateClient
import dev.tarkan.titlemanager.selection.SelectionHistory
import dev.tarkan.titlemanager.selection.SelectionStrategy
import dev.tarkan.titlemanager.time.CountdownNotification
import dev.tarkan.titlemanager.time.CountdownState
import dev.tarkan.titlemanager.time.Timing
import dev.tarkan.titlemanager.time.TitleManagerDuration
import dev.tarkan.titlemanager.time.units.ticks
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.runBlocking
import me.clip.placeholderapi.PlaceholderAPI
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import net.kyori.adventure.title.Title
import net.kyori.adventure.title.TitlePart
import net.milkbowl.vault.economy.Economy
import net.milkbowl.vault.permission.Permission
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Server
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.plugin.ServicePriority
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.entity.PlayerMock
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.InputStreamReader
import java.net.InetAddress
import java.nio.file.Path
import java.sql.DriverManager
import java.sql.SQLException
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.logging.Level
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteExisting
import kotlin.io.path.exists
import kotlin.io.path.fileSize
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import dev.tarkan.titlemanager.time.units.seconds as elapsedSeconds

class TitleManagerPluginLifecycleTest : TitleManagerPluginMockBukkitTestSupport() {
    @Test
    fun `API-only startup and reload leave missing examples absent until standard mode is selected`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            val folder = plugin.dataFolder
            plugin.updateClientFactory = { error("Disabled update client unavailable") }
            val settings = folder.resolve("config.yml")
            settings.writeText("schemaVersion: 1\nmode: api-only")
            server.pluginManager.enablePlugin(plugin)
            repeat(2) {
                assertNotNull(TitleManagerServices.findFor(plugin))
                assertEquals(listOf("config.yml"), folder.listFiles().orEmpty().filter { it.extension == "yml" }.map { it.name })
                assertFalse(folder.resolve("animations").exists())
                plugin.reload()
            }
            settings.writeText("schemaVersion: 1\nmode: standard")
            plugin.reload()
            assertTrue(folder.resolve("sidebar.yml").isFile)
            assertTrue(folder.resolve("animations/left-to-right.txt").isFile)
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `one configured display subscription handles a world change before and after reload`() {
        MockBukkit.mock()
        try {
            val plugin = MockBukkit.load(TitleManagerPlugin::class.java)
            fun subscriptions() = org.bukkit.event.player.PlayerChangedWorldEvent.getHandlerList().registeredListeners
                .count { it.plugin === plugin && it.priority == org.bukkit.event.EventPriority.MONITOR }
            // One binding refresh and one application of the configured displays.
            assertEquals(2, subscriptions())
            plugin.reload()
            assertEquals(2, subscriptions())
            plugin.dataFolder.toPath().resolve("config.yml").writeText("schemaVersion: 1\nmode: api-only")
            plugin.reload()
            assertEquals(1, subscriptions())
        } finally {
            MockBukkit.unmock()
        }
    }

    open class FixedClockPlugin : TitleManagerPlugin() {
        val elapsedTimeSource = TestTimeSource()
        private val epoch = elapsedTimeSource.markNow()
        override fun nanoTime() = epoch.elapsedNow().inWholeNanoseconds
        var wallTime = Instant.parse("2027-12-24T16:30:00Z")
        override fun serverClock(): Clock = Clock.fixed(wallTime, ZoneId.systemDefault())
    }

    @Test
    fun `display timers wait a full millisecond across a clock boundary`() {
        MockBukkit.mock()
        try {
            val plugin = MockBukkit.load(FixedClockPlugin::class.java)
            plugin.elapsedTimeSource += 999_999.nanoseconds
            val start = plugin.nanoTime()
            plugin.elapsedTimeSource += 999_999.nanoseconds
            assertEquals(0L, plugin.elapsedMillisSince(start))
            plugin.elapsedTimeSource += 1.nanoseconds
            assertEquals(1L, plugin.elapsedMillisSince(start))
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `elapsed jumps publish every crossing including missed warnings to callbacks and Bukkit`() {
        val server = MockBukkit.mock()
        try {
            val plugin = MockBukkit.load(FixedClockPlugin::class.java)
            val owner = MockBukkit.createMockPlugin("Quest")
            val api = TitleManagerServices.requireFor(owner)
            val viewer = MockBukkit.createMockPlugin("Shop")
            val messages = mutableListOf<String>()
            val events = mutableListOf<CountdownMilestoneEvent>()
            server.pluginManager.registerEvent(
                CountdownMilestoneEvent::class.java,
                object : Listener {},
                EventPriority.NORMAL,
                { _, event -> events += event as CountdownMilestoneEvent },
                viewer,
            )

            val timer = api.countdowns.serverWide("gate", 12.elapsedSeconds)
            val warning = timer.onMilestone(10.elapsedSeconds) { messages += "ten ${it.missed}" }
            timer.onMilestone(5.elapsedSeconds) { messages += "five ${it.missed}" }
            timer.onComplete { messages += "complete" }
            timer.onCancel { messages += "cancel" }
            timer.start()
            plugin.reload()
            plugin.elapsedTimeSource += 9.seconds
            server.scheduler.performTicks(1)
            assertEquals(listOf(10.elapsedSeconds, 5.elapsedSeconds), events.map { it.threshold })
            assertEquals(listOf(true, false), events.map { it.missed })
            assertEquals(listOf("ten true", "five false"), messages)
            warning.close()
            timer.add(9.elapsedSeconds)
            timer.subtract(7.elapsedSeconds)
            timer.cancel()
            timer.start()
            timer.subtract(20.elapsedSeconds)
            assertEquals(listOf("ten true", "five false", "five false", "cancel", "five true", "complete"), messages)
            assertEquals(4, events.size)
            assertFailsWith<IllegalArgumentException> { timer.onMilestone(10.ticks) {} }
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `Countdown restore skips offline warnings and completions and delivers the next live crossing once`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(FixedClockPlugin::class.java, emptyArray()) as FixedClockPlugin
            val folder = plugin.dataFolder.toPath()
            folder.resolve("welcome-title.yml").writeText("enabled: false\nfirstJoin: {enabled: false}")
            folder.resolve("announcer.yml").writeText(
                """
                enabled: false
                messages:
                  expired: {title: Expired}
                  missed: {title: Old}
                  next: {title: Next}
                """.trimIndent(),
            )
            folder.resolve("countdowns.yml").writeText(
                """
                countdowns:
                  short: {duration: 2s, start: automatic, persistent: true, onComplete: expired}
                  home:
                    scope: player
                    duration: 12s
                    start: automatic
                    persistent: true
                    milestones: {11s: {title: Live}, 10s: missed, 5s: next}
                """.trimIndent(),
            )
            server.pluginManager.enablePlugin(plugin)
            val player = CapturingPlayerMock(server, "Alice")
            server.addPlayer(player)
            plugin.elapsedTimeSource += 1.seconds
            server.scheduler.performTicks(3)
            awaitNextTitle(player, expectedTitle = "Live")
            server.pluginManager.disablePlugin(plugin)
            plugin.wallTime = plugin.wallTime.plusSeconds(5)
            server.pluginManager.enablePlugin(plugin)
            val timer = assertNotNull(plugin.countdowns.personal("home", player.uniqueId))
            val events = mutableListOf<CountdownNotification>()
            timer.observe { events += it }
            server.scheduler.performTicks(3)
            assertTrue(player.titles.none { it.title in setOf("Expired", "Old", "Next") }, player.titles.toString())
            plugin.elapsedTimeSource += 1.seconds
            server.scheduler.performTicks(3)
            awaitNextTitle(player, expectedTitle = "Next")
            assertEquals(listOf<CountdownNotification>(CountdownNotification.Milestone(TitleManagerDuration.seconds(5), false)), events)
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `Countdown restart distinguishes disconnect pauses from manual pauses and cancellation`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(FixedClockPlugin::class.java, emptyArray()) as FixedClockPlugin
            plugin.dataFolder.toPath().resolve("countdowns.yml").writeText(
                """
                countdowns:
                  automatic: { scope: player, duration: 12t, start: automatic, persistent: true, onDisconnect: pause }
                  manual: { scope: player, duration: 12t, persistent: true, onDisconnect: pause }
                  stopped: { scope: player, duration: 12t, persistent: true, onDisconnect: cancel }
                """.trimIndent(),
            )
            server.pluginManager.enablePlugin(plugin)
            val player = server.addPlayer("Bob")
            val id = player.uniqueId
            fun timer(name: String) = assertNotNull(plugin.countdowns.personal(name, id))
            timer("manual").start()
            timer("stopped").start()
            server.scheduler.performTicks(5)
            timer("manual").pause()
            assertTrue(player.disconnect())
            server.pluginManager.disablePlugin(plugin)
            server.pluginManager.enablePlugin(plugin)
            assertEquals(CountdownState.PAUSED, timer("automatic").snapshot().state)
            server.addPlayer(CapturingPlayerMock(server, "Bob", id))
            server.scheduler.performTicks(2)
            assertEquals(TitleManagerDuration.ticks(5), timer("automatic").snapshot().remaining)
            assertEquals(CountdownState.PAUSED, timer("manual").snapshot().state)
            assertEquals(TitleManagerDuration.ticks(7), timer("manual").snapshot().remaining)
            assertEquals(CountdownState.CANCELLED, timer("stopped").snapshot().state)
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `empty Countdown settings require no player listeners and the first ad hoc command survives reload`() {
        val server = MockBukkit.mock()
        try {
            val plugin = MockBukkit.load(TitleManagerPlugin::class.java)
            fun subscriptions() = org.bukkit.event.HandlerList.getRegisteredListeners(plugin)
                .count { it.listener is CountdownService }
            assertEquals(0, subscriptions())
            server.executeConsole("titlemanager", "cd", "start", "ad-hoc", "40t")
            server.scheduler.performTicks(2)
            plugin.reload()
            server.scheduler.performTicks(3)
            val timer = plugin.countdowns.global("ad-hoc")
            assertEquals(35L, assertNotNull(timer).snapshot().remaining.quantity)
            assertEquals(0, subscriptions())
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `Countdown cleanup retires only ended ad hoc runs after retention even across a reload`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(FixedClockPlugin::class.java, emptyArray()) as FixedClockPlugin
            plugin.dataFolder.toPath().resolve("countdowns.yml").writeText(
                """
                adHocRetention: 3t
                countdowns:
                  named: { duration: 1t, start: automatic }
                  stopped: { duration: 10s, start: automatic }
                """.trimIndent(),
            )
            server.pluginManager.enablePlugin(plugin)
            val player = server.addPlayer("Bob").uniqueId
            val timers = plugin.countdowns
            timers.startAdHoc("short", TitleManagerDuration.ticks(2))
            timers.startAdHoc("long", TitleManagerDuration.seconds(50), player).pause()
            timers.startAdHoc("cancelled", TitleManagerDuration.seconds(20), player).cancel()
            assertNotNull(timers.global("stopped")).cancel()
            server.scheduler.performTicks(2)
            plugin.reload()
            val reloaded = plugin.countdowns
            assertEquals(CountdownState.CANCELLED, assertNotNull(reloaded.personal("cancelled", player)).snapshot().state)
            assertEquals(CountdownState.COMPLETED, assertNotNull(reloaded.global("short")).snapshot().state)
            server.scheduler.performTicks(2)
            assertNull(reloaded.personal("cancelled", player))
            assertNotNull(reloaded.global("short"))
            server.scheduler.performTicks(1)
            assertNull(reloaded.global("short"))
            assertEquals(CountdownState.PAUSED, assertNotNull(reloaded.personal("long", player)).snapshot().state)
            assertEquals(CountdownState.COMPLETED, assertNotNull(reloaded.global("named")).snapshot().state)
            assertEquals(CountdownState.CANCELLED, assertNotNull(reloaded.global("stopped")).snapshot().state)
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `absolute Countdown restart preserves configured and implicit origins and an adjusted deadline`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(FixedClockPlugin::class.java, emptyArray()) as FixedClockPlugin
            plugin.dataFolder.toPath().resolve("countdowns.yml").writeText(
                """
                countdowns:
                  global: { deadline: '2027-12-24T17:00:00Z' }
                  local: { deadline: '2027-12-24T17:00:00Z', scope: player }
                  fixed: { deadline: '2027-12-24T17:00:00Z', startsAt: '2027-12-24T16:00:00Z' }
                  expired: { deadline: '2027-12-24T16:35:00Z' }
                """.trimIndent(),
            )
            server.pluginManager.enablePlugin(plugin)
            val player = server.addPlayer("Bob")
            val local = assertNotNull(plugin.countdowns.personal("local", player.uniqueId))
            local.setDeadline(Instant.parse("2027-12-24T17:30:00Z").toEpochMilli())
            assertTrue(player.disconnect())
            server.pluginManager.disablePlugin(plugin)
            plugin.wallTime = plugin.wallTime.plusSeconds(900)
            server.pluginManager.enablePlugin(plugin)
            val timers = plugin.countdowns
            assertEquals(0.5, assertNotNull(timers.global("global")).snapshot().progress)
            assertEquals(0.25, assertNotNull(timers.global("fixed")).snapshot().progress)
            val offline = assertNotNull(timers.personal("local", player.uniqueId))
            assertEquals(0.75, offline.snapshot().progress)
            offline.setDeadline(Instant.parse("2027-12-24T17:00:00Z").toEpochMilli())
            assertEquals(0.5, offline.snapshot().progress)
            assertEquals(CountdownState.COMPLETED, assertNotNull(timers.global("expired")).snapshot().state)
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `Countdown restart restores opted in elapsed deadlines ticks and exact pauses in both scopes`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(FixedClockPlugin::class.java, emptyArray()) as FixedClockPlugin
            plugin.dataFolder.toPath().resolve("countdowns.yml").writeText(
                buildString {
                    appendLine("countdowns:")
                    for (scope in listOf("global", "player")) {
                        appendLine("  ${scope}Elapsed: { scope: $scope, duration: 10s, persistent: true }")
                        appendLine("  ${scope}Ticks: { scope: $scope, duration: 30t, persistent: true }")
                        appendLine("  ${scope}Paused: { scope: $scope, duration: 10025ms, persistent: true }")
                        appendLine("  ${scope}Short: { scope: $scope, duration: 3s, persistent: true, start: automatic }")
                        appendLine("  ${scope}Temporary: { scope: $scope, duration: 1h }")
                    }
                },
            )
            server.pluginManager.enablePlugin(plugin)
            val player = server.addPlayer("Alice").uniqueId
            fun timers(name: String) = plugin.countdowns.let {
                listOf(assertNotNull(it.global("global$name")), assertNotNull(it.personal("player$name", player)))
            }
            for (name in listOf("Elapsed", "Ticks", "Paused", "Temporary")) timers(name).forEach { it.start() }
            server.scheduler.performTicks(7)
            plugin.elapsedTimeSource += 2.seconds
            timers("Paused").forEach { it.pause() }
            timers("Elapsed").forEach { it.add(TitleManagerDuration.seconds(2)) }
            server.pluginManager.disablePlugin(plugin)
            plugin.wallTime = plugin.wallTime.plusSeconds(5)
            server.pluginManager.enablePlugin(plugin)
            plugin.elapsedTimeSource += 1.seconds
            server.scheduler.performTicks(3)
            for (timer in timers("Elapsed")) {
                assertEquals(TitleManagerDuration.seconds(4), timer.snapshot().remaining)
                assertEquals(TitleManagerDuration.seconds(12), timer.snapshot().total)
            }
            timers("Ticks").forEach { assertEquals(TitleManagerDuration.ticks(20), it.snapshot().remaining) }
            timers("Paused").forEach {
                assertEquals(CountdownState.PAUSED, it.snapshot().state)
                assertEquals(TitleManagerDuration.milliseconds(8025), it.snapshot().remaining)
            }
            timers("Short").forEach { assertEquals(CountdownState.COMPLETED, it.snapshot().state) }
            timers("Temporary").forEach { assertEquals(CountdownState.IDLE, it.snapshot().state) }
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `Countdown reload applies presentation now and changes the clock only at reset or next start`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(FixedClockPlugin::class.java, emptyArray()) as FixedClockPlugin
            val file = plugin.dataFolder.toPath().resolve("countdowns.yml")
            file.writeText(
                """
                countdowns:
                  global: { duration: 60t, start: automatic, milestones: { 10t: { title: Old } } }
                  local: { duration: 80t, start: automatic, scope: player }
                  removed: { duration: 20s, start: automatic }
                """.trimIndent(),
            )
            server.pluginManager.enablePlugin(plugin)
            val player = server.addPlayer("Alice").uniqueId
            server.scheduler.performTicks(15)
            file.writeText("countdowns:\n  global: { duration: 1m, milestones: { 1s: missing } }")
            val error = assertFailsWith<ConfigurationLoadException> { plugin.reload() }
            assertTrue(error.message!!.contains("countdowns.global.milestones.1s"))
            file.writeText(
                """
                countdowns:
                  global: { duration: 1m, start: automatic, format: compact, milestones: { 1s: { title: New } } }
                  local: { duration: 5s, scope: player }
                """.trimIndent(),
            )
            plugin.reload()
            server.scheduler.performTicks(5)
            val timers = plugin.countdowns
            assertNull(timers.global("removed"))
            val global = assertNotNull(timers.global("global"))
            val local = assertNotNull(timers.personal("local", player))
            val config = plugin.runtime.settings.configuration
            assertEquals("2s", config.countdownsConfiguration.definitions.getValue("global").remainingText(global.snapshot()))
            assertEquals(TitleManagerDuration.ticks(60), local.snapshot().remaining)
            global.reset()
            assertEquals(TitleManagerDuration.minutes(1), global.snapshot().remaining)
            local.cancel()
            local.start()
            assertEquals(TitleManagerDuration.seconds(5), local.snapshot().remaining)
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `personal Countdowns start independently at join and stay separate from the server timeline`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(FixedClockPlugin::class.java, emptyArray()) as FixedClockPlugin
            plugin.dataFolder.toPath().resolve("countdowns.yml").writeText(
                """
                countdowns:
                  shared: { duration: 1m, start: automatic }
                  warmup: { duration: 40t, scope: player, start: automatic }
                  teleport: { duration: 5s, scope: player }
                """.trimIndent(),
            )
            server.pluginManager.enablePlugin(plugin)
            val timers = plugin.countdowns
            val alice = server.addPlayer("Alice").uniqueId
            server.scheduler.performTicks(15)
            plugin.elapsedTimeSource += 2.seconds
            val bob = server.addPlayer("Bob").uniqueId

            assertNull(timers.global("warmup"))
            assertNull(timers.personal("shared", bob))
            assertEquals(TitleManagerDuration.ticks(25), assertNotNull(timers.personal("warmup", alice)).snapshot().remaining)
            assertEquals(TitleManagerDuration.ticks(40), assertNotNull(timers.personal("warmup", bob)).snapshot().remaining)
            assertNotNull(timers.personal("teleport", alice)).start()
            plugin.elapsedTimeSource += 1.seconds
            assertEquals(TitleManagerDuration.seconds(4), assertNotNull(timers.personal("teleport", alice)).snapshot().remaining)
            assertEquals(CountdownState.IDLE, assertNotNull(timers.personal("teleport", bob)).snapshot().state)
            assertEquals(TitleManagerDuration.seconds(57), assertNotNull(timers.global("shared")).snapshot().remaining)
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `personal Countdown continues by default and starts another automatic run only after expiry`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(FixedClockPlugin::class.java, emptyArray()) as FixedClockPlugin
            plugin.dataFolder.toPath().resolve("countdowns.yml").writeText(
                """
                countdowns:
                  bonus: { duration: 10s, scope: player, start: automatic }
                  quest: { duration: 5s, scope: player, onDisconnect: continue }
                  holiday: { deadline: '2027-12-24T17:00:00Z', scope: player }
                """.trimIndent(),
            )
            server.pluginManager.enablePlugin(plugin)
            val timers = plugin.countdowns
            val alice = server.addPlayer("Alice")
            val id = alice.uniqueId
            val bonus = assertNotNull(timers.personal("bonus", id))
            val holiday = assertNotNull(timers.personal("holiday", id))
            assertNotNull(timers.personal("quest", id)).start()
            plugin.elapsedTimeSource += 2.seconds
            assertTrue(alice.disconnect())
            plugin.elapsedTimeSource += 4.seconds
            val replacement = CapturingPlayerMock(server, "Renamed", id)
            server.addPlayer(replacement)
            assertEquals(TitleManagerDuration.seconds(4), assertNotNull(timers.personal("bonus", id)).snapshot().remaining)
            assertEquals(CountdownState.COMPLETED, assertNotNull(timers.personal("quest", id)).snapshot().state)
            assertSame(holiday, timers.personal("holiday", id))

            assertTrue(replacement.disconnect())
            plugin.elapsedTimeSource += 8.seconds
            assertEquals(CountdownState.COMPLETED, bonus.snapshot().state)
            server.addPlayer(CapturingPlayerMock(server, "Renamed", id))
            assertEquals(TitleManagerDuration.seconds(10), assertNotNull(timers.personal("bonus", id)).snapshot().remaining)
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `personal Countdown pause resumes only a run frozen by disconnect`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(FixedClockPlugin::class.java, emptyArray()) as FixedClockPlugin
            plugin.dataFolder.toPath().resolve("countdowns.yml").writeText(
                """
                countdowns:
                  warmup: { duration: 40t, scope: player, start: automatic, onDisconnect: pause }
                  quest: { duration: 15s, scope: player, start: automatic, onDisconnect: pause }
                """.trimIndent(),
            )
            server.pluginManager.enablePlugin(plugin)
            val timers = plugin.countdowns
            val alice = server.addPlayer("Alice")
            val id = alice.uniqueId
            val bob = server.addPlayer("Bob")
            val warmup = assertNotNull(timers.personal("warmup", id))
            assertNotNull(timers.personal("quest", id)).pause()
            server.scheduler.performTicks(8)
            assertTrue(alice.disconnect())
            server.scheduler.performTicks(20)
            assertEquals(CountdownState.PAUSED, warmup.snapshot().state)
            assertEquals(TitleManagerDuration.ticks(32), warmup.snapshot().remaining)
            assertEquals(TitleManagerDuration.ticks(12), assertNotNull(timers.personal("warmup", bob.uniqueId)).snapshot().remaining)

            server.addPlayer(CapturingPlayerMock(server, "Alice", id))
            server.scheduler.performTicks(4)
            assertEquals(TitleManagerDuration.ticks(28), assertNotNull(timers.personal("warmup", id)).snapshot().remaining)
            assertEquals(CountdownState.PAUSED, assertNotNull(timers.personal("quest", id)).snapshot().state)
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `personal Countdown cancellation applies to active relative and absolute runs at disconnect`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(FixedClockPlugin::class.java, emptyArray()) as FixedClockPlugin
            plugin.dataFolder.toPath().resolve("countdowns.yml").writeText(
                """
                countdowns:
                  teleport: { duration: 5s, scope: player, onDisconnect: cancel }
                  holiday: { deadline: '2027-12-24T17:00:00Z', scope: player, onDisconnect: cancel }
                  ended: { duration: 2s, scope: player, start: automatic, onDisconnect: cancel }
                """.trimIndent(),
            )
            server.pluginManager.enablePlugin(plugin)
            val timers = plugin.countdowns
            val alice = server.addPlayer("Alice")
            val id = alice.uniqueId
            val teleport = assertNotNull(timers.personal("teleport", id))
            val holiday = assertNotNull(timers.personal("holiday", id))
            teleport.start()
            plugin.elapsedTimeSource += 2.seconds
            assertTrue(alice.disconnect())
            assertEquals(CountdownState.CANCELLED, teleport.snapshot().state)
            assertEquals(CountdownState.CANCELLED, holiday.snapshot().state)
            assertEquals(CountdownState.COMPLETED, assertNotNull(timers.personal("ended", id)).snapshot().state)
            server.addPlayer(CapturingPlayerMock(server, "Alice", id))
            assertEquals(CountdownState.CANCELLED, assertNotNull(timers.personal("teleport", id)).snapshot().state)
            assertEquals(CountdownState.RUNNING, assertNotNull(timers.personal("holiday", id)).snapshot().state)
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `personal Countdown reload keeps running and paused timelines online and offline without activating again`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(FixedClockPlugin::class.java, emptyArray()) as FixedClockPlugin
            plugin.dataFolder.toPath().resolve("countdowns.yml").writeText(
                """
                countdowns:
                  warmup: { duration: 40t, scope: player, start: automatic, onDisconnect: pause }
                  bonus: { duration: 20s, scope: player, start: automatic }
                """.trimIndent(),
            )
            server.pluginManager.enablePlugin(plugin)
            val timers = plugin.countdowns
            val alice = server.addPlayer("Alice")
            val id = alice.uniqueId
            val bob = server.addPlayer("Bob").uniqueId
            server.scheduler.performTicks(8)
            plugin.elapsedTimeSource += 2.seconds
            assertTrue(alice.disconnect())
            assertNotNull(timers.personal("bonus", bob)).pause()
            server.scheduler.performTicks(4)
            plugin.dataFolder.toPath().resolve("countdowns.yml").writeText(
                """
                countdowns:
                  warmup: { duration: 1m, scope: player, start: automatic, onDisconnect: pause }
                  bonus: { duration: 20s, scope: player, start: automatic }
                """.trimIndent(),
            )
            plugin.reload()
            val reloaded = plugin.countdowns
            plugin.elapsedTimeSource += 3.seconds
            server.scheduler.performTicks(6)
            assertEquals(TitleManagerDuration.ticks(22), assertNotNull(reloaded.personal("warmup", bob)).snapshot().remaining)
            assertEquals(CountdownState.PAUSED, assertNotNull(reloaded.personal("bonus", bob)).snapshot().state)
            assertEquals(CountdownState.PAUSED, assertNotNull(reloaded.personal("warmup", id)).snapshot().state)
            server.addPlayer(CapturingPlayerMock(server, "Alice", id))
            server.scheduler.performTicks(2)
            assertEquals(TitleManagerDuration.ticks(30), assertNotNull(reloaded.personal("warmup", id)).snapshot().remaining)
            assertEquals(TitleManagerDuration.seconds(15), assertNotNull(reloaded.personal("bonus", id)).snapshot().remaining)
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `personal Countdown lookups offline only find existing runs among many manual definitions`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(FixedClockPlugin::class.java, emptyArray()) as FixedClockPlugin
            plugin.dataFolder.toPath().resolve("countdowns.yml").writeText(
                buildString {
                    appendLine("countdowns:")
                    repeat(1000) { appendLine("  timer-$it: { duration: 1h, scope: player, onDisconnect: pause }") }
                },
            )
            server.pluginManager.enablePlugin(plugin)
            val timers = plugin.countdowns
            val alice = server.addPlayer("Alice")
            val id = alice.uniqueId
            assertNotNull(timers.personal("timer-999", id)).start()
            plugin.elapsedTimeSource += 60.seconds
            assertTrue(alice.disconnect())
            assertNull(timers.personal("timer-0", id))
            val started = assertNotNull(timers.personal("timer-999", id))
            assertEquals(CountdownState.PAUSED, started.snapshot().state)
            server.addPlayer(CapturingPlayerMock(server, "Alice", id))
            plugin.elapsedTimeSource += 60.seconds
            assertEquals(TitleManagerDuration.minutes(58), started.snapshot().remaining)
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `personal Countdown reload cannot pause an active deadline when its replacement is relative`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(FixedClockPlugin::class.java, emptyArray()) as FixedClockPlugin
            plugin.dataFolder.toPath().resolve("countdowns.yml").writeText(
                """
                countdowns:
                  holiday: { deadline: '2027-12-24T17:00:00Z', scope: player }
                  warmup: { duration: 10s, scope: player, start: automatic, onDisconnect: pause }
                """.trimIndent(),
            )
            server.pluginManager.enablePlugin(plugin)
            val timers = plugin.countdowns
            val alice = server.addPlayer("Alice")
            val id = alice.uniqueId
            val holiday = assertNotNull(timers.personal("holiday", id))
            plugin.dataFolder.toPath().resolve("countdowns.yml").writeText(
                """
                countdowns:
                  holiday: { duration: 30s, scope: player, onDisconnect: pause }
                  warmup: { duration: 10s, scope: player, start: automatic, onDisconnect: pause }
                """.trimIndent(),
            )
            plugin.reload()
            val reloaded = plugin.countdowns
            assertTrue(alice.disconnect())
            assertEquals(CountdownState.RUNNING, holiday.snapshot().state)
            assertEquals(CountdownState.PAUSED, assertNotNull(reloaded.personal("warmup", id)).snapshot().state)
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `invalid Countdown reload leaves automatic elapsed timers running through lag`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(FixedClockPlugin::class.java, emptyArray()) as FixedClockPlugin
            val file = plugin.dataFolder.toPath().resolve("countdowns.yml")
            file.writeText(
                buildString {
                    appendLine("countdowns:")
                    repeat(1000) { appendLine("  timer-$it: { duration: 1h, start: automatic }") }
                },
            )
            server.pluginManager.enablePlugin(plugin)
            plugin.elapsedTimeSource += 45.seconds
            file.writeText(
                """
                countdowns:
                  timer-0: { duration: 10m, start: automatic }
                  invalid: { deadline: '2027-10-31T02:30:00', timezone: Europe/Copenhagen }
                """.trimIndent(),
            )
            val error = assertFailsWith<ConfigurationLoadException> { plugin.reload() }
            assertTrue(error.message!!.contains("countdowns.invalid.deadline"))
            plugin.elapsedTimeSource += 15.seconds
            val timers = plugin.countdowns
            for (id in listOf("timer-0", "timer-999")) {
                assertEquals(TitleManagerDuration.minutes(59), assertNotNull(timers.global(id)).snapshot().remaining)
            }
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `absolute Countdown uses Copenhagen or offset and measures progress from startsAt or activation`() {
        val original = TimeZone.getDefault()
        for (host in listOf("Asia/Tokyo", "America/New_York")) {
            val server = MockBukkit.mock()
            try {
                TimeZone.setDefault(TimeZone.getTimeZone(host))
                val plugin = server.pluginManager.loadPlugin(FixedClockPlugin::class.java, emptyArray()) as FixedClockPlugin
                plugin.dataFolder.toPath().resolve("countdowns.yml").writeText(
                    """
                    countdowns:
                      christmas:
                        deadline: "2027-12-24T18:00:00"
                        startsAt: "2027-12-24T17:00:00"
                        timezone: Europe/Copenhagen
                      offset: { deadline: "2027-12-24T18:00:00+01:00" }
                      manual: { deadline: "2027-12-24T17:00:00Z", start: manual }
                    """.trimIndent(),
                )
                server.pluginManager.enablePlugin(plugin)
                val timers = plugin.countdowns
                val named = assertNotNull(timers.global("christmas")).snapshot()
                val offset = assertNotNull(timers.global("offset")).snapshot()
                assertEquals(TitleManagerDuration.minutes(30), named.remaining, host)
                assertEquals(named.remaining, offset.remaining, host)
                assertEquals(0.5, named.progress)
                assertEquals(1.0, offset.progress)
                assertEquals(CountdownState.IDLE, assertNotNull(timers.global("manual")).snapshot().state)
            } finally {
                TimeZone.setDefault(original)
                MockBukkit.unmock()
            }
        }
    }

    @Test
    fun `automatic server-wide Countdown starts at enable and bare durations follow ticks`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            plugin.dataFolder.toPath().resolve("countdowns.yml").writeText(
                """
                countdowns:
                  restart: { duration: 10m }
                  warmup: { duration: 40, start: automatic }
                  personal: { duration: 40, start: automatic, scope: player }
                """.trimIndent(),
            )
            server.pluginManager.enablePlugin(plugin)
            server.scheduler.performTicks(15)
            val timers = plugin.countdowns
            assertEquals(CountdownState.IDLE, assertNotNull(timers.global("restart")).snapshot().state)
            assertNull(timers.global("personal"))
            val warmup = assertNotNull(timers.global("warmup"))
            assertEquals(TitleManagerDuration.ticks(25), warmup.snapshot().remaining)
            server.scheduler.performTicks(25)
            assertEquals(CountdownState.COMPLETED, warmup.snapshot().state)
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `existing advanced files remain intact and warn once for just the retired settings present`() {
        val packets = "preventDuplicatePackets: false"
        val threads = "threadPoolSize: 4"
        val connection = "databaseConnectionString: secret"
        for (settings in listOf(packets, threads, "$packets\n$threads", connection)) {
            val server = MockBukkit.mock()
            try {
                val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
                val file = plugin.dataFolder.resolve("advanced.yml")
                val original = "# Existing settings\n$settings\nusingConfig: false\n"
                file.writeText(original)
                val warnings = mutableListOf<String>()
                plugin.logger.filter = java.util.logging.Filter { record ->
                    if (record.level == Level.WARNING && "advanced.yml" in record.message) warnings.add(record.message)
                    true
                }

                server.pluginManager.enablePlugin(plugin)
                assertNotNull(TitleManagerServices.findFor(plugin))
                val warning = warnings.single()
                assertEquals(packets in settings, "preventDuplicatePackets" in warning)
                assertEquals(threads in settings, "threadPoolSize" in warning)
                assertEquals(connection in settings, "databaseConnectionString" in warning)
                assertFalse("secret" in warning)
                repeat(2) { plugin.reload() }
                assertNotNull(TitleManagerServices.findFor(plugin))
                assertEquals(listOf(warning), warnings)
                assertEquals(original, file.readText())
            } finally {
                MockBukkit.unmock()
            }
        }
    }

    @Test
    fun `plugin enables successfully through Bukkit startup with default configs`() {
        val server = MockBukkit.mock()

        try {
            val plugin = MockBukkit.load(TitleManagerPlugin::class.java)

            assertTrue(plugin.isEnabled)
            assertNotNull(server.getPluginCommand("titlemanager"))
            assertTrue(plugin.dataFolder.toPath().resolve("data/titlemanager.sqlite").toFile().isFile)

            server.executeConsole("titlemanager", "version").apply {
                assertTrue(hasSucceeded())
                assertTrue(sender.nextMessage()!!.contains("TitleManager"))
                assertNull(sender.nextMessage())
            }
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `a hundred default visits and confirmed Welcomes create no preference rows until the first change`() {
        MockBukkit.mock()
        try {
            val plugin = MockBukkit.load(TitleManagerPlugin::class.java)
            val storage = plugin.runtime.storage
            val players = List(100) { UUID.randomUUID() }
            val choice = SelectionHistory(SelectionStrategy.SEQUENTIAL, "start", "start", emptySet())
            DriverManager.getConnection("jdbc:sqlite:${plugin.dataFolder.resolve("data/titlemanager.sqlite")}").use { db ->
                fun preferenceCount() = db.createStatement().use { sql ->
                    sql.executeQuery("SELECT count(*) FROM playerinfo").use {
                        assertTrue(it.next())
                        it.getInt(1)
                    }
                }
                runBlocking {
                    for (player in players) {
                        assertTrue(storage.load(player).isSidebarEnabled)
                        storage.setSidebarEnabled(player, true)
                        storage.recordWelcome(player, "home", choice)
                        storage.unload(player)
                    }
                    val player = players.first()
                    storage.load(player)
                    assertEquals(choice, storage.welcomeHistory(player, "home"))
                    assertEquals(0, preferenceCount())
                    storage.setBossBarEnabled(player, false)
                    storage.unload(player)
                    assertFalse(storage.load(player).isBossBarEnabled)
                    assertEquals(1, preferenceCount())
                }
            }
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `blocked Welcome writes coalesce by context and reconnect loads the latest choice`() {
        MockBukkit.mock()
        try {
            val plugin = MockBukkit.load(TitleManagerPlugin::class.java)
            val storage = plugin.runtime.storage
            val player = UUID.randomUUID()
            fun choice(id: String) = SelectionHistory(SelectionStrategy.SEQUENTIAL, id, id, emptySet())
            runBlocking { storage.load(player) }
            DriverManager.getConnection("jdbc:sqlite:${plugin.dataFolder.resolve("data/titlemanager.sqlite")}").use { db ->
                db.createStatement().use { sql ->
                    // Count durable writes at the SQLite boundary while another writer holds the lock.
                    sql.execute("CREATE TABLE write_count (id INTEGER PRIMARY KEY)")
                    sql.execute("CREATE TRIGGER count_choices AFTER INSERT ON welcome_history BEGIN INSERT INTO write_count VALUES (NULL); END")
                    sql.execute("BEGIN IMMEDIATE")
                    repeat(200) { storage.recordWelcome(player, "home", choice("$it")) }
                    storage.recordWelcome(player, "arena", choice("guide"))
                    storage.unload(player)
                    sql.execute("COMMIT")
                    runBlocking { storage.load(player) }
                    assertEquals(choice("199"), storage.welcomeHistory(player, "home"))
                    assertEquals(choice("guide"), storage.welcomeHistory(player, "arena"))
                    sql.executeQuery("SELECT count(*) FROM write_count").use {
                        assertTrue(it.next())
                        assertTrue(it.getInt(1) in 2..3, "At most one active write plus one per context")
                    }
                }
            }
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `diagnostics distinguish accepted changes from commits and remember failed preferences after a successful Welcome`() {
        val server = MockBukkit.mock()
        try {
            val plugin = MockBukkit.load(TitleManagerPlugin::class.java)
            val player = UUID.randomUUID()
            plugin.prepareSQLite(
                "CREATE TRIGGER reject_save BEFORE INSERT ON playerinfo BEGIN SELECT RAISE(ABORT, 'disk error'); END",
                path = "data/titlemanager.sqlite",
            )
            val storage = plugin.runtime.storage
            runBlocking {
                storage.load(player)
                storage.setSidebarEnabled(player, false)
                storage.recordWelcome(player, "home", SelectionHistory(SelectionStrategy.SEQUENTIAL, "b", "b", emptySet()))
                storage.unload(player)
                assertTrue(storage.load(player).isSidebarEnabled)
                assertEquals("b", storage.welcomeHistory(player, "home")?.previousId)
            }
            server.executeConsole("titlemanager", "diagnostics").apply {
                val status = generateSequence { sender.nextMessage() }.first { "SQLite=" in it }
                assertTrue("SQLite=degraded" in status, status)
                assertTrue("accepted=2" in status && "committed=1" in status && "failed=1" in status, status)
                assertTrue("preferences" in status, status)
            }
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `diagnostics identify failed Announcement and Countdown transactions across reload`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            plugin.dataFolder.mkdirs()
            plugin.dataFolder.resolve("countdowns.yml").writeText("countdowns: {gate: {duration: 500t, persistent: true}}")
            plugin.dataFolder.resolve("announcer.yml").writeText(
                """
                enabled: true
                messages: {a: {chat: [Alpha]}, b: {chat: [Bravo]}}
                schedules: {order: {interval: 1h, persistSelection: true, messages: [a, b]}}
                """.trimIndent(),
            )
            server.pluginManager.enablePlugin(plugin)
            server.addPlayer("Bob")
            plugin.prepareSQLite(
                "CREATE TRIGGER reject_timer BEFORE INSERT ON countdowns BEGIN SELECT RAISE(ABORT, 'disk error'); END",
                "CREATE TRIGGER reject_history BEFORE INSERT ON announcements BEGIN SELECT RAISE(ABORT, 'disk error'); END",
                path = "data/titlemanager.sqlite",
            )
            plugin.countdowns.global("gate")!!.start()
            plugin.announcer.next("order")
            plugin.reload()
            assertEventually {
                server.executeConsole("titlemanager", "diagnostics").apply {
                    val status = generateSequence { sender.nextMessage() }.first { "SQLite=" in it }
                    assertTrue("SQLite=degraded" in status && "Countdown" in status && "Announcement" in status, status)
                }
            }
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `a Welcome write ignored by SQLite is not counted as committed`() {
        val server = MockBukkit.mock()
        try {
            val plugin = MockBukkit.load(TitleManagerPlugin::class.java)
            val player = UUID.randomUUID()
            plugin.prepareSQLite(
                "CREATE TRIGGER skip_save BEFORE INSERT ON welcome_history BEGIN SELECT RAISE(IGNORE); END",
                path = "data/titlemanager.sqlite",
            )
            val storage = plugin.runtime.storage
            runBlocking {
                storage.load(player)
                storage.recordWelcome(player, "home", SelectionHistory(SelectionStrategy.SEQUENTIAL, "b", "b", emptySet()))
                storage.unload(player)
                storage.load(player)
            }
            assertNull(storage.welcomeHistory(player, "home"))
            val status = plugin.runtime.settings.diagnostics.snapshot().integrations.single { it.name == "SQLite" }
            assertEquals("degraded", status.status)
            assertTrue("accepted=1, committed=0, failed=1" in status.detail && "Welcome history" in status.detail, status.detail)
        } finally {
            MockBukkit.unmock()
        }
    }

    private fun TitleManagerPlugin.prepareSQLite(vararg statements: String, path: String = "playerinfo.sqlite") {
        Class.forName("org.sqlite.JDBC")
        val database = dataFolder.toPath().resolve(path)
        database.parent.createDirectories()
        DriverManager.getConnection("jdbc:sqlite:${database.toAbsolutePath()}").use { connection ->
            connection.createStatement().use { sql ->
                for (statement in statements) sql.executeUpdate(statement)
            }
        }
    }

    private fun TitleManagerPlugin.prepareLegacySQLite(playerId: UUID) {
        prepareSQLite(
            "CREATE TABLE playerinfo (uuid VARCHAR(36) NOT NULL, scoreboard_toggled INTEGER NOT NULL)",
            "INSERT INTO playerinfo (uuid, scoreboard_toggled) VALUES ('$playerId', 0)",
        )
    }

    @Test
    fun `SQLite databases already upgraded by 3_x keep newer preferences and accept new players`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            val playerId = UUID.randomUUID()
            plugin.prepareLegacySQLite(playerId)
            plugin.prepareSQLite(
                "ALTER TABLE playerinfo ADD COLUMN is_sidebar_enabled INTEGER NOT NULL DEFAULT 1",
                "ALTER TABLE playerinfo ADD COLUMN is_player_list_enabled INTEGER NOT NULL DEFAULT 1",
                "ALTER TABLE playerinfo ADD COLUMN is_welcome_title_enabled INTEGER NOT NULL DEFAULT 1",
                "ALTER TABLE playerinfo ADD COLUMN is_welcome_actionbar_enabled INTEGER NOT NULL DEFAULT 1",
                "ALTER TABLE playerinfo ADD COLUMN is_background_actionbar_enabled INTEGER NOT NULL DEFAULT 1",
                "ALTER TABLE playerinfo ADD COLUMN is_boss_bar_enabled INTEGER NOT NULL DEFAULT 1",
                "UPDATE playerinfo SET is_sidebar_enabled = 1, is_player_list_enabled = 0, is_boss_bar_enabled = 0",
                "CREATE TABLE welcome_history (uuid, context, strategy, previous_id, sequence_after_id, visited, draws, PRIMARY KEY (uuid, context))",
                """INSERT INTO welcome_history VALUES ('$playerId', 'home', 'SHUFFLE', 'b', NULL, '["a","b"]', 4)""",
            )

            server.pluginManager.enablePlugin(plugin)
            val storage = plugin.runtime.storage
            val saved = runBlocking { storage.load(playerId) }
            assertTrue(saved.isSidebarEnabled)
            assertFalse(saved.isPlayerListEnabled)
            assertFalse(saved.isBossBarEnabled)
            assertEquals(SelectionHistory(SelectionStrategy.SHUFFLE, "b", null, setOf("a", "b"), 4), storage.welcomeHistory(playerId, "home"))
            val latest = SelectionHistory(SelectionStrategy.SEQUENTIAL, "new", "new", emptySet())
            storage.recordWelcome(playerId, "home", latest)
            runBlocking { storage.setBossBarEnabled(playerId, true) }
            server.pluginManager.disablePlugin(plugin)
            server.pluginManager.enablePlugin(plugin)
            val reopened = plugin.runtime.storage
            assertTrue(runBlocking { reopened.load(playerId) }.isBossBarEnabled)
            assertEquals(latest, reopened.welcomeHistory(playerId, "home"))
            assertTrue(runBlocking { reopened.load(UUID.randomUUID()) }.isSidebarEnabled)
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `fresh SQLite installs persist the Sidebar toggle across restarts`() {
        val server = MockBukkit.mock()
        try {
            val plugin = MockBukkit.load(TitleManagerPlugin::class.java)
            val player = server.addPlayer("Newcomer")
            val storage = plugin.runtime.storage
            assertTrue(storage.get(player).isSidebarEnabled)
            runBlocking { storage.setSidebarEnabled(player.uniqueId, false) }

            server.pluginManager.disablePlugin(plugin)
            server.pluginManager.enablePlugin(plugin)
            assertEventually { assertEquals(false, runCatching { plugin.runtime.storage.get(player).isSidebarEnabled }.getOrNull()) }
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `SQLite upgrade can retry after a failed copy without losing the saved Sidebar preference`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            val playerId = UUID.randomUUID()
            plugin.openPersistence().close()
            plugin.prepareLegacySQLite(playerId)
            plugin.prepareSQLite(
                """
                CREATE TRIGGER block_copy AFTER INSERT ON playerinfo
                BEGIN SELECT RAISE(ABORT, 'copy interrupted'); END
                """.trimIndent(),
                path = "data/titlemanager.sqlite",
            )

            val failure = assertFailsWith<SQLException> { plugin.openPersistence().close() }
            assertTrue("copy interrupted" in failure.message.orEmpty())
            assertTrue(plugin.dataFolder.resolve("data/backups/playerinfo.sqlite").isFile)
            plugin.prepareSQLite("DROP TRIGGER block_copy", path = "data/titlemanager.sqlite")
            server.pluginManager.enablePlugin(plugin)
            val storage = plugin.runtime.storage
            assertFalse(runBlocking { storage.load(playerId) }.isSidebarEnabled)
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `SQLite upgrade from 2_3_6 keeps saved preferences and accepts players without a row`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            val playerId = UUID.randomUUID()
            plugin.prepareLegacySQLite(playerId)
            val source = plugin.dataFolder.resolve("playerinfo.sqlite")
            val original = source.readBytes()

            server.pluginManager.enablePlugin(plugin)
            assertContentEquals(original, source.readBytes())
            val backup = plugin.dataFolder.resolve("data/backups/playerinfo.sqlite")
            assertTrue(backup.isFile)
            DriverManager.getConnection("jdbc:sqlite:$backup").use { db ->
                db.createStatement().use { sql ->
                    sql.executeQuery("SELECT scoreboard_toggled FROM playerinfo WHERE uuid = '$playerId'").use {
                        assertTrue(it.next())
                        assertFalse(it.getBoolean(1))
                    }
                }
            }
            val player = CapturingPlayerMock(server, "Migrated", playerId)
            server.addPlayer(player)
            val playerStorage = plugin.runtime.storage
            val migratedInfo = playerStorage.get(player.uniqueId)

            assertFalse(migratedInfo.isSidebarEnabled)
            assertTrue(migratedInfo.isPlayerListEnabled)
            assertTrue(migratedInfo.isWelcomeTitleEnabled)
            assertTrue(migratedInfo.isWelcomeActionbarEnabled)

            val unsaved = UUID.randomUUID()
            runBlocking {
                assertTrue(playerStorage.load(unsaved).isSidebarEnabled)
                playerStorage.setSidebarEnabled(unsaved, false)
                playerStorage.setSidebarEnabled(playerId, true)
            }
            repeat(2) {
                server.pluginManager.disablePlugin(plugin)
                server.pluginManager.enablePlugin(plugin)
                val reopened = plugin.runtime.storage
                assertEventually { assertEquals(true, runCatching { reopened.get(playerId).isSidebarEnabled }.getOrNull()) }
                assertFalse(runBlocking { reopened.load(unsaved) }.isSidebarEnabled)
            }
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `using config false suppresses config driven feature listeners`() {
        val server = MockBukkit.mock()

        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            val dataFolder = plugin.dataFolder.toPath()
            dataFolder.resolve("advanced.yml").writeText(
                """
                    configVersion: 7
                    threadPoolSize: 4
                    usingConfig: false
                    usingBungeeCord: false
                    checkForUpdates: false
                    databaseConnectionString: ""
                """.trimIndent(),
            )
            dataFolder.resolve("welcome-title.yml").writeText(
                """
                    enabled: true
                    delayMilliseconds: 0
                    title: "Disabled Config Title"
                    subtitle: "Disabled Config Subtitle"
                    fadeIn: 0
                    stay: 1
                    fadeOut: 0
                    firstJoin:
                      enabled: true
                      delayMilliseconds: 0
                      title: "Disabled First Title"
                      subtitle: "Disabled First Subtitle"
                      fadeIn: 0
                      stay: 1
                      fadeOut: 0
                    worlds: {}
                """.trimIndent(),
            )
            dataFolder.resolve("welcome-actionbar.yml").writeText(
                """
                    enabled: true
                    delayMilliseconds: 0
                    title: "Disabled Config Actionbar"
                    firstJoin:
                      enabled: true
                      delayMilliseconds: 0
                      title: "Disabled First Actionbar"
                    worlds: {}
                """.trimIndent(),
            )
            dataFolder.resolve("player-list.yml").writeText(
                """
                    enabled: true
                    header: "Disabled Header %{balance}"
                    footer: "Disabled Footer %{safe-online}"
                    worlds: {}
                """.trimIndent(),
            )
            dataFolder.resolve("scoreboard.yml").writeText(
                """
                    enabled: true
                    title: "Disabled Board"
                    content: "Disabled Line"
                    worlds: {}
                """.trimIndent(),
            )

            server.pluginManager.enablePlugin(plugin)
            val player = CapturingPlayerMock(server, "Alice")
            server.addPlayer(player)

            assertNoTitleWithin(player)
            assertNoActionBarWithin(player)
            assertNoPlayerListWithin(player)
            assertFalse(plugin.runtime.contexts.getContext(player).hasScoreboard())
            assertNotNull(TitleManagerServices.findFor(plugin))
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `plugin reload leaves programmatic displays and their adapter in place`() {
        val server = MockBukkit.mock()
        val module = ThreadRecordingRuntimeModule()

        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            plugin.versionModuleSelectorFactory = {
                VersionModuleSelector(listOf(ThreadRecordingRuntimeModuleFactory(module)))
            }

            server.pluginManager.enablePlugin(plugin)
            val player = server.addPlayer("Alice")
            val api = TitleManagerServices.requireFor(plugin)

            api.titles.show(player, "Reload Title", "Reload Subtitle", Timing.default)
            api.actionbars.send(player, "Reload Actionbar")
            api.playerLists.show(player, "Reload Header", "Reload Footer")
            api.sidebars.show(player, "Reload Sidebar", listOf("Reload Line"))

            assertEventually {
                assertTrue(module.operations.contains("show-title"), "operations=${module.operations}")
                assertTrue(module.operations.contains("actionbar"), "operations=${module.operations}")
                assertTrue(module.operations.contains("player-list"), "operations=${module.operations}")
                assertTrue(module.operations.contains("sidebar-line"), "operations=${module.operations}")
            }

            module.operations.clear()
            module.offMainThreadOperations.clear()

            server.executeConsole("titlemanager", "reload").apply {
                assertTrue(hasSucceeded())
            }

            assertTrue(module.operations.isEmpty(), "operations=${module.operations}")
            assertTrue(module.offMainThreadOperations.isEmpty(), "Runtime reload cleanup ran off the main thread: ${module.offMainThreadOperations}")
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `plugin reload keeps live storage connections and the registered API`() {
        val server = MockBukkit.mock()

        try {
            val plugin = MockBukkit.load(TitleManagerPlugin::class.java)
            val player = server.addPlayer("Alice")
            player.setOp(true)
            val originalPlayerStorage = plugin.runtime.storage
            val originalPlayerContextManager = plugin.runtime.contexts
            val originalApi = TitleManagerServices.requireFor(plugin)

            server.execute("titlemanager", player, "sidebar", "toggle").apply {
                assertTrue(hasSucceeded())
            }
            assertFalse(originalPlayerStorage.get(player.uniqueId).isSidebarEnabled)
            assertEquals(1, originalPlayerContextManager.activeContextCount)

            server.executeConsole("titlemanager", "reload").apply {
                assertTrue(hasSucceeded())
            }

            val reloadedPlayerStorage = plugin.runtime.storage
            val reloadedPlayerContextManager = plugin.runtime.contexts
            val reloadedApi = TitleManagerServices.requireFor(plugin)

            assertSame(originalPlayerStorage, reloadedPlayerStorage)
            assertSame(originalPlayerContextManager, reloadedPlayerContextManager)
            assertSame(originalApi, reloadedApi)
            assertFalse(reloadedPlayerStorage.get(player.uniqueId).isSidebarEnabled)
            assertEquals(1, reloadedPlayerContextManager.activeContextCount)

            val joinedAfterReload = server.addPlayer("Bob")
            assertNotNull(reloadedPlayerStorage.get(joinedAfterReload.uniqueId))
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `plugin reload failure keeps existing runtime active`() {
        val server = MockBukkit.mock()

        try {
            val plugin = MockBukkit.load(TitleManagerPlugin::class.java)
            val player = server.addPlayer("Alice")
            val originalPlayerStorage = plugin.runtime.storage
            val originalPlayerContextManager = plugin.runtime.contexts

            writeInvalidAdvancedConfig(plugin.dataFolder.toPath().resolve("advanced.yml"))

            server.executeConsole("titlemanager", "reload").apply {
                assertTrue(hasSucceeded())
                assertTrue(sender.nextMessage()!!.contains("Reloading TitleManager configuration"))
                val failureMessage = sender.nextMessage()!!
                assertTrue(failureMessage.contains("reload failed"))
                assertTrue(failureMessage.contains("Failed to load configuration file 'advanced.yml'"))
                assertNull(sender.nextMessage())
            }

            assertSame(originalPlayerStorage, plugin.runtime.storage)
            assertSame(originalPlayerContextManager, plugin.runtime.contexts)
            assertNotNull(originalPlayerStorage.get(player.uniqueId))

            val joinedAfterFailedReload = server.addPlayer("Bob")
            joinedAfterFailedReload.setOp(true)
            assertNotNull(originalPlayerStorage.get(joinedAfterFailedReload.uniqueId))
            server.execute("titlemanager", joinedAfterFailedReload, "sidebar", "toggle").apply {
                assertTrue(hasSucceeded())
            }
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `plugin starts BungeeCord integration and renders network placeholders`() {
        val server = MockBukkit.mock()

        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            val dataFolder = plugin.dataFolder.toPath()
            dataFolder.resolve("advanced.yml").writeText(
                """
                    configVersion: 7
                    threadPoolSize: 4
                    usingConfig: true
                    usingBungeeCord: true
                    checkForUpdates: false
                    databaseConnectionString: ""
                """.trimIndent(),
            )
            dataFolder.resolve("player-list.yml").writeText(
                """
                    enabled: true
                    header: "%{server}|%{server-name}|%{bungeecord-online}|%{bungeecord-online-players}|%{online:lobby}|%{online:hub,lobby}"
                    footer: "Bungee Footer"
                    worlds: {}
                """.trimIndent(),
            )

            server.pluginManager.enablePlugin(plugin)
            val player = CapturingPlayerMock(server, "Alice")
            server.addPlayer(player)
            val bungeeCordService = plugin.runtime.network.value

            bungeeCordService.onPluginMessageReceived("BungeeCord", player, pluginMessage("GetServers", "hub, lobby"))
            bungeeCordService.onPluginMessageReceived("BungeeCord", player, pluginMessage("GetServer", "lobby"))
            bungeeCordService.onPluginMessageReceived("BungeeCord", player, pluginMessage("PlayerCount", "hub", 3))
            bungeeCordService.onPluginMessageReceived("BungeeCord", player, pluginMessage("PlayerCount", "lobby", 2))
            plugin.runtime.contexts.getContext(player).setConfigPlayerList()

            assertTrue(plugin.isEnabled)
            assertNotNull(TitleManagerServices.findFor(plugin))
            awaitNextPlayerList(player, expectedHeader = "lobby|lobby|5|5|2|5")

            server.executeConsole("titlemanager", "diagnostics").apply {
                assertTrue(hasSucceeded())
                repeat(11) { sender.nextMessage() }
                assertTrue(sender.nextMessage()!!.contains("BungeeCord=active"))
            }
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `plugin migrates legacy config during Bukkit startup`() {
        val server = MockBukkit.mock()

        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            val dataFolder = plugin.dataFolder.toPath()
            dataFolder.resolve("config.yml").writeText(
                LEGACY_CONFIG
                    .replace("using-config: false", "using-config: true")
                    .replace("using-bungeecord: true", "using-bungeecord: false"),
            )

            server.pluginManager.enablePlugin(plugin)

            assertTrue(plugin.isEnabled)
            assertTrue(dataFolder.resolve("config.yml.legacy-backup").toFile().isFile)
            assertTrue(dataFolder.resolve("welcome.yml").toFile().isFile)
            assertEquals(7, plugin.runtime.settings.advancedConfiguration.configVersion)
            assertEquals("da-DK", plugin.runtime.settings.placeholders.locale)
            assertEquals("\n\${shine:[0;2;0][&3;&b]Legacy Server}\n", plugin.runtime.settings.configuration.playerListConfiguration.header)
            assertEquals(false, plugin.runtime.settings.configuration.scoreboardConfiguration.worlds["legacy-disabled-world"]?.enabled)

            val player = server.addPlayer("Migrated")
            val playerContext = plugin.runtime.contexts.getContext(player)
            assertEventually {
                assertEquals("Legacy Board", playerContext.getScoreboardTitle())
                // Runtime slots start at the bottom, while 2.3.6 configuration starts at the top.
                assertEquals("§aLine 1", playerContext.getScoreboardValue(2))
                assertEquals("§bLine 2", playerContext.getScoreboardValue(1))
            }

            val oldWorld = player.world
            val disabledWorld = server.addSimpleWorld("legacy-disabled-world")
            assertTrue(player.teleport(Location(disabledWorld, 0.0, 64.0, 0.0)))
            server.pluginManager.callEvent(PlayerChangedWorldEvent(player, oldWorld))
            assertFalse(playerContext.hasScoreboard())

            server.executeConsole("titlemanager", "version").apply {
                assertTrue(hasSucceeded())
                assertTrue(sender.nextMessage()!!.contains("Running TitleManager"))
                assertNull(sender.nextMessage())
            }
        } finally {
            MockBukkit.unmock()
        }
    }
}
