package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.configuration.ConfigurationManager
import dev.tarkan.titlemanager.bukkit.configuration.convertSidebarOffline
import dev.tarkan.titlemanager.hud.ActionbarPacket
import dev.tarkan.titlemanager.hud.Client
import dev.tarkan.titlemanager.hud.Packet
import dev.tarkan.titlemanager.hud.Sidebar
import dev.tarkan.titlemanager.hud.SidebarRow
import dev.tarkan.titlemanager.hud.TitlePacket
import dev.tarkan.titlemanager.text.InlineObject
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

class ViewerSessionTest {
    @Test
    fun `the Viewer follows elapsed and tick based bars through lag and completion`(@TempDir folder: File) {
        linkedClocks.forEach { (name, source) -> folder.resolve(name).writeText(source) }
        val session = ViewerSession(null, folder, strict = true, playbackTicks = 90)
        session.send("""{"action":"environment","tick":0,"changes":[{"type":"server","capacity":20,"tps":10,"lagMillis":0,"serverTime":0}]}""")
        fun at(tick: Int): Client {
            val result = session.send("""{"action":"version","version":"1.20.4","tick":$tick}""")
            val client = Client("1.20.4")
            result.packets().filter { it.recipient == "Alice" }.forEach(client::receive)
            client.advanceTo(tick.toLong())
            return client
        }
        val bars = at(20).bossBars
        assertEquals(listOf("Real 2s", "Game 3s"), bars.map { it.text })
        assertEquals(listOf(0.5f, 0.75f), bars.map { it.progress })
        assertEquals("Game 2s", at(40).bossBars.single().text)
        assertEquals(emptyList(), at(80).bossBars)
    }

    @Test
    fun `the Viewer keeps a multiline header through automatic and forced footer updates`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("player-list.yml").writeText("header: |-\n  &aHello\n\n  Alice\nfooter: '\${pulse}'")
        folder.resolve("animations").mkdirs()
        folder.resolve("animations/pulse.txt").writeText("[4]&lBye\n[4]&lBack\n")
        val viewer = ViewerSession(null, folder, listOf(EnvironmentInput.Join("Alice")), strict = true, playbackTicks = 10)
        val automatic = viewer.send("""{"action":"version","version":"1.20.4","tick":10}""")
        val forced = viewer.send("""{"action":"adapter","adapter":"nms-v1_20_R3","tick":10}""")
        for (result in listOf(automatic, forced)) {
            val client = Client("1.20.4").apply { playerListOpen = true }
            val packets = result.packets().filter { it.id == 0x6a }
            assertEquals(listOf(1L, 6L, 10L), packets.map { it.tick })
            assertEquals(STYLED_PLAYER_LIST_REFERENCE, packets.first().payload.toHexString())
            assertEquals(STYLED_PLAYER_LIST_REFERENCE, packets.last().payload.toHexString())
            for ((packet, footer) in packets.zip(listOf("§lBye", "§lBack", "§lBye"))) {
                client.receive(packet)
                assertEquals("§aHello\n\nAlice", client.playerList!!.header)
                assertEquals(footer, client.playerList!!.footer)
            }
        }
    }

    @Test
    fun `a failed Viewer import keeps fallback defaults out of the installation`(@TempDir folder: File) {
        val sources = mapOf("scoreboard.yml" to "enabled: false", "hooks.yml" to "combatLogX: no-such-value")
        for ((file, text) in sources) folder.resolve(file).writeText(text)
        val viewer = ViewerSession(null, folder)
        assertContains(viewer.send("""{"action":"start"}""").getValue("warning").jsonPrimitive.content, "hooks.yml")
        assertEquals(sources.keys, folder.list()!!.toSet())
    }

    @Test
    fun `mining Sidebar replays the reference score and animates the right column across both boundaries`(@TempDir folder: File) {
        File(System.getProperty("hudExamples"), "mining").copyRecursively(folder)
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        val viewer = ViewerSession(
            null,
            folder,
            listOf(EnvironmentInput.Join("Alice")),
            strict = true,
            playbackTicks = 30,
        )
        for ((version, atlas) in mapOf("1.21.5" to null, "1.21.9" to "minecraft:blocks", "1.21.11" to "minecraft:items")) {
            val stream = viewer.send("""{"action":"version","version":"$version","tick":25}""").packets()
            val reference = checkNotNull(javaClass.getResource("/formatting/$version-mining.hex")).readText().trim()
            // PrismarineJS reference has a one-byte packet ID and two generated strings ("entry", "mining").
            val score = stream.filter { it.tick <= 5 && it.id == reference.take(2).toInt(16) }
            assertEquals(1, score.count { it.payload.toHexString().endsWith(reference.drop(28)) }, version)

            fun rows(tick: Long) = Client(version).apply {
                stream.filter { it.tick <= tick }.forEach { receive(it) }
                advanceTo(tick)
            }.sidebar!!.rows
            val first = rows(5)
            val second = rows(25)
            assertEquals(listOf(1, 0), first.map { it.score })
            assertEquals(first.last(), second.last())
            if (atlas == null) {
                assertEquals(listOf(SidebarRow("Alice", 1, "Diamond"), SidebarRow("Alex", 0, "Stone")), first)
                assertEquals(SidebarRow("Alice", 1, "Emerald"), second.first())
            } else {
                assertEquals(InlineObject.PlayerHead("Alice"), first.first().richText!!.runs().first().inlineObject)
                assertEquals(InlineObject.PlayerHead("Alex", hat = false), first.last().richText!!.runs().single().inlineObject)
                assertEquals(InlineObject.Sprite("minecraft:block/stone", "minecraft:blocks"), first.last().richValue!!.runs().single().inlineObject)
                assertEquals(InlineObject.Sprite("minecraft:item/diamond", atlas), first.first().richValue!!.runs().single().inlineObject)
                assertEquals(InlineObject.Sprite("minecraft:item/emerald", atlas), second.first().richValue!!.runs().single().inlineObject)
            }
        }
    }

    @Test
    fun `Sidebar preview follows object and atlas support across version switches`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true\ntextFormat: minimessage")
        folder.resolve("scoreboard.yml").writeText(
            """
            rows:
              - {text: 'L<head:%{player}:false>R', value: '<sprite:item/diamond>'}
            """.trimIndent(),
        )
        val viewer = ViewerSession(
            null,
            folder,
            listOf(EnvironmentInput.Join("Alice")),
            strict = true,
            playbackTicks = 10,
        )
        fun row(version: String): SidebarRow {
            val replay = viewer.send("""{"action":"version","version":"$version","tick":5}""")
            val client = Client(version)
            replay.packets().forEach(client::receive)
            client.advanceTo(5)
            return client.sidebar!!.rows.single()
        }
        for ((version, atlas) in mapOf("1.21.9" to "minecraft:blocks", "1.21.11" to "minecraft:items")) {
            val row = row(version)
            assertEquals("L\uFFFCR", row.text)
            assertEquals(InlineObject.PlayerHead("Alice", hat = false), row.richText!!.runs()[1].inlineObject)
            assertEquals(InlineObject.Sprite("minecraft:item/diamond", atlas), row.richValue!!.runs().single().inlineObject)
        }
        val older = row("1.21.5")
        assertEquals("LAliceR", older.text)
        assertEquals("Diamond", older.value)
        assertEquals("LAliceR Diamond", row("1.8.8").text)
    }

    @Test
    fun `Welcome preview reports unavailable overrides without silently selecting another greeting`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("welcome.yml").writeText(
            """
            variants:
              active: {title: Hello}
              disabled: {enabled: false, title: Disabled}
            """.trimIndent(),
        )
        val viewer = ViewerSession(null, folder, strict = true, playbackTicks = 25)
        for (variant in listOf("disabled", "missing")) {
            val result = viewer.send("""{"action":"welcome","welcomeVariant":"$variant","tick":22}""")
            assertContains(result.getValue("warning").jsonPrimitive.content, "Welcome variant '$variant'")
            val client = Client("1.20.4")
            result.packets().forEach(client::receive)
            client.advanceTo(22)
            assertEquals(null, client.title)
        }
        val error = assertFailsWith<IllegalArgumentException> {
            viewer.send("""{"action":"welcome","welcomeSeed":"9223372036854775808"}""")
        }
        assertContains(error.message.orEmpty(), "Welcome seed")
        assertEquals("missing", viewer.send("""{"action":"replay"}""").getValue("welcomeVariant").jsonPrimitive.content)
    }

    @Test
    fun `Welcome preview replays one player's seeded visits across versions despite unrelated draws`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("welcome.yml").writeText(
            """
            delay: 3t
            variants:
              a: {actionbar: Adventure}
              b: {actionbar: Build}
              c: {actionbar: Craft}
            worlds:
              arena:
                variants:
                  duel: {actionbar: Duel}
                  fight: {actionbar: Fight}
            """.trimIndent(),
        )
        val history = folder.resolve("playerinfo.sqlite").apply { writeText("production") }
        val seed = "9223372036854775807"
        fun visits(extra: Boolean): ViewerSession {
            val viewer = ViewerSession(null, folder, strict = true, playbackTicks = 30)
            viewer.send("""{"action":"welcome","welcomeSeed":"$seed","tick":0}""")
            fun at(tick: Int, edits: String) {
                viewer.send("""{"action":"environment","changes":[$edits],"tick":$tick}""")
            }
            if (extra) {
                at(1, """{"type":"join","name":"Bob"},{"type":"player","name":"Alice","world":"arena"}""")
                at(6, """{"type":"player","name":"Bob","world":"arena"}""")
            }
            for (tick in listOf(8, 14, 20)) {
                at(tick, """{"type":"disconnect","name":"Alice"},{"type":"join","name":"Alice"}""")
            }
            return viewer
        }
        fun bars(result: JsonObject): List<Pair<Long, String>> {
            val client = Client(result.getValue("version").jsonPrimitive.content)
            return result.packets().filter { it.recipient == "Alice" }.mapNotNull { packet ->
                (client.receive(packet) as? ActionbarPacket)?.let { packet.tick to it.text.removePrefix("§f") }
            }
        }
        val alone = visits(false)
        val baseline = alone.send("""{"action":"start","tick":25}""")
        assertEquals(seed, baseline.getValue("welcomeSeed").jsonPrimitive.content)
        val expected = bars(baseline)
        assertEquals(listOf(3L, 11L, 17L, 23L), expected.map { it.first })
        for ((a, b) in expected.zipWithNext()) assertNotEquals(a.second, b.second)
        assertNotEquals(expected, bars(alone.send("""{"action":"welcome","welcomeSeed":"42"}""")))
        val together = visits(true)
        for (target in titleTargets) {
            val result = together.send("""{"action":"version","version":"${target.version}","tick":25}""")
            assertEquals(25L, result.getValue("tick").jsonPrimitive.long)
            assertEquals(seed, result.getValue("welcomeSeed").jsonPrimitive.content)
            val actual = bars(result)
            assertEquals(4L, actual.first().first)
            assertContains(listOf("Duel", "Fight"), actual.first().second)
            // The first join was interrupted. Its choice must still be next after reconnecting.
            assertEquals(expected.take(3).map { it.second }, actual.drop(1).map { it.second }, target.version)
        }
        assertEquals("production", history.readText())
    }

    @Test
    fun `Welcome preview forces the requested variant before joining and delivers its parts on time`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("welcome.yml").writeText(
            """
            selection: sequential
            delay: 2t
            variants:
              first: {title: Other}
              community:
                title: Community
                actionbar: {text: Invite, delay: 6t}
            """.trimIndent(),
        )
        val viewer = ViewerSession(null, folder, strict = true, playbackTicks = 20)
        val result = viewer.send("""{"action":"welcome","welcomeVariant":"community","tick":8}""")
        assertEquals("community", result.getValue("welcomeVariant").jsonPrimitive.content)
        val client = Client("1.20.4")
        val packets = result.packets().filter { it.recipient == "Alice" }
        packets.filter { it.tick <= 5 }.forEach(client::receive)
        client.advanceTo(5)
        assertEquals("Community", client.title)
        assertEquals(null, client.actionbar)
        packets.filter { it.tick > 5 }.forEach(client::receive)
        client.advanceTo(8)
        assertEquals("Invite", client.actionbar)
        assertEquals(result, viewer.send("""{"action":"replay"}"""))
    }

    @Test
    fun `Viewer replays a weighted rotation through a private preview and paused reload`(@TempDir folder: File) {
        File(System.getProperty("hudExamples"), "announcements").copyRecursively(folder)
        val viewer = ViewerSession(
            null,
            folder,
            listOf(
                EnvironmentInput.Join("Alice", returning = true),
                EnvironmentInput.Player("Alice", op = true),
                EnvironmentInput.Join("Bob", returning = true),
            ),
            strict = true,
            playbackTicks = 60,
        )
        fun run(tick: Int, line: String) = viewer.send(
            """{"action":"run","tick":$tick,"command":"/tm ann $line","sender":"Alice"}""",
        )
        fun bars(tick: Int): List<String?> {
            val packets = viewer.send("""{"action":"start","tick":$tick}""").packets()
            return listOf("Alice", "Bob").map { name ->
                val client = Client("1.20.4")
                packets.filter { it.recipient == name }.forEach(client::receive)
                client.advanceTo(tick.toLong())
                client.actionbar
            }
        }
        run(1, "pause quests")
        run(2, "next news")
        run(4, "pause news")
        assertEquals(listOf("Map for Alice", "Map for Bob"), bars(5))
        run(6, "preview -schedule=news lobby")
        assertEquals(listOf("Lobby guide for Alice", "Map for Bob"), bars(8))
        viewer.send("""{"action":"reload","tick":10}""")
        assertContains(run(11, "schedules").getValue("commandFeedback").jsonPrimitive.content, "news (paused, 38t remaining)")
        run(12, "resume news")
        assertEquals(listOf("Lobby", "Lobby"), bars(49))
        assertEquals(listOf("Lobby guide for Alice", "Lobby guide for Bob"), bars(51))
        val result = viewer.send("""{"action":"start","tick":51}""")
        assertEquals(result, viewer.send("""{"action":"replay"}"""))
    }

    @Test
    fun `Viewer retains silent Announcement controls and private previews with no immediate HUD packet`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("welcome-actionbar.yml").writeText("enabled: false")
        folder.resolve("announcer.yml").writeText(
            """
            enabled: true
            messages:
              event: {actionbar: Ready}
              greeting: {chat: ["Hi %{name}", "Join us"]}
            schedules:
              events:
                interval: 20t
                messages: [{reference: event, actionbar: Local, delay: 6t}]
            """.trimIndent(),
        )
        val viewer = ViewerSession(
            null,
            folder,
            listOf(
                EnvironmentInput.Join("Alice", returning = true),
                EnvironmentInput.Player("Alice", op = true),
                EnvironmentInput.Join("Bob", returning = true),
            ),
            strict = true,
            playbackTicks = 80,
        )
        fun run(tick: Int, line: String) = viewer.send(
            """{"action":"run","tick":$tick,"command":"/tm ann $line","sender":"Alice"}""",
        )
        run(2, "pause -silent events")
        assertContains(run(4, "schedules").getValue("commandFeedback").jsonPrimitive.content, "events (paused, 18t remaining)")
        assertContains(assertFailsWith<IllegalArgumentException> { run(6, "pause missing") }.message.orEmpty(), "Unknown schedule")
        val chat = run(8, "preview greeting")
        assertEquals("Tick 8 · Hi Alice\nJoin us", chat.getValue("commandFeedback").jsonPrimitive.content)
        run(12, "preview -schedule=events event")
        fun actionbar(tick: Int, player: String): String? {
            val client = Client("1.20.4")
            viewer.send("""{"action":"start","tick":$tick}""").packets().filter { it.recipient == player }.forEach(client::receive)
            client.advanceTo(tick.toLong())
            return client.actionbar
        }
        assertEquals(null, actionbar(18, "Alice"))
        assertEquals("Local", actionbar(19, "Alice"))
        assertEquals(null, actionbar(28, "Bob"))
        run(30, "next -silent events")
        val result = viewer.send("""{"action":"start","tick":37}""")
        assertEquals(result, viewer.send("""{"action":"replay"}"""))
        assertEquals("Local", actionbar(37, "Bob"))
    }

    @Test
    fun `Viewer retains silent Countdown changes and reports status even without HUD packets`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        val viewer = ViewerSession(null, folder, strict = true, playbackTicks = 80)
        fun run(tick: Int, line: String) = viewer.send("""{"action":"run","tick":$tick,"command":"$line"}""")
        run(2, "/tm countdown start -silent race 40t")
        run(12, "/tm cd pause race")
        val result = run(20, "/tm cd status race")
        assertContains(result.getValue("commandFeedback").jsonPrimitive.content, "race is paused with 30t")
        assertEquals(result, viewer.send("""{"action":"replay"}"""))
        assertContains(assertFailsWith<IllegalArgumentException> { run(25, "/tm cd pause race") }.message.orEmpty(), "running")
        assertContains(run(30, "/tm cd list").getValue("commandFeedback").jsonPrimitive.content, "race")
    }

    @Test
    fun `Viewer preserves a plugin bar while an operator interrupts a scheduled Boss bar`(@TempDir folder: File) {
        File(System.getProperty("hudExamples"), "boss-bars").copyRecursively(folder)
        val session = ViewerSession(null, folder, strict = true, playbackTicks = 100)
        session.send("""{"action":"environment","tick":1,"changes":[{"type":"player","name":"Alice","pluginBossBar":true}]}""")
        session.send("""{"action":"run","tick":12,"command":"tm bb show Alice stop"}""")
        session.send("""{"action":"run","tick":42,"command":"tm bb hide Alice stop"}""")
        session.send("""{"action":"environment","tick":50,"changes":[{"type":"player","name":"Alice","pluginBossBar":false}]}""")
        fun at(version: String, tick: Int): Client {
            val result = session.send("""{"action":"version","version":"$version","tick":$tick}""")
            val client = Client(version)
            result.packets().filter { it.recipient == "Alice" }.forEach(client::receive)
            client.advanceTo(tick.toLong())
            return client
        }
        for (version in listOf("1.9", "1.20.4")) {
            val stopped = at(version, 20)
            assertEquals(listOf("Quest", "Stop"), stopped.bossBars.map { it.text })
            assertEquals(true, stopped.bossBarEffects.darkenSky)
            val resumed = at(version, 42)
            assertEquals(listOf("Quest", "Race"), resumed.bossBars.map { it.text })
            assertEquals(0.5f, resumed.bossBars.last().progress)
            assertEquals(false, resumed.bossBarEffects.darkenSky)
            assertEquals("Race", at(version, 50).bossBars.single().text)
            assertEquals(emptyList(), at(version, 82).bossBars)
        }
        val legacy = at("1.8.8", 20)
        assertEquals(emptyList(), legacy.bossBars)
        assertEquals("Race", legacy.title)
    }

    @Test
    fun `Viewer replays a shared Countdown beside personal timelines started on different ticks`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("countdowns.yml").writeText(
            """
            countdowns:
              shared: {duration: 80t, start: automatic}
              local: {duration: 80t, start: automatic, scope: player}
            """.trimIndent(),
        )
        folder.resolve("player-list.yml").writeText("header: '%{countdown:shared} %{countdown:local}'")
        val viewer = ViewerSession(null, folder, strict = true, playbackTicks = 80)
        viewer.send("""{"action":"join","tick":15,"name":"Bob"}""")
        for (version in listOf("1.8.8", "1.20.4")) {
            val result = viewer.send("""{"action":"version","version":"$version","tick":42}""")
            assertEquals("00:02 00:02", result.header("Alice"))
            assertEquals("00:02 00:03", result.header("Bob"))
        }
    }

    @Test
    fun `Viewer restores personal ticks while elapsed and absolute clocks diverge after edits`(@TempDir folder: File) {
        File(System.getProperty("hudExamples"), "countdowns").copyRecursively(folder)
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        val viewer = ViewerSession(null, folder, strict = true, playbackTicks = 150)
        fun run(tick: Int, line: String) = viewer.send("""{"action":"run","tick":$tick,"command":"/tm cd $line"}""")
        viewer.send(
            """{"action":"environment","tick":0,"changes":[
            {"type":"server","capacity":20,"tps":20,"lagMillis":50,"serverTime":0}]}""",
        )
        viewer.send("""{"action":"join","tick":20,"name":"Bob"}""")
        viewer.send("""{"action":"environment","tick":22,"changes":[{"type":"disconnect","name":"Alice"}]}""")
        run(25, "pause event")
        run(30, "add event 2s")
        val definitions = folder.resolve("countdowns.yml")
        definitions.writeText(definitions.readText().replace("duration: 10s", "duration: 30s\n    format: s.SSS"))
        viewer.send("""{"action":"reload","tick":35}""")
        run(40, "resume event")
        viewer.send("""{"action":"join","name":"Alice","tick":62}""")
        run(82, "status event")
        for (version in listOf("1.8.8", "1.20.4")) {
            val current = viewer.send("""{"action":"version","version":"$version","tick":82}""")
            assertEquals("Event 5.300 | Doors 00:02", current.header("Alice"))
            assertEquals(current.header("Alice"), current.header("Bob"))
            assertEquals("Round 00:08", current.playerList("Alice").footer)
            assertEquals("Round 00:07", current.playerList("Bob").footer)
            assertEquals("Tick 82 · Countdown event is running with 5300ms remaining.", current.getValue("commandFeedback").jsonPrimitive.content)
            assertEquals(current, viewer.send("""{"action":"replay"}"""))
            val expired = viewer.send("""{"action":"start","tick":138}""")
            assertEquals("Event 0.000 | Doors 00:00", expired.header("Alice"))
            assertEquals("Round 00:06", expired.playerList("Alice").footer)
            assertEquals("Round 00:05", expired.playerList("Bob").footer)
        }
    }

    @Test
    fun `account example replays a changed rank and balance for only one player`(@TempDir folder: File) {
        AccountExample.install(folder)
        val viewer = ViewerSession(
            null,
            folder,
            listOf(EnvironmentInput.Join("Alice"), EnvironmentInput.Join("Bob"), AccountExample.alice),
            integrations = AccountExample.initial,
            strict = true,
            playbackTicks = 80,
        )
        viewer.send(
            """{"action":"environment","tick":30,"changes":[
            {"type":"integrations","balances":{"Alice":1234.565,"Bob":7},"ranks":{"Alice":"senior_builder","Bob":"new_guide"}}]}""",
        )
        for (version in listOf("1.8.8", "1.20.4")) {
            val after = viewer.send("""{"action":"version","version":"$version","tick":60}""")
            val before = viewer.send("""{"action":"start","tick":25}""")
            AccountExample.check(before.playerList("Alice"), before.playerList("Bob"))
            assertEquals("§aNew Guide · $7,00", after.header("Bob"))
            assertEquals(before.header("Alice"), after.header("Alice"))
        }
    }

    @Test
    fun `simulated identity reconnects with a fresh client and keeps the chosen UUID`(@TempDir folder: File) {
        val viewer = viewer(folder, "%{uuid} %{health} %{is-flying}")
        val id = "11111111-2222-4333-8444-555555555555"
        viewer.send(
            """{"action":"environment","tick":5,"changes":[
            {"type":"player","name":"Alice","uuid":"$id","health":5.5,"flying":true}]}""",
        )
        viewer.send("""{"action":"environment","tick":32,"changes":[{"type":"disconnect","name":"Alice"}]}""")
        viewer.send("""{"action":"join","tick":35,"name":"Alice"}""")
        for (version in listOf("1.8", "1.20.4")) {
            val result = viewer.send("""{"action":"version","version":"$version","tick":65}""")
            assertEquals("$id 20 false", result.header("Alice"))
            assertEquals("$id 5.5 true", viewer.send("""{"action":"start","tick":30}""").header("Alice"))
        }
        assertFailsWith<IllegalArgumentException> {
            viewer.send("""{"action":"environment","tick":66,"changes":[{"type":"player","name":"Bob","uuid":"$id"}]}""")
        }
    }

    @Test
    fun `simulated position and biome follow the destination across world changes`(@TempDir folder: File) {
        val viewer = viewer(folder, "%{world} %{dimension} %{biome} %{x} %{y} %{z} %{coordinates} %{x:1} %{yaw} %{pitch} %{direction}")
        viewer.send(
            """{"action":"environment","tick":0,"changes":[
            {"type":"player","name":"Alice","x":-0.2,"y":64.2,"z":1.5,"yaw":90,"pitch":-25.5,"biome":"dark_forest"}]}""",
        )
        viewer.send(
            """{"action":"environment","tick":30,"changes":[
            {"type":"player","name":"Alice","world":"caves","dimension":"nether","biome":"nether_wastes","x":7.5,"y":31,"z":-3.1,"yaw":0,"pitch":20}]}""",
        )
        for (version in listOf("1.20.4", "1.19.3")) {
            val result = viewer.send("""{"action":"version","version":"$version","tick":60}""")
            assertEquals("caves Nether Nether Wastes 7 31 -4 7, 31, -4 7.5 0 20 South", result.header("Alice"))
            assertEquals(
                "world Overworld Dark Forest -1 64 1 -1, 64, 1 -0.2 90 -25.5 West",
                viewer.send("""{"action":"start","tick":25}""").header("Alice"),
            )
        }
    }

    @Test
    fun `simulated movement and game mode change without changing the other player`(@TempDir folder: File) {
        val viewer = viewer(folder, "%{gamemode} %{locale} %{is-flying} %{is-sneaking} %{is-sprinting} %{is-swimming} %{is-op}")
        viewer.send(
            """{"action":"environment","tick":0,"changes":[
            {"type":"player","name":"Alice","gamemode":"creative","locale":"da_dk","flying":true,"sneaking":true,"op":true},
            {"type":"player","name":"Bob","gamemode":"adventure","locale":"de_de"}]}""",
        )
        viewer.send(
            """{"action":"environment","tick":30,"changes":[
            {"type":"player","name":"Alice","gamemode":"survival","locale":"en_us","flying":false,"sneaking":false,"sprinting":true,"swimming":true,"op":false}]}""",
        )
        for (version in listOf("1.20.4", "1.19.3")) {
            val result = viewer.send("""{"action":"version","version":"$version","tick":60}""")
            assertEquals("Survival en_us false false true true false", result.header("Alice"))
            assertEquals("Adventure de_de false false false false false", result.header("Bob"))
            assertEquals("Creative da_dk true true false false true", viewer.send("""{"action":"start","tick":25}""").header("Alice"))
        }
    }

    @Test
    fun `simulated hunger and submersion replay together`(@TempDir folder: File) {
        val viewer = viewer(folder, "%{food} %{food-percentage}% %{saturation} %{exhaustion} %{air}/%{max-air} %{air-percentage}% %{air-seconds}s")
        viewer.send(
            """{"action":"environment","tick":0,"changes":[
            {"type":"player","name":"Alice","food":16,"saturation":3.5,"exhaustion":1.25,"air":240,"maxAir":400}]}""",
        )
        viewer.send("""{"action":"environment","tick":30,"changes":[{"type":"player","name":"Alice","food":8,"air":-9}]}""")
        for (version in listOf("1.8", "1.20.4")) {
            val result = viewer.send("""{"action":"version","version":"$version","tick":60}""")
            assertEquals("8 40% 3.5 1.25 0/400 0% 0s", result.header("Alice"))
            assertEquals("16 80% 3.5 1.25 240/400 60% 12s", viewer.send("""{"action":"start","tick":25}""").header("Alice"))
        }
    }

    @Test
    fun `simulated level transitions preserve total XP until explicitly changed`(@TempDir folder: File) {
        val viewer = viewer(folder, "%{level} %{xp}/%{xp-required} %{xp-remaining} %{xp-percentage}% %{total-xp}")
        viewer.send("""{"action":"environment","tick":0,"changes":[{"type":"player","name":"Alice","level":30,"xpProgress":0.25,"totalXp":900}]}""")
        viewer.send("""{"action":"environment","tick":30,"changes":[{"type":"player","name":"Alice","level":31,"xpProgress":0}]}""")
        for (version in listOf("1.8", "1.20.4")) {
            assertEquals("31 0/121 121 0% 900", viewer.send("""{"action":"version","version":"$version","tick":60}""").header("Alice"))
            assertEquals("30 28/112 84 25% 900", viewer.send("""{"action":"start","tick":25}""").header("Alice"))
        }
    }

    private fun ViewerSession.send(json: String) = submit(Json.parseToJsonElement(json).jsonObject)

    @Test
    fun `the full player status example replays a level change and a dive for only Alice`(@TempDir folder: File) {
        File(System.getProperty("hudExamples"), "player-status").copyRecursively(folder)
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        val viewer = ViewerSession(
            null,
            folder,
            listOf(EnvironmentInput.Join("Alice"), EnvironmentInput.Join("Bob")),
            strict = true,
            playbackTicks = 80,
        )
        viewer.send(
            """{"action":"environment","tick":0,"changes":[
            {"type":"player","name":"Alice","health":24.75,"maxHealth":32,"absorption":4,"level":30,"xpProgress":0.25,"totalXp":900,
             "food":16,"saturation":3.5,"exhaustion":1.25,"air":240,"maxAir":400,"gamemode":"creative","locale":"da_dk","flying":true,
             "op":true,"x":-0.2,"y":64.2,"z":1.5,"yaw":90,"pitch":-25.5,"biome":"forest"},
            {"type":"player","name":"Bob","health":20,"maxHealth":20,"absorption":1,"level":1,"xpProgress":0,"totalXp":7,
             "food":20,"saturation":5,"exhaustion":0,"air":300,"maxAir":300,"gamemode":"adventure","locale":"de_de","sneaking":true,
             "world":"caves","dimension":"nether","x":2.5,"y":30,"z":-3.5,"yaw":180,"pitch":10,"biome":"desert"}]}""",
        )
        viewer.send(
            """{"action":"environment","tick":30,"changes":[
            {"type":"player","name":"Alice","health":8,"level":31,"xpProgress":0,"food":8,"air":-9,"gamemode":"survival",
             "flying":false,"sprinting":true,"swimming":true,"x":-1.2,"y":60,"biome":"ocean"}]}""",
        )

        for (version in listOf("1.8.8", "1.20.4")) {
            val after = viewer.send("""{"action":"version","version":"$version","tick":60}""")
            val before = viewer.send("""{"action":"start","tick":25}""")
            val idle = if (version == "1.8.8") "Unknown" else "false"
            val diving = if (version == "1.8.8") "Unknown" else "true"
            fun checkDisplay(result: JsonObject, name: String, header: String, footer: String) {
                val list = result.playerList(name)
                assertEquals(header.trimIndent(), list.header, "$name $version")
                assertEquals(footer.trimIndent(), list.footer, "$name $version")
            }
            checkDisplay(
                before,
                "Alice",
                """
                HP 24.8/32 (77.34%) +4 absorption
                Hearts 12.38/16
                Lv. 30 · 28/112 XP (25%) · 84 left · Total 900
                Food 16 (80%) · Saturation 3.5 · Exhaustion 1.25
                Air 240/400 ticks (60%) · 12s
            """,
                """
                CREATIVE · da_dk · OP true
                Flying true · Sneaking false · Sprinting false · Swimming $idle
                Overworld · forest · West · Yaw 90° · Pitch -25.5°
                Block -1, 64, 1 · Position -0.2, 64.2, 1.5
                10920508-d5d8-3eed-93d2-92f193afe7d7
            """,
            )
            checkDisplay(
                after,
                "Alice",
                """
                HP 8/32 (25%) +4 absorption
                Hearts 4/16
                Lv. 31 · 0/121 XP (0%) · 121 left · Total 900
                Food 8 (40%) · Saturation 3.5 · Exhaustion 1.25
                Air 0/400 ticks (0%) · 0s
            """,
                """
                SURVIVAL · da_dk · OP true
                Flying false · Sneaking false · Sprinting true · Swimming $diving
                Overworld · ocean · West · Yaw 90° · Pitch -25.5°
                Block -2, 60, 1 · Position -1.2, 60, 1.5
                10920508-d5d8-3eed-93d2-92f193afe7d7
            """,
            )
            for (result in listOf(before, after)) {
                checkDisplay(
                    result,
                    "Bob",
                    """
                HP 20/20 (100%) +1 absorption
                Hearts 10/10
                Lv. 1 · 0/9 XP (0%) · 9 left · Total 7
                Food 20 (100%) · Saturation 5 · Exhaustion 0
                Air 300/300 ticks (100%) · 15s
            """,
                    """
                ADVENTURE · de_de · OP false
                Flying false · Sneaking true · Sprinting false · Swimming $idle
                Nether · desert · North · Yaw 180° · Pitch 10°
                Block 2, 30, -4 · Position 2.5, 30, -3.5
                faa5dca3-c3d4-354b-ae1b-dde9e5a14b3b
            """,
                )
            }
        }
    }

    private fun JsonObject.header(name: String) = playerList(name).header

    private fun JsonObject.playerList(name: String) = Client(getValue("version").jsonPrimitive.content).apply {
        playerListOpen = true
        packets().filter { it.recipient == name }.forEach { receive(it) }
    }.playerList!!

    private fun viewer(folder: File, header: String): ViewerSession {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("player-list.yml").writeText("header: '$header'\nupdateIntervalMilliseconds: 50")
        return ViewerSession(
            null,
            folder,
            listOf(EnvironmentInput.Join("Alice"), EnvironmentInput.Join("Bob")),
            strict = true,
            playbackTicks = 80,
        )
    }

    @Test
    fun `simulated damage and maximum health replay independently for each player`(@TempDir folder: File) {
        val viewer = viewer(folder, "%{health}/%{max-health} %{hearts}/%{max-hearts} %{health-percentage}% +%{absorption}")
        viewer.send("""{"action":"environment","tick":0,"changes":[{"type":"player","name":"Alice","health":24.5,"maxHealth":35,"absorption":4.5}]}""")
        viewer.send("""{"action":"environment","tick":30,"changes":[{"type":"player","name":"Alice","health":8.75}]}""")
        for (version in listOf("1.20.4", "1.19.3")) {
            val result = viewer.send("""{"action":"version","version":"$version","tick":60}""")
            assertEquals("8.75/35 4.38/17.5 25% +4.5", result.header("Alice"))
            assertEquals("20/20 10/10 100% +0", result.header("Bob"))
            assertEquals("24.5/35 12.25/17.5 70% +4.5", viewer.send("""{"action":"start","tick":25}""").header("Alice"))
        }
    }

    @Test
    fun `the shipped background is opt in and visible during the Welcome delay`(@TempDir folder: File) {
        ConfigurationManager({ javaClass.classLoader.getResourceAsStream(it) }, folder.toPath())
        fun viewer() = ViewerSession(
            null,
            folder,
            listOf(
                EnvironmentInput.Join("Alice"),
                EnvironmentInput.Player("Alice", ping = 33),
                EnvironmentInput.Join("Bob", world = "world_nether"),
                EnvironmentInput.Player("Bob", ping = 56),
                EnvironmentInput.Join("Carol", world = "world_the_end"),
            ),
            strict = true,
            playbackTicks = 25,
        )

        fun ViewerSession.view(name: String, tick: Int) = Client("1.20.4").apply {
            submit(
                buildJsonObject {
                    put("action", "start")
                    put("tick", tick)
                },
            ).packets()
                .filter { it.recipient == name }.forEach { receive(it) }
        }.actionbar

        val fresh = viewer()
        assertEquals("Welcome to My Server", fresh.view("Alice", 25))
        val file = folder.resolve("actionbar.yml")
        file.writeText(file.readText().replaceFirst("enabled: false", "enabled: true"))
        val enabled = viewer()
        assertEquals("§bAlice§r §7|§r §f33ms", enabled.view("Alice", 5))
        assertEquals("§cThe Nether§r §7|§r §f56ms", enabled.view("Bob", 5))
        assertEquals("Welcome to My Server", enabled.view("Carol", 25))
        assertEquals("Welcome to My Server", enabled.view("Alice", 25))
    }

    @Test
    fun `a fresh Sidebar can load the two column example and keep it through a failed reload`(@TempDir folder: File) {
        ConfigurationManager({ javaClass.classLoader.getResourceAsStream(it) }, folder.toPath())
        val file = folder.resolve("sidebar.yml")
        val viewer = ViewerSession(
            null,
            folder,
            listOf(
                EnvironmentInput.Join("Alice", world = "world_nether"),
                EnvironmentInput.Player("Alice", ping = 24),
            ),
            strict = true,
        )
        fun view(version: String, tick: Int) = Client(version).apply {
            viewer.submit(
                buildJsonObject {
                    put("action", "version")
                    put("version", version)
                    put("tick", tick)
                },
            ).packets().forEach { receive(it) }
        }.sidebar!!
        val fresh = view("1.20.4", 5)
        assertEquals("§bAlice", fresh.rows[2].text)
        assertEquals(null, fresh.rows[2].score)

        fun edit(text: String, tick: Int) = viewer.submit(
            buildJsonObject {
                put("action", "reload")
                put("tick", tick)
                put("name", file.name)
                put("original", file.readText())
                put("text", text)
            },
        )
        val design = File(System.getProperty("hudExamples"), "columns/sidebar.yml").readText()
        edit(design, 5)
        val modern = Sidebar(
            "§cThe Nether",
            listOf(
                SidebarRow("§7Player", 4, "§bAlice"),
                SidebarRow("§7Ping", 3, "§a24ms"),
                SidebarRow("§7Rank", 2, "§6§l2"),
                SidebarRow("", null),
                SidebarRow("", 0, "§eplay.example.com"),
            ),
        )
        assertEquals(modern, view("1.20.4", 10))
        val bad = design.replace("world_nether:", "world_nether:\n    scoreStyle: points")
        val failure = assertFailsWith<IllegalStateException> { edit(bad, 10) }
        assertContains(failure.message.orEmpty(), "worlds.world_nether.scoreStyle")
        assertEquals(design, file.readText())
        assertEquals(modern, view("1.20.4", 15))
        assertEquals(
            Sidebar(
                "§cThe Nether",
                listOf(
                    SidebarRow("§7Player§r §bAlice", 4),
                    SidebarRow("§7Latency§r §a24ms", 3),
                    SidebarRow("§7Rank", 2),
                    SidebarRow("", 1),
                    SidebarRow("§eplay.example.com", 0),
                ),
            ),
            view("1.20.2", 15),
        )
    }

    @Test
    fun `the Viewer preserves the migrated Sidebar through preview and both conversion workflows`(@TempDir folder: File) {
        val legacy = folder.resolve("config.yml")
        legacy.writeText(
            """
            config-version: 7
            scoreboard:
              title: "&6Ravenhold"
              lines: ["&7Online: &f%{online}", "", "&f%{name}"]
              disabled-worlds: [world_the_end]
            """.trimIndent(),
        )
        ConfigurationManager({ javaClass.classLoader.getResourceAsStream(it) }, folder.toPath())
        val file = folder.resolve("sidebar.yml")
        val migrated = file.readText()
        assertContains(migrated, "content:")
        assertEquals(legacy.readText(), folder.resolve("config.yml.legacy-backup").readText())

        fun checkViews() {
            val viewer = ViewerSession(
                null,
                folder,
                listOf(
                    EnvironmentInput.Join("Alice"),
                    EnvironmentInput.Join("Bob", world = "world_the_end"),
                ),
                strict = true,
                playbackTicks = 5,
            )
            for (version in listOf("1.20.2", "1.20.4")) {
                val packets = viewer.submit(
                    buildJsonObject {
                        put("action", "version")
                        put("version", version)
                        put("tick", 5)
                    },
                ).packets()
                fun sidebar(name: String) = Client(version).apply {
                    packets.filter { it.recipient == name }.forEach { receive(it) }
                }.sidebar
                assertEquals(
                    Sidebar(
                        "§6Ravenhold",
                        listOf(
                            SidebarRow("§fAlice", 2),
                            SidebarRow("", 1),
                            SidebarRow("§7Online: §f2", 0),
                        ),
                    ),
                    sidebar("Alice"),
                )
                assertEquals(null, sidebar("Bob"))
            }
        }

        checkViews()
        val preview = convertSidebarOffline(folder.toPath())
        assertEquals(migrated, file.readText())
        val applied = convertSidebarOffline(folder.toPath(), apply = true)
        assertEquals(0, applied.exitCode, applied.errors.toString())
        assertEquals(preview.sidebarConversion?.proposed, file.readText())
        checkViews()

        // HUD Designer's manual Ravenhold conversion, retaining the disabled world.
        file.writeText(
            """
            title: "&6Ravenhold"
            rows: ["&f%{name}", "", "&7Online: &f%{online}"]
            showScores: true
            worlds:
              world_the_end:
                enabled: false
            """.trimIndent(),
        )
        checkViews()
    }

    @Test
    fun `a duration replacement can supersede an expiry on the same tick`(@TempDir folder: File) {
        val viewer = ViewerSession(null, folder)
        fun show(tick: Int, message: String) = viewer.submit(
            buildJsonObject {
                put("action", "run")
                put("tick", tick)
                put("command", "tm amsg -duration=5t Alice $message")
            },
        )
        show(0, "First")
        val replacement = show(5, "Second")
        val client = Client("1.20.4")
        replacement.packets().forEach { client.receive(it) }
        assertEquals("Second", client.actionbar)
    }

    @Test
    fun `Actionbar handoff from delayed Welcome to scheduled reward restores live animation without a clear`(@TempDir folder: File) {
        File(System.getProperty("hudExamples"), "actionbar").copyRecursively(folder)
        ConfigurationManager({ javaClass.classLoader.getResourceAsStream(it) }, folder.toPath())
        val viewer = ViewerSession(
            null,
            folder,
            listOf(EnvironmentInput.Join("Alice", returning = true)),
            strict = true,
            playbackTicks = 210,
        )
        viewer.send("""{"action":"environment","tick":30,"changes":[{"type":"player","name":"Alice","ping":33}]}""")
        viewer.send("""{"action":"run","tick":50,"command":"tm amsg Alice Native"}""")
        viewer.send("""{"action":"environment","tick":60,"changes":[{"type":"player","name":"Alice","world":"arena"}]}""")
        viewer.send("""{"action":"run","tick":120,"command":"tm amsg -duration=2s -expiration=fade Alice Fade"}""")
        for (version in listOf("1.8.8", "1.20.4")) {
            val result = viewer.send("""{"action":"version","version":"$version","tick":201}""")
            val client = Client(version)
            val frames = mutableListOf<Pair<Long, String>>()
            val packets = result.packets().groupBy { it.tick }
            for (tick in 0L..201L) {
                for (packet in packets[tick].orEmpty()) {
                    if (client.receive(packet) is ActionbarPacket) {
                        frames += tick to checkNotNull(client.actionbar) { "Unexpected clear at tick $tick" }
                    }
                }
                client.advanceTo(tick)
                if (tick in 1L..46L) assertEquals(1.0, client.actionbarOpacity, "$version tick $tick")
                if (tick in 23L..46L) assertEquals("Double XP", client.title)
                if (tick == 101L || tick == 191L) assertEquals(0.5, client.actionbarOpacity)
            }
            assertEquals(
                listOf(
                    1L to "Ping 0 ms", 11L to "Welcome back, Alice", 21L to "Bonus for Alice",
                    41L to "Bonus for Alice", 46L to "world · 33 ms", 51L to "Native",
                    111L to "Arena · 33 ms", 121L to "Fade", 141L to "Fade", 201L to "Arena · 33 ms",
                ),
                frames,
                version,
            )
        }
    }

    @Test
    fun `Viewer suspension silences refreshes and expires on disconnect`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("welcome-actionbar.yml").writeText("enabled: false")
        folder.resolve("actionbar.yml").writeText("enabled: true\ntext: Lobby")
        val viewer = ViewerSession(
            null,
            folder,
            listOf(EnvironmentInput.Join("Alice", returning = true)),
            strict = true,
            playbackTicks = 120,
        )
        fun suspendAt(tick: Int, suspended: Boolean) = viewer.send(
            """{"action":"environment","tick":$tick,
            "changes":[{"type":"player","name":"Alice","actionbarSuspended":$suspended}]}""",
        )
        suspendAt(2, true)
        viewer.send("""{"action":"run","tick":3,"command":"tm amsg -duration=5t Alice Expired"}""")
        viewer.send("""{"action":"reload","tick":5}""")
        val invalid = assertFailsWith<IllegalArgumentException> {
            viewer.send("""{"action":"run","tick":6,"command":"tm amsg -duration=0 Alice Invalid"}""")
        }
        assertContains(invalid.message.orEmpty(), "-duration=0")
        suspendAt(72, false)
        suspendAt(73, true)
        viewer.send("""{"action":"run","tick":73,"command":"tm amsg -persistent Alice Hidden"}""")
        suspendAt(74, false)
        suspendAt(74, true)
        viewer.send("""{"action":"environment","tick":74,"changes":[{"type":"disconnect","name":"Alice"}]}""")
        viewer.send("""{"action":"join","tick":75,"name":"Alice"}""")
        for (version in listOf("1.8.8", "1.20.4")) {
            val result = viewer.send("""{"action":"version","version":"$version","tick":97}""")
            val client = Client(version)
            val frames = result.packets().mapNotNull { packet ->
                (client.receive(packet) as? ActionbarPacket)?.let { packet.tick to it.text }
            }
            assertEquals(
                listOf(
                    1L to "Lobby",
                    72L to "Lobby",
                    74L to "Hidden",
                    76L to "Lobby",
                    96L to "Lobby",
                ),
                frames,
            )
            assertEquals("Lobby", client.actionbar)
        }
    }

    @Test
    fun `the Viewer restores the destination background after a replacement expires`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("welcome-actionbar.yml").writeText("enabled: false\nfirstJoin: {enabled: false}\nworlds: {}")
        folder.resolve("actionbar.yml").writeText(
            """
            enabled: true
            text: "Lobby"
            worlds:
              arena:
                text: "Arena %{ping}"
            """.trimIndent(),
        )
        val viewer = ViewerSession(null, folder, strict = true, playbackTicks = 20)
        fun submit(json: String) = viewer.submit(Json.parseToJsonElement(json).jsonObject)
        submit("""{"action":"run","tick":2,"command":"tm amsg -duration=5t Alice Reward"}""")
        submit("""{"action":"run","tick":4,"command":"tm amsg -duration=10t Alice Maintenance"}""")
        submit("""{"action":"environment","tick":6,"changes":[{"type":"player","name":"Alice","world":"arena","ping":33}]}""")
        for (version in listOf("1.8.8", "1.20.4")) {
            val packets = submit("""{"action":"version","version":"$version","tick":15}""").packets()
            fun at(tick: Long) = Client(version).apply {
                packets.filter { it.recipient == "Alice" && it.tick <= tick }.forEach { receive(it) }
                advanceTo(tick)
            }.actionbar
            assertEquals("Lobby", at(1))
            assertEquals("Reward", at(3))
            assertEquals("Maintenance", at(14))
            assertEquals("Arena 33", at(15))
        }
    }

    @Test
    fun `first and destination Welcomes replace intervening messages only when due`(@TempDir folder: File) {
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        folder.resolve("actionbar.yml").writeText("enabled: false")
        folder.resolve("welcome-actionbar.yml").writeText(
            """
            firstJoin: {title: First, delayMilliseconds: 200, duration: 5t}
            worlds:
              world: {title: Returning, delayMilliseconds: 0}
              arena: {title: Arena, delayMilliseconds: 200, duration: 1s}
            """.trimIndent(),
        )
        val viewer = ViewerSession(null, folder, listOf(EnvironmentInput.Join("Alice")), strict = true, playbackTicks = 40)
        fun submit(json: String) = viewer.submit(Json.parseToJsonElement(json).jsonObject)
        submit("""{"action":"run","tick":1,"command":"tm amsg -persistent Alice Loading"}""")
        submit("""{"action":"run","tick":11,"command":"tm amsg -persistent Alice Reward"}""")
        submit("""{"action":"environment","tick":12,"changes":[{"type":"player","name":"Alice","world":"arena"}]}""")
        for (version in listOf("1.8.8", "1.20.4")) {
            val packets = submit("""{"action":"version","version":"$version","tick":37}""").packets()
            fun at(tick: Long) = Client(version).apply {
                packets.filter { it.recipient == "Alice" && it.tick <= tick }.forEach { receive(it) }
                advanceTo(tick)
            }.actionbar
            assertEquals("Loading", at(4))
            assertEquals("First", at(5))
            assertEquals(null, at(10))
            assertEquals("Reward", at(16))
            assertEquals("Arena", at(17))
            assertEquals("Arena", at(36))
            assertEquals(null, at(37))
        }
    }

    @Test
    fun `the Viewer replays both duration clocks at the same instant across versions`(@TempDir folder: File) {
        folder.resolve("welcome-actionbar.yml").writeText(
            """
            duration: 20
            firstJoin:
              duration: "20"
            worlds:
              lobby:
                duration: 1s
            """.trimIndent(),
        )
        val viewer = ViewerSession(
            null,
            folder,
            listOf(
                EnvironmentInput.Server(20, 10, 0, 0),
                EnvironmentInput.Join("Alice"),
                EnvironmentInput.Join("Bob"),
            ),
        )
        for (command in listOf("tm amsg -duration=20 Alice Ticks", "tm actionbar msg -duration=1s Bob Elapsed")) {
            viewer.submit(
                buildJsonObject {
                    put("action", "run")
                    put("command", command)
                    put("tick", 0)
                },
            )
        }
        fun replay(version: String) = viewer.submit(
            buildJsonObject {
                put("action", "version")
                put("version", version)
                put("tick", 11)
            },
        )
        val modern = replay("1.20.4")
        for (response in listOf(modern, replay("1.8.8"))) {
            assertEquals(null, response["warning"])
            assertEquals(100L, response.getValue("tickDurations").jsonObject.getValue("0").jsonPrimitive.long)
            fun visible(name: String) = Client(response.getValue("version").jsonPrimitive.content).apply {
                response.packets().filter { it.recipient == name }.forEach { receive(it) }
            }.actionbar
            assertEquals("Ticks", visible("Alice"))
            assertEquals(null, visible("Bob"))
        }
        assertEquals(modern, replay("1.20.4"))
    }

    @Test
    fun `the Viewer reports the same duration errors on reload and command submission`(@TempDir folder: File) {
        val viewer = ViewerSession(null, folder)
        val file = folder.resolve("welcome-actionbar.yml")
        val original = file.readText()
        for ((input, reason) in mapOf("1s10t" to "ticks or elapsed", "1month" to "w, d, h, m, s or ms", "0" to "positive")) {
            val reload = assertFailsWith<IllegalStateException> {
                viewer.submit(
                    buildJsonObject {
                        put("action", "reload")
                        put("name", file.name)
                        put("original", original)
                        put("text", "firstJoin:\n  duration: $input")
                    },
                )
            }
            assertContains(reload.message.orEmpty(), "firstJoin.duration")
            assertContains(reload.message.orEmpty(), reason)
            assertEquals(original, file.readText())
            val command = assertFailsWith<IllegalArgumentException> {
                viewer.submit(
                    buildJsonObject {
                        put("action", "run")
                        put("command", "tm actionbar msg -duration=$input Alice Test")
                    },
                )
            }
            assertContains(command.message.orEmpty(), "-duration=$input")
            assertContains(command.message.orEmpty(), reason)
        }
    }

    @Test
    fun `restoring only the missing Ravenhold animation repairs the Player list header`(@TempDir folder: File) {
        val example = File(System.getProperty("hudExamples"), "ravenhold")
        example.resolve("player-list.yml").copyTo(folder.resolve("player-list.yml"))
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        fun onJoin() = Client("1.20.4").apply {
            playerListOpen = true
            val replay = ViewerSession(null, folder).submit(buildJsonObject { put("action", "start") })
            replay.packets().filter { it.tick <= 10 }.forEach { receive(it) }
        }.playerList!!

        val broken = ViewerSession(null, folder).send("""{"action":"start"}""").getValue("warning").jsonPrimitive.content
        assertContains(broken, "player-list.yml")
        assertContains(broken, "animations/ravenhold.txt")
        val asset = "animations/ravenhold.txt"
        example.resolve(asset).copyTo(folder.resolve(asset))
        val repaired = onJoin()
        assertEquals("§6Ravenhold", repaired.header)
        assertContains(repaired.footer, "Online:")
    }

    @Test
    fun `Ravnborg greets Danish players with a short hint followed by a Title`(@TempDir folder: File) {
        File(System.getProperty("hudExamples"), "designs/ravnborg").copyRecursively(folder)
        val viewer = ViewerSession(
            null,
            folder,
            listOf(
                EnvironmentInput.Join("Alice", returning = false),
                EnvironmentInput.Join("Bob", returning = true),
            ),
        )
        val result = viewer.submit(
            buildJsonObject {
                put("action", "replay")
                put("tick", 140)
            },
        )
        assertEquals(null, result["warning"])
        val packets = result.packets()
        fun at(name: String, tick: Long) = Client("1.20.4").apply {
            playerListOpen = true
            packets.filter { it.recipient == name && it.tick <= tick }.forEach { receive(it) }
            advanceTo(tick)
        }

        val first = at("Alice", 20)
        assertEquals("§fByg et ly før mørket falder på.", first.actionbar)
        assertEquals("§fPorten står åben.", at("Bob", 10).actionbar)
        assertEquals("§6Ravnborg", first.sidebar?.title)
        assertEquals(listOf("Alice", "", "I riget: 2"), first.sidebar?.rows?.map { it.text.replace(Regex("§."), "") })
        assertEquals("§7Verden: §fworld", first.playerList?.footer)
        assertEquals("§6> §fRavnborg §6<", first.playerList?.header)

        assertEquals(null, at("Bob", 19).title)
        assertEquals("§fVelkommen igen, Bob", at("Bob", 33).subtitle)
        assertEquals(null, at("Bob", 55).title)
        assertEquals(null, at("Alice", 59).title)
        val later = at("Alice", 73)
        assertEquals(null, later.actionbar)
        assertEquals("§6Ravnborg", later.title)
        assertEquals("§fVelkommen, Alice", later.subtitle)
        assertEquals("§e> §fRavnborg §e<", later.playerList?.header)
        assertEquals("§6Ravnborg", at("Alice", 100).title)
        val end = at("Alice", 140)
        assertEquals(null, end.title)
        assertEquals(first.playerList?.header, end.playerList?.header)
    }

    @Test
    fun `Ravenhold preserves a blank row below the player and animates the Player list across versions`() {
        val examples = File(System.getProperty("hudExamples"))
        val folder = createTempDirectory().toFile()
        try {
            examples.resolve("ravenhold").copyRecursively(folder)
            folder.resolve("advanced.yml").writeText("usingConfig: true")
            checkRavenhold(ViewerSession(null, folder), "Online: 1")

            examples.resolve("ravenhold-vault/sidebar.yml").copyTo(folder.resolve("sidebar.yml"), overwrite = true)
            val economy = IntegrationResponses(balances = mapOf("Alice" to 81.0))
            checkRavenhold(ViewerSession(null, folder, integrations = economy), "Coins: 81")
        } finally {
            folder.deleteRecursively()
        }
    }

    private fun checkRavenhold(viewer: ViewerSession, bottom: String) {
        for (version in listOf("1.20.4", "1.8.8")) {
            val replay = viewer.submit(
                buildJsonObject {
                    put("action", "version")
                    put("version", version)
                    put("tick", 77)
                },
            )
            val client = Client(version).apply { playerListOpen = true }
            val headers = replay.packets().mapNotNull {
                client.receive(it)
                client.playerList?.header
            }
            val visible = headers.filter { it.isNotBlank() }
            assertEquals("§6Ravenhold", visible.first())
            assertEquals("§6Ravenhold", visible.last())
            assertEquals(setOf("Ravenhold"), visible.map { it.replace(Regex("§."), "") }.toSet())
            val highlights = visible.mapNotNull { Regex("§f(.)").find(it)?.groupValues?.get(1) }
            assertEquals("Ravenhold", highlights.distinct().joinToString(""))
            assertEquals("§6Ravenhold", client.sidebar?.title)
            assertEquals(
                listOf("Alice", "", bottom),
                client.sidebar?.rows?.map { it.text.replace(Regex("§."), "") },
            )
        }
    }

    @Test
    fun browserSampleReplaysTheSameWelcomeWithVersionSpecificPackets() {
        val samples = sampleReplays()
        assertEquals(titleTargets.map { it.version }.toSet(), samples.keys)
        for ((version, titleId) in mapOf("1.8.8" to 0x45, "1.20.4" to 0x63)) {
            val result = samples.getValue(version).jsonObject
            val client = Client(version)
            val packets = result.packets().filter { it.recipient == "Alice" && it.tick <= 22 }
            val decoded = packets.map { it.id to client.receive(it) }
            assertEquals(titleId, decoded.single { it.second is TitlePacket.Title }.first)
            client.advanceTo(22)
            assertEquals("§6Ravenhold", client.title)
            assertEquals("Welcome, Alice", client.subtitle)
            assertEquals(1.0, client.opacity)
            assertEquals("Guide · 81 coins", client.actionbar)
        }
    }

    @Test
    fun `rewinding before a command allows a replacement with the same packet count`() {
        val folder = createTempDirectory().toFile()
        try {
            val session = ViewerSession("Hello", folder)
            fun run(tick: Int, text: String) = session.submit(
                buildJsonObject {
                    put("action", "run")
                    put("tick", tick)
                    put("command", "tm actionbar msg Alice $text")
                },
            )
            run(10, "Before")
            val replacement = run(9, "After")
            val client = Client("1.20.4")
            replacement.packets().forEach { client.receive(it) }
            assertEquals("After", client.actionbar)
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun reproduceTitleMismatch() {
        fun run(line: String) = scenario("1.8.8", roster = true) {
            join("Alice")
            command(line)
            advanceTo(1)
        }
        val action = "/tm title msg Alice World<nl>One"
        val trace = run(action)
        val expected = run("/tm title msg Alice Hello<nl>One")
        val failure = assertFailsWith<AssertionError> { trace.assertMatches(expected, action) }
        assertContains(failure.message.orEmpty(), action)
        assertContains(failure.message.orEmpty(), "1.8.8 (legacy-direct-nms-v1_8_R3) packet #3")
        assertContains(failure.message.orEmpty(), "expected tick 1 Alice 0x45 00072248656c6c6f22")
        assertContains(failure.message.orEmpty(), "got tick 1 Alice 0x45 000722576f726c6422")

        val folder = createTempDirectory().toFile()
        try {
            val viewer = ViewerSession("World<nl>One", folder)
            val snapshot = viewer.submit(
                buildJsonObject {
                    put("action", "version")
                    put("version", "1.8.8")
                    put("tick", 1)
                },
            )
            val replay = Trace(
                snapshot.getValue("version").jsonPrimitive.content,
                snapshot.getValue("adapter").jsonPrimitive.content,
                snapshot.packets(),
                snapshot.getValue("tick").jsonPrimitive.long,
            )
            replay.assertMatches(trace)
            val client = replay.client("Alice")
            assertEquals("World", client.title)
            assertEquals("One", client.subtitle)
            assertEquals(0.0, client.opacity)
            client.advanceTo(11)
            assertEquals(0.5, client.opacity)
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `the viewer replays integration responses and restores unavailable services`() {
        val folder = createTempDirectory().toFile()
        try {
            folder.resolve("advanced.yml").writeText("usingConfig: false\nusingBungeeCord: true")
            val viewer = ViewerSession("Hello", folder)
            fun submit(json: String) = viewer.submit(Json.parseToJsonElement(json).jsonObject)
            submit("""{"action":"join","name":"Bob"}""")
            submit("""{"action":"environment","tick":6,"changes":[{"type":"integrations","balances":{"Alice":81,"Bob":7},"ranks":{"Alice":"Guide","Bob":"Guest"},"lobbyCount":31}]}""")
            fun message(name: String) = submit(
                """{"action":"run","command":"tm msg $name %hud_rank% %{balance}<nl>%{online:lobby}"}""",
            )
            message("Alice")
            val result = message("Bob")
            val snapshot = result.getValue("environment").jsonObject.getValue("6").jsonObject
            assertEquals(31, snapshot.getValue("integrations").jsonObject.getValue("lobbyCount").jsonPrimitive.int)
            for ((player, title) in listOf("Alice" to "Guide 81", "Bob" to "Guest 7")) {
                val client = Client("1.20.4")
                result.packets().filter { it.recipient == player }.forEach { client.receive(it) }
                assertEquals(title, client.title)
                assertEquals("31", client.subtitle)
            }
            submit("""{"action":"version","version":"1.8.8"}""")
            assertEquals(result, submit("""{"action":"version","version":"1.20.4"}"""))
            submit("""{"action":"environment","changes":[{"type":"integrations"}]}""")
            val client = Client("1.20.4")
            message("Alice").packets().filter { it.recipient == "Alice" }.forEach { client.receive(it) }
            assertEquals("%hud_rank% no-econ", client.title)
            assertEquals("0", client.subtitle)
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `a compatible override persists on replay and clears on a switch to an incompatible target`() {
        val folder = createTempDirectory().toFile()
        try {
            val session = ViewerSession("Hello", folder)
            fun select(adapter: String?) = session.submit(
                buildJsonObject {
                    put("action", "adapter")
                    put("adapter", adapter)
                },
            )
            for ((version, direct) in mapOf("1.20.2" to "nms-v1_20_R2", "1.20.4" to "nms-v1_20_R3")) {
                val automatic = session.submit(
                    buildJsonObject {
                        put("action", "version")
                        put("version", version)
                        put("tick", 7)
                    },
                )
                assertEquals("bukkit-api", automatic.getValue("adapter").jsonPrimitive.content)
                assertEquals(listOf("bukkit-api", direct), automatic.getValue("adapters").jsonArray.map { it.jsonPrimitive.content })
                val forced = select(direct)
                assertEquals("bukkit-api", forced.getValue("automatic").jsonPrimitive.content)
                assertEquals(direct, forced.getValue("adapter").jsonPrimitive.content)
                val title = helloReferences.single { it.version == version && it.adapter == direct }.packets[1]
                val packet = forced.packets().single { it.id == title.take(2).toInt(16) }
                assertEquals(title.drop(2), packet.payload.toHexString())
                assertEquals(forced, session.submit(buildJsonObject { put("action", "replay") }))
                assertEquals(automatic, select(null))
            }
            select("nms-v1_20_R3")
            val legacy = session.submit(
                buildJsonObject {
                    put("action", "version")
                    put("version", "1.8.8")
                },
            )
            assertEquals("legacy-direct-nms-v1_8_R3", legacy.getValue("adapter").jsonPrimitive.content)
            assertEquals(JsonNull, legacy["override"])
            assertEquals(listOf("legacy-direct-nms-v1_8_R3"), legacy.getValue("adapters").jsonArray.map { it.jsonPrimitive.content })
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `a replay uses the animation in effect when each command ran`() {
        val folder = createTempDirectory().toFile()
        try {
            val animation = folder.resolve("animations/greeting.txt")
            animation.parentFile.mkdirs()
            animation.writeText("[0;20;0]Before")
            val session = ViewerSession("\${greeting}", folder)
            animation.writeText("[0;20;0]After")
            session.submit(buildJsonObject { put("action", "reload") })
            assertEquals("After", session.greeting())
            animation.writeText("[0;20;0]Unrelated")
            val replay = session.submit(
                buildJsonObject {
                    put("action", "version")
                    put("version", "1.8.8")
                },
            )
            val client = Client("1.8.8")
            val titles = replay.packets().map { client.receive(it) }.filterIsInstance<TitlePacket.Title>()
            assertEquals(listOf("Before", "After"), titles.map { it.text }.filter { it.isNotEmpty() })
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun `switching away and back mid fade replays only the inputs up to that instant`() {
        val folder = createTempDirectory().toFile()
        try {
            val session = ViewerSession("Hello", folder)
            session.submit(
                buildJsonObject {
                    put("action", "join")
                    put("tick", 6)
                    put("name", "Bob")
                },
            )
            session.submit(
                buildJsonObject {
                    put("action", "run")
                    put("tick", 9)
                    put("command", "tm msg -fadein=4 -stay=2 -fadeout=6 Bob New<nl>Hi")
                },
            )
            fun switch(version: String, tick: Int) = session.submit(
                buildJsonObject {
                    put("action", "version")
                    put("version", version)
                    put("tick", tick)
                },
            )
            val beforeJoin = switch("1.8.8", 5)
            assertEquals(listOf("Alice"), beforeJoin.getValue("players").jsonArray.map { it.jsonPrimitive.content })
            val legacy = switch("1.8.8", 12)
            val modern = switch("1.20.4", 12)
            for ((response, titleId) in listOf(legacy to 0x45, modern to 0x63)) {
                val client = Client(response.getValue("version").jsonPrimitive.content)
                val packets = response.packets().filter { it.recipient == "Bob" }
                packets.forEach { client.receive(it) }
                client.advanceTo(response.getValue("tick").jsonPrimitive.long)
                client.playerListOpen = true
                assertEquals(listOf("Alice", "Bob"), client.playerList!!.columns.single().map { it.name })
                assertEquals("New", client.title)
                assertEquals("Hi", client.subtitle)
                assertEquals(0.5, client.opacity)
            }
            assertEquals(legacy, switch("1.8.8", 12))
        } finally {
            folder.deleteRecursively()
        }
    }

    private fun JsonObject.packets() = getValue("packets").jsonArray.map { item ->
        val data = item.jsonObject
        Packet(
            data.getValue("tick").jsonPrimitive.long,
            data.getValue("recipient").jsonPrimitive.content,
            data.getValue("id").jsonPrimitive.int,
            data.getValue("payload").jsonPrimitive.content.hexToByteArray(),
        )
    }

    @Test
    fun `an invalid named gradient fails on reload and the previous palette survives commands and replay`() {
        val valid = """
            gradients:
              ember:
                colorSpace: HSL Long
                precision: 100
                colors: ["oklch(70% 100% 35)", "#000000"]
        """.trimIndent()
        withViewerFiles(mapOf("gradients.yml" to valid)) { folder ->
            val session = ViewerSession("Hello", folder)
            for ((value, invalid) in mapOf(
                "oklch(bad)" to valid.replace("#000000", "oklch(bad)"),
                "#bad" to valid.replace("#000000", "#bad"),
                "RGB" to valid.replace("HSL Long", "RGB"),
                "-7" to valid.replace("precision: 100", "precision: -7"),
                "#000000" to valid.replace("\"oklch(70% 100% 35)\", ", ""),
            )) {
                folder.resolve("gradients.yml").writeText(invalid)
                val failure = assertFailsWith<IllegalStateException> {
                    session.submit(buildJsonObject { put("action", "reload") })
                }
                assertContains(failure.message.orEmpty(), "ember")
                assertContains(failure.message.orEmpty(), value)
            }
            val run = session.submit(
                buildJsonObject {
                    put("action", "run")
                    put("command", "tm title msg Alice \${cycle:[0;500;0]ember}Hot")
                },
            )
            val replay = session.submit(buildJsonObject { put("action", "replay") })
            assertEquals(run["packets"], replay["packets"])
            val client = Client("1.20.4")
            replay.packets().forEach { client.receive(it) }
            assertEquals("§x§f§f§6§7§4§1Hot", client.title)
        }
    }

    @Test
    fun `a failed reload preserves animation files used by subsequent title commands`() {
        val folder = createTempDirectory().toFile()
        try {
            val animation = folder.resolve("animations/greeting.txt")
            animation.parentFile.mkdirs()
            animation.writeText("[0;20;0]Before")
            val session = ViewerSession("Hello", folder)
            animation.writeText("[0;20;0]After")
            val config = folder.resolve("advanced.yml")
            config.writeText("usingConfig: [")
            val failure = assertFailsWith<IllegalStateException> {
                session.submit(buildJsonObject { put("action", "reload") })
            }
            assertContains(failure.message.orEmpty(), "advanced.yml")
            assertEquals("Before", session.greeting())
            config.writeText("usingConfig: false")
            session.submit(buildJsonObject { put("action", "reload") })
            assertEquals("After", session.greeting())
        } finally {
            folder.deleteRecursively()
        }
    }

    private fun ViewerSession.greeting(): String? {
        val response = submit(
            buildJsonObject {
                put("action", "run")
                put("command", "/tm title msg Alice \${greeting}")
            },
        )
        val client = Client(response.getValue("version").jsonPrimitive.content)
        response.packets().forEach { client.receive(it) }
        return client.title
    }
}
