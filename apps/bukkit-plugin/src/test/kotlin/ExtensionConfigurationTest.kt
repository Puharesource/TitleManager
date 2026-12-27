import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationLoadException
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationResourceProvider
import dev.tarkan.titlemanager.bukkit.configuration.convertSidebarOffline
import dev.tarkan.titlemanager.bukkit.configuration.convertTextOffline
import dev.tarkan.titlemanager.bukkit.configuration.convertWelcomeOffline
import dev.tarkan.titlemanager.bukkit.configuration.validateOffline
import dev.tarkan.titlemanager.engine.animation.AnimationEngine
import dev.tarkan.titlemanager.minecraft.authoring.DesignValidator
import dev.tarkan.titlemanager.minecraft.authoring.ExtensionField
import dev.tarkan.titlemanager.minecraft.authoring.ExtensionSection
import dev.tarkan.titlemanager.minecraft.authoring.Severity
import dev.tarkan.titlemanager.minecraft.yaml.YamlReader
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class ExtensionConfigurationTest {
    @TempDir lateinit var folder: Path

    @Test
    fun `unknown providers cannot introduce live references or reuse retired keys`() {
        val designs = listOf("advanced", "scoreboard", "actionbar", "player-list", "countdowns", "boss-bars", "welcome", "announcer")
        val data = "extensions: {'shop:threadPoolSize': {title: '\${absent}', threadPoolSize: [null, 1]}}"
        for (design in designs) {
            val prefix = if (design == "advanced") "threadPoolSize: 1\n" else ""
            folder.resolve("$design.yml").writeText(prefix + data)
        }
        val report = validateOffline(folder)
        assertEquals(0, report.exitCode, report.errors.toString())
        val warnings = report.diagnostics.filter { it.code == "extension.unavailable" }
        assertEquals(designs.map { "$it.yml" }.sorted(), warnings.map { it.location.name }.sorted())
        assertEquals(data, folder.resolve("scoreboard.yml").readText())
    }

    @Test
    fun `row and text edits preserve missing settings and reopening validates them`() {
        val file = folder.resolve("sidebar.yml")
        file.writeText(
            """
            title: '&aShop'
            content: '&bBalance'
            extensions:
              shop:wave:
                title: '&bKeep this'
                speed: 0 # paused
            """.trimIndent(),
        )
        val rows = convertSidebarOffline(folder, apply = true)
        assertEquals(0, rows.exitCode, rows.errors.toString())
        val text = convertTextOffline(folder, apply = true)
        assertEquals(0, text.exitCode, text.errors.toString())
        val saved = file.readText()
        assertContains(saved, "<green>Shop")
        assertContains(saved, "rows:")
        assertContains(saved, "# paused")
        assertContains(saved, "&bKeep this")
        val engine = AnimationEngine()
        val title = ExtensionField("title", ExtensionField.Kind.TEXT, true, "Label")
        val speed = ExtensionField("speed", ExtensionField.Kind.INTEGER, true, "Steps per second")
        ExtensionSection("shop:wave", listOf(title, speed)) {
            val value = it.mapping().getValue("speed")
            if (value.integer() < 1) value.fail("shop.slow", "Speed must be positive", "Use 1")
            value.integer()
        }.register(engine.owner())
        val error = DesignValidator(engine).sidebar { YamlReader.sidebar("sidebar.yml", saved) }.single { it.severity == Severity.ERROR }
        assertEquals("shop.slow", error.code)
    }

    @Test
    fun `Welcome conversion keeps both sections and refuses to overwrite a duplicate`() {
        val title = folder.resolve("welcome-title.yml")
        val bar = folder.resolve("welcome-actionbar.yml")
        val welcome = folder.resolve("welcome.yml")
        title.writeText("extensions: {'shop:wave': {speed: 3}}")
        bar.writeText("extensions: {'SHOP:wave': {speed: 5}}")
        assertEquals(1, convertWelcomeOffline(folder, apply = true).exitCode)
        assertFalse(welcome.exists())
        bar.writeText("extensions: {'other:wave': {speed: 5}}")
        assertEquals(0, convertWelcomeOffline(folder, apply = true).exitCode)
        val fields = YamlReader.read("welcome.yml", welcome.readText()).mapping().getValue("extensions").mapping()
        assertEquals(3, fields.getValue("shop:wave").mapping().getValue("speed").integer())
        assertEquals(5, fields.getValue("other:wave").mapping().getValue("speed").integer())
    }

    @Test
    fun `a host loading player lists sees typed values until the provider is removed`() {
        val file = folder.resolve("player-list.yml")
        val resources = ConfigurationResourceProvider { javaClass.classLoader.getResourceAsStream(it) }
        val engine = AnimationEngine()
        val owner = engine.owner()
        val speed = ExtensionField("speed", ExtensionField.Kind.INTEGER, true, "Steps per second")
        val section = ExtensionSection("shop:wave", listOf(speed)) { it.mapping().getValue("speed").integer() }
        section.register(owner)
        file.writeText("extensions: {'shop:wave': {speed: 2}}")
        val loaded = ConfigurationManager(resources, folder, engine)
        assertEquals(2, loaded.extensionSettings.getValue("player-list.yml")[section])
        file.writeText("extensions: {'shop:wave': {speed: false}}")
        assertFailsWith<ConfigurationLoadException> { ConfigurationManager(resources, folder, engine) }
        owner.close()
        val reopened = ConfigurationManager(resources, folder, engine)
        assertEquals("extension.unavailable", reopened.extensionSettings.getValue("player-list.yml").diagnostics.single().code)
    }
}
