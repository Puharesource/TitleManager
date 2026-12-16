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
            "TM0001", PlayerList(field(0, "Animated TM0001"), field(1, "Playing world"), emptyList()),
            Sidebar(field(2, "Animated"), rows.mapIndexed { i, row -> SidebarRow(field(i + 3, row), i) }.reversed()),
            null, null, 0.0, null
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
}
