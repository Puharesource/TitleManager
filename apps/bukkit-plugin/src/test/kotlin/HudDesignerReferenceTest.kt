import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationResourceProvider
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class HudDesignerReferenceTest {
    @Test
    fun `the world example keeps timing and blank fields across restarts`(@TempDir folder: Path) {
        val example = reference.substringAfter("### Override a Player list header", "")
            .substringAfter("```yaml\n", "").substringBefore("\n```")
        assertContains(example, "shop: {header: Shop}")
        folder.resolve("config.yml").writeText("schemaVersion: 1")
        folder.resolve("player-list.yml").writeText(example)
        val resources = ConfigurationResourceProvider { javaClass.classLoader.getResourceAsStream(it) }
        repeat(2) {
            val lists = ConfigurationManager(resources, folder).playerListConfiguration
            val shop = lists.worlds.getValue("shop")
            assertEquals("Shop", shop.header)
            assertEquals("Info", shop.footer)
            assertEquals(500L, shop.updateIntervalMilliseconds)
            assertEquals("", lists.worlds.getValue("arena").footer)
            assertEquals(false, lists.worlds.getValue("quiet").enabled)
            assertEquals(null, lists.worlds["world_nether"])
            assertEquals(example, folder.resolve("player-list.yml").readText())
        }
    }

    @Test
    fun `the portable mining Sidebar uses the same files in the docs and HUD Designer`() {
        val example = Path.of("../../skills/titlemanager-minecraft-config/examples/mining")
        val page = Path.of("../../website/manual/title-messages.mdx").readText()
        for (file in listOf("sidebar.yml", "icons.yml", "animations/target.txt")) {
            assertContains(reference, "(../examples/mining/$file)")
            assertContains(page, example.resolve(file).readText().trimEnd())
        }
        for (detail in listOf("1.21.9", "1.21.11", "<head:%{player}:false>", "minecraft:items", "fallback")) {
            assertContains(reference.substringAfter("### Animated icons", "").substringBefore("###"), detail)
        }
    }

    @Test
    fun `the conversion guide packages every rich text fixture for offline comparison`() {
        val example = Path.of("../../skills/titlemanager-minecraft-config/examples/rich-text")
        for (file in example.toFile().walk().filter { it.isFile }) {
            assertContains(reference, "(../examples/rich-text/${file.relativeTo(example.toFile()).invariantSeparatorsPath})")
        }
        assertContains(reference, "--text-format=preview")
        assertContains(reference, "--text-format=apply")
        assertContains(reference, "<aqua><bold>Welcome </bold></aqua><white>%{player}</white>")
    }

    @Test
    fun `each player value has both registered spellings and the status example explains how to use them`() {
        val section = hudConfigurationGuide(System.getProperty("titleManagerVersion"))
            .substringAfter("## Registered values").substringBefore("## Registered animations")
        val names = """
            health max-health health-percentage hearts max-hearts absorption
            level xp xp-required xp-remaining xp-percentage total-xp
            food food-percentage saturation exhaustion air max-air air-percentage air-seconds
            gamemode uuid locale is-flying is-sneaking is-sprinting is-swimming is-op
            x y z coordinates yaw pitch direction biome dimension
        """.trimIndent().split(Regex("""\s+"""))
        for (name in names) {
            assertContains(section, "| `%{$name}`, `%{builtin:$name}` |")
        }
        assertContains(section, "examples/player-status/player-list.yml")
        assertContains(section, "%{builtin:health:1}")
        assertContains(section, "%{is-swimming|default:Unknown}")
        assertContains(section, "/tm diagnostics")
    }

    @Test
    fun `the guide connects the bundled bars to the scheduled race replay`() {
        assertContains(reference, "/tm bb bc -bar=server-capacity")
        assertContains(reference, "/tm bb bc -bar=double-xp")
        for (file in listOf("advanced.yml", "boss-bars.yml", "announcements.yml", "welcome-title.yml")) {
            assertContains(reference, "(../examples/boss-bars/$file)")
        }
        assertContains(reference, "`pluginBossBar`")
    }

    @Test
    fun `the guide links every file for replaying an Actionbar handoff`() {
        for (file in listOf("actionbar.yml", "welcome-actionbar.yml", "announcements.yml", "animations/status.txt")) {
            assertContains(reference, "(../examples/actionbar/$file)")
        }
        assertContains(reference, "`actionbarSuspended`")
    }

    @Test
    fun `guide distinguishes Actionbar lifetimes from old delay and interval units`() {
        assertContains(reference, "/tm actionbar msg -duration=20t Alice")
        assertContains(reference, "/tm actionbar msg -duration=1s Bob")
        assertContains(reference, "delayMilliseconds: 20")
        assertFalse("delay: null\n  delayMilliseconds:" in reference)
        assertFalse("updateInterval: null\nupdateIntervalMilliseconds:" in reference)
        assertContains(reference, "interval: 1")
        assertContains(reference, "20 server ticks")
    }

    @Test
    fun `the guide pairs named Countdown examples with the separate animation syntax`() {
        for (file in listOf("countdowns.yml", "player-list.yml")) {
            assertContains(reference, "(../examples/countdowns/$file)")
        }
        assertContains(reference, "%{countdown:event:HH:mm:ss}")
        assertContains(reference, "\${countdown:10}")
        assertContains(reference, "playerinfo.sqlite")
    }

    private val reference = Path.of("../../skills/titlemanager-minecraft-config/references/configuration.md").readText()

    @Test
    fun `reference matches the plugin release models and resources`() {
        val generated = hudConfigurationGuide(System.getProperty("titleManagerVersion"))
        assertCurrent(generated, reference)
        val missingRegistration = reference.replace("`%{money}`", "")
        assertFailsWith<AssertionError> { assertCurrent(generated, missingRegistration) }
    }

    private fun assertCurrent(generated: String, candidate: String) {
        assertEquals(
            generated,
            candidate,
            "Refresh the skill with ./gradlew :apps:bukkit-plugin:generateHudConfigurationGuide",
        )
    }

    @Test
    fun `guide includes concrete animation arguments and file timing`() {
        val section = reference.substringAfter("## Registered animations", "")
        assertContains(section, "\${marquee:[0;2;0][8]Ravenhold}")
        assertContains(section, "\${gradient:[sunset]Ravenhold}")
        assertContains(section, "\${left-to-right}")
        assertContains(section, "`[0;20;0]` holds for 1000 ms")
    }

    @Test
    fun `compatibility separates legacy fallbacks from direct delivery and RGB support`() {
        val section = hudConfigurationGuide(System.getProperty("titleManagerVersion"))
            .substringAfter("## Minecraft compatibility", "")
        assertContains(section, "Minecraft 1.8 through 26.3 on Java 11 or later")
        assertContains(section, "Unsupported")
        assertContains(section, "1.7.10 is unsupported")
        assertContains(section, "Without a matching revision")
        assertContains(section, "1.8 through 1.11.2")
        assertContains(section, "1.12 through 1.16.1")
        assertContains(section, "Verified Spigot builds on Java 11 for Minecraft 1.8, 1.8.3, 1.8.4")
        assertContains(section, "Verified Paper builds on Java 25 for Minecraft 1.18.2, 1.19")
        assertContains(section, "issues/885")
        assertContains(section, "| Server versions | Player list | Actionbar | Colour | Title timing | Boss bar | Support |")
        fun limits(version: String) = section.lineSequence().single { row ->
            row.startsWith("| ") && version in row.removePrefix("| ").substringBefore(" |").split(", ")
        }.substringAfter(" | ")
        assertEquals("yes | yes | legacy | custom | no | Full |", limits("1.8.8"))
        assertEquals("no | no | legacy | default | no | Partial |", limits("1.8.9"))
        assertEquals("no | no | legacy | default | yes | Partial |", limits("1.11.1"))
        assertEquals("yes | yes | legacy | custom | yes | Full |", limits("1.12"))
        assertEquals("yes | yes | legacy | custom | yes | Full |", limits("1.14.1"))
        assertEquals("yes | yes | legacy | custom | yes | Full |", limits("1.15.2"))
        assertEquals("no | yes | RGB | custom | yes | Partial |", limits("1.16"))
        assertEquals("yes | yes | RGB | custom | yes | Full |", limits("1.16.1"))
        assertEquals("yes | yes | RGB | custom | yes | Full |", limits("26.3"))
    }

    @Test
    fun `all shipped configuration sections in the skill reproduce a fresh installation`(@TempDir folder: Path) {
        val resources = ConfigurationResourceProvider { javaClass.classLoader.getResourceAsStream(it) }
        val fresh = folder.resolve("fresh")
        ConfigurationManager(resources, fresh)

        for (file in fresh.listDirectoryEntries("*.yml").map { it.name }) {
            val section = reference.substringAfter("## `$file`\n", "").substringBefore("\n## ")
            val yaml = section.substringAfter("```yaml\n", "").substringBefore("\n```")
            assertEquals(fresh.resolve(file).readText().trimEnd().lines().map(String::trimEnd), yaml.lines().map(String::trimEnd), file)
            folder.resolve(file).writeText(yaml)
        }

        val installed = ConfigurationManager(resources, folder)
        assertEquals("en-US", installed.placeholderConfiguration.locale)
        assertContains(reference, "configVersion: 0")
        assertContains(reference, "nether-world")
        assertContains(reference, "`delayMilliseconds` | Long | milliseconds")
        assertContains(reference, "`firstJoin.stay` | String | client ticks")
        assertContains(reference, "`announcements.*.interval` | Long | seconds")
    }
}
