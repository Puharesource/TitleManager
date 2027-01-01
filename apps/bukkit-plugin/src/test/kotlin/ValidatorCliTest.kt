import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationException
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationLoadException
import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.RuntimeConfigurationValidator
import dev.tarkan.titlemanager.bukkit.configuration.validateOffline
import dev.tarkan.titlemanager.bukkit.diagnostics.DiagnosticsStatus
import dev.tarkan.titlemanager.bukkit.plugin.diagnostics.RuntimeCapabilities
import dev.tarkan.titlemanager.minecraft.authoring.DesignValidator
import dev.tarkan.titlemanager.minecraft.yaml.YamlReader
import dev.tarkan.titlemanager.time.TitleManagerDuration
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import java.util.jar.JarFile
import java.util.zip.ZipFile
import kotlin.io.path.Path
import kotlin.io.path.bufferedReader
import kotlin.io.path.copyTo
import kotlin.io.path.createDirectories
import kotlin.io.path.createDirectory
import kotlin.io.path.deleteExisting
import kotlin.io.path.exists
import kotlin.io.path.getLastModifiedTime
import kotlin.io.path.getPosixFilePermissions
import kotlin.io.path.inputStream
import kotlin.io.path.isDirectory
import kotlin.io.path.isReadable
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.notExists
import kotlin.io.path.readLines
import kotlin.io.path.readText
import kotlin.io.path.relativeTo
import kotlin.io.path.setPosixFilePermissions
import kotlin.io.path.walk
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ValidatorCliTest {
    @Test
    fun `placeholder conversion reports both conflicting keys before writing`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        val overrides = candidate.resolve("placeholders.yml")
        fun rejects(source: String, first: String, second: String) {
            overrides.writeText(source)
            val error = report(candidate, 1, "--placeholders=apply").getValue("errors").toString()
            for (key in listOf("placeholders.yml", first, second)) assertContains(error, key)
        }
        rejects("refreshIntervals: {}\nrefreshIntervalsMilliseconds: {}", "refreshIntervals", "refreshIntervalsMilliseconds")
        rejects("refreshIntervals: {'%{papi:hud_rank}': 3s, '%hud_rank%': 2s}", "%{papi:hud_rank}", "%hud_rank%")
        rejects("refreshIntervals: {'%{papi:hud_rank|upper}': 3s}", "refreshIntervals", "transformations")
    }

    @Test
    fun `placeholder conversion previews and backs up aliases overrides messages and animations`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        val inputs = mapOf(
            "placeholders.yml" to "aliases: {rank: '%hud_rank%'}\nrefreshIntervalsMilliseconds: {'%hud_rank%': 500, '%{balance}': 2000}",
            "player-list.yml" to "header: '10% %hud_x|y% %{name|default:%hud_rank%}'\nfooter: '\${roles}'",
            "animations/roles.txt" to "[10]%hud_rank%\n[20]%{rank}!",
        )
        for ((file, source) in inputs) candidate.resolve(file).apply { parent.createDirectories() }.writeText(source)
        val option = "--placeholders"
        val preview = report(candidate, 0, "$option=preview").getValue("placeholderConversion").jsonObject
        val changes = preview.getValue("proposed").jsonObject.mapValues { it.value.jsonPrimitive.content }
        assertEquals(inputs.keys, changes.keys)
        val placeholders = changes.getValue("placeholders.yml")
        assertContains(placeholders, "%{papi:hud_rank}")
        assertContains(placeholders, "refreshIntervals:")
        assertContains(placeholders, "500ms")
        assertContains(placeholders, "2000ms")
        val list = changes.getValue("player-list.yml")
        assertContains(list, "10% %{papi:hud_x")
        assertContains(list, "%{name|default:%hud_rank%}")
        assertEquals("[10]%{papi:hud_rank}\n[20]%{rank}!", changes.getValue("animations/roles.txt"))
        invokeCli(candidate, 0, "$option=apply")
        for ((file, source) in inputs) {
            assertEquals(source, candidate.resolve("$file.backup").readText())
            assertEquals(changes.getValue(file), candidate.resolve(file).readText())
        }
        assertTrue("placeholderConversion" !in report(candidate, 0, "$option=preview"))
    }

    @Test
    fun `raw and transformed requests require one canonical live check per field`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("player-list.yml").writeText("header: '%hud_rank% %{papi:hud_rank|upper}'\nfooter: '90% %hud_x|y%'")
        val checks = validateOffline(candidate).runtimeChecks.filter { "PlaceholderAPI" in it }
        assertEquals(2, checks.size)
        assertContains(checks.single { "header" in it }, "%{papi:hud_rank}")
        assertContains(checks.single { "footer" in it }, "%{papi:hud_x\\|y}")
    }

    @Test
    fun `the archived editor example passes with the same missing extension warning until its animation is removed`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        val release = System.getenv("TITLEMANAGER_RELEASE_TAG") ?: System.getProperty("titleManagerVersion")
        val directory = "titlemanager-schemas-$release"
        val files = listOf("sidebar.yml", "animations/route.txt")
        ZipFile("../../build/distributions/$directory.zip").use { zip ->
            for (file in files) {
                val entry = requireNotNull(zip.getEntry("$directory/example/plugins/TitleManager/$file")) { "Missing $file" }
                val source = zip.getInputStream(entry).bufferedReader().use { it.readText() }
                assertEquals(Path("../../skills/titlemanager-minecraft-config/examples/dispatch/$file").readText(), source)
                candidate.resolve(file).parent.createDirectories()
                candidate.resolve(file).writeText(source)
            }
        }
        val checked = report(candidate, 0, "--server-version=1.20.4")
        assertContains(checked.getValue("warnings").toString(), "dispatch:map")
        val diagnostic = checked.getValue("diagnostics").jsonArray.map { it.jsonObject }
            .single { it.getValue("code").jsonPrimitive.content == "extension.unavailable" }
        assertEquals("WARNING", diagnostic.getValue("severity").jsonPrimitive.content)
        assertEquals("LIVE", diagnostic.getValue("stage").jsonPrimitive.content)
        assertEquals("dispatch:map", diagnostic.getValue("context").jsonPrimitive.content)
        candidate.resolve("animations/route.txt").deleteExisting()
        val missing = report(candidate, 1, "--server-version=1.20.4")
        assertContains(missing.getValue("diagnostics").toString(), "animation.missing")
        assertContains(missing.getValue("errors").toString(), "route")
    }

    @Test
    fun `validation rejects conflicting names before staging legacy migration and never writes to the source`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("config.yml").writeText("scoreboard: {enabled: true}")
        candidate.resolve("scoreboard.yml").writeText("enabled: false")
        candidate.resolve("sidebar.yml").writeText("enabled: true")
        val problem = report(candidate, 1).getValue("errors").jsonArray.single().jsonPrimitive.content
        assertContains(problem, "scoreboard.yml")
        assertContains(problem, "sidebar.yml")
    }

    @Test
    fun `older paths identify custom art without an alternative and respect intentional omissions`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("icons.yml").writeText("icons: {decoration: {sprite: 'hud:item/logo', fallback: ''}}")
        candidate.resolve("player-list.yml").writeText(
            """
            textFormat: minimessage
            header: '<sprite:"hud:item/ruby">'
            footer: '<icon:decoration>Lobby'
            """.trimIndent(),
        )
        val result = validateOffline(candidate, mapOf("server-version" to "1.21.8"))
        assertEquals(0, result.exitCode)
        assertContains(result.warnings.single { "header" in it }, "no readable fallback")
        assertContains(result.warnings.single { "footer" in it }, "empty fallback")
    }

    @Test
    fun `graphic identifiers from fixed aliases are checked offline and live providers stay runtime checks`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("placeholder.yml").writeText("aliases: {ore: 'Bad Key', owner: 'Bad Name'}")
        candidate.resolve("icons.yml").writeText("icons: {gem: {sprite: 'item/%{ore}', fallback: Gem}}")
        candidate.resolve("scoreboard.yml").writeText(
            """
            textFormat: mixed
            rows: [{text: '<icon:gem>', value: '${'$'}{badge}'}]
            """.trimIndent(),
        )
        candidate.resolve("animations").createDirectory().resolve("badge.txt")
            .writeText("[0;10;0]<head:%{owner}>\n[0;10;0]<sprite:item/%{papi:hud_material}>")
        val report = validateOffline(candidate)
        assertEquals(1, report.exitCode)
        val sprite = report.errors.single { "icons.gem.sprite" in it }
        for (detail in listOf("scoreboard.yml", "row 1 text", "icons.yml", "aliases.ore")) assertContains(sprite, detail)
        assertContains(report.errors.single { "animations/badge.txt: frame 1" in it }, "aliases.owner")
        assertContains(report.runtimeChecks.single { "frame 2" in it && "placeholder" in it }, "animations/badge.txt")
    }

    @Test
    fun `graphic checks separate unknown assets and dynamic values from unsupported delivery paths`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("icons.yml").writeText(
            """
            icons:
              token: {sprite: 'hud:item/ruby', atlas: 'hud:gems', fallback: Ruby}
              portrait: {head: '%{player}', fallback: ''}
            """.trimIndent(),
        )
        candidate.resolve("scoreboard.yml").writeText(
            """
            textFormat: minimessage
            rows:
              - {text: '<icon:portrait>%{player}', value: '<icon:token>'}
              - {text: '<head:Alex:false>', value: '<sprite:items:item/diamond>'}
            """.trimIndent(),
        )

        fun inspect(version: String) = validateOffline(candidate, mapOf("server-version" to version))
            .also { assertEquals(emptyList(), it.errors) }
        val old = inspect("1.21.8")
        val warning = old.warnings.single { "scoreboard.yml" in it && "row 1 value" in it }
        for (detail in listOf("1.21.8", "fallback", "icons.yml", "icons.token")) assertContains(warning, detail)
        val modern = inspect("1.21.9")
        assertContains(modern.runtimeChecks.single { "icons.token" in it }, "resource pack")
        assertContains(modern.runtimeChecks.single { "icons.portrait" in it }, "placeholder")
        assertContains(modern.runtimeChecks.single { "row 2 text" in it }, "skin")
        assertContains(modern.warnings.single { "row 2 value" in it }, "minecraft:blocks")
        assertTrue(inspect("1.21.11").warnings.none { "row 2 value" in it })
    }

    @Test
    fun `invalid shadows identify the Title or named style without affecting legacy text`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        val title = candidate.resolve("welcome-title.yml")
        for (tag in listOf(
            "<shadow>", "<shadow:>", "<shadow:#abc>", "<shadow:#ffffffgg>", "<shadow:unknown>",
            "<shadow:black:-0.1>", "<shadow:red:1.1>", "<shadow:red:NaN>", "<shadow:gold:0:1>", "<!shadow:red>",
        )) {
            title.writeText("textFormat: mixed\ntitle: '$tag!'")
            val errors = validateOffline(candidate).errors
            assertEquals(1, errors.size, tag)
            for (part in listOf("welcome-title.yml", "title", tag)) assertContains(errors.single(), part)
        }
        title.writeText("textFormat: legacy\ntitle: '<shadow:bad>'")
        assertEquals(emptyList(), validateOffline(candidate).errors)
        for (definition in listOf("true", "{}", "{color: bad}", "{color: red, opacity: 1.1}", "{color: red, opacity: bad}")) {
            candidate.resolve("styles.yml").writeText("styles: {heading: {shadow: $definition}}")
            val error = validateOffline(candidate).errors.single()
            for (part in listOf("styles.yml", "styles.heading", "shadow")) assertContains(error, part)
        }
    }

    @Test
    fun `animated shadow errors identify the frame even on a server that omits shadows`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        examples.resolve("shadows").toFile().copyRecursively(candidate.toFile())
        val file = candidate.resolve("animations/warning.txt")
        val frames = file.readText()
        for (invalid in listOf("purpleish", "red:1.2", "red:-0.1")) {
            file.writeText(frames.replace("red:1.0", invalid))
            val report = validateOffline(candidate, mapOf("server-version" to "1.21.3"))
            assertEquals(1, report.exitCode)
            for (part in listOf("animations/warning.txt", "frame 3", invalid)) assertContains(report.errors.single(), part)
        }
    }

    @Test
    fun `valid shadow overrides warn at their source only where delivery is known to fall back`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        examples.resolve("shadows").toFile().copyRecursively(candidate.toFile())
        val older = report(candidate, 0, "--server-version=1.21.3")
        val warnings = older.getValue("warnings").jsonArray.map { it.jsonPrimitive.content }.filter { "shadow" in it }
        for (source in listOf(
            "sidebar.yml: scoreboard row 1 text",
            "animations/warning.txt: frame 3",
            "animations/recipient.txt: frame 5",
        )) {
            val warning = warnings.single { source in it }
            for (part in listOf("1.21.3", "1.21.4", "default")) assertContains(warning, part)
        }
        assertTrue(warnings.none { "frame 6" in it })
        for (version in listOf("unknown", "1.21.4", "26.3")) {
            val report = validateOffline(candidate, mapOf("server-version" to version))
            assertEquals(0, report.exitCode)
            assertTrue(report.warnings.none { "shadow" in it })
            assertTrue(report.runtimeChecks.any { "shadow" in it && "client" in it && "adapter" in it })
        }
    }

    @Test
    fun `offline shadow checks follow mixed aliases and ignore escaped unused and legacy markup`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("styles.yml").writeText("styles: {unused: {shadow: false}}")
        candidate.resolve("placeholder.yml").writeText("aliases: {badge: '<!shadow>Star</!shadow>'}")
        candidate.resolve("player-list.yml").writeText(
            """
            textFormat: mixed
            header: '\<shadow:blue>'
            footer: '%{badge}'
            """.trimIndent(),
        )
        candidate.resolve("welcome-title.yml").writeText("textFormat: legacy\ntitle: '<shadow:red>Hi'")
        val report = validateOffline(candidate, mapOf("server-version" to "1.21.3"))
        assertEquals(0, report.exitCode, report.errors.toString())
        assertContains(report.warnings.single { "shadow" in it }, "placeholder.yml: aliases.badge")
    }

    @Test
    fun `only visible Sidebar scores warn about a shadow override`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("scoreboard.yml").writeText(
            """
            textFormat: minimessage
            rows:
              - {text: Visible, showScore: true, scoreStyle: '<!shadow>'}
              - {text: Hidden, scoreStyle: '<shadow:red>'}
              - {text: Fixed, showScore: true, value: '10', scoreStyle: '<shadow:gold>'}
            """.trimIndent(),
        )
        val report = validateOffline(candidate, mapOf("server-version" to "1.21.3"))
        assertEquals(0, report.exitCode, report.errors.toString())
        assertContains(report.warnings.single { "shadow" in it }, "scoreboard.yml: rows[0].scoreStyle")
    }

    @Test
    fun `named icon placeholders identify invalid transformations before reload`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        for (field in listOf("head", "fallback")) {
            val source = if (field == "head") "" else "sprite: item/diamond, "
            candidate.resolve("icons.yml").writeText("icons: {badge: {$source$field: '%{player|typo}'}}")
            val error = validateOffline(candidate).errors.single()
            for (part in listOf("icons.yml", "icons.badge.$field", "typo")) assertContains(error, part)
        }
    }

    @Test
    fun `named icon references are checked only in modern fields and point back to icons yml`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        val list = candidate.resolve("player-list.yml")
        list.writeText("header: '<icon:missing>'")
        assertEquals(0, validateOffline(candidate).exitCode)
        list.writeText("textFormat: mixed\nheader: '<icon:currency>'")
        val missing = validateOffline(candidate).errors.single()
        for (detail in listOf("player-list.yml", "header", "currency", "icons.yml")) assertContains(missing, detail)
        candidate.resolve("icons.yml").writeText("icons: {currency: {sprite: item/emerald}}")
        assertEquals(emptyList(), validateOffline(candidate).errors)
        for (tag in listOf("<icon>", "<icon:>", "<icon:currency:extra>", "<icon:currency")) {
            list.writeText("textFormat: minimessage\nheader: '$tag'")
            assertContains(validateOffline(candidate).errors.single(), tag)
        }
    }

    @Test
    fun `named icon definitions select exactly one valid source and only sprites accept an atlas`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        for ((definition, detail) in listOf(
            "fallback: USD" to "sprite or head",
            "sprite: item/diamond, head: Steve" to "sprite or head",
            "head: Steve, atlas: items" to "atlas",
            "sprite: item/diamond, atlas: Bad" to "atlas",
            "head: Bad Name" to "head",
            "sprite: Bad" to "sprite",
        )) {
            candidate.resolve("icons.yml").writeText("icons: {currency: {$definition}}")
            val error = validateOffline(candidate).errors.single()
            for (part in listOf("icons.yml", "icons.currency", detail)) assertContains(error, part)
        }
    }

    @Test
    fun `rotation edits diagnose forced alternation, unstable positions and duplicate IDs offline`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        examples.resolve("announcements").toFile().copyRecursively(candidate.toFile())
        val file = candidate.resolve("announcements.yml")
        val edited = file.readText()
            .replace("selection: weighted", "selection: weighted\n    avoidRepeats: true")
            .replace("weight: 5", "weight: 90").replace("weight: 2", "weight: 10")
            .replace("- map", "- {actionbar: Map}")
        file.writeText(edited)
        val warnings = report(candidate, 0).getValue("warnings").jsonArray.map { it.jsonPrimitive.content }
        assertContains(warnings.single { "schedules.news" in it }, "alternate")
        assertContains(warnings.single { "schedules.tours.messages[1]" in it }, "reorder")
        file.writeText(edited.replace("id: exit", "id: entrance"))
        val error = report(candidate, 1).getValue("errors").jsonArray.single().jsonPrimitive.content
        for (detail in listOf("announcements.yml", "schedules.tours.messages[2]", "entrance", "messages[0]")) {
            assertContains(error, detail)
        }
    }

    @Test
    fun `Quest replay validates offline and identifies a broken personal Announcement reference`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        examples.resolve("announcements").toFile().copyRecursively(candidate.toFile())
        report(candidate, 0, "--server-version=1.20.4")
        val legacy = report(candidate, 0, "--server-version=1.8.8")
        assertContains(legacy.getValue("warnings").toString(), "Minecraft 1.8.8 skips Boss bars")
        val countdown = candidate.resolve("countdowns.yml")
        countdown.writeText(countdown.readText().replace("reference: chapter", "reference: missing"))
        val error = report(candidate, 1).getValue("errors").jsonArray.single().jsonPrimitive.content
        for (detail in listOf("countdowns.yml", "challenge.milestones.5t.reference", "missing")) assertContains(error, detail)
    }

    @Test
    fun `text preview can stage all structural edits and validates the whole proposal before apply`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("welcome-title.yml").writeText("title: '&eWelcome'\nworlds: {}")
        candidate.resolve("scoreboard.yml").writeText("content: '&aRow'\nworlds: {}")
        candidate.resolve("announcer.yml").writeText("announcements: {one: {titles: ['&bTitle']}}")
        val options = listOf("text-format", "sidebar-rows", "welcome", "announcements")
        fun flags(mode: String) = options.map { "--$it=$mode" }.toTypedArray()
        report(candidate, 2, "--welcome=apply", "--text-format=preview")
        report(candidate, 1, *flags("apply"), "--titles=unavailable")
        val result = report(candidate, 0, *flags("preview"))
        val text = result.getValue("textConversion").jsonObject.getValue("proposed").jsonObject
        val changes = mapOf(
            "welcome.yml" to "<yellow>Welcome</yellow>",
            "scoreboard.yml" to "<green>Row</green>",
            "announcer.yml" to "<aqua>Title</aqua>",
        )
        assertEquals(changes.keys, text.keys)
        for ((file, fragment) in changes) assertContains(text.getValue(file).jsonPrimitive.content, fragment)
        for (type in listOf("welcome", "sidebar", "announcement")) assertTrue("${type}Conversion" in result)
        val applied = invokeCli(candidate, 0, *flags("apply"))
        for (file in changes.keys) assertEquals(1, applied.lineSequence().count { it == "Applied $file" })
        assertContains(applied, "Converted legacy text")
        for ((file, value) in text) assertEquals(value.jsonPrimitive.content, candidate.resolve(file).readText())
        val repeated = report(candidate, 0, *flags("apply"))
        assertTrue(repeated.keys.none { it.endsWith("Conversion") })
    }

    @Test
    fun `text preview is read only and apply backs up a split greeting exactly once`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        val file = candidate.resolve("welcome-title.yml")
        val source = "title: '&b&lWelcome &f%{player}'"
        file.writeText(source)
        candidate.resolve("welcome-title.yml.backup").writeText("Older design")
        val before = contents(candidate)!!
        report(candidate, 0)
        val preview = report(candidate, 0, "--text-format=preview")
        val proposed = preview.getValue("textConversion").jsonObject.getValue("proposed").jsonObject
            .getValue("welcome-title.yml").jsonPrimitive.content
        assertContains(proposed, "<aqua><bold>Welcome </bold></aqua><white>%{player}</white>")
        assertContains(proposed, "textFormat: minimessage")
        assertEquals(source, file.readText())
        report(candidate, 2, "--text-format=auto")
        assertEquals(before, contents(candidate))
        assertContains(invokeCli(candidate, 0, "--text-format=apply"), "Applied welcome-title.yml")
        val applied = before + mapOf(Path("welcome-title.yml") to proposed, Path("welcome-title.yml.backup-1") to source)
        assertEquals(applied, contents(candidate))
        assertTrue("textConversion" !in report(candidate, 0, "--text-format=apply"))
        assertEquals(applied, contents(candidate))
    }

    @Test
    fun `malformed inline graphics identify the source Title and leave legacy and escaped text alone`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        val file = candidate.resolve("welcome-title.yml")
        for (tag in listOf(
            "<sprite>", "<sprite:>", "<sprite:item/stone", "<head:\"hud:bad>", "<sprite:Bad:item/diamond>", "<sprite:items:item/stone:extra>",
            "<sprite:\"hud:\">", "<head>", "<head:>", "<head:Bad Name>", "<head:Alice:no>", "<head:Alice:true:extra>",
        )) {
            file.writeText("textFormat: minimessage\ntitle: 'Hi $tag!'")
            val errors = validateOffline(candidate).errors
            assertEquals(1, errors.size, tag)
            for (part in listOf("welcome-title.yml", "title", tag)) assertContains(errors.single(), part)
        }
        file.writeText("textFormat: mixed\ntitle: '\\<head:Bad Name> <head:%{name}> <sprite:item/%{name}>'")
        assertEquals(emptyList(), validateOffline(candidate).errors)
        file.writeText("textFormat: legacy\ntitle: '<head:Bad Name> <sprite>'")
        assertEquals(emptyList(), validateOffline(candidate).errors)
    }

    @Test
    fun `animated placeholder errors point to their display field`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("player-list.yml").writeText("textFormat: minimessage\nheader: '\${text_write:<bold>%{name|typo}</bold>}'")
        val problem = validateOffline(candidate).errors.single()
        for (detail in listOf("player-list.yml", "header", "typo")) assertContains(problem, detail)
    }

    @Test
    fun `malformed named style references identify animation frames`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("player-list.yml").writeText("textFormat: minimessage\nheader: '\${ranks}'")
        candidate.resolve("styles.yml").writeText("styles: {heading: {color: aqua}}")
        val file = candidate.resolve("animations").createDirectory().resolve("ranks.txt")
        for (reference in listOf("<style:unknown>", "<style:heading:bad>", "<style>", "<style:>")) {
            file.writeText("[20]One\n[20]${reference}Two</style>")
            val errors = validateOffline(candidate).errors
            assertEquals(1, errors.size, reference)
            for (part in listOf("animations/ranks.txt", "frame 2", reference)) assertContains(errors.single(), part)
        }
    }

    @Test
    fun `malformed named styles identify the definition and invalid field`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("advanced.yml").writeText("fontFallbacks: {myserver:logo: {text: Existing}}")
        for ((key, definition, detail) in listOf(
            Triple("heading", "color: nope", "color"),
            Triple("heading", "color: '#123'", "color"),
            Triple("heading", "font: Not:valid", "font"),
            Triple("heading", "", "formatting"),
            Triple("bad name", "bold: true", "name"),
            Triple("logo", "fallback: {text: Logo}", "font"),
            Triple("logo", "font: myserver:other, fallback: {text: ' '}", "fallback.text"),
            Triple("logo", "font: myserver:logo, fallback: {text: Different}", "myserver:logo"),
        )) {
            candidate.resolve("styles.yml").writeText("styles:\n  '$key': {$definition}")
            val error = validateOffline(candidate).errors.single()
            for (part in listOf("styles.yml", "styles.$key", detail)) assertContains(error, part)
        }
    }

    @Test
    fun `named style references resolve in modern fields and point back to their source`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        val list = candidate.resolve("player-list.yml")
        list.writeText("header: '<style:missing>Rank</style>'")
        assertEquals(0, validateOffline(candidate).exitCode)
        list.writeText("textFormat: mixed\nheader: '<style:missing>Rank</style>'")
        val missing = validateOffline(candidate).errors.single()
        for (detail in listOf("player-list.yml", "header", "missing", "styles.yml")) assertContains(missing, detail)
        candidate.resolve("styles.yml").writeText("styles: {heading: {color: aqua}}")
        list.writeText("textFormat: minimessage\nheader: '<style:heading>Rank</style>'\nfooter: '\\<style:literal>'")
        val valid = validateOffline(candidate)
        assertEquals(0, valid.exitCode, valid.errors.toString())
        assertTrue(valid.warnings.none { "MiniMessage" in it })
        list.writeText("textFormat: minimessage\nheader: '%{rank}'")
        candidate.resolve("placeholder.yml").writeText("aliases: {rank: '<style:bad>Rank</style>'}")
        val error = validateOffline(candidate).errors.single()
        for (detail in listOf("placeholder.yml", "aliases.rank", "bad", "styles.yml")) assertContains(error, detail)
    }

    @Test
    fun `font fallback diagnostics identify the key and reject unreadable replacements`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        val advanced = candidate.resolve("advanced.yml")
        for ((key, rule, detail) in listOf(
            Triple("HUD:logo", "text: My Server", "namespace:path"),
            Triple("hud:", "text: My Server", "namespace:path"),
            Triple("logo", "text: My Server", "namespace:path"),
            Triple("myserver:logo", "packId: wrong", "packId"),
            Triple("myserver:logo", "text: '  '", "text"),
            Triple("myserver:logo", "text: '\uE001'", "text"),
            Triple("myserver:logo", "font: another:logo, text: My Server", "font"),
        )) {
            advanced.writeText("fontFallbacks:\n  '$key': {$rule}")
            val error = report(candidate, 1).getValue("errors").jsonArray.single().jsonPrimitive.content
            assertContains(error, "advanced.yml")
            assertContains(error, "fontFallbacks.$key")
            assertContains(error, detail)
        }
    }

    @Test
    fun `offline checks flag undeclared Countdown names without requiring live timer state`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("player-list.yml").writeText("header: '%{countdown:round:HH:mm:ss} %{extra} %{countdown}'")
        candidate.resolve("placeholder.yml").writeText("aliases: {extra: '%{countdown:bonus}', countdown: Clock}")
        candidate.resolve("countdowns.yml").writeText("countdowns: {round: {duration: 60t}}")
        candidate.resolve("countdown-state.json").writeText("private clock")
        candidate.resolve("playerinfo.sqlite").writeText("private player")
        val response = report(candidate, 0)
        val check = response.getValue("runtimeChecks").jsonArray.single { "Countdown" in it.toString() }.jsonPrimitive.content
        for (detail in listOf("player-list.yml", "header", "bonus", "countdowns.yml", "ad hoc")) assertContains(check, detail)
        assertTrue("private" !in response.toString())
    }

    @Test
    fun `styled aliases are checked in the format of the referencing feature`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("placeholder.yml").writeText(
            """
            aliases:
              badge: '<font:HUD:bad>VIP</font>'
              label: '%{badge} %{name}'
            """.trimIndent(),
        )
        val list = candidate.resolve("player-list.yml")
        list.writeText("textFormat: legacy\nheader: '%{label|upper}'")
        assertEquals(0, dev.tarkan.titlemanager.bukkit.configuration.validateOffline(candidate).exitCode)
        list.writeText("textFormat: minimessage\nheader: '%{label|upper}'")
        val error = dev.tarkan.titlemanager.bukkit.configuration.validateOffline(candidate).errors.single()
        assertContains(error, "placeholder.yml")
        assertContains(error, "aliases.badge")
        assertContains(error, "HUD:bad")
    }

    @Test
    fun `account example defers rank verification and accepts missing Vault but rejects invalid precision`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        val example = Path("../../skills/titlemanager-minecraft-config/examples/account")
        for (file in listOf("placeholder.yml", "player-list.yml")) {
            example.resolve(file).copyTo(candidate.resolve(file))
        }
        fun check(code: Int) = report(candidate, code, "--vault-economy=unavailable")
        assertContains(check(0).getValue("runtimeChecks").toString(), "%{papi:hud_rank}")

        val aliases = candidate.resolve("placeholder.yml")
        aliases.writeText(aliases.readText().replace("round:1", "round:13"))
        val error = check(1).getValue("errors").jsonArray.single().jsonPrimitive.content
        assertContains(error, "placeholder.yml")
        assertContains(error, "aliases.health-label")
        assertContains(error, "0 to 12")
    }

    @Test
    fun `Actionbar handoff example validates as a set and identifies missing dependencies`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        examples.resolve("actionbar").toFile().copyRecursively(candidate.toFile())
        report(candidate, 0, "--actionbar=available")
        val background = candidate.resolve("actionbar.yml")
        val original = background.readText()
        background.writeText(original.replace("reward:", "gift:"))
        val reference = report(candidate, 1).getValue("errors").toString()
        for (detail in listOf("announcements.yml", "actionbar.reference", "reward")) assertContains(reference, detail)

        background.writeText(original)
        candidate.resolve("animations/status.txt").deleteExisting()
        val animation = report(candidate, 1).getValue("errors").toString()
        for (detail in listOf("actionbar.yml", "animations/status.txt")) assertContains(animation, detail)
    }

    @Test
    fun `named Actionbars require delivery support even when the background is disabled`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("welcome-actionbar.yml").writeText("enabled: false\nfirstJoin: {enabled: false}\nworlds: {}")
        candidate.resolve("actionbar.yml").writeText("enabled: false\nmessages: {reward: {text: Hi}}")
        val result = dev.tarkan.titlemanager.bukkit.configuration.validateOffline(candidate, mapOf("actionbar" to "unavailable"))
        val error = result.errors.single()
        assertContains(error, "actionbar.yml")
        assertContains(error, "messages")
        assertContains(error, "capability 'actionbar'")
    }

    @Test
    fun `named Actionbar validation reports the message and invalid setting while disabled`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        for ((entry, setting) in mapOf(
            "text: ' '" to "text",
            "text: Hi, persistent: true, duration: 1s" to "persistent",
            "text: Hi, duration: 0" to "duration",
            "text: Hi, duration: 10t, expiration: drop" to "expiration",
            "text: Hi, persistent: true, expiration: fade" to "expiration",
            "text: Hi, animationMode: loop" to "animationMode",
            "text: Hi, persistent: true, animationMode: stop" to "animationMode",
            "text: '%{balance|format:missing}'" to "formats.missing",
        )) {
            candidate.resolve("actionbar.yml").writeText("enabled: false\nmessages:\n  reward: {$entry}")
            val result = dev.tarkan.titlemanager.bukkit.configuration.validateOffline(candidate)
            assertEquals(1, result.exitCode, entry)
            val error = result.errors.single()
            for (detail in listOf("actionbar.yml", "reward", setting)) assertContains(error, detail)
        }
    }

    @Test
    fun `PlaceholderAPI requests require checking the expansion on the server`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("player-list.yml").writeText("header: '%{papi:vault_eco_balance|compact|default:N/A}'")
        val checks = report(candidate, 0).getValue("runtimeChecks").jsonArray
        val check = checks.single { "PlaceholderAPI" in it.jsonPrimitive.content }.jsonPrimitive.content
        assertContains(check, "player-list.yml")
        assertContains(check, "header")
        assertContains(check, "%{papi:vault_eco_balance}")
    }

    @Test
    fun `PlaceholderAPI requires one request with an identifier and no percent signs`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        for (request in listOf("papi:", "papi:%hud_rank%", "papi:bad name_rank", "papi:rank", "papi:_rank")) {
            candidate.resolve("player-list.yml").writeText("header: '%{$request|default:N/A}'")
            val error = dev.tarkan.titlemanager.bukkit.configuration.validateOffline(candidate).errors.single()
            assertContains(error, "player-list.yml")
            assertContains(error, "header")
            assertContains(error, "papi:identifier_parameters")
        }
    }

    @Test
    fun `unknown named format references identify the display and missing definition even with a fallback`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("player-list.yml").writeText("header: '%{balance|format:currency|default:N/A}'")
        val error = report(candidate, 1).getValue("errors").jsonArray.single().jsonPrimitive.content
        assertContains(error, "player-list.yml")
        assertContains(error, "header")
        assertContains(error, "placeholder.yml")
        assertContains(error, "formats.currency")
        candidate.resolve("placeholder.yml").writeText("formats: {Currency: {pattern: '#,##0.00', prefix: '$'}}")
        report(candidate, 0)
    }

    @Test
    fun `named format definitions report the invalid key or pattern even when unused`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        for ((entry, path) in listOf(
            "'bad name': {pattern: '0'}" to "formats.bad name",
            "a: {pattern: '0'}, A: {pattern: '0'}" to "formats.A",
            "price: {pattern: '0.0.0'}" to "formats.price.pattern",
            "price: {pattern: '0.#0'}" to "formats.price.pattern",
            "price: {pattern: 'money'}" to "formats.price.pattern",
            "price: {pattern: ''}" to "formats.price.pattern",
            "price: {pattern: '0.0000000000000'}" to "formats.price.pattern",
        )) {
            candidate.resolve("placeholder.yml").writeText("formats: {$entry}")
            val result = dev.tarkan.titlemanager.bukkit.configuration.validateOffline(candidate)
            assertEquals(1, result.exitCode, entry)
            val error = result.errors.single()
            assertContains(error, "placeholder.yml")
            assertContains(error, path)
        }
    }

    @Test
    fun `background diagnostics inspect inherited text in enabled worlds only`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("welcome-actionbar.yml").writeText("enabled: false\nfirstJoin: {enabled: false}\nworlds: {}")
        candidate.resolve("actionbar.yml").writeText(
            """
            enabled: false
            textFormat: minimessage
            text: "<red><bold>%{balance}</bold>"
            worlds:
              arena:
                enabled: true
              quiet:
                text: '%{group}'
            """.trimIndent(),
        )
        val result = dev.tarkan.titlemanager.bukkit.configuration.validateOffline(
            candidate,
            mapOf(
                "actionbar" to "unavailable",
                "vault-economy" to "unavailable",
                "vault-groups" to "unavailable",
            ),
        )
        assertEquals(2, result.errors.size)
        assertContains(result.errors.first(), "actionbar.yml")
        assertContains(result.errors.first(), "capability 'actionbar'")
        assertContains(result.errors.last(), "arena")
        assertContains(result.errors.last(), "%{balance}")
        assertContains(result.warnings.joinToString(), "actionbar.yml")
    }

    @Test
    fun `invalid background mode identifies the world and suggests both supported modes`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("actionbar.yml").writeText("worlds:\n  arena:\n    animationMode: pause")
        val error = dev.tarkan.titlemanager.bukkit.configuration.validateOffline(candidate).errors.single()
        for (detail in listOf("actionbar.yml", "arena", "animationMode", "pause", "loop", "hold")) {
            assertContains(error, detail)
        }
    }

    @Test
    fun `invalid background settings identify the file and world before activation`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        for ((yaml, path) in mapOf(
            "updateIntervalMilliseconds: 0" to "updateIntervalMilliseconds",
            "worlds:\n  arena:\n    updateIntervalMilliseconds: -1" to "worlds.arena.updateIntervalMilliseconds",
            "enabled: true\ntext: ' '" to "text",
            "worlds:\n  arena:\n    enabled: true\n    text: ''" to "worlds.arena.text",
        )) {
            candidate.resolve("actionbar.yml").writeText(yaml)
            val error = dev.tarkan.titlemanager.bukkit.configuration.validateOffline(candidate).errors.single()
            assertContains(error, "actionbar.yml")
            assertContains(error, path)
        }
    }

    @Test
    fun `transformation validation identifies the exact animation frame even before it is used`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("animations").createDirectory().resolve("news.txt").writeText("[2]Hello\n[2]%{name|round:13}")
        val error = report(candidate, 1).getValue("errors").jsonArray.single().jsonPrimitive.content
        assertContains(error, "animations/news.txt")
        assertContains(error, "frame 2")
        assertContains(error, "0 to 12")
    }

    @Test
    fun `transformation validation identifies the setting and bad step before rendering`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        val title = candidate.resolve("welcome-title.yml")
        for ((pipeline, reason) in listOf(
            "tps:5|roun:2" to "roun",
            "ping|round:-1" to "0 to 12",
            "name|round:13" to "0 to 12",
            "ping|divide:0.00|default:N/A" to "nonzero",
            "ping|clamp:10:-5" to "minimum",
            "ping|clamp:1" to "2 arguments",
            "ping|multiply:8+4" to "decimal",
            "ping|add:1e9" to "decimal",
            "ping|fixed:13" to "0 to 12",
            "ping|fixed:-1" to "0 to 12",
            "ping|pad:-1" to "width",
            "ping|pad:2147483647" to "width",
            "ping|format:" to "format name",
            "ping|format:coin purse" to "format name",
            "name|number:1" to "0 arguments",
            "name|round" to "1 argument",
            "name|truncate:-1" to "nonnegative character count",
            "name|truncate:1.5" to "nonnegative character count",
            "name|trim:1" to "0 arguments",
            "name|replace::x" to "nonempty search text",
            "name||number" to "empty",
            "unregistered|number" to "unregistered",
        )) {
            title.writeText("firstJoin:\n  title: '%{$pipeline}'")
            val result = dev.tarkan.titlemanager.bukkit.configuration.validateOffline(candidate)
            assertEquals(1, result.exitCode, pipeline)
            val error = result.errors.single()
            assertContains(error, "welcome-title.yml")
            assertContains(error, "firstJoin title")
            assertContains(error, reason)
        }
        title.writeText("firstJoin:\n  title: '%{tps:5|round:12} %{countdown:restart:HH:mm:ss}'")
        report(candidate, 0)
    }

    @Test
    fun `conversion identifies an oversized disabled world without changing any files`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("scoreboard.yml").writeText(
            "rows: [Keep]\nworlds:\n  dungeon:\n    enabled: false\n    content: |-\n" +
                "      repeat\n".repeat(16),
        )
        val errors = report(candidate, 1, "--sidebar-rows=apply").getValue("errors").toString()
        assertContains(errors, "scoreboard.yml")
        assertContains(errors, "dungeon")
        assertContains(errors, "16")
        assertContains(errors, "15")
    }

    @Test
    fun `offline previews retain chosen clocks and reject conflicting spellings without rewriting`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        val title = candidate.resolve("welcome-title.yml")
        val bar = candidate.resolve("welcome-actionbar.yml")
        val board = candidate.resolve("sidebar.yml")
        title.writeText("delay: 20\nfirstJoin: {delay: 1s, delayMilliseconds: 1000}")
        val error = report(candidate, 1).getValue("errors").toString()
        assertContains(error, "firstJoin.delay")
        assertContains(error, "delayMilliseconds")
        title.writeText("delay: 20\nworlds: {}")
        bar.writeText("delay: 3t\nworlds: {}")
        board.writeText("content: Lobby\nworlds: {shop: {content: Shop, updateInterval: 5t}}")
        val before = contents(candidate)
        val welcome = report(candidate, 0, "--welcome=preview").getValue("welcomeConversion").jsonObject
        assertContains(welcome.getValue("proposed").jsonPrimitive.content, "delay: 20t")
        assertContains(welcome.getValue("proposed").jsonPrimitive.content, "delay: 3t")
        val sidebar = report(candidate, 0, "--sidebar-rows=preview").getValue("sidebarConversion").jsonObject
        assertContains(sidebar.getValue("proposed").jsonPrimitive.content, "updateInterval: 5t")
        assertEquals(before, contents(candidate))
    }

    @Test
    fun `Welcome preview preserves declared units and apply only creates the proposed greeting once`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        val title = candidate.resolve("welcome-title.yml")
        val bar = candidate.resolve("welcome-actionbar.yml")
        val target = candidate.resolve("welcome.yml")
        val before = "title: ''\nsubtitle: '&aHi'\ndelayMilliseconds: 175\nfadeIn: 4\nstay: 55\nfadeOut: 0\nworlds: {}"
        title.writeText(before)
        bar.writeText("title: Ready\ndelayMilliseconds: 700\nduration: 12t\nfirstJoin: {duration: 1.5s}\nworlds: {}")
        val result = report(candidate, 0, "--welcome=preview")
        val proposed = result.getValue("welcomeConversion").jsonObject.getValue("proposed").jsonPrimitive.content
        for (field in listOf("title: \"\"", "&aHi", "175ms", "4t", "55t", "0t", "Ready", "700ms", "12t", "firstJoin", "duration: 1.5s")) {
            assertContains(proposed, field)
        }
        assertTrue("nether-world" !in proposed)
        assertContains(result.getValue("warnings").toString(), "delay")
        assertTrue(target.notExists())
        report(candidate, 2, "--announcements=apply", "--welcome=apply")
        report(candidate, 1, "--titles=unavailable", "--welcome=apply")
        assertTrue(target.notExists())
        assertContains(invokeCli(candidate, 0, "--welcome=apply"), "Applied welcome.yml")
        assertEquals(proposed, target.readText())
        assertEquals(before, title.readText())
        assertEquals(3, candidate.listDirectoryEntries().size)
        val repeated = report(candidate, 0, "--welcome=apply")
        assertTrue("welcomeConversion" !in repeated)
        for (file in listOf(title, bar)) assertContains(repeated.getValue("warnings").toString(), file.name)
        assertEquals(proposed, target.readText())
    }

    @Test
    fun `Announcement conversion rejects name collisions and competing requests without writing`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("announcer.yml").writeText(
            """
            announcements: {news: {titles: [Legacy]}}
            schedules: {news: {interval: 1m, messages: [{title: Existing}]}}
            """.trimIndent(),
        )
        val result = report(candidate, 1, "--announcements=apply")
        assertContains(result.getValue("errors").toString(), "schedules.news already exists")
        report(candidate, 2, "--announcements=apply", "--sidebar-rows=apply")
    }

    @Test
    fun `Announcement conversion keeps unrelated flow settings and document comments`() {
        val legacy = "announcements: {hello: {titles: [Hi]}}"
        val manual = """messages:  {info: {chat: [Tip]}}, extensions: {"shop:theme": {color:   orange}}"""
        val schedule = "schedules: {news: {interval: 1h, messages: [info]}}"
        for ((index, source) in listOf(
            "{$legacy, $manual} # hi",
            "{$schedule, $manual, $legacy} # hi",
            "{messages: {info: {title: '🙂'}}, $legacy, $schedule} # hi",
            "---\nannouncements:\n  hello:\n    titles: [Hi]\n... # end\n",
            "  $legacy\n  messages:  {info: {chat: [Tip]}} # hi",
        ).withIndex()) {
            val candidate = workspace.resolve("candidate-$index").createDirectory()
            val file = candidate.resolve("announcements.yml")
            file.writeText(source)
            invokeCli(candidate, 0, "--announcements=apply")
            val converted = file.readText()
            assertContains(converted, if ("# hi" in source) "# hi" else "... # end")
            if (manual in source) assertContains(converted, manual)
            if (source.startsWith("  ")) assertContains(converted, "  messages:  {info: {chat: [Tip]}}")
            assertContains(converted, "interval: 60s")
            assertEquals(source, candidate.resolve("announcements.yml.backup").readText())
        }
    }

    @Test
    fun `Announcement preview preserves declared units and apply replaces only the selected legacy lists once`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        val file = candidate.resolve("announcer.yml")
        file.writeText(
            """
            enabled: true
            textFormat: legacy
            announcements:
              event:
                interval: 60
                timings: {fadeIn: 20, stay: 75, fadeOut: 0}
                titles: ["&aHello<nl>World"]
                actionbar: [Welcome]
            # Leave manual settings as written
            messages:  {info: {chat: [Tip]}} # comment
            schedules: {tips: {interval: 1h, messages: [info]}}
            extensions:
              shop:theme:
                color:   orange
            """.trimIndent(),
        )
        val before = file.readText()
        val backup = candidate.resolve("announcer.yml.backup")
        val result = report(candidate, 0, "--announcements=preview")
        assertTrue(backup.notExists())
        val proposed = result.getValue("announcementConversion").jsonObject.getValue("proposed").jsonPrimitive.content
        for (field in listOf("interval: 60s", "fadeIn: 20t", "stay: 75t", "fadeOut: 0t", "&aHello", "World", "Welcome")) {
            assertContains(proposed, field)
        }
        assertTrue("announcements:" !in proposed)
        val warning = result.getValue("warnings").toString()
        for (term in listOf("20 TPS", "10 TPS", "120 seconds", "60 seconds")) assertContains(warning, term)
        assertContains(invokeCli(candidate, 0, "--announcements=apply"), "Applied announcer.yml")
        assertEquals(proposed, file.readText())
        assertEquals(before, backup.readText())
        assertContains(proposed, "# Leave manual settings as written\nmessages:  {info: {chat: [Tip]}} # comment")
        assertContains(proposed, "color:   orange")
        assertContains(validate(candidate, 0, "--announcements=apply"), "No legacy Announcement")
        report(candidate, 0)
    }

    @Test
    fun `applying the preview changes only the Sidebar once and reports each effective world`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        val file = candidate.resolve("scoreboard.yml")
        val original = "# Keep heading\nschemaVersion: 1\nconfigVersion: 7\ntitle: Old\n# Keep layout\ncontent: |- # Keep lines\n  Bottom\n  Top\n"
        file.writeText(original)
        candidate.resolve("advanced.yml").writeText("textFormat: legacy")
        candidate.resolve("scoreboard.yml.backup").writeText("Older design")
        val preview = report(candidate, 0, "--sidebar-rows=preview").getValue("sidebarConversion").jsonObject
        val expected = preview.getValue("proposed").jsonPrimitive.content
        val before = contents(candidate)!!
        val result = invokeCli(candidate, 0, "--sidebar-rows=apply")
        assertContains(result, "Applied")
        assertContains(result, "world_nether")
        assertContains(result, "10 rows")
        assertContains(result, "2 rows")
        assertContains(expected, "schemaVersion: 1")
        assertContains(expected, "configVersion: 7")
        assertContains(expected, "# Keep heading")
        assertContains(expected, "# Keep layout")
        assertContains(expected, "# Keep lines")
        val applied = before + mapOf(Path("scoreboard.yml") to expected, Path("scoreboard.yml.backup-1") to original)
        assertEquals(applied, contents(candidate))
        val modified = file.getLastModifiedTime()
        assertContains(validate(candidate, 0, "--sidebar-rows=apply"), "No multiline")
        assertEquals(applied, contents(candidate))
        assertEquals(modified, file.getLastModifiedTime())
    }

    @Test
    fun `Sidebar preview displays the proposed file without editing the installation`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("scoreboard.yml").writeText(
            """
            title: "&6Server"
            content: |-
              &a%{name}

              Same
              Same
              ${'$'}{cycle:sunset}Top
            worlds: {}
            """.trimIndent(),
        )
        val result = report(candidate, 0, "--sidebar-rows=preview")
        val preview = result.getValue("sidebarConversion").jsonObject
        val yaml = preview.getValue("proposed").jsonPrimitive.content
        val proposed = workspace.resolve("preview").createDirectory()
        proposed.resolve("scoreboard.yml").writeText(yaml)
        val sidebar = ConfigurationManager({ javaClass.classLoader.getResourceAsStream(it) }, proposed).scoreboardConfiguration
        assertEquals("&6Server", sidebar.title)
        assertEquals(listOf("\${cycle:sunset}Top", "Same", "Same", "", "&a%{name}"), sidebar.rows?.map { it.text })
        assertTrue(sidebar.showScores)
        assertTrue(sidebar.worlds.isEmpty())
        assertContains(validate(candidate, 0, "--sidebar-rows=preview"), yaml)
    }

    @Test
    fun `a delay can be immediate but lifetimes and repeat intervals have a positive minimum`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        val welcome = candidate.resolve("welcome-actionbar.yml")
        welcome.writeText("delayMilliseconds: 0\nfirstJoin:\n  duration: 0ms")
        val error = report(candidate, 1).getValue("errors").toString()
        assertContains(error, "firstJoin.duration")
        assertContains(error, "positive")
        welcome.writeText("delayMilliseconds: 0\nfirstJoin:\n  duration: 1s")
        val announcer = candidate.resolve("announcer.yml")
        announcer.writeText("announcements:\n  hint:\n    interval: 0")
        assertContains(report(candidate, 1).getValue("errors").toString(), "greater than zero")
        announcer.writeText("announcements:\n  hint:\n    interval: 1")
        report(candidate, 0)
    }

    @TempDir
    lateinit var workspace: Path

    private val examples = Path("../../skills/titlemanager-minecraft-config/examples")

    @Test
    fun `malformed MiniMessage arguments identify the offending file and field`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("advanced.yml").writeText("textFormat: minimessage")
        val welcome = candidate.resolve("welcome-title.yml")
        for (invalid in listOf(
            "<color:missing>Hi</color>",
            "<font:HUD:bad>Hi</font>",
            "<gradient:red:nope>X</gradient>",
            "<font:hud:bad:key>Hi</font>",
            "<font::label>Hi</font>",
            "<font:hud:>Hi</font>",
        )) {
            welcome.writeText("firstJoin:\n  title: '$invalid'")
            val result = dev.tarkan.titlemanager.bukkit.configuration.validateOffline(candidate)
            assertEquals(1, result.exitCode)
            val error = result.errors.single()
            assertContains(error, "welcome-title.yml")
            assertContains(error, "firstJoin title")
            assertContains(error, invalid)
        }
    }

    @Test
    fun `MiniMessage warnings locate interrupted spans without flagging shorthand or reset`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("player-list.yml").writeText(
            """
            textFormat: mixed
            header: '<green>Players'
            footer: '<red>Alert<reset> normal'
            worlds:
              arena:
                header: |-
                  &bRound
                  <gold><bold>Starts</gold>
                footer: '${'$'}{round}'
            """.trimIndent(),
        )
        candidate.resolve("animations").createDirectory().resolve("round.txt")
            .writeText("[0;20;0]<aqua>One\n[0;20;0]<red><italic>Two</red>")
        val result = dev.tarkan.titlemanager.bukkit.configuration.validateOffline(candidate)
        assertEquals(0, result.exitCode, result.errors.toString())
        assertEquals(2, result.warnings.size, result.warnings.toString())
        val header = result.warnings.single { "player-list.yml" in it }
        assertContains(header, "arena")
        assertContains(header, "header")
        assertContains(header, "bold")
        assertContains(header, "line 2")
        val frame = result.warnings.single { "animations/round.txt" in it }
        assertContains(frame, "frame 2")
        assertContains(frame, "italic")
    }

    @Test
    fun `only fresh installations enable MiniMessage automatically`() {
        fun install(name: String, existing: String? = null): String {
            val folder = workspace.resolve(name).createDirectory()
            if (existing != null) folder.resolve("welcome-title.yml").writeText(existing)
            ConfigurationManager({ javaClass.classLoader.getResourceAsStream(it) }, folder)
            return folder.resolve(if (existing == null) "config.yml" else "advanced.yml").readText()
        }
        assertContains(install("fresh"), "textFormat: minimessage")
        assertContains(install("partial", "title: '&eWelcome'"), "textFormat: legacy")
    }

    @Test
    fun `offline duration checks preserve numeric YAML clocks and accept timed Welcome Actionbars`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        val file = candidate.resolve("welcome-actionbar.yml")
        examples.resolve("durations/welcome-actionbar.yml").copyTo(file)
        val warnings = report(candidate, 0).getValue("warnings").toString()
        assertTrue("welcome-actionbar.yml" !in warnings, warnings)

        file.writeText(
            file.readText().replaceFirst("duration: 20t", "duration: 20")
                .replaceFirst("duration: 1s", "duration: \"20\""),
        )
        report(candidate, 0)
        val config = ConfigurationManager({ javaClass.classLoader.getResourceAsStream(it) }, candidate).welcomeActionbarConfiguration
        assertEquals(20L, config.delayMilliseconds)
        assertEquals(TitleManagerDuration.ticks(20), config.duration)
        assertEquals(config.duration, config.firstJoin.duration)
        assertEquals(config.duration, config.worlds.getValue("lobby").duration)
        assertEquals(TitleManagerDuration.minutes(90), config.worlds.getValue("nether").duration)
    }

    @Test
    fun `a bad Welcome Actionbar duration identifies the specific setting and suggests a correction`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        val welcome = candidate.resolve("welcome-actionbar.yml")
        for ((input, correction) in mapOf("1s10t" to "ticks or elapsed", "1month" to "w, d, h, m, s or ms")) {
            welcome.writeText("worlds:\n  lobby:\n    duration: $input")
            val error = report(candidate, 1).getValue("errors").jsonArray.single().jsonPrimitive.content
            assertContains(error, "welcome-actionbar.yml")
            assertContains(error, "worlds.lobby.duration")
            assertContains(error, input)
            assertContains(error, correction)
        }
    }

    @Test
    fun `unreadable scripts subtree reports an invocation error in JSON`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        val child = candidate.resolve("scripts/blocked").createDirectories()
        org.junit.jupiter.api.Assumptions.assumeTrue(child.fileSystem.supportedFileAttributeViews().contains("posix"))
        val permissions = child.getPosixFilePermissions()
        try {
            child.setPosixFilePermissions(emptySet())
            org.junit.jupiter.api.Assumptions.assumeFalse(Files.isReadable(child))
            val output = Json.parseToJsonElement(invokeCli(candidate, 2, "--json")).jsonObject
            assertEquals("2", output.getValue("exitCode").jsonPrimitive.content)
            assertContains(output.getValue("errors").toString(), "blocked")
        } finally {
            child.setPosixFilePermissions(permissions)
        }
    }

    @Test
    fun `only reachable animation frames require providers`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        val animations = candidate.resolve("animations").createDirectory()
        animations.resolve("banner.txt").writeText("[0;60;0]\${cash}")
        animations.resolve("cash.txt").writeText("[0;60;0]%{balance}")
        animations.resolve("unused.txt").writeText("[0;60;0]%{group}")
        val header = candidate.resolve("player-list.yml")
        header.writeText("header: '\${banner}'")
        val missing = arrayOf("--vault-economy=unavailable", "--vault-groups=unavailable")
        val error = report(candidate, 1, *missing).getValue("errors").jsonArray.single().jsonPrimitive.content
        assertContains(error, "animations/cash.txt")
        assertContains(error, "Vault economy")
        assertContains(report(candidate, 0).getValue("runtimeChecks").toString(), "animations/cash.txt")
        header.writeText("enabled: false\nheader: '\${banner}'")
        report(candidate, 0, *missing)
    }

    @Test
    fun `the complete player status example validates offline with one alias warning`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        val example = Path("../../skills/titlemanager-minecraft-config/examples/player-status")
        for (file in listOf("placeholder.yml", "player-list.yml")) {
            example.resolve(file).copyTo(candidate.resolve(file))
        }
        val warning = report(candidate, 0).getValue("warnings").jsonArray.single().jsonPrimitive.content
        assertContains(warning, "Health")
        assertContains(warning, "%{builtin:health}")
    }

    @Test
    fun `location placeholders validate offline and a biome alias keeps explicit access`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("placeholder.yml").writeText("aliases: {Biome: forest}")
        candidate.resolve("player-list.yml").writeText(
            """
            header: '%{builtin:x:1} %{builtin:y|fixed:2} %{builtin:z} %{builtin:coordinates}'
            footer: '%{builtin:yaw:2} %{builtin:pitch} %{builtin:direction:lower} %{biome} %{builtin:biome:title} %{builtin:dimension:upper}'
            """.trimIndent(),
        )
        val warning = report(candidate, 0).getValue("warnings").jsonArray.single().jsonPrimitive.content
        assertContains(warning, "Biome")
        assertContains(warning, "%{builtin:biome}")
    }

    @Test
    fun `identity names validate offline and a game mode alias retains explicit access`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("placeholder.yml").writeText("aliases: {GameMode: Adventure}")
        val header = candidate.resolve("player-list.yml")
        header.writeText(
            """
            header: '%{gamemode} %{builtin:gamemode:upper} %{builtin:uuid} %{builtin:locale:lower}'
            footer: '%{builtin:is-flying} %{builtin:is-sneaking} %{builtin:is-sprinting} %{builtin:is-swimming|default:Unknown} %{builtin:is-op}'
            """.trimIndent(),
        )
        val warning = report(candidate, 0).getValue("warnings").jsonArray.single().jsonPrimitive.content
        assertContains(warning, "GameMode")
        assertContains(warning, "%{builtin:gamemode}")
        header.writeText("header: '%{builtin:gamemode:2}'")
        val error = report(candidate, 1).getValue("errors").jsonArray.single().jsonPrimitive.content
        assertContains(error, "player-list.yml")
        assertContains(error, "expects upper, lower or title")
    }

    @Test
    fun `survival names validate offline and an air alias reports explicit access`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("placeholder.yml").writeText("aliases: {Air: Breeze}")
        candidate.resolve("player-list.yml").writeText(
            """
            header: '%{food} %{food-percentage}% %{saturation} %{exhaustion:3}'
            footer: '%{air} %{builtin:air}/%{max-air} %{air-percentage|percent} %{air-seconds}s'
            """.trimIndent(),
        )
        val warning = report(candidate, 0).getValue("warnings").jsonArray.single().jsonPrimitive.content
        assertContains(warning, "Air")
        assertContains(warning, "%{builtin:air}")
    }

    @Test
    fun `XP names validate offline and a level alias keeps its meaning`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("placeholder.yml").writeText("aliases: {Level: Veteran}")
        candidate.resolve("player-list.yml").writeText(
            """
            header: '%{level} %{builtin:level} %{xp}/%{xp-required}'
            footer: '%{builtin:xp-remaining} left %{xp-percentage:1}% %{total-xp|number}'
            """.trimIndent(),
        )
        val warning = report(candidate, 0).getValue("warnings").jsonArray.single().jsonPrimitive.content
        assertContains(warning, "Level")
        assertContains(warning, "%{builtin:level}")
    }

    @Test
    fun `computed aliases check required providers only for enabled references without defaults`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("placeholder.yml").writeText(
            """
            aliases:
              badge: '%{rank} %{coins}'
              rank: '%{papi:hud_rank|title}'
              coins: '%{balance|round:2}'
            """.trimIndent(),
        )
        fun validate(code: Int) = report(candidate, code, "--vault-economy=unavailable")
        validate(0)
        candidate.resolve("player-list.yml").writeText("header: '%{badge}'")
        val invalid = validate(1)
        val error = invalid.getValue("errors").jsonArray.single().jsonPrimitive.content
        assertContains(error, "player-list.yml")
        assertContains(error, "balance")
        val checks = invalid.getValue("runtimeChecks").jsonArray
        assertTrue(checks.any { "%{papi:hud_rank}" in it.toString() })
        candidate.resolve("player-list.yml").writeText("header: '%{coins|default:Unknown}'")
        validate(0)
    }

    @Test
    fun `computed alias errors point to the definition even when unused`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        for ((value, problem) in listOf(
            "%{unknown-value}" to "unknown-value",
            "%{health|fixed:13}" to "0 to 12",
            "%{health|made-up}" to "made-up",
            "%{health" to "}",
        )) {
            candidate.resolve("placeholder.yml").writeText("aliases: {stat: '$value'}")
            val error = report(candidate, 1).getValue("errors").jsonArray.single().jsonPrimitive.content
            assertContains(error, "placeholder.yml")
            assertContains(error, "aliases.stat")
            assertContains(error, problem)
        }
    }

    @Test
    fun `computed alias cycles identify the defining key and complete reference chain`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        for ((aliases, chain) in listOf(
            "A: '%{a|upper}'" to "A -> A",
            "A: 'Hi %{B}', B: '%{Last|default:Guest}', Last: '%{a}'" to "A -> B -> Last -> A",
        )) {
            candidate.resolve("placeholder.yml").writeText("aliases: {$aliases}")
            val error = report(candidate, 1).getValue("errors").jsonArray.single().jsonPrimitive.content
            assertContains(error, "placeholder.yml")
            assertContains(error, "aliases.A")
            assertContains(error, chain)
        }
    }

    @Test
    fun `a player placeholder collision warns once and suggests explicit access`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("placeholder.yml").writeText("aliases: {HeAlTh: Vitality, unit: points}")
        candidate.resolve("player-list.yml").writeText(
            """
            header: '%{health} %{builtin:HEALTH} %{unit}'
            footer: '%{builtin:max-health} %{health-percentage:1}% %{hearts} %{builtin:max-hearts} %{builtin:absorption|round:1}'
            """.trimIndent(),
        )
        val warning = report(candidate, 0).getValue("warnings").jsonArray.single().jsonPrimitive.content
        assertContains(warning, "placeholder.yml")
        assertContains(warning, "HeAlTh")
        assertContains(warning, "%{builtin:health}")
    }

    @Test
    fun `unknown built-in names identify the affected display even when an alias exists`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("placeholder.yml").writeText("aliases: {heath: Vitality}")
        candidate.resolve("player-list.yml").writeText("header: '%{builtin:heath}'")
        val error = report(candidate, 1).getValue("errors").jsonArray.single().jsonPrimitive.content
        assertContains(error, "player-list.yml")
        assertContains(error, "header")
        assertContains(error, "%{builtin:heath}")
    }

    @Test
    fun `aliases cannot register unknown built-in names`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("placeholder.yml").writeText("aliases: {'BuIlTiN:heath': Vitality}")
        val error = report(candidate, 1).getValue("errors").jsonArray.single().jsonPrimitive.content
        assertContains(error, "placeholder.yml")
        assertContains(error, "BuIlTiN:heath")
    }

    @Test
    fun `aliases cannot shadow registered placeholder names regardless of case`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("placeholder.yml").writeText("aliases: {NaMe: Hero}")
        val error = report(candidate, 1).getValue("errors").jsonArray.single().jsonPrimitive.content
        assertContains(error, "placeholder.yml")
        assertContains(error, "NaMe")
    }

    @Test
    fun `the plugin bundles i18n4k and only the shared YAML engine`() {
        JarFile(System.getProperty("validator.jar")).use { jar ->
            val shaded = "dev/tarkan/titlemanager/shaded"
            assertTrue(jar.getJarEntry("$shaded/it/krzeminski/snakeyaml/engine/kmp/api/Load.class") != null)
            assertTrue(jar.getJarEntry("$shaded/de/comahe/i18n4k/messages/MessageBundle.class") != null)
            val obsolete = listOf("org/snakeyaml/", "org/yaml/snakeyaml/", "com/charleskorn/kaml/")
            val entries = jar.entries().asSequence().map { it.name }
            val unexpected = entries.firstOrNull { name ->
                name.endsWith(".class") && obsolete.any(name::contains)
            }
            assertEquals(null, unexpected)
        }
    }

    @Test
    fun `the matching validator can be identified before execution`() {
        val version = System.getProperty("titleManagerVersion")
        JarFile(System.getProperty("validator.jar")).use { jar ->
            val plugin = jar.getInputStream(jar.getJarEntry("plugin.yml")).bufferedReader().use { it.readLines() }
            assertContains(plugin, "name: TitleManager")
            assertTrue(plugin.none { "CombatLogX" in it })
            assertEquals(null, jar.getJarEntry("DefaultConfigs/integrations.yml"))
            for (folder in listOf("DefaultConfigs", "LegacyConfigs")) {
                val settings = jar.getInputStream(jar.getJarEntry("$folder/advanced.yml")).bufferedReader().use { it.readText() }
                assertTrue("databaseConnectionString" !in settings)
            }
            assertContains(plugin, "version: $version")
            assertEquals("dev.tarkan.titlemanager.bukkit.configuration.ValidatorCliKt", jar.manifest.mainAttributes.getValue("Main-Class"))
        }
    }

    @Test
    fun `curated designs pass the packaged offline checks`() {
        val designs = examples.resolve("designs").listDirectoryEntries().filter { it.isDirectory() }
        assertTrue(designs.isNotEmpty())
        for (design in designs) {
            val candidate = workspace.resolve(design.name)
            design.toFile().copyRecursively(candidate.toFile())
            val result = report(candidate, 0)
            assertTrue(result.getValue("errors").jsonArray.isEmpty(), design.name)
        }
    }

    @Test
    fun `a generated Ravenhold edit is rechecked in context after replacing a missing economy`() {
        val candidate = workspace.resolve("candidate")
        examples.resolve("designs/classic").toFile().copyRecursively(candidate.toFile())
        examples.resolve("welcome-title.yml").copyTo(candidate.resolve("welcome-title.yml"), overwrite = true)
        examples.resolve("ravenhold/player-list.yml").copyTo(candidate.resolve("player-list.yml"), overwrite = true)
        val sidebar = candidate.resolve("sidebar.yml")
        examples.resolve("ravenhold-vault/sidebar.yml").copyTo(sidebar, overwrite = true)

        assertContains(report(candidate, 1).getValue("errors").toString(), "animations/ravenhold.txt")
        examples.resolve("ravenhold/animations").toFile().copyRecursively(candidate.resolve("animations").toFile())
        val unknown = report(candidate, 0)
        assertContains(unknown.getValue("runtimeChecks").toString(), "Vault economy")
        val evidence = arrayOf("--server-version=1.15.2", "--vault-economy=unavailable")
        val rejected = report(candidate, 1, *evidence)
        assertContains(rejected.getValue("errors").toString(), "%{balance}")

        examples.resolve("ravenhold/sidebar.yml").copyTo(sidebar, overwrite = true)
        val corrected = report(candidate, 0, *evidence)
        assertEquals(rejected.getValue("assumptions"), corrected.getValue("assumptions"))
        assertTrue(corrected.getValue("errors").jsonArray.isEmpty())
        assertContains(corrected.getValue("warnings").toString(), "RGB")
        assertContains(corrected.getValue("runtimeChecks").toString(), "player-list")
    }

    @Test
    fun `reviewing the busy Sidebar leaves it untouched and the requested calmer version preserves its rows`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        val file = candidate.resolve("scoreboard.yml")
        examples.resolve("busy-sidebar/sidebar.yml").copyTo(file)
        validate(candidate, 0)

        val before = ConfigurationManager({ javaClass.classLoader.getResourceAsStream(it) }, candidate).scoreboardConfiguration
        assertEquals("&8\${text_write:Ravenhold}", before.title)
        assertEquals(50L, before.updateIntervalMilliseconds)
        examples.resolve("ravenhold/sidebar.yml").copyTo(file, overwrite = true)
        val after = ConfigurationManager({ javaClass.classLoader.getResourceAsStream(it) }, candidate).scoreboardConfiguration
        assertEquals("&6Ravenhold", after.title)
        assertEquals(1000L, after.updateIntervalMilliseconds)
        assertEquals(before.content, after.content)
        assertEquals(before.worlds, after.worlds)
        assertEquals(before.enabled, after.enabled)
    }

    @Test
    fun `bundled defaults load offline without populating the candidate`() {
        val candidate = workspace.resolve("new installation").createDirectory()
        ConfigurationManager({ javaClass.classLoader.getResourceAsStream(it) }, workspace.resolve("plugin"))

        val output = validate(candidate, 0)
        assertContains(output, "Offline checks passed")
        assertContains(output, "Vault")
    }

    @Test
    fun `a truncated welcome edit fails in the plugin and offline before delivery`() {
        val candidate = workspace.resolve("candidate")
        examples.resolve("designs/classic").toFile().copyRecursively(candidate.toFile())
        val edited = examples.resolve("returning-title/welcome-title.yml").readText()
        val welcome = candidate.resolve("welcome-title.yml")
        welcome.writeText(edited.substringBefore("Welcome home"))
        val failure = assertFailsWith<ConfigurationLoadException> {
            ConfigurationManager({ javaClass.classLoader.getResourceAsStream(it) }, candidate)
        }
        assertEquals("welcome-title.yml", failure.fileName)
        assertContains(report(candidate, 1).getValue("errors").toString(), "welcome-title.yml")

        welcome.writeText(edited)
        assertTrue(report(candidate, 0).getValue("errors").jsonArray.isEmpty())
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
    fun `retired settings warn privately and both old hook filenames still conflict`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("advanced.yml").writeText("databaseConnectionString: secret")
        val hooks = listOf("hooks.yml", "integrations.yml")
        for (file in hooks) {
            candidate.resolve(file).writeText("combatLogX: true")
            val warnings = report(candidate, 0).getValue("warnings").toString()
            for (detail in listOf("advanced.yml", "databaseConnectionString", file, "combatLogX")) assertContains(warnings, detail)
            assertTrue("secret" !in warnings)
            candidate.resolve(file).deleteExisting()
        }

        hooks.forEach { candidate.resolve(it).writeText("combatLogX: false") }
        val error = validate(candidate, 1)
        hooks.forEach { assertContains(error, it) }
    }

    @Test
    fun `migration reports only changed and unsupported 2x command responses by path`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        val source = checkNotNull(javaClass.getResource("/config-2.3.6.yml")).readText()
            .replace("&aTitleManager reloaded", "Genindlæst")
            .replace("messages:\n", "messages:\n  custom: other\n")
        candidate.resolve("config.yml").writeText(source)

        val warnings = report(candidate, 0).getValue("warnings").toString()
        assertContains(warnings, "messages.command-reload.reloaded")
        assertContains(warnings, "messages.custom")
        assertTrue("messages.no-permission" !in warnings && "messages.command-reload.description" !in warnings)
        assertTrue("Genindlæst" !in warnings)

        val config = ConfigurationManager({ javaClass.classLoader.getResourceAsStream(it) }, candidate)
        assertTrue(config.warnings.any { "messages.command-reload.reloaded" in it })
        assertEquals(source, candidate.resolve("config.yml.legacy-backup").readText())
        assertTrue("messages" !in candidate.resolve("config.yml").readText())
    }

    @Test
    fun `unused legacy scripts warn during migration and offline validation`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("config.yml").writeText("config-version: 2")
        candidate.resolve("scripts/legacy").createDirectories().resolve("example.js").writeText("untrusted")
        val plugin = workspace.resolve("plugin")
        candidate.toFile().copyRecursively(plugin.toFile())
        val config = ConfigurationManager({ javaClass.classLoader.getResourceAsStream(it) }, plugin)
        val warning = config.warnings.single { "scripts/" in it }
        assertContains(warning, "ignored")
        assertEquals("untrusted", plugin.resolve("scripts/legacy/example.js").readText())
        assertTrue(plugin.resolve("config.yml.legacy-backup").exists())

        assertContains(validate(candidate, 0), warning)
    }

    @Test
    fun `inline animations in migrated player list headers are compiled without touching config yml`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("config.yml").writeText("player-list:\n  header: '\${cycle:absent}'")

        val output = validate(candidate, 1)
        assertContains(output, "player-list header")
        assertContains(output, "No gradient with name 'absent' found")
    }

    @Test
    fun `YAML errors identify invalid fields syntax and duplicate keys without writing to the installation`() {
        fun rejects(file: String, source: String, expected: String) {
            val candidate = Files.createTempDirectory(workspace, "candidate")
            candidate.resolve(file).writeText(source)
            val error = report(candidate, 1).getValue("errors").jsonArray.single().jsonPrimitive.content
            assertContains(error, file)
            assertContains(error, expected)
        }

        rejects("scoreboard.yml", "title: Hi\nunknown: true", "Unknown setting 'unknown'")
        rejects("config.yml", "scoreboard: [bad\n", "line 1, column 13")
        rejects("config.yml", "scoreboard: true\nscoreboard: false\n", "duplicate key scoreboard")
    }

    @Test
    fun `JSON reports the same configuration failure as readable output`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("welcome-title.yml").writeText("delayMilliseconds: -1")
        val output = validate(candidate, 1)
        val report = report(candidate, 1)
        val error = report.getValue("errors").jsonArray.single().jsonPrimitive.content
        assertContains(error, "welcome-title.yml")
        assertContains(output, error)
        assertTrue(report.getValue("warnings").jsonArray.isEmpty())
    }

    @Test
    fun `capability diagnostics match plugin decisions and preserve unknowns`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        val plugin = ConfigurationManager({ javaClass.classLoader.getResourceAsStream(it) }, workspace.resolve("plugin"))
        val capabilities = RuntimeCapabilities(
            "test",
            "main",
            listOf(
                DiagnosticsStatus("titles", "available", "supplied"),
                DiagnosticsStatus("actionbar", "available", "supplied"),
                DiagnosticsStatus("sidebar", "available", "supplied"),
                DiagnosticsStatus("player-list", "unavailable", "supplied"),
            ),
        )
        val failure = assertFailsWith<ConfigurationException> {
            RuntimeConfigurationValidator().validate(plugin, capabilities)
        }
        val options = arrayOf("--titles=available", "--player-list=unavailable")
        val report = report(candidate, 1, *options)
        val error = report.getValue("errors").jsonArray.single().jsonPrimitive.content
        assertContains(error, "player-list")
        assertContains(failure.message!!, error)
        val outstanding = report.getValue("runtimeChecks").jsonArray.toString()
        assertContains(outstanding, "sidebar")
        assertTrue("titles" !in outstanding && "player-list" !in outstanding)
        assertContains(validate(candidate, 1, *options), error)
        validate(candidate, 0, "--player-list=available")
    }

    @Test
    fun `partial Vault evidence suggests a default and leaves expansion results unchecked`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        val list = candidate.resolve("player-list.yml")
        val evidence = arrayOf("--vault-economy=available", "--vault-groups=unavailable")
        fun configure(group: String) = list.writeText(
            "header: '%{money} $group'\nfooter: '%{papi:hud_rank|default:Guest}'",
        )

        configure("%{group-name}")
        val error = report(candidate, 1, *evidence).getValue("errors").jsonArray.single().jsonPrimitive.content
        assertContains(error, "Vault permission")
        assertContains(error, "%{group-name|default:Unknown}")
        configure("%{group-name|default:Unknown}")
        val checks = report(candidate, 0, *evidence).getValue("runtimeChecks").toString()
        assertContains(checks, "%{papi:hud_rank}")
        assertTrue("Vault" !in checks)
    }

    @Test
    fun `Vault provider requirements are specific to enabled placeholders and supplied evidence`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("player-list.yml").writeText("header: '%{balance}'\nfooter: '%{group-name}'")
        val unknown = report(candidate, 0).getValue("runtimeChecks").jsonArray
        assertTrue(unknown.any { "player-list header" in it.toString() && "Vault economy" in it.toString() })
        assertTrue(unknown.any { "player-list footer" in it.toString() && "Vault permission" in it.toString() })

        val available = report(candidate, 0, "--vault-economy=available", "--vault-groups=available")
        assertTrue("Vault" !in available.getValue("runtimeChecks").toString())

        val options = arrayOf("--vault-economy=unavailable", "--vault-groups=unknown")
        val unavailable = report(candidate, 1, *options)
        val error = unavailable.getValue("errors").jsonArray.single().jsonPrimitive.content
        assertContains(error, "Vault economy")
        assertContains(error, "%{balance}")
        assertContains(validate(candidate, 1, *options), error)
        assertContains(unavailable.getValue("runtimeChecks").toString(), "Vault permission")
    }

    @Test
    fun `Server version predicts RGB fallback without assuming a server adapter`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("player-list.yml").writeText("header: '\${cycle:sunset}Welcome'")
        val legacy = report(candidate, 0, "--server-version=1.15.2")
        val warning = legacy.getValue("warnings").jsonArray.single().jsonPrimitive.content
        assertContains(warning, "RGB")
        assertContains(warning, "1.15.2")
        assertContains(validate(candidate, 0, "--server-version=1.15.2"), warning)
        assertContains(legacy.getValue("runtimeChecks").toString(), "player-list")
        val modern = report(candidate, 0, "--server-version=1.16")
        assertTrue(modern.getValue("warnings").jsonArray.isEmpty())
        assertEquals("1.16", modern.getValue("assumptions").jsonObject.getValue("server-version").jsonPrimitive.content)
    }

    @Test
    fun `proxy and Sidebar failures are reported together with the affected files`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("player-list.yml").writeText("header: '%{server-name}'")
        candidate.resolve("scoreboard.yml").writeText("content: |-\n" + (1..16).joinToString("\n") { "  Row $it" })
        val plugin = workspace.resolve("plugin")
        candidate.toFile().copyRecursively(plugin.toFile())
        val config = ConfigurationManager({ javaClass.classLoader.getResourceAsStream(it) }, plugin)
        val failure = assertFailsWith<ConfigurationException> { RuntimeConfigurationValidator().validate(config, null) }
        val errors = report(candidate, 1).getValue("errors").jsonArray.map { it.jsonPrimitive.content }
        val readable = validate(candidate, 1)
        assertEquals(2, errors.size)
        assertTrue(errors.any { "usingBungeeCord" in it && "player-list.yml" in it })
        assertTrue(errors.any { "16 lines" in it && "scoreboard.yml" in it })
        errors.forEach {
            assertContains(failure.message!!, it)
            assertContains(readable, it)
        }
    }

    @Test
    fun `invalid evidence gives a machine readable invocation error with the allowed options`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        val invalid = report(candidate, 2, "--vault=installed")
        val error = invalid.getValue("errors").jsonArray.single().jsonPrimitive.content
        assertContains(error, "--vault-economy")
        assertContains(error, "--vault-groups")
        assertTrue(invalid.getValue("runtimeChecks").jsonArray.isEmpty())
        report(candidate, 2, "--server-version=latest")
        report(candidate, 2, "--sidebar=available", "--sidebar=unavailable")
    }

    @Test
    fun `enabling proxy settings still leaves the connection to check live`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("advanced.yml").writeText("usingBungeeCord: true")
        candidate.resolve("player-list.yml").writeText("header: '%{server-name}'")
        val checks = report(candidate, 0).getValue("runtimeChecks").jsonArray
        assertTrue(checks.any { "BungeeCord" in it.toString() && "server-name" in it.toString() })
    }

    @Test
    fun `CLI and editor point to the same invalid animation reference`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        val design = "rows: ['\${banner}']"
        val file = "animations/banner.txt"
        val animation = "[1]Hello\n[3]\${gone}"
        candidate.resolve("sidebar.yml").writeText(design)
        candidate.resolve("animations").createDirectory()
        candidate.resolve(file).writeText(animation)
        val editor = DesignValidator().animation(file, animation).sidebar { YamlReader.sidebar("sidebar.yml", design) }
            .single { it.code == "animation.missing" }
        val result = report(candidate, 1)
        val diagnostic = result.getValue("diagnostics").jsonArray.map { it.jsonObject }
            .single { it.getValue("code").jsonPrimitive.content == editor.code }
        assertEquals(editor.context, diagnostic.getValue("context").jsonPrimitive.content)
        assertEquals(editor.correction, diagnostic.getValue("correction").jsonPrimitive.content)
        val location = diagnostic.getValue("location").jsonObject
        assertEquals(editor.location.name, location.getValue("name").jsonPrimitive.content)
        assertEquals(editor.location.line.toString(), location.getValue("line").jsonPrimitive.content)
        assertEquals(editor.location.column.toString(), location.getValue("column").jsonPrimitive.content)
        assertContains(result.getValue("errors").toString(), editor.message)
    }

    @Test
    fun `CLI identifies the capability and provider for each level of evidence`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        candidate.resolve("player-list.yml").writeText("header: '%{balance}'\nfooter: '%{group-name}'")
        val result = report(candidate, 1, "--sidebar=unavailable", "--vault-economy=unavailable", "--server-version=1.15.2")
        val findings = result.getValue("diagnostics").jsonArray.map { it.jsonObject }
        fun check(code: String, context: String, severity: String) {
            val finding = findings.first { it.getValue("code").jsonPrimitive.content == code && it.getValue("context").jsonPrimitive.content == context }
            assertEquals(severity, finding.getValue("severity").jsonPrimitive.content)
        }
        check("platform.unavailable", "minecraft:sidebar", "ERROR")
        check("platform.degraded", "rgb", "WARNING")
        check("provider.unavailable", "vault-economy", "ERROR")
        check("provider.unknown", "vault-groups", "UNCHECKED")
    }

    @Test
    fun `global conflicts and unsupported versions identify the authored value`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        val file = candidate.resolve("config.yml")
        fun diagnostic(path: String): JsonObject {
            val finding = report(candidate, 1).getValue("diagnostics").jsonArray.single().jsonObject
            assertEquals("STRUCTURAL", finding.getValue("stage").jsonPrimitive.content)
            val location = finding.getValue("location").jsonObject
            assertEquals("config.yml", location.getValue("name").jsonPrimitive.content)
            assertEquals(path, location.getValue("path").jsonPrimitive.content)
            assertEquals("2", location.getValue("line").jsonPrimitive.content)
            return finding
        }
        file.writeText("mode: standard\nschemaVersion: 2")
        diagnostic("schemaVersion")
        file.writeText("schemaVersion: 1\ngeneral: {debug: true}")
        candidate.resolve("advanced.yml").writeText("debug: false")
        val conflict = diagnostic("general.debug")
        assertEquals("settings.conflict", conflict.getValue("code").jsonPrimitive.content)
        for (name in listOf("config.yml", "advanced.yml")) assertContains(conflict.getValue("message").jsonPrimitive.content, name)
    }

    @Test
    fun `CLI and editor agree on conflicting settings in the historical file`() {
        val candidate = workspace.resolve("candidate").createDirectory()
        val source = "rows: []\ncontent: Hi"
        candidate.resolve("scoreboard.yml").writeText(source)
        val editor = DesignValidator().sidebar { YamlReader.sidebar("scoreboard.yml", source) }.single()
        val result = report(candidate, 1)
        val diagnostic = result.getValue("diagnostics").jsonArray.single().jsonObject
        assertEquals(editor.code, diagnostic.getValue("code").jsonPrimitive.content)
        val location = diagnostic.getValue("location").jsonObject
        assertEquals(editor.location.name, location.getValue("name").jsonPrimitive.content)
        assertEquals(editor.location.path, location.getValue("path").jsonPrimitive.content)
        assertEquals(editor.location.line.toString(), location.getValue("line").jsonPrimitive.content)
    }

    private fun report(candidate: Path, expectedExit: Int, vararg options: String) = Json.parseToJsonElement(validate(candidate, expectedExit, "--json", *options)).jsonObject.also {
        assertEquals(expectedExit.toString(), it.getValue("exitCode").jsonPrimitive.content)
    }

    private fun validate(candidate: Path, expectedExit: Int, vararg options: String): String {
        val before = contents(candidate)
        val output = invokeCli(candidate, expectedExit, *options)
        assertEquals(before, contents(candidate))
        return output
    }

    private fun invokeCli(candidate: Path, expectedExit: Int, vararg options: String): String {
        val jar = Path(System.getProperty("validator.jar")).copyTo(workspace.resolve("TitleManager.jar"), overwrite = true)
        val process = ProcessBuilder(
            Path(System.getProperty("java.home"), "bin", "java").toString(),
            "-jar",
            jar.name,
            candidate.name,
            *options,
        ).directory(workspace.toFile()).redirectErrorStream(true).start()
        try {
            assertTrue(process.waitFor(30, TimeUnit.SECONDS), "CLI timed out")
            val output = process.inputStream.bufferedReader().readText()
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
    } else {
        null
    }
}
