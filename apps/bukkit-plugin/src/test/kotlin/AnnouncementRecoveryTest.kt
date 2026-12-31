import dev.tarkan.titlemanager.bukkit.announcer.AnnouncementHistoryStore
import dev.tarkan.titlemanager.bukkit.plugin.TitleManagerPlugin
import dev.tarkan.titlemanager.selection.SelectionHistory
import dev.tarkan.titlemanager.selection.SelectionStrategy
import org.junit.jupiter.api.io.TempDir
import org.mockbukkit.mockbukkit.MockBukkit
import java.io.File
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class AnnouncementRecoveryTest {
    private val sequential = """{"strategy":"SEQUENTIAL","previousId":"a","sequenceAfterId":"a","visitedIds":[],"seededDraws":0}"""

    @Test
    fun `upgrade backs up independent rotations once and leaves unsaved schedules fresh`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            val folder = plugin.dataFolder
            folder.mkdirs()
            folder.resolve("announcer.yml").writeText(
                """
                enabled: true
                messages:
                  a: {chat: [Alpha]}
                  b: {chat: [Bravo]}
                  c: {chat: [Charlie]}
                schedules:
                  order: {interval: 1h, persistSelection: true, messages: [a, b, c]}
                  shuffle: {interval: 1h, persistSelection: true, selection: shuffle, messages: [a, b, c]}
                  avoid: {interval: 1h, persistSelection: true, selection: random, avoidRepeats: true, messages: [a, b]}
                  fresh: {interval: 1h, messages: [a, b, c]}
                """.trimIndent(),
            )
            val source = folder.resolve("announcement-history.json")
            val original = """
                {
                  "order": $sequential,
                  "shuffle": {"strategy":"SHUFFLE","previousId":"b","sequenceAfterId":null,"visitedIds":["b","a"],"seededDraws":2},
                  "avoid": {"strategy":"RANDOM","previousId":"a","sequenceAfterId":null,"visitedIds":[],"seededDraws":1},
                  "fresh": $sequential
                }
            """.trimIndent()
            source.writeText(original)
            server.pluginManager.enablePlugin(plugin)
            val player = server.addPlayer("Bob")
            fun next(schedule: String, expected: String) {
                plugin.announcer.next(schedule)
                assertEquals(expected, player.nextMessage())
            }
            next("order", "Bravo")
            next("shuffle", "Charlie")
            next("avoid", "Bravo")
            next("fresh", "Alpha")
            server.pluginManager.disablePlugin(plugin)
            assertEquals(original, folder.resolve("data/backups/announcement-history.json").readText())
            assertEquals(original, source.readText())
            source.writeText("a later edit must be ignored")

            server.pluginManager.enablePlugin(plugin)
            next("order", "Charlie")
            next("avoid", "Alpha")
            next("fresh", "Alpha")
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `a cold reader sees the confirmed choice before shutdown and skips empty turns and manual deliveries`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            val folder = plugin.dataFolder
            folder.mkdirs()
            folder.resolve("announcer.yml").writeText(
                """
                enabled: true
                messages: {a: {chat: [Alpha]}, b: {chat: [Bravo]}}
                schedules:
                  order: {interval: 1h, persistSelection: true, messages: [a, b]}
                """.trimIndent(),
            )
            server.pluginManager.enablePlugin(plugin)
            fun read() = AnnouncementHistoryStore(folder, Logger.getAnonymousLogger(), setOf("order")).use { it.load("order") }
            plugin.announcer.next("order")
            val player = server.addPlayer("Bob")
            player.setOp(true)
            server.execute("titlemanager", player, "ann", "preview", "-schedule=order", "a")
            assertEquals("Alpha", player.nextMessage())
            server.execute("titlemanager", player, "ann", "send", "-silent", "Bob", "b")
            assertEquals("Bravo", player.nextMessage())
            assertNull(read())

            plugin.announcer.next("order")
            assertEquals("Alpha", player.nextMessage())
            val start = System.nanoTime()
            var saved = read()
            while (saved == null && System.nanoTime() - start < 3_000_000_000L) {
                Thread.sleep(10)
                saved = read()
            }
            assertEquals("a", saved?.sequenceAfterId)
        } finally {
            MockBukkit.unmock()
        }
    }

    @Test
    fun `a failed import rolls back and a repaired snapshot cannot overwrite newer progress`(@TempDir folder: File) {
        val source = folder.resolve("announcement-history.json")
        fun open() = AnnouncementHistoryStore(folder, Logger.getAnonymousLogger(), setOf("first", "second", "third"))
        val newer = SelectionHistory(SelectionStrategy.SHUFFLE, "b", null, setOf("a", "b"), 3)
        open().use { it.save("third", newer) }
        val invalid = sequential.replace("\"seededDraws\":0", "\"seededDraws\":-1")
        val broken = """{"first":$sequential,"second":$invalid}"""
        source.writeText(broken)
        assertFailsWith<IllegalArgumentException> { open().close() }
        assertEquals(broken, folder.resolve("data/backups/announcement-history.json").readText())

        val corrected = """{"second":$sequential,"third":$sequential}"""
        source.writeText(corrected)
        open().use {
            assertNull(it.load("first"))
            assertEquals("a", it.load("second")?.previousId)
            assertEquals(newer, it.load("third"))
        }
        assertEquals(corrected, folder.resolve("data/backups/announcement-history.json.1").readText())
    }

    @Test
    fun `reload saves existing choices on opt-in and forgets reset or opted-out progress before restart`() {
        val server = MockBukkit.mock()
        try {
            val plugin = server.pluginManager.loadPlugin(TitleManagerPlugin::class.java, emptyArray()) as TitleManagerPlugin
            val folder = plugin.dataFolder
            folder.mkdirs()
            fun configure(changed: Boolean) = folder.resolve("announcer.yml").writeText(
                """
                enabled: true
                messages: {a: {chat: [Alpha]}, b: {chat: [Bravo]}}
                schedules:
                  newly: {interval: 1h, persistSelection: $changed, messages: [a, b]}
                  retired: {interval: 1h, persistSelection: ${!changed}, messages: [a, b]}
                  clear: {interval: 1h, persistSelection: true, messages: [a, b]}
                """.trimIndent(),
            )
            configure(false)
            server.pluginManager.enablePlugin(plugin)
            val player = server.addPlayer("Bob")
            val schedules = setOf("newly", "retired", "clear")
            for (id in schedules) {
                plugin.announcer.next(id)
                assertEquals("Alpha", player.nextMessage())
            }
            configure(true)
            plugin.reload()
            plugin.announcer.reset("clear")
            server.pluginManager.disablePlugin(plugin)
            AnnouncementHistoryStore(folder, Logger.getAnonymousLogger(), schedules).use {
                assertEquals("a", it.load("newly")?.sequenceAfterId)
                assertNull(it.load("retired"))
                assertNull(it.load("clear"))
            }
        } finally {
            MockBukkit.unmock()
        }
    }
}
