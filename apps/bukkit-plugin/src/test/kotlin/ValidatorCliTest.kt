import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationLoadException
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.UnsupportedLegacyFeatureException
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.io.path.*
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ValidatorCliTest {
    @TempDir
    lateinit var workspace: Path

    @Test
    fun `bundled defaults load offline without populating the candidate`() {
        val candidate = workspace.resolve("new installation").createDirectory()
        ConfigurationManager({ javaClass.classLoader.getResourceAsStream(it) }, workspace.resolve("plugin"))

        val output = validate(candidate, 0)
        assertContains(output, "Offline checks passed")
        assertContains(output, "Vault")
    }

    @Test
    fun `invalid timing is reported with the plugin diagnostic and the input file`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("welcome-title.yml").writeText("delayMilliseconds: -1")
        val plugin = workspace.resolve("plugin")
        candidate.toFile().copyRecursively(plugin.toFile())
        val failure = assertFailsWith<ConfigurationLoadException> {
            ConfigurationManager({ javaClass.classLoader.getResourceAsStream(it) }, plugin)
        }

        val output = validate(candidate, 1)
        assertContains(output, "welcome-title.yml")
        assertContains(output, failure.message!!)
    }

    @Test
    fun `missing directory is an invocation error`() {
        val output = validate(workspace.resolve("missing"), 2)
        assertContains(output, "missing")
        assertContains(output, "Usage")
    }

    @Test
    fun `broken animation identifies the file and missing gradient`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("animations").createDirectory().resolve("banner.txt").writeText("[2]\${cycle:absent}")

        val output = validate(candidate, 1)
        assertContains(output, "animations/banner.txt")
        assertContains(output, "No gradient with name 'absent' found")
    }

    @Test
    fun `offline runtime rules reject proxy placeholders when proxy integration is disabled`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("player-list.yml").writeText("header: '%{server-name}'")

        val output = validate(candidate, 1)
        assertContains(output, "player-list header")
        assertContains(output, "%{server-name}")
    }

    @Test
    fun `legacy scripts still fail after migration without creating split files or backups`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("config.yml").writeText("config-version: 2")
        candidate.resolve("scripts/legacy").createDirectories().resolve("example.js").writeText("untrusted")
        val plugin = workspace.resolve("plugin")
        candidate.toFile().copyRecursively(plugin.toFile())
        val failure = assertFailsWith<UnsupportedLegacyFeatureException> {
            ConfigurationManager({ javaClass.classLoader.getResourceAsStream(it) }, plugin)
        }
        assertTrue(plugin.resolve("config.yml.legacy-backup").exists())

        val output = validate(candidate, 1)
        assertContains(output, failure.message!!)
    }

    @Test
    fun `inline animations in migrated player list headers are compiled without touching config yml`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("config.yml").writeText("player-list:\n  header: '\${cycle:absent}'")

        val output = validate(candidate, 1)
        assertContains(output, "player-list header")
        assertContains(output, "No gradient with name 'absent' found")
    }

    private fun validate(candidate: Path, expectedExit: Int): String {
        val before = contents(candidate)
        val jar = Path(System.getProperty("validator.jar")).copyTo(workspace.resolve("TitleManager.jar"))
        val process = ProcessBuilder(
            Path(System.getProperty("java.home"), "bin", "java").toString(),
            "-jar", jar.name, candidate.name
        ).directory(workspace.toFile()).redirectErrorStream(true).start()
        try {
            assertTrue(process.waitFor(30, TimeUnit.SECONDS), "CLI timed out")
            val output = process.inputStream.bufferedReader().readText()
            assertEquals(before, contents(candidate))
            assertEquals(expectedExit, process.exitValue(), output)
            return output
        } finally {
            process.destroyForcibly()
        }
    }

    private fun contents(directory: Path) = if (directory.exists()) {
        Files.walk(directory).use { paths ->
            paths.toList().associate { it.relativeTo(directory) to if (it.isDirectory()) null else it.readText() }
        }
    } else null
}
