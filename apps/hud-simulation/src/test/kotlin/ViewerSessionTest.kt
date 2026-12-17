package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.Client
import dev.tarkan.titlemanager.hud.Packet
import dev.tarkan.titlemanager.hud.TitlePacket
import kotlinx.serialization.json.*
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ViewerSessionTest {
    @Test
    fun `a duration replacement can supersede an expiry on the same tick`(@TempDir folder: File) {
        val viewer = ViewerSession(null, folder)
        fun show(tick: Int, message: String) = viewer.submit(buildJsonObject {
            put("action", "run")
            put("tick", tick)
            put("command", "tm amsg -duration=5t Alice $message")
        })
        show(0, "First")
        val replacement = show(5, "Second")
        val client = Client("1.20.4")
        replacement.packets().forEach { client.receive(it) }
        assertEquals("Second", client.actionbar)
    }

    @Test
    fun `the Viewer replays both duration clocks at the same instant across versions`(@TempDir folder: File) {
        folder.resolve("welcome-actionbar.yml").writeText("""
            duration: 20
            firstJoin:
              duration: "20"
            worlds:
              lobby:
                duration: 1s
        """.trimIndent())
        val viewer = ViewerSession(null, folder, listOf(
            EnvironmentInput.Server(20, 10, 0, 0),
            EnvironmentInput.Join("Alice"), EnvironmentInput.Join("Bob")
        ))
        for (command in listOf("tm amsg -duration=20 Alice Ticks", "tm actionbar msg -duration=1s Bob Elapsed")) {
            viewer.submit(buildJsonObject {
                put("action", "run")
                put("command", command)
                put("tick", 0)
            })
        }
        fun replay(version: String) = viewer.submit(buildJsonObject {
            put("action", "version")
            put("version", version)
            put("tick", 11)
        })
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
                viewer.submit(buildJsonObject {
                    put("action", "reload")
                    put("name", file.name)
                    put("original", original)
                    put("text", "firstJoin:\n  duration: $input")
                })
            }
            assertContains(reload.message.orEmpty(), "firstJoin.duration")
            assertContains(reload.message.orEmpty(), reason)
            assertEquals(original, file.readText())
            val command = assertFailsWith<IllegalArgumentException> {
                viewer.submit(buildJsonObject {
                    put("action", "run")
                    put("command", "tm actionbar msg -duration=$input Alice Test")
                })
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

        val broken = onJoin()
        assertEquals("Unknown-Animation-Placeholder", broken.header)
        val asset = "animations/ravenhold.txt"
        example.resolve(asset).copyTo(folder.resolve(asset))
        val repaired = onJoin()
        assertEquals("§6Ravenhold", repaired.header)
        assertEquals(broken.footer, repaired.footer)
    }

    @Test
    fun `Ravnborg greets Danish players with a short hint followed by a Title`(@TempDir folder: File) {
        File(System.getProperty("hudExamples"), "designs/ravnborg").copyRecursively(folder)
        val viewer = ViewerSession(null, folder, listOf(
            EnvironmentInput.Join("Alice", returning = false),
            EnvironmentInput.Join("Bob", returning = true)
        ))
        val result = viewer.submit(buildJsonObject {
            put("action", "replay")
            put("tick", 140)
        })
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

            examples.resolve("ravenhold-vault/scoreboard.yml").copyTo(folder.resolve("scoreboard.yml"), overwrite = true)
            val economy = IntegrationResponses(balances = mapOf("Alice" to 81.0))
            checkRavenhold(ViewerSession(null, folder, integrations = economy), "Coins: 81")
        } finally {
            folder.deleteRecursively()
        }
    }

    private fun checkRavenhold(viewer: ViewerSession, bottom: String) {
        for (version in listOf("1.20.4", "1.8.8")) {
            val replay = viewer.submit(buildJsonObject {
                put("action", "version")
                put("version", version)
                put("tick", 30)
            })
            val client = Client(version).apply { playerListOpen = true }
            val headers = replay.packets().mapNotNull {
                client.receive(it)
                client.playerList?.header
            }
            assertContains(headers, "§6Ravenhold")
            assertContains(headers, "§eRavenhold")
            assertEquals("§6Ravenhold", client.sidebar?.title)
            assertEquals(listOf("Alice", "", bottom),
                client.sidebar?.rows?.map { it.text.replace(Regex("§."), "") })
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
            fun run(tick: Int, text: String) = session.submit(buildJsonObject {
                put("action", "run")
                put("tick", tick)
                put("command", "tm actionbar msg Alice $text")
            })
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
            val snapshot = viewer.submit(buildJsonObject {
                put("action", "version")
                put("version", "1.8.8")
                put("tick", 1)
            })
            val replay = Trace(
                snapshot.getValue("version").jsonPrimitive.content,
                snapshot.getValue("adapter").jsonPrimitive.content,
                snapshot.packets(),
                snapshot.getValue("tick").jsonPrimitive.long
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
                """{"action":"run","command":"tm msg $name %hud_rank% %{balance}<nl>%{online:lobby}"}"""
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
            fun select(adapter: String?) = session.submit(buildJsonObject {
                put("action", "adapter")
                put("adapter", adapter)
            })
            for ((version, direct) in mapOf("1.20.2" to "nms-v1_20_R2", "1.20.4" to "nms-v1_20_R3")) {
                val automatic = session.submit(buildJsonObject {
                    put("action", "version")
                    put("version", version)
                    put("tick", 7)
                })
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
            val legacy = session.submit(buildJsonObject {
                put("action", "version")
                put("version", "1.8.8")
            })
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
            val replay = session.submit(buildJsonObject {
                put("action", "version")
                put("version", "1.8.8")
            })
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
            session.submit(buildJsonObject {
                put("action", "join")
                put("tick", 6)
                put("name", "Bob")
            })
            session.submit(buildJsonObject {
                put("action", "run")
                put("tick", 9)
                put("command", "tm msg -fadein=4 -stay=2 -fadeout=6 Bob New<nl>Hi")
            })
            fun switch(version: String, tick: Int) = session.submit(buildJsonObject {
                put("action", "version")
                put("version", version)
                put("tick", tick)
            })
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
            data.getValue("payload").jsonPrimitive.content.hexToByteArray()
        )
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
        val response = submit(buildJsonObject {
            put("action", "run")
            put("command", "/tm title msg Alice \${greeting}")
        })
        val client = Client(response.getValue("version").jsonPrimitive.content)
        response.packets().forEach { client.receive(it) }
        return client.title
    }
}
