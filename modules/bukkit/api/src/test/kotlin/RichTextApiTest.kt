import dev.tarkan.titlemanager.bukkit.api.HudText
import dev.tarkan.titlemanager.text.RichText
import dev.tarkan.titlemanager.text.richText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RichTextApiTest {
    @Test
    fun `a non-text Adventure child must be resolved to text before import`() {
        val error = assertFailsWith<IllegalArgumentException> {
            HudText.fromAdventureJson("""{"text":"Hello ","extra":[{"translate":"hud.name"}]}""")
        }
        assertContains(error.message.orEmpty(), "text")
    }

    private fun welcome(name: String) = richText(
        "Welcome ", color = "gold", font = "hud:heading", bold = true,
        children = listOf(richText(name, color = "green", bold = false, underlined = true), richText("!"))
    )

    @Test
    fun `Java and Kotlin build identical nested greetings with literal names`() {
        val name = "<red>%{player}"
        assertEquals(welcome(name), JavaGreeting.welcome(name))
    }

    @Test
    fun `MiniMessage produces the same greeting as Java and Kotlin without a server`() {
        val parsed = HudText.parse(
            "<gold><font:hud:heading><bold>Welcome <green><!bold><underlined>Alice</underlined></!bold></green>!</bold></font></gold>"
        )
        assertEquals(welcome("Alice").runs(), parsed.runs())
        assertEquals(JavaGreeting.welcome("Alice").runs(), parsed.runs())
    }

    @Test
    fun `all decorations support explicit opt outs when nesting literal spans`() {
        val parent = RichText.builder("A").italic(true).strikethrough(true).obfuscated(true)
        val child = RichText.builder("B").italic(false).strikethrough(false).obfuscated(false)
        assertEquals(
            richText("A", italic = true, strikethrough = true, obfuscated = true, children = listOf(
                richText("B", italic = false, strikethrough = false, obfuscated = false)
            )),
            parent.append(child.build()).build()
        )
    }
}
