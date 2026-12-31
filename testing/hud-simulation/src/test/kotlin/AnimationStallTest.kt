package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.time.Timing
import kotlin.test.Test
import kotlin.test.assertEquals

class AnimationStallTest {
    private val files = mapOf(
        "animations/pulse.txt" to "[4]Blue\n[4]Gold\n[4]Pink\n",
        "animations/greeting.txt" to "[4]Blue %{name}\n[4]Gold %{name}\n[4]Pink %{name}\n",
    )

    @Test
    fun `a legacy effect file still wins over the built-in after a stall`() {
        val inputs = mapOf(
            "advanced.yml" to "usingConfig: true\ntextFormat: legacy",
            "animations/shine.txt" to "[2]Start\n[2]Middle\n[3]End",
            "player-list.yml" to "header: '\${shine}'\nfooter: Lobby\nupdateIntervalMilliseconds: 50",
            "scoreboard.yml" to "enabled: false",
        )
        val trace = withScenarioFiles(inputs) { folder ->
            scenario("1.20.4", folder) {
                join("Alice")
                advanceTo(1)
                fun header() = client("Alice").apply { playerListOpen = true }.playerList!!.header
                assertEquals("Start", header())
                timing(lagMillis = 150)
                advanceTo(2)
                assertEquals("End", header())
            }
        }
        assertEquals(1, trace.work(2L..2, display = Display.PLAYER_LIST).packets)
    }

    @Test
    fun `a shared shine resumes once per viewer at each original offset`() {
        val inputs = mapOf(
            "advanced.yml" to "usingConfig: true\ntextFormat: mixed",
            "player-list.yml" to "header: '\${shine:[0;1;0][&3;&b]ABCDE}'\nfooter: '%{name}'\nupdateIntervalMilliseconds: 50",
            "scoreboard.yml" to "enabled: false",
        )
        val trace = withScenarioFiles(inputs) { folder ->
            scenario("1.20.4", folder, pauseWorkersDuringLag = true) {
                join("Alice")
                join("Bob")
                advanceTo(1)
                join("Carol")
                advanceTo(2)
                timing(lagMillis = 100)
                advanceTo(3)
                for (name in listOf("Alice", "Bob", "Carol")) {
                    val display = client(name).apply { playerListOpen = true }.playerList!!
                    assertEquals(if (name == "Carol") "§bABC§3DE" else "§3A§bBCD§3E", display.header)
                    assertEquals(name, display.footer)
                }
            }
        }
        assertEquals(3, trace.work(3L..3, display = Display.PLAYER_LIST).packets)
    }

    @Test
    fun `the shipped highlight and a personalized reveal match browser playback after a pause`() {
        val asset = checkNotNull(javaClass.getResource("/DefaultAnimations/left-to-right.txt")).readText()
        val inputs = mapOf(
            "advanced.yml" to "usingConfig: true\ntextFormat: minimessage",
            "animations/left-to-right.txt" to asset,
            "player-list.yml" to "header: '\${left-to-right}'\nfooter: '<gold>\${text_write:%{name}}</gold>'\nupdateIntervalMilliseconds: 50",
        )
        val trace = withScenarioFiles(inputs) { folder ->
            scenario("1.20.4", folder, pauseWorkersDuringLag = true) {
                join("Alice")
                advanceTo(1)
                timing(lagMillis = 1050)
                advanceTo(2)
                val display = client("Alice").apply { playerListOpen = true }.playerList!!
                val light = display.richHeader!!.runs()
                assertEquals("---------", light.first().text)
                assertEquals("aqua", light.last().style.color)
                val name = display.richFooter!!.runs().single()
                assertEquals("A", name.text)
                assertEquals("gold", name.style.color)
            }
        }
        assertEquals(1, trace.work(2L..2, display = Display.PLAYER_LIST).packets)
    }

    @Test
    fun `composed effects skip stale frames and preserve player values after a stall`() {
        val inputs = mapOf(
            "advanced.yml" to "usingConfig: true\ntextFormat: mixed",
            "player-list.yml" to "header: 'Hi \${motion:[steps=split+sparkle,ticks=2,hold=20]%{name}}'\nfooter: Lobby\nupdateIntervalMilliseconds: 100",
        )
        withScenarioFiles(inputs) { folder ->
            scenario("1.20.4", folder, pauseWorkersDuringLag = true) {
                join("Alice")
                join("Steve")
                advanceTo(1)
                timing(lagMillis = 750)
                advanceTo(3)
                for (name in listOf("Alice", "Steve")) {
                    val view = client(name).apply { playerListOpen = true }
                    assertEquals("Hi $name", view.playerList!!.header.replace(Regex("§."), ""))
                }
            }
        }
    }

    @Test
    fun `rich headings sample fast loops on delivery and skip stalled frames`() {
        val inputs = mapOf(
            "advanced.yml" to "usingConfig: true\ntextFormat: minimessage",
            "animations/fast.txt" to (0..15).joinToString("\n") { "[1]F$it" },
            "player-list.yml" to "header: '\${fast}'\nfooter: Lobby\nupdateIntervalMilliseconds: 100",
            "scoreboard.yml" to "title: '\${fast}'\nrows: [{text: Row, value: '\${fast}'}]\nupdateIntervalMilliseconds: 100",
        )
        withScenarioFiles(inputs) { folder ->
            scenario("1.20.4", folder, pauseWorkersDuringLag = true) {
                join("Alice")
                fun headings() = client("Alice").run {
                    playerListOpen = true
                    listOf(playerList!!.header, sidebar!!.title)
                }
                advanceTo(1)
                assertEquals(listOf("F0", "F0"), headings())
                advanceTo(3)
                assertEquals(listOf("F2", "F2"), headings())
                timing(lagMillis = 350)
                advanceTo(4)
                assertEquals(listOf("F10", "F10"), headings())
                timing(lagMillis = 0)
                advanceTo(6)
                assertEquals(listOf("F12", "F12"), headings())
            }
        }
    }

    @Test
    fun `a personalized file selects its frame when Bukkit can read the player`() {
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                api.sidebars.show(join("Alice"), "\${greeting}", emptyList())
                advanceTo(1)
                timing(lagMillis = 350)
                advanceTo(2) // Workers requested Gold at 200 ms, Bukkit resumes at 450 ms.
                timing(lagMillis = 0)
                advanceTo(4)
                assertEquals("Pink Alice", client("Alice").sidebar!!.title)
                advanceTo(7)
                assertEquals("Blue Alice", client("Alice").sidebar!!.title)
            }
        }
    }

    @Test
    fun `a slow Bukkit tick delivers only the current frame and keeps the original deadlines`() {
        for (lag in listOf(59800L, 400L)) {
            val trace = withScenarioFiles(files) { folder ->
                scenario("1.20.4", folder) {
                    api.playerLists.show(join("Alice"), "\${pulse}", "")
                    fun header() = client("Alice").apply { playerListOpen = true }.playerList!!.header
                    advanceTo(1)
                    assertEquals("Blue", header())
                    timing(lagMillis = lag)
                    advanceTo(2) // 500 ms into a 600 ms loop
                    assertEquals("Pink", header())
                    timing(lagMillis = 0)
                    advanceTo(4)
                    assertEquals("Pink", header())
                    advanceTo(6)
                    assertEquals("Blue", header())
                }
            }
            assertEquals(listOf(1L, 2L, 6L), trace.packets.map { it.tick })
            assertEquals(HudWork(renders = 2, conversions = 2, scheduled = 4, packets = 1, bytes = 11), trace.work(2L..2))
        }
    }

    @Test
    fun `a finished animation cannot restart an expired Actionbar or Title`() {
        val trace = withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                api.titles.show(alice, "\${pulse}", "Subtitle", Timing.default)
                api.actionbars.send(alice, "\${pulse}")
                advanceTo(1)
                assertEquals("Blue", client("Alice").title)
                assertEquals("Blue", client("Alice").actionbar)
                timing(lagMillis = 4000)
                advanceTo(2)
                timing(lagMillis = 0)
                advanceTo(12)
                assertEquals(null, client("Alice").actionbar)
                assertEquals(null, client("Alice").title)
            }
        }
        assertEquals(HudWork(scheduled = 16), trace.work(2L..12))
    }

    @Test
    fun `a slow tick preserves a command then an announcement and ignores replaced sessions`() {
        val trace = scenario("1.20.4") {
            val alice = join("Alice")
            reload(
                files + mapOf(
                    "advanced.yml" to "usingConfig: true\n",
                    "player-list.yml" to "enabled: false\n",
                    "scoreboard.yml" to "enabled: false\n",
                    "announcer.yml" to """
                    enabled: true
                    announcements:
                      news:
                        interval: 1
                        actionbar: [News]
                    """.trimIndent(),
                ),
            )
            advanceTo(18)
            timing(lagMillis = 4000)
            val old = api.playerLists.show(alice, "\${pulse}", "")
            advanceTo(18) // Queue the old handoff before replacing it.
            val current = api.playerLists.show(alice, "Fresh", "")
            command("tm msg -fadein=0 -stay=100 -fadeout=0 Alice Quest<nl>Active")
            api.actionbars.send(alice, "Ready")
            advanceTo(19)
            old.close()
            assertEquals("Fresh", client("Alice").apply { playerListOpen = true }.playerList!!.header)
            assertEquals("Ready", client("Alice").actionbar)
            assertEquals("Quest", client("Alice").title)
            advanceTo(20)
            timing(lagMillis = 0)
            advanceTo(21)
            assertEquals("News", client("Alice").actionbar)
            assertEquals("Active", client("Alice").subtitle)
            current.close()
            advanceTo(22)
            assertEquals("Quest", client("Alice").title)
        }
        assertEquals(2, trace.work(display = Display.PLAYER_LIST).packets)
        assertEquals(2, trace.work(display = Display.ACTIONBAR).packets)
    }

    @Test
    fun `loops keep separate starts and finite frames skip to the same point during a stall`() {
        val trace = withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice")
                val pulse = "\${pulse}"
                api.sidebars.show(alice, pulse, listOf(pulse))
                api.actionbars.send(alice, pulse)
                advanceTo(3)
                val bob = join("Bob")
                api.sidebars.show(bob, pulse, listOf(pulse))
                api.playerLists.show(bob, "$pulse %{name}", pulse)
                advanceTo(4)
                timing(lagMillis = 250)
                advanceTo(5) // Alice at 500 ms, Bob at 350 ms.
                assertEquals("Pink", client("Alice").sidebar!!.title)
                assertEquals("Pink", client("Alice").sidebar!!.rows.single().text)
                assertEquals("Pink", client("Alice").actionbar)
                assertEquals("Gold", client("Bob").sidebar!!.title)
                assertEquals("Gold", client("Bob").sidebar!!.rows.single().text)
                val list = client("Bob").apply { playerListOpen = true }.playerList!!
                assertEquals("Gold Bob", list.header)
                assertEquals("Gold", list.footer)
                timing(lagMillis = 0)
                advanceTo(68)
                assertEquals(null, client("Alice").actionbar)
            }
        }
        assertEquals(2, trace.work(display = Display.ACTIONBAR).packets)
        assertEquals(1, trace.work(5L..5, display = Display.ACTIONBAR).renders)
    }

    @Test
    fun `a process pause skips worker deadlines in a personalized loop and a finite message`() {
        withScenarioFiles(files) { folder ->
            scenario("1.20.4", folder, pauseWorkersDuringLag = true) {
                val alice = join("Alice")
                api.playerLists.show(alice, $$"${pulse} %{name}", $$"${pulse}")
                api.actionbars.send(alice, "\${pulse}")
                api.sidebars.show(alice, "\${greeting}", emptyList())
                advanceTo(1)
                timing(lagMillis = 350)
                advanceTo(2) // Workers resume 450 ms into the animation.
                timing(lagMillis = 0)
                advanceTo(4)
                val list = client("Alice").apply { playerListOpen = true }.playerList!!
                assertEquals("Pink Alice", list.header)
                assertEquals("Pink", list.footer)
                assertEquals("Pink", client("Alice").actionbar)
                assertEquals("Pink Alice", client("Alice").sidebar!!.title)
                advanceTo(7)
                assertEquals("Blue Alice", client("Alice").apply { playerListOpen = true }.playerList!!.header)
            }
        }
    }

    @Test
    fun `a process pause skips the same colors as an uninterrupted gradient`() {
        fun gradient(paused: Boolean) = scenario("1.20.4", pauseWorkersDuringLag = paused) {
            api.actionbars.send(join("Alice"), "\${cgradient:[0;200;0][sunset]ABC}")
            advanceTo(1)
            if (paused) {
                timing(lagMillis = 350)
                advanceTo(2)
                timing(lagMillis = 0)
                advanceTo(4)
            } else {
                advanceTo(11)
            }
        }.client("Alice").actionbar
        assertEquals(gradient(false), gradient(true))
    }

    @Test
    fun `continuous animated displays keep changing when frames arrive before a display update`() {
        for (interval in listOf(50, 100)) {
            val inputs = mapOf(
                "player-list.yml" to "updateIntervalMilliseconds: $interval",
                "scoreboard.yml" to "updateIntervalMilliseconds: $interval",
            )
            val trace = withScenarioFiles(inputs) { folder ->
                scenario("1.20.4", folder) {
                    val alice = join("Alice")
                    val heading = "\${shine:[0;1;0][&3;&b]Animated}"
                    val footer = "\${shine:[0;1;0][&4;&c]Playing}"
                    api.playerLists.show(alice, "$heading %{name}", "$footer %{world}")
                    api.sidebars.show(alice, heading, listOf("$footer %{name}"))
                    fun fields() = client("Alice").run {
                        playerListOpen = true
                        listOf(playerList!!.header, playerList!!.footer, sidebar!!.title, sidebar!!.rows.single().text)
                    }
                    advanceTo(1)
                    assertEquals(
                        listOf("§3Animated Alice", "§4Playing world", "§bA§3nimated", "§4Playing Alice"),
                        fields(),
                    )
                    advanceTo(5)
                    val header = if (interval == 50) "§bAni§3mated" else "§bAn§3imated"
                    val playing = if (interval == 50) "§cPla§4ying" else "§cPl§4aying"
                    assertEquals(
                        listOf("$header Alice", "$playing world", "§3An§bima§3ted", "$playing Alice"),
                        fields(),
                    )
                }
            }
            assertEquals(2, trace.work().lookups)
            assertEquals(20, trace.work().scheduled)
            assertEquals(if (interval == 50) 8 else 3, trace.work(2L..5).packets)
        }
    }
}
