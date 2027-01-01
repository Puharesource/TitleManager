import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationMigrationException
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationResourceProvider
import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.configuration.validateOffline
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.createDirectory
import kotlin.io.path.deleteExisting
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LegacyImportTest {
    private val resources = ConfigurationResourceProvider { javaClass.classLoader.getResourceAsStream(it) }

    @Test
    fun `ignored nested legacy settings warn by path without disclosing their values`(@TempDir folder: Path) {
        val original = """
            bandwidth: {prevent-duplicate-packets: false, player-list-ms-per-tick: 100}
            scoreboard: {custom: PRIVATE, lines: [Hi]}
            announcer: {announcements: {news: {titles: [World], timings: {typo: PRIVATE}}}}
        """.trimIndent()
        folder.resolve("config.yml").writeText(original)
        val offline = validateOffline(folder)
        val config = ConfigurationManager(resources, folder)
        for (warnings in listOf(offline.warnings, config.warnings)) {
            for (key in listOf("bandwidth.prevent-duplicate-packets", "scoreboard.custom", "announcer.announcements.news.timings.typo")) {
                assertTrue(warnings.any { key in it }, key)
            }
            assertFalse(warnings.any { "PRIVATE" in it || "player-list-ms-per-tick" in it })
        }
        assertFalse("prevent-duplicate-packets" in folder.resolve("config.yml").readText())
        assertEquals(original, folder.resolve("config.yml.legacy-backup").readText())
    }

    @Test
    fun `the released 2_3_6 config becomes a versioned legacy text installation exactly once`(@TempDir folder: Path) {
        // git show 2.3.6:src/main/resources/config.yml
        val original = checkNotNull(javaClass.getResource("/config-2.3.6.yml")).readText()
        val source = folder.resolve("config.yml")
        source.writeText(original)
        val report = validateOffline(folder)
        assertEquals(0, report.exitCode, report.errors.joinToString())
        assertEquals(listOf(source), folder.listDirectoryEntries())
        assertEquals(original, source.readText())

        repeat(2) {
            val config = ConfigurationManager(resources, folder)
            assertEquals(1, config.global?.schemaVersion)
            assertEquals(7, config.advancedConfiguration.configVersion)
            assertTrue(config.advancedConfiguration.checkForUpdates)
            assertEquals(TextFormat.LEGACY, config.advancedConfiguration.textFormat)
            assertEquals("EEE, dd MMM yyyy HH:mm:ss z", config.placeholderConfiguration.dateFormat)
            assertTrue(folder.resolve("placeholders.yml").exists())
            assertFalse(folder.resolve("advanced.yml").exists())
            assertFalse(folder.resolve("placeholder.yml").exists())
            assertTrue(config.playerListConfiguration.worlds.isEmpty())
            assertEquals(original, folder.resolve("config.yml.legacy-backup").readText())
            assertFalse(folder.resolve("config.yml.legacy-backup-1").exists())
        }
    }

    @Test
    fun `a failed target write keeps the global source and resumes around edits`(@TempDir folder: Path) {
        val original = """
            locale: da-DK
            player-list: {header: First}
            welcome-title: {title: Hello}
            announcer: {enabled: true, announcements: {news: {titles: [Original]}}}
        """.trimIndent()
        val source = folder.resolve("config.yml")
        val backup = folder.resolve("config.yml.legacy-backup")
        source.writeText(original)
        val blocked = folder.resolve("announcements.yml").createDirectory()
        assertFailsWith<ConfigurationMigrationException> { ConfigurationManager(resources, folder) }
        assertEquals(original, source.readText())
        assertEquals(original, backup.readText())

        blocked.deleteExisting()
        val welcome = folder.resolve("welcome.yml")
        val edit = "title: Edited"
        welcome.writeText(edit)
        repeat(2) {
            val config = ConfigurationManager(resources, folder)
            assertEquals(1, config.global?.schemaVersion)
            assertEquals("da-DK", config.placeholderConfiguration.locale)
            assertEquals("Edited", config.welcomes?.default?.enabledEntries?.single()?.value?.title)
            assertEquals("Original", config.announcements.schedules.getValue("news").messages.single().message.title)
            assertEquals(edit, welcome.readText())
            assertEquals(original, backup.readText())
            assertFalse(folder.resolve("config.yml.legacy-backup-1").exists())
        }
    }

    @Test
    fun `invalid authored timings are diagnosed before replacing any target`(@TempDir folder: Path) {
        val invalid = "welcome-title: {title: Old, delay: soon}"
        val source = folder.resolve("config.yml")
        source.writeText(invalid)
        val report = validateOffline(folder)
        assertEquals(1, report.exitCode)
        assertTrue(report.errors.single().contains("delay"))
        assertEquals(listOf(source), folder.listDirectoryEntries())
        val failure = assertFailsWith<ConfigurationMigrationException> { ConfigurationManager(resources, folder) }
        assertTrue(failure.message.orEmpty().contains("delay"))
        assertEquals(invalid, source.readText())
        assertEquals(invalid, folder.resolve("config.yml.legacy-backup").readText())
        assertFalse(folder.resolve("welcome.yml").exists())
    }

    @Test
    fun `protected split worlds and Welcome halves retain their own defaults`(@TempDir root: Path) {
        for (worlds in listOf("", "worlds: {arena: {header: Arena}}")) {
            val folder = root.resolve(if (worlds.isEmpty()) "implicit" else "replacement").createDirectory()
            val playerList = "enabled: false\nfooter: Main\n$worlds"
            val old = "welcome-actionbar: {title: Old}\nplayer-list: {header: Ignored}"
            folder.resolve("config.yml").writeText(old)
            folder.resolve("player-list.yml").writeText(playerList)
            folder.resolve("welcome-title.yml").writeText("title: Edited")
            repeat(2) {
                val config = ConfigurationManager(resources, folder)
                val world = config.playerListConfiguration.worlds.values.single()
                assertTrue(world.enabled)
                assertFalse(world.footer == "Main")
                assertEquals("Edited", config.welcomeTitleConfiguration.title)
                assertEquals("Old", config.welcomeActionbarConfiguration.title)
                assertFalse(folder.resolve("welcome.yml").exists())
                assertEquals(playerList, folder.resolve("player-list.yml").readText())
                assertEquals(old, folder.resolve("config.yml").readText())
                assertFalse(folder.resolve("config.yml.legacy-backup-1").exists())
            }
        }
    }

    @Test
    fun `absent displays and missing subtitle do not gain greetings or examples`(@TempDir folder: Path) {
        folder.resolve("config.yml").writeText("welcome-title: {title: Hi}")
        val config = ConfigurationManager(resources, folder)
        val message = checkNotNull(config.welcomes).default.enabledEntries.single().value
        assertEquals("Hi", message.title)
        assertTrue(message.subtitle.isNullOrEmpty())
        assertEquals(null, message.actionbar)
        assertFalse(config.scoreboardConfiguration.enabled)
        assertFalse(config.playerListConfiguration.enabled)
        assertTrue(config.announcements.schedules.isEmpty())
    }

    @Test
    fun `a protected modern format cannot reinterpret imported legacy text`(@TempDir folder: Path) {
        val advanced = "textFormat: minimessage"
        folder.resolve("advanced.yml").writeText(advanced)
        folder.resolve("config.yml").writeText(
            """
            player-list: {header: '&aHi'}
            scoreboard: {title: '&eBoard', lines: [Hi]}
            announcer: {enabled: true, announcements: {news: {titles: ['&aHi']}}}
            welcome-title: {title: '&aHi'}
            """.trimIndent(),
        )
        repeat(2) {
            val config = ConfigurationManager(resources, folder)
            assertEquals(advanced, folder.resolve("advanced.yml").readText())
            assertEquals(TextFormat.MINIMESSAGE, config.advancedConfiguration.textFormat)
            assertEquals(TextFormat.LEGACY, config.playerListConfiguration.textFormat)
            assertEquals(TextFormat.LEGACY, config.scoreboardConfiguration.textFormat)
            assertEquals(TextFormat.LEGACY, config.announcerConfiguration.textFormat)
            assertEquals(TextFormat.LEGACY, config.welcomes?.textFormat)
        }
    }

    @Test
    fun `blank Actionbar slots preserve the matching Title phases and idle turns`(@TempDir folder: Path) {
        folder.resolve("config.yml").writeText(
            """
            announcer:
              enabled: true
              announcements:
                news:
                  timings: {fade-in: 2, stay: 42, fade-out: 3}
                  titles: [First, '', Last]
                  actionbar: ['', '', End]
            """.trimIndent(),
        )
        val config = ConfigurationManager(resources, folder)
        val entries = config.announcements.schedules.getValue("news").messages
        assertEquals(listOf("First", null, "Last"), entries.map { it.message.title })
        assertEquals(42L, entries.first().message.timings.stay.quantity)
        assertEquals("End", entries.last().message.actionbar?.text)
    }

    @Test
    fun `unknown 2x settings are reported on import and recoverable in the numbered backup`(@TempDir folder: Path) {
        val original = "config-version: 7\ncustom-feature: {enabled: true}"
        folder.resolve("config.yml").writeText(original)
        folder.resolve("config.yml.legacy-backup").writeText("earlier")
        val warning = validateOffline(folder).warnings.single { "custom-feature" in it }
        assertTrue("config.yml" in warning)
        assertTrue(warning in ConfigurationManager(resources, folder).warnings)
        assertEquals("earlier", folder.resolve("config.yml.legacy-backup").readText())
        assertEquals(original, folder.resolve("config.yml.legacy-backup-1").readText())
        assertFalse(warning in ConfigurationManager(resources, folder).warnings)
    }
}
