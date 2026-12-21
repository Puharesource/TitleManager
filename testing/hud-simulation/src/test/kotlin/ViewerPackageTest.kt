package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.convertTextOffline
import dev.tarkan.titlemanager.bukkit.configuration.convertWelcomeOffline
import dev.tarkan.titlemanager.hud.Client
import dev.tarkan.titlemanager.hud.Packet
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class ViewerPackageTest {
    @Test
    fun `an incomplete import opens for repair without starting playback`() {
        val board = "# dispatch\nrows: ['\${missing}']"
        val draft = request(archive("sidebar.yml" to board))
        val failed = previewPackage(draft)
        assertEquals(board, failed.getValue("files").jsonObject.getValue("sidebar.yml").jsonPrimitive.content)
        val validation = failed.getValue("validation").jsonObject
        assertEquals(1, validation.getValue("exitCode").jsonPrimitive.int)
        assertContains(validation.getValue("diagnostics").toString(), "animation.missing")
        assertNull(failed["packets"])
        assertNull(failed["download"])
        val edits = buildJsonObject { put("sidebar.yml", board.replace("\${missing}", "Ready")) }
        val fixed = previewPackage(JsonObject(draft + ("edits" to edits)))
        assertEquals(listOf("Ready"), fixed.client("Alice").visibleRows())
    }

    @Test
    fun `exporting a focused draft keeps invalid sources out of the installation download`() {
        val board = "# Keep this comment\r\nextensions: {'dispatch:map': {marker: '\${absent}'}}\r\nrows: ["
        val changes = mapOf("sidebar.yml" to board, "animations/route.txt" to "")
        val input = request(archive("sidebar.yml" to "title: Dispatch")) + mapOf(
            "mode" to JsonPrimitive("focused"),
            "baseline" to JsonPrimitive(archive("sidebar.yml" to "title: Before", "welcome-title.yml" to welcome)),
            "edits" to Json.encodeToJsonElement(changes),
            "draftOnly" to JsonPrimitive(true),
        )
        val result = previewPackage(JsonObject(input))
        assertEquals(changes, unzip(result.getValue("draft").jsonPrimitive.content))
        assertNull(result["packets"])
        assertNull(result["download"])
    }

    @Test
    fun `a missing extension leaves the timed Dispatch Sidebar playable and editable`() {
        val folder = File(System.getProperty("hudExamples"), "dispatch")
        val sources = folder.walk().filter { it.isFile }.associate { it.relativeTo(folder).invariantSeparatorsPath to it.readText() }
        val replay = previewPackage(request(archive(*sources.toList().toTypedArray())))
        val validation = replay.getValue("validation").jsonObject
        assertEquals(0, validation.getValue("exitCode").jsonPrimitive.int)
        val warning = validation.getValue("diagnostics").jsonArray.map { it.jsonObject }
            .single { it["code"] == JsonPrimitive("extension.unavailable") }
        assertEquals(JsonPrimitive("dispatch:map"), warning["context"])
        assertEquals("sidebar.yml", warning.getValue("location").jsonObject.getValue("name").jsonPrimitive.content)
        assertEquals(listOf("Alice", "East"), replay.client("Alice", 10).sidebar!!.rows.map { it.value })
        assertEquals(listOf("Bob", "West"), replay.client("Bob", 30).sidebar!!.rows.map { it.value })
        val files = unzip(replay.getValue("download").jsonPrimitive.content)
        sources.forEach { (name, source) -> assertEquals(source, files[name]) }
    }

    @Test
    fun `a historical Sidebar wins over a blank default in a Viewer package`() {
        val board = "content: |-\n  Bottom\n  Top"
        val preview = previewPackage(request(archive("scoreboard.yml" to board, "sidebar.yml" to "")))
        assertEquals(listOf("Top", "Bottom"), preview.client("Alice").visibleRows())
        val renamed = previewPackage(request(archive("sidebar.yml" to board)))
        assertEquals(preview.client("Alice").sidebar, renamed.client("Alice").sidebar)
        val conflict = previewPackage(request(archive("scoreboard.yml" to board, "sidebar.yml" to "enabled: false")))
        assertContains(conflict.getValue("error").jsonPrimitive.content, "scoreboard.yml")
        assertContains(conflict.getValue("error").jsonPrimitive.content, "sidebar.yml")
    }

    @Test
    fun `the seeded Welcome design keeps its first visit return and world entry on a legacy server`() {
        val folder = File(System.getProperty("hudExamples"), "welcome/variants")
        val zip = archive(
            "welcome.yml" to folder.resolve("welcome.yml").readText(),
            "boss-bars.yml" to folder.resolve("boss-bars.yml").readText(),
        )
        val edits = Json.parseToJsonElement("""[{"tick":110,"player":{"name":"Bob","world":"world_nether"}}]""")
        fun preview(version: String) = previewPackage(
            JsonObject(
                request(zip, version) + mapOf(
                    "welcomeSeed" to JsonPrimitive("42"),
                    "playerEdits" to edits,
                    "tick" to JsonPrimitive(130),
                ),
            ),
        )
        val modern = preview("1.20.4")
        val legacy = preview("1.8.8")
        for (result in listOf(modern, legacy)) {
            val alice = result.client("Alice", 20)
            assertEquals("§aWelcome to the server!", alice.title)
            assertEquals("§7Start with /help", alice.subtitle)
            assertEquals("§dJoin our community!", result.client("Bob", 20).title)
            assertEquals("§7Use /discord to learn more", result.client("Bob", 20).actionbar)
            assertEquals("§cThe Nether", result.client("Bob", 130).title)
            assertEquals("§7Watch your step", result.client("Bob", 130).subtitle)
        }
        assertEquals("§aExplore our server with /help", modern.client("Alice").bossBars.single().text)
        assertEquals(emptyList(), legacy.client("Alice").bossBars)
        assertContains(legacy["warning"].toString(), "welcome.yml")
        assertContains(legacy["warning"].toString(), "Minecraft 1.8.8 skips Boss bars")
    }

    @Test
    fun `a focused conversion previews only one Welcome and reports both ignored sources`(@TempDir folder: File) {
        val split = mapOf(
            "welcome-title.yml" to """
                firstJoin: {title: Hello, subtitle: One, delayMilliseconds: 0, fadeIn: 0, stay: 70, fadeOut: 0}
                title: Next
                subtitle: Two
                delayMilliseconds: 0
                fadeIn: 0
                stay: 70
                fadeOut: 0
            """.trimIndent(),
            "welcome-actionbar.yml" to "firstJoin: {title: Ready, delayMilliseconds: 0}\ntitle: Go\ndelayMilliseconds: 0",
        )
        split.forEach { (name, yaml) -> folder.resolve(name).writeText(yaml) }
        val report = convertWelcomeOffline(folder.toPath())
        val proposed = requireNotNull(report.welcomeConversion).proposed
        val baseline = archive(*split.toList().toTypedArray())
        val changes = mapOf("welcome.yml" to proposed)
        val converted = previewPackage(
            JsonObject(
                request(archive(*changes.toList().toTypedArray())) + mapOf(
                    "mode" to JsonPrimitive("focused"),
                    "baseline" to JsonPrimitive(baseline),
                ),
            ),
        )
        val reference = checkNotNull(javaClass.getResource("/paper/1.20.4-api.hex")).readText().lines()
        val original = previewPackage(request(baseline))
        for (result in listOf(original, converted)) {
            for ((player, ticks) in mapOf("Alice" to 1..2, "Bob" to 5..6)) {
                val expected = reference.filter { it.substringBefore(' ').toIntOrNull() in ticks }.take(4).map {
                    val bytes = it.substringAfter(' ')
                    // The split renderer adds 20 ticks of overlap to a static Title with zero fades.
                    if (result === original && bytes.startsWith("64")) "64000000000000005a00000000" else bytes
                }
                val sent = result.getValue("packets").jsonArray.map { it.jsonObject }.filter {
                    it["recipient"] == JsonPrimitive(player) && it.getValue("id").jsonPrimitive.int in listOf(0x64, 0x63, 0x61, 0x4a)
                }
                assertEquals(listOf(1L, 1L, 1L, 1L), sent.map { it.getValue("tick").jsonPrimitive.long })
                assertEquals(
                    expected.sorted(),
                    sent.map {
                        it.getValue("id").jsonPrimitive.int.toString(16) + it.getValue("payload").jsonPrimitive.content
                    }.sorted(),
                )
            }
            assertEquals("Hello", result.client("Alice").title)
            assertEquals("Go", result.client("Bob").actionbar)
        }
        assertEquals(changes, unzip(converted.getValue("download").jsonPrimitive.content))
        split.keys.forEach { assertContains(converted["warning"].toString(), it) }
        assertContains(report.warnings.joinToString(), "20 ticks")
    }

    @Test
    fun `rich text example replays the same visits before and after the offline proposal`() {
        val folder = File(System.getProperty("hudExamples"), "rich-text")
        val sources = folder.walk().filter { it.isFile }.associate { it.relativeTo(folder).invariantSeparatorsPath to it.readText() }
        val converted = requireNotNull(convertTextOffline(folder.toPath()).textConversion).proposed
        for (files in listOf(sources, sources + converted)) {
            val result = previewPackage(request(archive(*files.toList().toTypedArray())))
            for (name in listOf("Alice", "Bob")) {
                val client = result.client(name).apply { playerListOpen = true }
                assertEquals("§b§lWelcome §f$name", client.title)
                assertEquals("§6Lobby §r<1>", client.subtitle)
                assertEquals("§6Hi §a$name§6!", client.actionbar)
                assertEquals("§eTeam §aReady", client.playerList?.header)
                assertContains(client.bossBars.single().text, "Race")
                assertContains(client.sidebar!!.rows.single().text, "Rank")
            }
        }
    }

    @Test
    fun `Welcome preview replays configuration edits and excludes seed and override from the download`() {
        val yaml = """
            selection: sequential
            delay: 2t
            variants:
              first: {actionbar: Other}
              build: {actionbar: Ready}
        """.trimIndent()
        val source = request(archive("welcome.yml" to yaml))
        val preview = JsonObject(
            source + mapOf(
                "welcomeSeed" to JsonPrimitive("-72057594037927937"),
                "welcomeVariant" to JsonPrimitive("build"),
            ),
        )
        val result = previewPackage(preview)
        assertEquals("Ready", result.client("Alice").actionbar)
        assertEquals("Ready", result.client("Bob").actionbar)
        val paper = checkNotNull(javaClass.getResource("/paper/1.20.4-api.hex")).readText()
            .lineSequence().single { it.startsWith("2 ") }.substringAfter(' ')
        val actionbar = result.getValue("packets").jsonArray.map { it.jsonObject }.single {
            it["recipient"] == JsonPrimitive("Alice") && it["id"] == JsonPrimitive(0x4a)
        }
        assertEquals(2L, actionbar.getValue("tick").jsonPrimitive.long)
        assertEquals(paper, "4a" + actionbar.getValue("payload").jsonPrimitive.content)
        assertEquals(previewPackage(source)["download"], result["download"])
        val edits = buildJsonObject { put("welcome.yml", yaml.replace("Ready", "Set")) }
        val edited = previewPackage(JsonObject(preview + ("edits" to edits)))
        assertEquals("Set", edited.client("Bob").actionbar)
        assertEquals(preview["welcomeSeed"], edited["welcomeSeed"])
        assertEquals(preview["welcomeVariant"], edited["welcomeVariant"])
    }

    @Test
    fun `a fresh unified Welcome can be previewed and downloaded without split defaults`() {
        val welcome = checkNotNull(javaClass.getResource("/DefaultConfigs/welcome.yml")).readText()
        val input = request(archive("welcome.yml" to welcome))
        val result = previewPackage(JsonObject(input + ("returningWorld" to JsonPrimitive("world_nether"))))
        assertEquals("Welcome to My Server", result.client("Alice").title)
        assertEquals("§cHope you enjoy your stay", result.client("Bob").subtitle)
        assertEquals("Welcome to My Server", result.client("Bob").actionbar)
        val downloaded = unzip(result.getValue("download").jsonPrimitive.content)
        assertEquals(welcome, downloaded["welcome.yml"])
        assertNull(downloaded["welcome-title.yml"])
        assertNull(downloaded["welcome-actionbar.yml"])
    }

    @Test
    fun `the Countdown example previews all clocks and exports definitions without player or timer state`() {
        val folder = File(System.getProperty("hudExamples"), "countdowns")
        val definitions = folder.resolve("countdowns.yml").readText()
        val zip = archive("countdowns.yml" to definitions, "player-list.yml" to folder.resolve("player-list.yml").readText())
        val result = previewPackage(request(zip))
        for (name in listOf("Alice", "Bob")) {
            val list = result.client(name).apply { playerListOpen = true }.playerList!!
            assertEquals("Event 00:09 | Doors 00:09", list.header)
            assertEquals("Round 00:09", list.footer)
        }
        val files = result.getValue("files").jsonObject
        assertEquals(definitions, files.getValue("countdowns.yml").jsonPrimitive.content)
        assertNull(files["countdown-state.json"])
        assertNull(files["playerinfo.sqlite"])
        val downloaded = result.getValue("download").jsonPrimitive.content
        assertEquals(files, previewPackage(request(downloaded)).getValue("files"))
    }

    @Test
    fun `the Actionbar package replays each visit with independent suspensions`() {
        val folder = File(System.getProperty("hudExamples"), "actionbar")
        val zip = archive(
            *folder.walk().filter { it.isFile }.map {
                it.relativeTo(folder).invariantSeparatorsPath to it.readText()
            }.toList().toTypedArray(),
        )
        val edits = Json.parseToJsonElement(
            """
            [{"tick":15,"player":{"name":"Alice","actionbarSuspended":true}},
             {"tick":30,"player":{"name":"Bob","ping":33}},
             {"tick":50,"player":{"name":"Alice","actionbarSuspended":false}}]
        """,
        )
        val result = previewPackage(
            JsonObject(
                request(zip) + mapOf(
                    "playerEdits" to edits,
                    "tick" to JsonPrimitive(50),
                ),
            ),
        )
        assertEquals("Welcome, Alice", result.client("Alice", 11).actionbar)
        assertEquals("Welcome back, Bob", result.client("Bob", 11).actionbar)
        assertEquals("Welcome, Alice", result.client("Alice", 46).actionbar)
        assertEquals("Bonus for Bob", result.client("Bob", 45).actionbar)
        assertEquals("world · 33 ms", result.client("Bob", 46).actionbar)
        assertEquals("world · 0 ms", result.client("Alice", 50).actionbar)
        assertEquals(previewPackage(request(zip)).getValue("download"), result.getValue("download"))
    }

    @Test
    fun `account example replays supplied providers alongside player edits without exporting them`() {
        val folder = File(System.getProperty("hudExamples"), "account")
        val zip = archive(
            "placeholder.yml" to folder.resolve("placeholder.yml").readText(),
            "player-list.yml" to folder.resolve("player-list.yml").readText(),
        )
        val original = request(zip)
        val edits = Json.parseToJsonElement(
            """
            [{"tick":5,"player":{"name":"Alice","health":15.75,"maxHealth":20}},
             {"tick":8,"integrations":{"balances":{"Alice":1234.565,"Bob":-15.75},"ranks":{"Alice":"senior_builder"}}}]
        """,
        )
        val result = previewPackage(JsonObject(original + ("playerEdits" to edits)))
        fun list(name: String) = result.client(name).apply { playerListOpen = true }.playerList!!
        AccountExample.check(list("Alice"), list("Bob"))
        assertEquals(previewPackage(original).getValue("download"), result.getValue("download"))
    }

    private val welcome = """
        delayMilliseconds: 0
        title: 'Back %{name}'
        firstJoin:
          delayMilliseconds: 0
          title: 'First %{name}'
    """.trimIndent()

    @Test
    fun timedPlayerEditsReplayAcrossVersionsWithoutChangingTheInstallation() {
        val scoreboard = "title: Realm\nupdateIntervalMilliseconds: 500\ncontent: '%{world} %{ping} %{health-percentage}%'"
        val zip = archive("scoreboard.yml" to scoreboard)
        val edits = Json.parseToJsonElement(
            """
            [{"tick":10,"player":{"name":"Alice","world":"Keep","worldTime":18000,"ping":42,"permissions":["hud.vip"],
                "maxHealth":35,"health":24.5,"locale":"da_dk","uuid":"11111111-2222-4333-8444-555555555555"}}]
        """,
        )
        for (version in listOf("1.20.4", "1.8.8")) {
            val request = request(zip, version)
            val original = previewPackage(request)
            val result = previewPackage(
                JsonObject(
                    request + mapOf(
                        "playerEdits" to edits,
                        "tick" to JsonPrimitive(80),
                    ),
                ),
            )
            assertEquals(listOf("Keep 42 70%"), result.client("Alice").visibleRows())
            assertEquals(listOf("world 0 100%"), result.client("Bob").visibleRows())
            assertEquals(original.getValue("endTick"), result.getValue("endTick"))
            assertEquals(original.getValue("download"), result.getValue("download"))
        }
    }

    @Test
    fun freshPackageRunsBothVisitsWithPluginDefaultsOnEachVersion() {
        val zip = archive("welcome-title.yml" to welcome)
        for (version in listOf("1.20.4", "1.8.8")) {
            val result = previewPackage(request(zip, version))
            assertEquals("First Alice", result.client("Alice").title)
            assertEquals("Back Bob", result.client("Bob").title)
            assertContains(result.getValue("defaults").jsonArray, JsonPrimitive("advanced.yml"))
            assertEquals(welcome, result.getValue("files").jsonObject.getValue("welcome-title.yml").jsonPrimitive.content)
        }
    }

    @Test
    fun focusedChangesResolveAnimationsAndRetainTheBaseline() {
        val zip = archive("animations/banner.txt" to "[0;60;0]Festival")
        val changes = request(zip).toMutableMap().apply { put("mode", JsonPrimitive("focused")) }
        val error = assertFailsWith<IllegalArgumentException> { previewPackage(JsonObject(changes)) }
        assertContains(error.message.orEmpty(), "baseline")
        val baseline = archive(
            "welcome-title.yml" to welcome,
            "welcome-actionbar.yml" to "delayMilliseconds: 0\ntitle: '\${banner}'",
            "animations/banner.txt" to "[0;60;0]Yesterday",
        )
        changes["baseline"] = JsonPrimitive(baseline)
        val bob = previewPackage(JsonObject(changes)).client("Bob")
        assertEquals("Back Bob", bob.title)
        assertEquals("Festival", bob.actionbar)
    }

    @Test
    fun rejectsDeclinedAndUnsafePackagesBeforeReplay() {
        val declined = request("never decode this") + ("consent" to JsonPrimitive(false))
        val failure = assertFailsWith<IllegalArgumentException> { previewPackage(JsonObject(declined)) }
        assertContains(failure.message.orEmpty(), "consent")
        for ((archive, diagnostic) in listOf(
            archive("../welcome-title.yml" to welcome) to "Unsafe",
            archive("countdowns.yml" to "countdowns: {}", "countdown-state.json" to "private") to "Unsafe",
            archive("countdowns.yml" to "countdowns: {}", "playerinfo.sqlite" to "private") to "Unsafe",
            archive("animations/../welcome-title.yml" to welcome) to "Unsafe",
            archive("animations/banner.txt" to "One", "animations/BANNER.txt" to "Two") to "Duplicate",
            archive("welcome-title.yml" to "#".repeat(65537)) to "64 KiB",
            "bm90IFpJUA==" to "ZIP",
        )) {
            val error = assertFailsWith<IllegalArgumentException> { previewPackage(request(archive)) }
            assertContains(error.message.orEmpty(), diagnostic)
        }
    }

    @Test
    fun replayUsesSelectedWorldAndSimulatedProvidersBeyondTenSeconds() {
        val zip = archive("welcome-title.yml" to "stay: 400\ntitle: '%{world} %hud_rank% %{balance}'")
        val response = previewPackage(
            JsonObject(
                request(zip) + mapOf(
                    "returningWorld" to JsonPrimitive("Isle"),
                    "seconds" to JsonPrimitive(15),
                    "tick" to JsonPrimitive(267),
                ),
            ),
        )
        assertEquals("Isle Guest 7", response.client("Bob").title)
    }

    @Test
    fun malformedYamlOrMissingAnimationDoesNotReplaceTheWorkingReplay() {
        val working = request(archive("welcome-title.yml" to welcome))
        val original = previewPackage(working)
        for ((content, diagnostic) in listOf(
            "" to "empty",
            "title: [" to "welcome-title.yml",
            "worlds:\n  volcano:\n    title: '\${absent}'" to "absent",
        )) {
            val invalid = request(archive("welcome-title.yml" to content))
            val rejected = previewPackage(invalid)
            assertContains(rejected.getValue("error").jsonPrimitive.content, diagnostic)
            assertEquals(content, rejected.getValue("files").jsonObject.getValue("welcome-title.yml").jsonPrimitive.content)
            assertNull(rejected["download"])
        }
        assertEquals("Back Bob", original.client("Bob").title)
        assertEquals("Back Bob", previewPackage(working).client("Bob").title)
    }

    @Test
    fun fullInstallationShowsTheSameDanishWelcomeAndAnimatedHeaderAsTheViewer() {
        val result = design("ravnborg", tick = 73)
        val alice = result.client("Alice").apply { playerListOpen = true }
        assertEquals("§fVelkommen, Alice", alice.subtitle)
        assertEquals("§6Ravnborg", alice.sidebar?.title)
        assertEquals("§e> §fRavnborg §e<", alice.playerList?.header)
    }

    @Test
    fun editsReplaceTheSidebarAndAnimationFromTheBeginningOfTheReplay() {
        val original = request(
            archive(
                "scoreboard.yml" to "title: Old",
                "player-list.yml" to "header: '\${banner}'",
                "animations/banner.txt" to "[0;60;0]Yesterday",
            ),
        )
        val edited = JsonObject(
            original + (
                "edits" to buildJsonObject {
                    put("scoreboard.yml", "title: Festival")
                    put("animations/banner.txt", "[0;60;0]Today")
                }
                ),
        )
        val alice = previewPackage(edited).client("Alice").apply { playerListOpen = true }
        assertEquals("Festival", alice.sidebar?.title)
        assertEquals("Today", alice.playerList?.header)
        assertEquals("Old", previewPackage(original).client("Alice").sidebar?.title)
    }

    @Test
    fun focusedDownloadInstallsOnlyChangedFilesAndReplaysAgainstTheOriginalBaseline() {
        val baseline = mapOf(
            "welcome-title.yml" to welcome,
            "player-list.yml" to "header: '\${banner}'\nfooter: 'Custom footer'",
            "scoreboard.yml" to "title: Old\ncontent: '%{name}'",
            "animations/unused.txt" to "[0;60;0]Unrelated",
        )
        val source = request(archive("animations/banner.txt" to "[0;60;0]Draft")) + mapOf(
            "mode" to JsonPrimitive("focused"),
            "baseline" to JsonPrimitive(archive(*baseline.toList().toTypedArray())),
            "firstWorld" to JsonPrimitive("PrivateWorld"),
        )
        val changed = mapOf(
            "scoreboard.yml" to "title: Festival\ncontent: '%{name}'",
            "animations/banner.txt" to "[0;20;0]Morning\n[0;20;0]Evening",
        )
        val draft = source + ("edits" to Json.encodeToJsonElement(changed))
        val download = previewPackage(JsonObject(draft)).getValue("download").jsonPrimitive.content
        val entries = unzip(download)
        assertEquals(changed, entries)
        withViewerFiles(baseline + entries) { directory ->
            val resources = ConfigurationManager::class.java.classLoader
            val plugin = ConfigurationManager(resources::getResourceAsStream, directory.toPath())
            assertEquals("Custom footer", plugin.playerListConfiguration.footer)
            assertEquals("Festival", plugin.scoreboardConfiguration.title)
        }
        for (tick in listOf(10, 30)) {
            fun replay(input: Map<String, JsonElement>) = previewPackage(JsonObject(input + ("tick" to JsonPrimitive(tick)))).client("Alice")
                .apply { playerListOpen = true }
            val reviewed = replay(draft)
            val installed = replay(source + ("archive" to JsonPrimitive(download)))
            assertEquals(if (tick == 10) "Morning" else "Evening", reviewed.playerList?.header)
            assertEquals(reviewed.playerList?.header, installed.playerList?.header)
            assertEquals(reviewed.sidebar, installed.sidebar)
            assertEquals("First Alice", installed.title)
        }
    }

    @Test
    fun freshDownloadIncludesPluginDefaultsAndOnlyInstallationFiles() {
        val source = request(archive("welcome-title.yml" to "title: '%{world} %hud_rank% %{balance}'"))
        val result = previewPackage(JsonObject(source + ("returningWorld" to JsonPrimitive("PrivateWorld"))))
        assertEquals("PrivateWorld Guest 7", result.client("Bob").title)
        val download = result.getValue("download").jsonPrimitive.content
        val entries = unzip(download)
        assertEquals(
            setOf(
                "actionbar.yml", "advanced.yml", "announcements.yml", "boss-bars.yml", "countdowns.yml", "gradients.yml", "integrations.yml", "placeholder.yml", "player-list.yml",
                "sidebar.yml", "welcome-title.yml", "welcome-actionbar.yml",
                "animations/left-to-right.txt", "animations/right-to-left.txt",
            ),
            entries.keys,
        )
        assertEquals("title: '%{world} %hud_rank% %{balance}'", entries["welcome-title.yml"])
        val fresh = previewPackage(request(download))
        assertEquals("world Guest 7", fresh.client("Bob").title)
        assertEquals(JsonArray(emptyList()), fresh.getValue("defaults"))
    }

    @Test
    fun pluginDefaultsCanPushTheDownloadPastTheZipLimitWithoutBlockingImport() {
        val files = (1..54).map { "animations/name$it.txt" to "[0;60;0]Custom" }
        val result = previewPackage(request(archive("welcome-title.yml" to welcome, *files.toTypedArray())))
        assertEquals("Back Bob", result.client("Bob").title)
        assertContains(result.getValue("exportError").jsonPrimitive.content, "64 files")
        assertNull(result["download"])
    }

    private fun unzip(encoded: String) = ZipInputStream(Base64.getDecoder().decode(encoded).inputStream()).use { zip ->
        buildMap {
            while (true) {
                val entry = zip.nextEntry ?: break
                put(entry.name, zip.readBytes().decodeToString())
            }
        }
    }

    @Test
    fun skyblockKeepsTheGradientInThePlayerList() {
        val replay = design("cirrus")
        val alice = replay.client("Alice").apply { playerListOpen = true }
        assertEquals("§bCirrus", alice.title)
        assertEquals("§fSave a sapling", alice.subtitle)
        assertEquals("§fWelcome back, Bob", replay.client("Bob").actionbar)
        assertContains(alice.playerList!!.header, "§bC§x")
        assertEquals("§bCirrus", alice.sidebar?.title)
        assertEquals(listOf("Alice", "", "World: world", "Online: 2"), alice.visibleRows())
    }

    @Test
    fun competitiveLayoutKeepsTheCentreClearForBothVisits() {
        val replay = design("clash")
        val alice = replay.client("Alice")
        assertEquals(null, alice.title)
        assertEquals("§fPick a kit before the duel", alice.actionbar)
        assertEquals(listOf("Ping: 0 ms", "Online: 2"), alice.visibleRows())
        val bob = replay.client("Bob")
        assertEquals(null, bob.title)
        assertEquals(null, bob.actionbar)
    }

    @Test
    fun vanillaMovesTheCountOffTheSidebar() {
        val replay = design("grove")
        val alice = replay.client("Alice").apply { playerListOpen = true }
        assertEquals(null, alice.sidebar)
        assertEquals("§fWelcome to Grove", alice.actionbar)
        assertEquals("§f2 online", alice.playerList?.footer)
        assertEquals(null, replay.client("Bob").actionbar)
    }

    @Test
    fun minigameLobbyMovesTheLightsWithoutMovingTheMenu() {
        val replay = design("orbit", tick = 59)
        val alice = replay.client("Alice", tick = 22).apply { playerListOpen = true }
        assertEquals("§fPick a portal", alice.subtitle)
        assertEquals(listOf("Alice", "", "Here: 2", "Online: 2", "", "Pick a portal"), alice.visibleRows())
        val rest = "§7> > §dOrbit §7< <"
        assertEquals(rest, alice.playerList?.header)
        // Follow every change through the first pulse and back to the resting frame.
        val lights = buildList {
            for (tick in 22L..59L) {
                val viewer = replay.client("Alice", tick).apply { playerListOpen = true }
                val header = viewer.playerList?.header
                if (header != lastOrNull()) add(header)
            }
        }
        assertEquals(
            listOf(
                rest,
                "§e> §7> §dOrbit §7< §e<",
                "§f> §e> §dOrbit §e< §f<",
                "§e> §f> §dOrbit §f< §e<",
                "§7> §e> §dOrbit §e< §7<",
                rest,
            ),
            lights,
        )
        assertEquals("§ePlay again, Bob!", replay.client("Bob", tick = 22).actionbar)
    }

    @Test
    fun retroKeepsTheLegacyBannerAndRowsOnMinecraft188() {
        val replay = design("classic", version = "1.8.8")
        val alice = replay.client("Alice").apply { playerListOpen = true }
        assertEquals("§eClassic", alice.title)
        assertEquals("§fPunch a tree", alice.subtitle)
        assertEquals("§a[ §eClassic §a]", alice.playerList?.header)
        assertEquals(listOf("Alice", "Online: 2"), alice.visibleRows())
        assertEquals("§eBack to mining!", replay.client("Bob").actionbar)
    }

    private fun Client.visibleRows() = sidebar?.rows?.map { it.text.replace(Regex("§."), "") }

    private fun design(name: String, version: String = "1.20.4", tick: Int = 22): JsonObject {
        val folder = File(System.getProperty("hudExamples"), "designs/$name")
        val entries = folder.walk().filter { it.isFile }.map {
            it.relativeTo(folder).invariantSeparatorsPath to it.readText()
        }.toList()
        val input = request(archive(*entries.toTypedArray()), version)
        return previewPackage(JsonObject(input + ("tick" to JsonPrimitive(tick))))
    }

    private fun request(zip: String, version: String = "1.20.4") = buildJsonObject {
        put("consent", true)
        put("mode", "fresh")
        put("archive", zip)
        put("version", version)
        put("tick", 22)
    }

    private fun archive(vararg entries: Pair<String, String>): String {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            for ((path, text) in entries) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(text.encodeToByteArray())
                zip.closeEntry()
            }
        }
        return Base64.getEncoder().encodeToString(bytes.toByteArray())
    }

    private fun JsonObject.client(name: String, tick: Long = getValue("tick").jsonPrimitive.long): Client {
        val client = Client(getValue("version").jsonPrimitive.content)
        for (value in getValue("packets").jsonArray) {
            val packet = value.jsonObject
            val sent = packet.getValue("tick").jsonPrimitive.long
            if (sent > tick || packet.getValue("recipient").jsonPrimitive.content != name) continue
            client.receive(
                Packet(
                    sent,
                    name,
                    packet.getValue("id").jsonPrimitive.int,
                    packet.getValue("payload").jsonPrimitive.content.hexToByteArray(),
                ),
            )
        }
        client.advanceTo(tick)
        return client
    }
}
