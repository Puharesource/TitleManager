package dev.tarkan.titlemanager.simulation

import kotlin.test.Test
import kotlin.test.assertEquals

class BroadcastScopeTest {
    private val broadcasts = listOf("title broadcast", "t bc", "broadcast", "bc", "actionbar broadcast", "a bc", "abroadcast", "abc")

    @Test
    fun `literal punctuation and negative numbers can begin an unrestricted broadcast`() {
        scenario("1.20.4") {
            join("Alice")
            join("Bob", world = "other")
            command("tm bc - Welcome -")
            command("tm abc -5 points")
            advanceTo(2)
            for (name in listOf("Alice", "Bob")) {
                assertEquals("- Welcome -", client(name).title)
                assertEquals("-5 points", client(name).actionbar)
            }
        }
    }

    @Test
    fun `invalid and locationless radii do no HUD work on grouped commands or shortcuts`() {
        val trace = scenario("1.20.4") {
            val alice = join("Alice").apply { isOp = true }
            join("Bob", world = "other")
            advanceTo(1)
            for (broadcast in broadcasts) {
                for (radius in listOf("bad", "NaN", "Infinity", "0", "-1")) {
                    command("tm $broadcast -radius=$radius Danger", alice)
                }
                command("tm $broadcast -radius=10 Danger")
            }
            advanceTo(3)
        }
        assertEquals(HudWork(), trace.work(1L..3))
    }

    @Test
    fun `a missing value or conflicting targets never widen the audience`() {
        val trace = scenario("1.20.4") {
            val alice = join("Alice").apply { isOp = true }
            join("Bob", world = "other")
            advanceTo(1)
            for (broadcast in broadcasts) {
                for (target in listOf(
                    "-radius", "-radius=", "-world=", "-wrold=world", "-world=missing", "-world -radius=5", "-radius=1 -world=world",
                    "-radius=1 -RADIUS=50", "-world=world -WORLD=other",
                )) {
                    command("tm $broadcast $target Danger", alice)
                }
                command("tm $broadcast -world Danger")
                command("tm $broadcast Danger -world=other")
                command("tm $broadcast Danger -RADIUS=50", alice)
            }
            command("tm title -world=world bc -world=other Danger", alice)
            command("tm actionbar -radius=1 bc -radius=5 Danger", alice)
            advanceTo(3)
        }
        assertEquals(HudWork(), trace.work(1L..3))
    }

    @Test
    fun `Titles and Actionbars reach only the requested world or sphere and everyone without a target`() {
        scenario("1.20.4") {
            val alice = join("Alice", world = "arena").apply { isOp = true }
            join("Bob", world = "arena").teleport(alice.location.add(3.0, 0.0, 4.0))
            join("Carol", world = "arena").teleport(alice.location.add(4.0, 0.0, 4.0))
            join("Dave")

            fun expectDisplays(tick: Long, vararg messages: String?) {
                advanceTo(tick)
                val players = listOf("Alice", "Bob", "Carol", "Dave")
                assertEquals(messages.toList(), players.map { client(it).title })
                assertEquals(messages.toList(), players.map { client(it).actionbar })
            }

            command("tm title broadcast -world=arena Arena")
            command("tm actionbar broadcast -world=arena Arena")
            expectDisplays(2, "Arena", "Arena", "Arena", null)
            command("tm bc -radius=5 Near", alice)
            command("tm abc -radius=5 Near", alice)
            expectDisplays(4, "Near", "Near", "Arena", null)
            command("tm t bc -world Here", alice)
            command("tm a bc -world Here", alice)
            expectDisplays(6, "Here", "Here", "Here", null)
            command("tm broadcast All")
            command("tm abroadcast All")
            expectDisplays(8, "All", "All", "All", "All")
        }
    }
}
