import dev.tarkan.titlemanager.bukkit.configuration.AdvancedConfiguration
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationResourceProvider
import dev.tarkan.titlemanager.bukkit.configuration.TextFormat
import dev.tarkan.titlemanager.bukkit.configuration.decodeSettings
import dev.tarkan.titlemanager.minecraft.authoring.SourceException
import dev.tarkan.titlemanager.minecraft.yaml.YamlReader
import dev.tarkan.titlemanager.minecraft.yaml.internal.readSettingsYaml
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class YamlCompatibilityTest {
    private val resources = ConfigurationResourceProvider { javaClass.classLoader.getResourceAsStream(it) }

    @Test
    fun legacyTextKeepsItsSpellingAcrossMigrationAndReload(@TempDir folder: Path) {
        val original = "scoreboard:\n  enabled: true\n  title: 0x10\n  lines: [TRUE, Null, 0012, 'null', '']\n"
        folder.resolve("config.yml").writeText(original)
        repeat(2) {
            val board = ConfigurationManager(resources, folder).scoreboardConfiguration
            assertEquals("0x10", board.title)
            assertEquals(listOf("TRUE", "Null", "0012", "null", ""), board.rows?.map { it.text })
            assertTrue(folder.resolve("config.yml").readText().startsWith("schemaVersion: 1"))
            assertEquals(original, folder.resolve("config.yml.legacy-backup").readText())
        }
    }

    @Test
    fun advancedSettingsUseTheDeclaredTypeAndOmittedDefaults(@TempDir folder: Path) {
        val source = """
            configVersion: 0x10
            debug: !!bool TRUE
            databaseConnectionString: !!str 0001
            textFormat: mixed
            threadPoolSize: 4
            fontFallbacks:
              'example:font': {text: 'null', packId: null}
        """.trimIndent()
        val file = folder.resolve("advanced.yml")
        file.writeText(source)
        val settings = ConfigurationManager(resources, folder).advancedConfiguration
        assertEquals(16, settings.configVersion)
        assertTrue(settings.debug)
        assertTrue(settings.usingConfig)
        assertEquals("0001", settings.databaseConnectionString)
        assertEquals(TextFormat.MIXED, settings.textFormat)
        assertEquals("null", settings.fontFallbacks.getValue("example:font").text)
        assertEquals(source, file.readText())
    }

    @Test
    fun tagsStillFailOnRootsKeysAndDocumentsWithExtensions() {
        for (source in listOf("!!map {debug: true}", "!!str debug: true", "debug: !!bool true\nextensions: {}")) {
            assertFailsWith<SourceException>(source) { readSettingsYaml("advanced.yml", source) }
        }
    }

    @Test
    fun invalidSettingsReportTheOffendingField() {
        for ((source, path) in listOf(
            "configVersion: 2147483648" to "configVersion",
            "debug: yes" to "debug",
            "textFormat: MIXED" to "textFormat",
            "databaseConnectionString: null" to "databaseConnectionString",
            "fontFallbacks: {custom: {typo: false}}" to "fontFallbacks.custom.typo",
        )) {
            val error = assertFailsWith<SourceException>(source) {
                YamlReader.read("advanced.yml", source).decodeSettings<AdvancedConfiguration>()
            }
            assertEquals(path, error.location.path)
        }
    }
}
