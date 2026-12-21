package dev.tarkan.titlemanager.simulation

import dev.tarkan.titlemanager.bukkit.configuration.convertSidebarOffline
import dev.tarkan.titlemanager.hud.Sidebar
import dev.tarkan.titlemanager.hud.SidebarRow
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SidebarConversionTest {
    @Test
    fun `converting before or after a formatting edit preserves player views and refreshes`(@TempDir folder: File) {
        val file = folder.resolve("scoreboard.yml")
        folder.resolve("advanced.yml").writeText("usingConfig: true")
        val source = """
            textFormat: legacy
            title: Stats
            showScores: false
            scoreStyle: "&6"
            content: |-
              &a%{name}
              Same

              Same
              ${'$'}{heading}
            worlds:
              arena:
                title: Arena
                content: |-
                  Bottom
                  Top
              shop:
                rows: [{text: Shop, value: "%{name}"}, "Open"]
              world_the_end:
                enabled: false
        """.trimIndent()
        folder.resolve("animations").mkdir()
        folder.resolve("animations/heading.txt").writeText("[0;10;0]First\n[0;10;0]Next")

        fun views() = buildList<Sidebar?> {
            scenario("1.20.4", folder) {
                join("Alice")
                advanceTo(5)
                add(client("Alice").sidebar)
                advanceTo(15)
                add(client("Alice").sidebar)
                for ((index, world) in listOf("arena", "shop", "world_the_end").withIndex()) {
                    changeWorld("Alice", world)
                    advanceTo(20L + index * 5)
                    add(client("Alice").sidebar)
                }
            }
        }

        // A separate formatting migration edits only the formatting mode and syntax.
        fun modern(yaml: String) = yaml.replace("textFormat: legacy", "textFormat: minimessage")
            .replace("&a%{name}", "<green>%{name}</green>").replace("&6", "<gold>")

        file.writeText(source)
        val before = views()
        assertEquals(listOf("First", "Same", "", "Same", "§aAlice"), before[0]?.rows?.map { it.text })
        assertEquals("Next", before[1]?.rows?.first()?.text)
        assertEquals(listOf(SidebarRow("Top", 1), SidebarRow("Bottom", 0)), before[2]?.rows)
        assertEquals("Alice", before[3]?.rows?.first()?.value)
        assertNull(before[4])
        assertEquals(source, file.readText())

        for (original in listOf(source, modern(source))) {
            file.writeText(original)
            val conversion = convertSidebarOffline(folder.toPath(), apply = true)
            assertEquals(0, conversion.exitCode, conversion.errors.toString())
            assertTrue(assertNotNull(conversion.sidebarConversion).applied)
            assertEquals(before, views())
            val formatted = modern(file.readText())
            file.writeText(formatted)
            val repeat = convertSidebarOffline(folder.toPath(), apply = true)
            assertEquals(0, repeat.exitCode, repeat.errors.toString())
            assertNull(repeat.sidebarConversion)
            assertEquals(formatted, file.readText())
            assertEquals(before, views())
        }
    }
}
