import com.charleskorn.kaml.YamlMap
import com.charleskorn.kaml.YamlScalar
import dev.tarkan.titlemanager.bukkit.configuration.convertAnnouncementsOffline
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationResourceProvider
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.*
import kotlin.test.Test
import kotlin.test.assertEquals

class HudDesignerMigrationTest {
    private val resources = ConfigurationResourceProvider { javaClass.classLoader.getResourceAsStream(it) }
    private val examples = Path.of("../../skills/titlemanager-minecraft-config/examples")

    @Test
    fun `conversion keeps duplicate pairs and distinguishes blank and absent elements`(@TempDir folder: Path) {
        val file = folder.resolve("announcer.yml")
        file.writeText("""
            enabled: true
            announcements:
              news:
                titles: ["Same", "Same", "<nl>Only", "", "End"]
                actionbar: ["Pair", "Pair", ""]
              other:
                titles: ["Hi"]
                actionbar: ["First", "", "Last"]
        """.trimIndent())
        val original = file.readText()
        assertEquals(2, ConfigurationManager(resources, folder).announcerConfiguration.announcements.size)
        assertEquals(original, file.readText())
        val conversion = convertAnnouncementsOffline(folder, apply = true)
        assertEquals(0, conversion.exitCode, conversion.errors.joinToString())
        val schedules = ConfigurationManager(resources, folder).announcerConfiguration.schedules
        fun entries(name: String) = schedules.getValue(name).messages.map { node ->
            (node as YamlMap).entries.entries.associate { (key, value) -> key.content to (value as YamlScalar).content }
        }
        val pair = mapOf("title" to "Same", "actionbar" to "Pair")
        assertEquals(listOf(pair, pair, mapOf("subtitle" to "Only", "actionbar" to ""),
            mapOf("title" to ""), mapOf("title" to "End")), entries("news"))
        assertEquals(listOf(mapOf("title" to "Hi", "actionbar" to "First"),
            mapOf("actionbar" to ""), mapOf("actionbar" to "Last")), entries("other"))
    }

    @Test
    fun `fresh installations use disabled Announcement schedules`(@TempDir folder: Path) {
        val config = ConfigurationManager(resources, folder).announcerConfiguration
        assertEquals(false, config.enabled)
        assertEquals(emptyMap(), config.announcements)
        assertEquals("60s", config.schedules.getValue("example").interval)
        assertEquals(2, config.schedules.getValue("example").messages.size)
    }

    @Test
    fun `migration keeps custom Sidebar and allows a focused Player list edit before full rollback`(@TempDir temp: Path) {
        val folder = temp.resolve("TitleManager").createDirectory()
        folder.resolve("config.yml").writeText(
            """
            player-list:
              header: "Ravenhold"
              footer: "Enjoy your stay"
            bandwidth:
              player-list-ms-per-tick: 500
            scoreboard:
              title: "Old heading"
            """.trimIndent()
        )
        examples.resolve("ravenhold/scoreboard.yml").copyTo(folder.resolve("scoreboard.yml"))
        val playerList = folder.resolve("player-list.yml").createFile()
        val startingFiles = contents(folder)
        val backup = temp.resolve("backup")
        folder.toFile().copyRecursively(backup.toFile())
        assertEquals(startingFiles, contents(backup))

        val migrated = ConfigurationManager(resources, folder)
        assertEquals("Ravenhold", migrated.playerListConfiguration.header)
        assertEquals("&6Ravenhold", migrated.scoreboardConfiguration.title)
        assertEquals(startingFiles["config.yml"], folder.resolve("config.yml.legacy-backup").readText())

        examples.resolve("migrated/player-list.yml").copyTo(playerList, overwrite = true)
        val edited = ConfigurationManager(resources, folder)
        assertEquals("&6Ravenhold", edited.playerListConfiguration.header)
        assertEquals("Enjoy your stay", edited.playerListConfiguration.footer)
        assertEquals(500L, edited.playerListConfiguration.updateIntervalMilliseconds)
        assertEquals(startingFiles["config.yml"], folder.resolve("config.yml").readText())
        assertEquals(startingFiles["scoreboard.yml"], folder.resolve("scoreboard.yml").readText())

        folder.moveTo(temp.resolve("upgraded"))
        backup.toFile().copyRecursively(folder.toFile())
        assertEquals(startingFiles, contents(folder))
    }

    private fun contents(folder: Path) = folder.listDirectoryEntries().associate { it.name to it.readText() }
}
