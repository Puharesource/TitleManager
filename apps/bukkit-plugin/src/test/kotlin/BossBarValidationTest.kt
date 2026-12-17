import dev.tarkan.titlemanager.bukkit.configuration.validateOffline
import java.nio.file.Path
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import org.junit.jupiter.api.io.TempDir

class BossBarValidationTest {
    @Test
    fun `invalid named definitions report their file and setting even before activation`(@TempDir folder: Path) {
        for ((entry, setting) in mapOf(
            "color: orange" to "color",
            "style: segmented-8" to "style",
            "progress: -1" to "progress",
            "progress: 100.01" to "progress",
            "progress: NaN" to "progress",
            "effects: {fog: nope}" to "effects.fog",
            "type: automatic" to "type",
            "type: timed" to "duration",
            "type: timed, duration: 0t" to "duration",
            "duration: 5s" to "duration"
        )) {
            folder.resolve("boss-bars.yml").writeText("bars:\n  info: {text: Hi, $entry}")
            val result = validateOffline(folder)
            assertEquals(1, result.exitCode, entry)
            val error = result.errors.single()
            assertContains(error, "boss-bars.yml")
            for (part in "bars.info.$setting".split('.')) assertContains(error, part)
        }
    }
}
