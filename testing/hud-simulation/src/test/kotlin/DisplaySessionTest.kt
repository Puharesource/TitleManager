package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.hud.ActionbarPacket
import dev.tarkan.titlemanager.hud.PlayerListPacket
import dev.tarkan.titlemanager.hud.TitlePacket
import dev.tarkan.titlemanager.time.Timing
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class DisplaySessionTest {
    @Test
    fun `the first join Actionbar waits one second and overlaps the welcome Title`() {
        val trace = withViewerFiles(mapOf("advanced.yml" to "usingConfig: true\n")) { folder ->
            scenario("1.20.4", folder) {
                join("Alice", returning = false)
                advanceTo(19)
                assertEquals(emptyList(), decoded("Alice").filterIsInstance<ActionbarPacket>())
                advanceTo(20)
                assertEquals("Welcome to My Server", client("Alice").actionbar)
                assertEquals("Welcome to My Server", client("Alice").title)
                advanceTo(80)
                assertEquals(null, client("Alice").actionbar)
            }
        }
        assertEquals(1, trace.work(display = Display.ACTIONBAR).packets)
    }

    @Test
    fun `a short welcome Title animation begins at its first frame after the delay`() {
        val inputs = mapOf(
            "advanced.yml" to "usingConfig: true\n",
            "welcome-title.yml" to "firstJoin:\n  title: '\${greet}'\n  delayMilliseconds: 1000\n",
            "animations/greet.txt" to "[0;2;0]First\n[0;2;0]Second\n",
        )
        withViewerFiles(inputs) { folder ->
            scenario("1.20.4", folder) {
                join("Alice")
                advanceTo(19)
                assertEquals(null, client("Alice").title)
                advanceTo(20)
                assertEquals("First", client("Alice").title)
                advanceTo(23)
                assertEquals("Second", client("Alice").title)
            }
        }
    }

    @Test
    fun `an identical Player list reasserts both fields without a blank frame or stale write`() {
        for ((version, adapter) in listOf("1.8.8" to null, "1.20.4" to null, "1.20.4" to "nms-v1_20_R3")) {
            scenario(version, adapter = adapter) {
                val alice = join("Alice")
                val bob = join("Bob")
                val obsolete = api.setPlayerListHeaderAndFooter(alice, "Pending", "Pending")
                advanceTo(0) // The send is queued for the next Bukkit tick.
                val first = api.setPlayerListHeaderAndFooter(alice, "A", "B")
                api.setPlayerListHeaderAndFooter(bob, "A", "B")
                advanceTo(1)
                val latest = api.setPlayerListHeaderAndFooter(alice, "A", "B")
                obsolete.close()
                first.close()
                advanceTo(2)
                assertEquals("B", client("Alice").apply { playerListOpen = true }.playerList!!.footer)
                latest.close()
                latest.close()
                val update = PlayerListPacket.HeaderFooter("A", "B")
                assertEquals(listOf(update, update, PlayerListPacket.HeaderFooter("", "")), decoded("Alice"))
                assertEquals(listOf(1L, 2L, 2L), packets("Alice").map { it.tick })
                assertEquals(listOf(update), decoded("Bob"))
            }
        }
    }

    @Test
    fun `an immediate Title replacement restarts timing without intermediate clears`() {
        for ((version, adapter) in listOf("1.8.8" to null, "1.20.4" to null, "1.20.4" to "nms-v1_20_R3")) {
            scenario(version, adapter = adapter) {
                val alice = join("Alice")
                val timing = Timing(100u, 100u, 100u)
                val previous = api.showTitle(alice, "Quest", "Active", timing)
                advanceTo(6)
                assertEquals(0.5, client("Alice").opacity)
                val latest = api.showTitle(alice, "Quest", "Active", timing)
                previous.close()
                advanceTo(8)
                assertEquals(0.5, client("Alice").opacity)
                advanceTo(9)
                assertEquals("Quest", client("Alice").title)
                assertEquals(1.0, client("Alice").opacity)
                val frame = listOf(TitlePacket.Times(2, 2, 2), TitlePacket.Title("Quest"), TitlePacket.Subtitle("Active"))
                assertEquals(frame + frame, decoded("Alice"))
                latest.close()
                latest.close()
                assertEquals("", client("Alice").title)
                assertEquals("", client("Alice").subtitle)
                assertEquals(if (version == "1.20.4" && adapter == null) 9 else 8, packets("Alice").size)
            }
        }
    }

    @Test
    fun `both reload outcomes preserve the Actionbar and replacement retires the old handle`() {
        scenario("1.20.4") {
            val alice = join("Alice")
            val old = api.sendActionbar(alice, "Ready")
            advanceTo(1)
            assertFailsWith<IllegalStateException> {
                reload(mapOf("advanced.yml" to "unknown: true\n"))
            }
            advanceTo(3)
            assertEquals("Ready", client("Alice").actionbar)
            assertEquals(1, packets("Alice").size)
            reload(mapOf("advanced.yml" to "usingConfig: false\n"))
            assertEquals("Ready", client("Alice").actionbar)
            assertEquals(1, packets("Alice").size)
            val latest = api.sendActionbar(alice, "Ready")
            advanceTo(4)
            old.close()
            assertEquals("Ready", client("Alice").actionbar)
            api.clearActionbar(alice)
            latest.close()
            assertEquals(null, client("Alice").actionbar)
            assertEquals(listOf(1L, 4L, 4L), packets("Alice").map { it.tick })
        }
    }

    @Test
    fun `toggling off a Sidebar retires the animation and reconnect starts a fresh session`() {
        val inputs = mapOf(
            "advanced.yml" to "usingConfig: true\n",
            "animations/rotatingrows.txt" to "[0;2;0]First\n[0;2;0]Second\n",
            "scoreboard.yml" to "title: '%{world}'\ncontent: '\${rotatingrows}'\n",
        )
        val trace = withViewerFiles(inputs) { folder ->
            scenario("1.20.4", folder) {
                val alice = join("Alice").apply { isOp = true }
                join("Bob")
                advanceTo(2)
                assertEquals("world", client("Alice").sidebar!!.title)
                changeWorld("Alice", "island")
                advanceTo(4)
                assertEquals("island", client("Alice").sidebar!!.title)
                assertEquals("world", client("Bob").sidebar!!.title)
                command("tm sidebar toggle", alice)
                advanceTo(15)
                assertEquals(null, client("Alice").sidebar)
                command("tm sidebar toggle", alice)
                advanceTo(17)
                val stale = api.setSidebar(alice, "Again", listOf("Row"))
                advanceTo(18)
                disconnect("Alice")
                val back = join("Alice")
                api.setSidebar(back, "Again", listOf("Row"))
                advanceTo(20)
                stale.close()
                assertEquals("Again", client("Alice").sidebar!!.title)
                assertEquals("Row", client("Alice").sidebar!!.rows.single().text)
            }
        }
        assertEquals(HudWork(), trace.work(7L..14, "Alice", Display.SIDEBAR))
    }

    @Test
    fun `a reconnect forgets the previous connection's Title timing`() {
        scenario("1.20.4") {
            join("Alice")
            command("tm msg -fadein=1 -stay=2 -fadeout=3 Alice First")
            advanceTo(2)
            assertEquals(TitlePacket.Times(1, 2, 3), decoded("Alice").first())
            disconnect("Alice")
            val fresh = join("Alice")
            val session = api.showTitle(fresh, "Next", "Now")
            advanceTo(4)
            session.close()
            assertEquals(TitlePacket.Times(10, 70, 20), decoded("Alice").takeLast(3).first())
        }
    }

    @Test
    fun `a subtitle command supersedes the old combined Title handle`() {
        scenario("1.20.4") {
            val alice = join("Alice")
            val previous = api.showTitle(alice, "First", "Before")
            advanceTo(1)
            command("tm msg Alice <nl>After")
            advanceTo(4)
            assertEquals("After", client("Alice").subtitle)
            val beforeClose = packets("Alice")
            previous.close()
            assertEquals(beforeClose, packets("Alice"))
            assertEquals("After", client("Alice").subtitle)
        }
    }
}
