import dev.tarkan.titlemanager.bukkit.api.HudText
import dev.tarkan.titlemanager.text.InlineObject
import dev.tarkan.titlemanager.text.RichText
import dev.tarkan.titlemanager.text.richText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RichTextApiTest {
    @Test
    fun `heads keep skin sources and layer choices beside escaped tags and unresolved sprite expressions`() {
        val uuid = "12345678-1234-1234-1234-123456789abc"
        val title = HudText.parse(
            """\<head:Literal><bold><head:Puharesource:false><head:$uuid><head:entity/player/wide/steve>""" +
                """<head:"hud:skin/alex":true><head:%{player}><head:%{name|default:Alex}:false><sprite:items:"hud:item/%{held-item}"></bold>"""
        )
        val runs = title.runs()
        assertEquals("<head:Literal>", runs.first().text)
        assertEquals(listOf(
            InlineObject.PlayerHead("Puharesource", false),
            InlineObject.PlayerHead(uuid),
            InlineObject.PlayerHead("entity/player/wide/steve"),
            InlineObject.PlayerHead("hud:skin/alex", true),
            InlineObject.PlayerHead("%{player}"),
            InlineObject.PlayerHead("%{name|default:Alex}", false),
            InlineObject.Sprite("hud:item/%{held-item}", "items")
        ), runs.drop(1).map { it.inlineObject })
        assertEquals(setOf(true), runs.drop(1).map { it.style.bold }.toSet())
    }

    @Test
    fun `a Title retains adjacent sprites and distinguishes implicit and explicit blocks atlases`() {
        val title = HudText.parse("<gold>A<sprite:block/stone><sprite:blocks:block/stone></gold>B")
        val runs = title.runs()
        assertEquals(listOf("A", "", "", "B"), runs.map { it.text })
        assertEquals(listOf("gold", "gold", "gold", null), runs.map { it.style.color })
        assertEquals(InlineObject.Sprite("block/stone"), runs[1].inlineObject)
        assertEquals(InlineObject.Sprite("block/stone", "blocks"), runs[2].inlineObject)
    }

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
