import dev.tarkan.titlemanager.hud.PlayerList
import dev.tarkan.titlemanager.hud.Sidebar
import dev.tarkan.titlemanager.hud.SidebarRow
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StandardTest {
    private fun snapshot(frozen: Int? = null, styled: Boolean = true): Snapshot {
        fun field(index: Int, text: String): String {
            if (!styled) return text
            val base = if (index == 1) "§4" else "§3"
            val shine = if (index == 1) "§c" else "§b"
            return if (frozen == null || frozen == index) base + text else shine + text.first() + base + text.drop(1)
        }
        val rows = listOf("Player TM0001", "World world", "Online 1") + (4..15).map { "Row %02d".format(it) }
        return Snapshot(
            "TM0001",
            PlayerList(field(0, "Animated TM0001"), field(1, "Playing world"), emptyList()),
            Sidebar(field(2, "Animated"), rows.mapIndexed { i, row -> SidebarRow(field(i + 3, row), i) }.reversed()),
            null,
            null,
            0.0,
            null,
        )
    }

    @Test
    fun `every animation must progress independently in each window`() {
        val first = listOf(snapshot())
        val moving = listOf(snapshot(-1))
        val check = HudCheck("animated", first)
        assertFalse(check.complete(moving, 2000))
        assertFailsWith<IllegalStateException> { check.complete(moving, 4000) }
        for (frozen in 0..17) {
            assertFailsWith<IllegalStateException>("field $frozen") {
                HudCheck("animated", first).complete(listOf(snapshot(frozen)), 2000)
            }
        }
        assertTrue(first.single().matches("animated", 1))
        assertFalse(snapshot(styled = false).matches("animated", 1))
    }

    @Test
    fun `restoring defaults after a Soak world change expects red Sidebars only for the Nether half`() {
        fun restored(name: String, nether: Boolean): Snapshot {
            val color = if (nether) "§c" else "§b"
            val divider = if (nether) "§c§m" else "§6§m"
            val bar = divider + "-".repeat(34)
            val rows = listOf(
                bar, "$color> Player Name", color + name, "", "$color> Online", "${color}2 players",
                "", "$color> Server Time", "${color}12:00", bar,
            )
            return Snapshot(
                name,
                PlayerList("§3My Server", "§7---§b-§7------ §72 Online Players ------§b-§7---", emptyList()),
                Sidebar(if (nether) "§4My Server" else "§3My Server", rows.mapIndexed { i, row -> SidebarRow(row, i) }.reversed()),
                null,
                null,
                0.0,
                null,
            )
        }

        for (offset in listOf(0, 2)) {
            val nether = restored("TM000${offset + 1}", true)
            val world = restored("TM000${offset + 2}", false)
            val check = HudCheck("reload-steady", listOf(nether, world))
            assertTrue(check.complete(listOf(nether, world), 100))
            assertFalse(check.complete(listOf(restored(nether.name, false), world), 100))
            assertFalse(check.complete(listOf(nether, restored(world.name, true)), 100))
            assertFalse(nether.matches("steady", 2))
            assertTrue(restored(nether.name, false).matches("steady", 2))
            val wrongDividers = nether.copy(sidebar = restored(nether.name, false).sidebar!!.copy(title = "§4My Server"))
            assertFalse(check.complete(listOf(wrongDividers, world), 100))
        }
    }
}
