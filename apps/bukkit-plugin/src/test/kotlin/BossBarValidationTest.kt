import dev.tarkan.titlemanager.bukkit.configuration.validateOffline
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.createDirectory
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class BossBarValidationTest {
    @Test
    fun `API-only checks expressions in named bars and skips the automatic background`(@TempDir folder: Path) {
        folder.resolve("config.yml").writeText("schemaVersion: 1\nmode: api-only")
        folder.resolve("boss-bars.yml").writeText(
            """
            enabled: true
            bars:
              auto: {text: '%{balance|format:unused}'}
              quest: {type: controlled, text: '%{balance|format:missing}'}
            """.trimIndent(),
        )
        val problem = validateOffline(folder).errors.single()
        assertContains(problem, "bars.quest.text")
        assertContains(problem, "formats.missing")
    }

    @Test
    fun `offline link errors point to the world that changed the Countdown`(@TempDir folder: Path) {
        folder.resolve("countdowns.yml").writeText("countdowns: {race: {duration: 40t}}")
        folder.resolve("boss-bars.yml").writeText(
            """
            enabled: true
            bars:
              clock:
                text: Race
                progress: {countdown: race}
                worlds:
                  arena: {progress: {countdown: missing}}
            """.trimIndent(),
        )
        val problem = validateOffline(folder).diagnostics.single { it.code == "countdown.missing" }
        assertEquals("bars.clock.worlds.arena.progress.countdown", problem.location.path)
        assertEquals(7, problem.location.line)
    }

    @Test
    fun `only a controlled bar can delegate its lifetime to one named Countdown`(@TempDir folder: Path) {
        folder.resolve("countdowns.yml").writeText("countdowns: {event: {duration: 20t}}")
        val file = folder.resolve("boss-bars.yml")
        val linked = "progress: {countdown: event, follow: true}"
        val valid = "type: controlled, $linked"
        file.writeText("bars: {time: {text: Hi, $valid}}")
        assertEquals(0, validateOffline(folder).exitCode)
        for (fields in listOf(
            linked,
            "type: timed, duration: 5s, $linked",
            "type: controlled, progress: {value: 50, follow: true}",
            "type: controlled, progress: {countdown: event, value: 50}",
            valid.replace("event", "missing"),
            "$valid, worlds: {arena: {progress: {countdown: event, follow: false}}}",
        )) {
            file.writeText("bars: {time: {text: Hi, $fields}}")
            val error = validateOffline(folder).errors.single()
            assertContains(error, "boss-bars.yml")
            assertContains(error, "bars.time")
            assertContains(error, "progress")
        }
    }

    @Test
    fun `invalid named definitions report their file and setting even before activation`(@TempDir folder: Path) {
        for ((entry, setting) in mapOf(
            "color: orange" to "color",
            "style: segmented-8" to "style",
            "progress: -1" to "progress",
            "progress: 100.01" to "progress",
            "progress: NaN" to "progress",
            "progress: {current: 1, max: 0}" to "progress.max",
            "progress: {current: 1, max: -1}" to "progress.max",
            "progress: {current: unknown, max: 4}" to "progress.current",
            "progress: {value: 20, current: 1, max: 4}" to "progress",
            "progress: {current: 10}" to "progress",
            "progress: {countdown: restart}" to "progress",
            "progress: {value: elapsed, inverted: true}" to "progress",
            "progress: {value: 20, transition: -1s}" to "progress.transition",
            "progress: remaining" to "progress",
            "type: controlled, progress: remaining" to "progress",
            "effects: {fog: nope}" to "effects.fog",
            "type: automatic" to "type",
            "type: timed" to "duration",
            "type: timed, duration: 0t" to "duration",
            "duration: 5s" to "duration",
        )) {
            folder.resolve("boss-bars.yml").writeText("bars:\n  info: {text: Hi, $entry}")
            val result = validateOffline(folder)
            assertEquals(1, result.exitCode, entry)
            val error = result.errors.single()
            assertContains(error, "boss-bars.yml")
            for (part in "bars.info.$setting".split('.')) assertContains(error, part)
        }
    }

    @Test
    fun `Boss bar text uses shared formatting and placeholder diagnostics`(@TempDir folder: Path) {
        val file = folder.resolve("boss-bars.yml")
        fun settings(text: String) {
            file.writeText("enabled: true\ntextFormat: minimessage\nbars: {info: {text: '$text'}}")
        }
        settings("%{balance|format:missing}")
        val error = validateOffline(folder).errors.single()
        assertContains(error, "boss-bars.yml: bars.info.text")
        assertContains(error, "formats.missing")
        settings("<aqua><bold>Welcome</bold>")
        assertContains(validateOffline(folder).warnings.joinToString(), "boss-bars.yml: bars.info.text")
    }

    @Test
    fun `offline check warns when a target server will skip enabled bars`(@TempDir folder: Path) {
        folder.resolve("boss-bars.yml").writeText("enabled: true\nbars: {info: {text: Hi}}")
        val legacy = validateOffline(folder, mapOf("server-version" to "1.8.8"))
        assertEquals(0, legacy.exitCode)
        assertContains(legacy.warnings.joinToString(), "boss-bars.yml")
        assertContains(legacy.warnings.joinToString(), "1.9")
        assertContains(validateOffline(folder).runtimeChecks.joinToString(), "boss-bars.yml")
    }

    @Test
    fun `a static animation error identifies the bar and source frame`(@TempDir folder: Path) {
        val file = folder.resolve("animations").createDirectory().resolve("event.txt")
        for ((field, frames) in mapOf(
            "color" to "[2]green\n[2]orange",
            "style" to "[2]solid\n[2]segmented-8",
            "progress" to "[2]%{online}\n[2]101",
        )) {
            folder.resolve("boss-bars.yml").writeText("enabled: true\nbars: {info: {text: Hi, $field: '\${event}'}}")
            file.writeText(frames)
            val error = validateOffline(folder).errors.single()
            assertContains(error, "boss-bars.yml: bars.info.$field")
            assertContains(error, "animations/event.txt: frame 2")
        }
    }

    @Test
    fun `visibility errors identify the limit or the offending world property`(@TempDir folder: Path) {
        val file = folder.resolve("boss-bars.yml")
        file.writeText("maxVisibleBars: -1")
        assertContains(validateOffline(folder).errors.single(), "maxVisibleBars")
        file.writeText("bars: {hello: {text: Hi, worlds: {arena: {progress: -10}}}}")
        assertContains(validateOffline(folder).errors.single(), "bars.hello.worlds.arena.progress")
        folder.resolve("animations").createDirectory().resolve("colors.txt").writeText("[1]orange")
        file.writeText("enabled: true\nbars: {hello: {text: Hi, worlds: {arena: {color: '\${colors}'}}}}")
        assertContains(validateOffline(folder).errors.single(), "bars.hello.worlds.arena.color")
    }
}
