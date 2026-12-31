import dev.tarkan.titlemanager.bukkit.announcer.AnnouncementHistoryStore
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationResourceProvider
import dev.tarkan.titlemanager.bukkit.countdown.CountdownStore
import dev.tarkan.titlemanager.bukkit.storage.CachedPlayerStorage
import dev.tarkan.titlemanager.bukkit.storage.SaveDiagnostics
import dev.tarkan.titlemanager.bukkit.storage.SqlitePlayerStore
import dev.tarkan.titlemanager.bukkit.storage.initializePlayers
import dev.tarkan.titlemanager.bukkit.storage.openDatabase
import dev.tarkan.titlemanager.bukkit.storage.schema.PlayerInfo
import dev.tarkan.titlemanager.minecraft.storage.PlayerPersistence
import dev.tarkan.titlemanager.selection.SelectionHistory
import dev.tarkan.titlemanager.selection.SelectionStrategy
import dev.tarkan.titlemanager.time.Countdown
import dev.tarkan.titlemanager.time.CountdownClock
import dev.tarkan.titlemanager.time.CountdownState
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.io.TempDir
import org.sqlite.Function
import java.io.File
import java.net.URLClassLoader
import java.nio.file.Files
import java.sql.DriverManager
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val alice = UUID(0, 1)
private val log = Logger.getAnonymousLogger()
private fun choice(id: String) = SelectionHistory(SelectionStrategy.SEQUENTIAL, id, id, emptySet())

class StorageRecoveryTest {
    @Test
    fun `a killed import retries both player tables without retaining a partial copy`(@TempDir folder: File) {
        SqlitePlayerStore(folder, log, SaveDiagnostics()).close()
        val legacy = folder.resolve("legacy")
        SqlitePlayerStore(legacy, log, SaveDiagnostics()).use {
            it.savePreferences(alice.toString(), PlayerInfo(alice, isSidebarEnabled = false))
            it.saveWelcome(alice.toString(), "home", choice("first"))
        }
        val source = folder.resolve("playerinfo.sqlite")
        Files.move(legacy.resolve("data/titlemanager.sqlite").toPath(), source.toPath())
        killAtBarrier(folder, "import")
        assertTrue(folder.resolve("data/backups/playerinfo.sqlite").isFile)
        // If only preferences escaped the transaction, the retry would preserve the old row.
        DriverManager.getConnection("jdbc:sqlite:$source").use { db ->
            db.createStatement().use { it.executeUpdate("UPDATE playerinfo SET is_player_list_enabled = 0") }
        }
        repeat(2) {
            SqlitePlayerStore(folder, log, SaveDiagnostics()).use {
                val data = it.load(alice.toString())
                assertEquals(PlayerInfo(alice, isSidebarEnabled = false, isPlayerListEnabled = false), data.preferences)
                assertEquals(choice("first"), data.welcomes["home"])
            }
        }
    }

    @Test
    fun `a crash rolls back pending changes while a graceful stop drains all four categories`(@TempDir folder: File) {
        folder.resolve("countdowns.yml").writeText("countdowns: {gate: {duration: 500t, persistent: true}}")
        killAtBarrier(folder, "playing")
        repeat(2) {
            Installation(folder).use { it.verify("saved", sidebar = false, ticks = 350) }
        }
        Installation(folder).use { it.change("shutdown", sidebar = true, elapsed = 20) }
        val restored = folder.resolve("restore")
        folder.resolve("data/titlemanager.sqlite").copyTo(restored.resolve("data/titlemanager.sqlite"))
        folder.resolve("countdowns.yml").copyTo(restored.resolve("countdowns.yml"))
        Installation(restored).use { it.verify("shutdown", sidebar = true, ticks = 330) }
    }

    private fun killAtBarrier(folder: File, mode: String) {
        val java = File(System.getProperty("java.home"), "bin/java")
        val classes = (javaClass.classLoader as? URLClassLoader)?.urLs
            ?.joinToString(File.pathSeparator) { File(it.toURI()).path } ?: System.getProperty("java.class.path")
        val output = folder.resolve("child.log")
        val child = ProcessBuilder(java.path, "-cp", classes, StorageProcess::class.java.name, mode)
            .directory(folder).redirectErrorStream(true).redirectOutput(output).start()
        try {
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20)
            while (!folder.resolve("ready").exists()) {
                check(child.isAlive && System.nanoTime() < deadline) { output.readText() }
                Thread.sleep(10)
            }
        } finally {
            child.destroyForcibly()
            assertTrue(child.waitFor(10, TimeUnit.SECONDS))
        }
    }
}

private class Installation(folder: File) : AutoCloseable {
    private val clock = object : CountdownClock {
        override var serverTicks = 0L
        override val elapsedMillis = 0L
        override val epochMillis = 0L
    }
    val saves = SaveDiagnostics()
    private val players = CachedPlayerStorage(PlayerPersistence.owned({ SqlitePlayerStore(folder, log, saves) }) { throw it }, saves)
    private val announcements = AnnouncementHistoryStore(folder, log, setOf("order"), saves)
    private val countdowns = CountdownStore(folder.toPath(), log, saves)
    private val gate: Countdown

    init {
        runBlocking { players.load(alice) }
        val resources = ConfigurationResourceProvider { javaClass.classLoader.getResourceAsStream(it) }
        val config = ConfigurationManager(resources, folder.toPath()).countdownsConfiguration
        var restored: Countdown? = null
        countdowns.load(config, clock) { _, _, timer -> restored = timer }
        gate = restored ?: config.definitions.getValue("gate").timing.create(clock)
    }

    fun change(id: String, sidebar: Boolean, elapsed: Long) {
        runBlocking { players.setSidebarEnabled(alice, sidebar) }
        players.recordWelcome(alice, "home", choice(id))
        announcements.save("order", choice(id))
        if (gate.snapshot().state == CountdownState.PAUSED) gate.resume() else gate.start()
        clock.serverTicks += elapsed
        gate.pause()
        countdowns.checkpoint("gate", null, gate)
    }

    fun verify(id: String, sidebar: Boolean, ticks: Long) {
        assertEquals(sidebar, players.get(alice).isSidebarEnabled)
        assertEquals(choice(id), players.welcomeHistory(alice, "home"))
        assertEquals(choice(id), announcements.load("order"))
        assertEquals(CountdownState.PAUSED, gate.snapshot().state)
        assertEquals(ticks, gate.snapshot().remaining.quantity)
    }

    override fun close() {
        players.close()
        announcements.close()
        countdowns.close()
    }
}

/** Only the test's child JVM waits for forced termination. No shutdown hook can drain its queues. */
private object StorageProcess {
    private fun barrier() {
        check(File("ready").createNewFile())
        System.`in`.read()
        error("Parent exited")
    }

    @JvmStatic
    fun main(args: Array<String>) {
        val folder = File(".").canonicalFile
        when (args.single()) {
            "import" -> openDatabase(folder) {
                Function.create(
                    this,
                    "pause_import",
                    object : Function() {
                        override fun xFunc() = barrier()
                    },
                )
                createStatement().use {
                    it.execute("CREATE TEMP TRIGGER pause AFTER INSERT ON welcome_history BEGIN SELECT pause_import(); END")
                }
                initializePlayers(folder)
            }

            "playing" -> Installation(folder).use { app ->
                app.change("saved", sidebar = false, elapsed = 150)
                while ("committed=4" !in app.saves.snapshot().detail) Thread.sleep(10)
                openDatabase(folder) {}.use { lock ->
                    lock.createStatement().use { it.execute("BEGIN IMMEDIATE") }
                    app.change("pending", sidebar = true, elapsed = 10)
                    check("accepted=8, committed=4, failed=0" == app.saves.snapshot().detail)
                    barrier()
                }
            }
        }
    }
}
