import dev.tarkan.titlemanager.bukkit.configuration.validateOffline
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class WelcomeValidationTest {
    @Test
    fun `a legacy target warns about the missing Welcome part without rejecting its Title`(@TempDir folder: Path) {
        folder.resolve("boss-bars.yml").writeText("enabled: true")
        folder.resolve("welcome.yml").writeText(
            """
            firstJoin:
              variants:
                introduction: {title: Hello, bossBar: {text: Guide}}
            """.trimIndent(),
        )
        for (version in listOf("1.8.8", "1.9")) {
            val report = validateOffline(folder, mapOf("server-version" to version))
            assertEquals(0, report.exitCode, report.errors.joinToString())
            assertEquals(version == "1.8.8", report.warnings.any { "welcome.yml" in it && "Boss bar" in it })
        }
    }

    @Test
    fun `a disabled Boss bar service warns only for an enabled Welcome with a bar`(@TempDir folder: Path) {
        folder.resolve("boss-bars.yml").writeText("enabled: false")
        for (enabled in listOf(true, false)) {
            folder.resolve("welcome.yml").writeText(
                """
                title: Hello
                worlds:
                  arena:
                    onEnter: {enabled: $enabled, bossBar: {text: Quest}}
                """.trimIndent(),
            )
            val report = validateOffline(folder)
            assertEquals(0, report.exitCode, report.errors.joinToString())
            assertEquals(enabled, report.warnings.any { "welcome.yml" in it && "boss-bars.yml" in it })
        }
    }

    @Test
    fun `unequal weights warn only when repeat avoidance forces alternation`(@TempDir folder: Path) {
        for (avoid in listOf(true, false)) {
            folder.resolve("welcome.yml").writeText(
                """
                selection: weighted
                avoidRepeats: $avoid
                variants:
                  community: {title: Join, weight: 90}
                  shop: {title: Shop, weight: 10}
                  extra: {title: Later, enabled: false}
                """.trimIndent(),
            )
            val report = validateOffline(folder)
            assertEquals(0, report.exitCode, report.errors.joinToString())
            val warnings = report.warnings.filter { "welcome.yml" in it }
            if (avoid) {
                assertContains(warnings.single(), "alternate")
                assertContains(warnings.single(), "avoidRepeats: false")
            } else {
                assertEquals(emptyList(), warnings)
            }
        }
    }

    @Test
    fun `an explicit unified file reports ignored split files without requiring valid split content`(@TempDir folder: Path) {
        folder.resolve("welcome-title.yml").writeText("broken: [")
        folder.resolve("welcome.yml").writeText("title: Hello")
        val report = validateOffline(folder)
        assertEquals(0, report.exitCode, report.errors.joinToString())
        assertContains(report.warnings.joinToString(), "welcome-title.yml")
        assertContains(report.warnings.joinToString(), "welcome.yml")
    }

    @Test
    fun `only enabled Welcome contexts and variants need display support`(@TempDir folder: Path) {
        val welcome = folder.resolve("welcome.yml")
        val evidence = mapOf("titles" to "unavailable", "actionbar" to "unavailable")
        for (enabled in listOf(false, true)) {
            welcome.writeText(
                """
                firstJoin: {enabled: $enabled, title: Welcome}
                worlds:
                  nether:
                    onJoin: {enabled: false, title: Disabled}
                    onEnter:
                      variants:
                        news: {enabled: $enabled, actionbar: News}
                """.trimIndent(),
            )
            val report = validateOffline(folder, evidence)
            assertEquals(if (enabled) 2 else 0, report.errors.size, report.errors.joinToString())
            report.errors.forEach { assertContains(it, "welcome.yml") }
        }
    }

    @Test
    fun `invalid variant settings identify the offending field even when disabled`(@TempDir folder: Path) {
        for ((content, path) in mapOf(
            "variants: {intro: {title: Hello, weight: 0}}" to "variants.intro.weight",
            "weight: -1" to "welcome.weight",
            "selection: unknown" to "welcome.selection",
            "firstJoin: {variants: {intro: {timings: {stay: -1t}}}}" to "firstJoin.variants.intro.timings.stay",
            "variants: {intro: {actionbar: {text: Hi, duration: 0s}}}" to "variants.intro.actionbar.duration",
            "variants: {intro: {}}" to "variants.intro",
            "variants: {intro: {title: '%{balance|format:missing}'}}" to "variants.intro.title",
            "firstJoin: {bossBar: {text: Test, progress: {countdown: missing}}}" to "firstJoin.bossBar.progress",
        )) {
            folder.resolve("welcome.yml").writeText("enabled: false\n$content")
            val result = validateOffline(folder)
            assertEquals(1, result.exitCode, content)
            assertContains(result.errors.single(), "welcome.yml")
            assertContains(result.errors.single(), path)
        }
    }

    @Test
    fun `world events can override inherited Actionbars and named or inline Boss bars`(@TempDir folder: Path) {
        folder.resolve("boss-bars.yml").writeText("enabled: true\nbars: {intro: {text: Hi}}")
        val welcome = folder.resolve("welcome.yml")
        val example = """
            selection: random
            avoidRepeats: true
            delay: 1s
            timings: {fadeIn: 500ms, stay: 3s, fadeOut: 1s}
            variants:
              greeting:
                title: Welcome back
                subtitle: Enjoy your stay
                actionbar: {text: Online, delay: 5s, duration: 5s}
              community: {title: Join us, actionbar: Use /discord}
            firstJoin:
              variants:
                introduction:
                  title: Welcome
                  bossBar: {text: Explore, duration: 15s, color: green, progress: remaining}
            worlds:
              world_nether:
                selection: weighted
                title: The Nether
                actionbar: Watch your step!
                bossBar: intro
                onJoin:
                  actionbar: {duration: 1s}
                  bossBar: {duration: 5s, progress: remaining}
                onEnter:
                  variants:
                    danger: {actionbar: {delay: 5t}, bossBar: {color: red}}
        """.trimIndent()
        welcome.writeText(example)
        val valid = validateOffline(folder)
        assertEquals(0, valid.exitCode, valid.errors.joinToString())

        welcome.writeText(example.replace("bossBar: intro", "bossBar: absent"))
        assertContains(validateOffline(folder).errors.single(), "worlds.world_nether.bossBar.reference")
        welcome.writeText(example.replace("delay: 5t", "delay: -1s"))
        assertContains(validateOffline(folder).errors.single(), "worlds.world_nether.onEnter.variants.danger.actionbar.delay")
        welcome.writeText(example.replace("onEnter:", "onEnter:\n      title: Mixed"))
        assertContains(validateOffline(folder).errors.single(), "worlds.world_nether.onEnter: move")
    }

    @Test
    fun `a greeting cannot mix direct content and variants at the same level`(@TempDir folder: Path) {
        for (field in listOf("title", "subtitle", "actionbar", "bossBar")) {
            folder.resolve("welcome.yml").writeText("$field: Hi\nvariants: {hello: {title: Hello}}")
            val error = validateOffline(folder).errors.single()
            assertContains(error, "welcome.yml")
            assertContains(error, "variants")
            assertContains(error, "move")
        }
    }
}
