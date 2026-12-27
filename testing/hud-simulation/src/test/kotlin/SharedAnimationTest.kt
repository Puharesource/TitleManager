package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.engine.animation.typewriter
import dev.tarkan.titlemanager.engine.placeholder.Placeholders
import dev.tarkan.titlemanager.engine.playback.Content
import dev.tarkan.titlemanager.engine.playback.Playback
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class SharedAnimationTest {
    @Test
    fun `one host sample updates both Player lists after skipping several frames`() {
        val reveal = typewriter("Quest", 50)
        val samples = mutableListOf<Long>()
        val heading = Content { elapsed, _ ->
            samples.add(elapsed)
            reveal.frameAt(elapsed)
        }
        val trace = scenario("1.20.4") {
            val live = Playback(Placeholders<String>())
            val names = listOf("Alice", "Bob")
            for (name in names) {
                val player = join(name)
                live.watch(name, heading) { api.setPlayerListHeaderAndFooter(player, "#${it.plainText()}", "") }
            }
            fun headers() = names.map { client(it).apply { playerListOpen = true }.playerList!!.header }
            advanceTo(4)
            assertEquals(listOf("#", "#"), headers())
            live.advanceTo(200)
            advanceTo(5)
            assertEquals(listOf("#Ques", "#Ques"), headers())
            live.advanceTo(250)
            advanceTo(8)
            assertEquals(listOf("#Quest", "#Quest"), headers())
            assertEquals(null, live.nextWakeMillis)
            advanceTo(200)
        }
        assertEquals(listOf(0L, 200L, 250L), samples)
        assertEquals(6, trace.work().packets)
        assertEquals(HudWork(), trace.work(9L..200))
    }

    @Test
    fun `one set of frames serves every synchronized Player list and Sidebar`() {
        val inputs = mapOf("animations/pulse.txt" to "[4]Blue\n[4]Gold\n")
        for (players in listOf(10, 1)) {
            val trace = withViewerFiles(inputs) { folder ->
                scenario("1.20.4", folder) {
                    val names = (1..players).map { "Player$it" }
                    for (name in names) {
                        val player = join(name)
                        val text = "Team \${pulse}"
                        api.setPlayerListHeaderAndFooter(player, text, text)
                        api.setSidebar(player, text, listOf(text))
                    }
                    for ((tick, expected) in listOf(1L to "Team Blue", 6L to "Team Gold", 10L to "Team Blue")) {
                        advanceTo(tick)
                        for (name in names) {
                            val client = client(name).apply { playerListOpen = true }
                            assertEquals(expected, client.playerList!!.header)
                            assertEquals(expected, client.playerList!!.footer)
                            assertEquals(expected, client.sidebar!!.title)
                            assertEquals(expected, client.sidebar!!.rows.single().text)
                        }
                    }
                }
            }
            assertEquals(3 * players, trace.work(display = Display.PLAYER_LIST).packets)
            assertEquals(12 * players, trace.work().conversions)
            assertEquals(2, trace.work().renders)
            assertEquals(2, trace.work().preparedFrames)
        }
    }

    @Test
    fun `a later start gets the first frame and a different shine keeps its colors`() {
        for (version in listOf("1.8.8", "1.20.4")) {
            val trace = scenario(version) {
                fun start(name: String, world: String, colors: String) {
                    val heading = "\${shine:[0;4;0][$colors]ABC}"
                    val footer = "\${cycle:[0;200;0]sunset}Line"
                    api.setPlayerListHeaderAndFooter(join(name, world = world), heading, footer)
                }
                fun list(name: String) = client(name).apply { playerListOpen = true }.playerList!!
                start("Alice", "world", "&3;&b")
                start("Bob", "island", "&3;&b")
                start("Carol", "world", "&4;&c")
                advanceTo(2)
                assertEquals("§3ABC", list("Alice").header)
                assertEquals("§4ABC", list("Carol").header)
                val first = list("Alice").footer
                assertEquals(version == "1.20.4", first.startsWith("§x"))
                start("Dave", "world", "&3;&b")
                advanceTo(6)
                assertEquals("§bA§3BC", list("Alice").header)
                assertEquals("§bA§3BC", list("Bob").header)
                assertEquals("§cA§4BC", list("Carol").header)
                assertEquals("§3ABC", list("Dave").header)
                assertEquals(first, list("Dave").footer)
                advanceTo(8)
                assertEquals("§bA§3BC", list("Dave").header)
                assertEquals(list("Alice").footer, list("Dave").footer)
            }
            assertEquals(6, trace.work().renders)
            assertEquals(114, trace.work().preparedFrames) // Two seven-frame shines and the 100 sunset colors.
            assertEquals(8, trace.work().packets)
        }
    }

    @Test
    fun `a common animation beside placeholders keeps both worlds and ranks private`() {
        val inputs = mapOf("animations/pulse.txt" to "[4]Blue\n[4]Gold\n")
        val ranks = IntegrationResponses(ranks = mapOf("Alice" to "Guide", "Bob" to "Guest"))
        val trace = withViewerFiles(inputs) { folder ->
            scenario("1.20.4", folder, integrations = ranks) {
                val heading = "\${pulse} %{name} %{world} %hud_rank%"
                for ((name, world) in listOf("Alice" to "world", "Bob" to "island")) {
                    api.setPlayerListHeaderAndFooter(join(name, world = world), heading, "")
                }
                fun heading(name: String) = client(name).apply { playerListOpen = true }.playerList!!.header
                advanceTo(1)
                assertEquals("Blue Alice world Guide", heading("Alice"))
                assertEquals("Blue Bob island Guest", heading("Bob"))
                advanceTo(6)
                assertEquals("Gold Alice world Guide", heading("Alice"))
                assertEquals("Gold Bob island Guest", heading("Bob"))
            }
        }
        assertEquals(2, trace.work().preparedFrames)
        assertEquals(4, trace.work().packets)
    }

    @Test
    fun `the last replaced or disconnected display releases its cycle and reload reads new frames`() {
        val path = "animations/pulse.txt"
        val inputs = mapOf(path to "[4]Blue\n[4]Gold\n")
        val trace = withViewerFiles(inputs) { folder ->
            scenario("1.20.4", folder) {
                val frame = "\${pulse}"
                val alice = join("Alice")
                val bob = join("Bob")
                api.setPlayerListHeaderAndFooter(alice, frame, frame)
                api.setPlayerListHeaderAndFooter(bob, frame, frame)
                advanceTo(2)
                api.setPlayerListHeaderAndFooter(alice, "Fixed", "")
                advanceTo(6)
                fun header(name: String) = client(name).apply { playerListOpen = true }.playerList!!.header
                assertEquals("Fixed", header("Alice"))
                assertEquals("Gold", header("Bob"))
                disconnect("Bob")
                advanceTo(9)
                api.setPlayerListHeaderAndFooter(alice, frame, frame)
                advanceTo(11)
                assertEquals("Blue", header("Alice"))
                reload(mapOf("advanced.yml" to "usingConfig: false\n", path to "[4]Red\n[4]Green\n"))
                api.setPlayerListHeaderAndFooter(alice, frame, frame)
                advanceTo(13)
                assertEquals("Red", header("Alice"))
                advanceTo(17)
                assertEquals("Green", header("Alice"))
                disconnect("Alice")
                advanceTo(50)
            }
        }
        assertEquals(2, trace.work(0L..8).preparedFrames)
        assertEquals(2, trace.work(9L..10).preparedFrames)
        assertEquals(2, trace.work(11L..17).preparedFrames)
        assertEquals(HudWork(), trace.work(8L..50, "Bob"))
        assertEquals(HudWork(), trace.work(20L..50))
    }

    @Test
    fun `fixed precision and clamped gradients each prepare a single independent loop`() {
        val trace = scenario("1.20.4") {
            val names = listOf("Alice", "Bob")
            for (name in names) {
                api.setPlayerListHeaderAndFooter(
                    join(name),
                    "\${gradient:[0;200;0][sunset]ABC}",
                    "\${cgradient:[0;200;0][sunset]ABC}",
                )
            }
            fun list(name: String) = client(name).apply { playerListOpen = true }.playerList!!
            advanceTo(1)
            val first = list("Alice").footer
            assertEquals("ABC", first.replace(Regex("§."), ""))
            advanceTo(6)
            assertEquals(list("Alice").header, list("Bob").header)
            assertEquals(list("Alice").footer, list("Bob").footer)
            assertNotEquals(first, list("Alice").footer)
            assertNotEquals(list("Alice").header, list("Alice").footer)
        }
        assertEquals(104, trace.work().preparedFrames)
        assertEquals(4, trace.work().renders)
        assertEquals(4, trace.work().packets)
    }
}
