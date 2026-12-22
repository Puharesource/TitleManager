import dev.tarkan.titlemanager.bukkit.api.HudText
import dev.tarkan.titlemanager.text.InlineObject
import dev.tarkan.titlemanager.text.RichText
import dev.tarkan.titlemanager.text.TextShadow
import dev.tarkan.titlemanager.text.richText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RichTextApiTest {
    @Test
    fun `invalid inline arguments identify the offending slot without rendering markup`() {
        assertContains(assertFailsWith<IllegalArgumentException> { HudText.head("Alice><red>") }.message.orEmpty(), "head")
        assertContains(assertFailsWith<IllegalArgumentException> { HudText.sprite("item/Bad") }.message.orEmpty(), "sprite")
        assertContains(
            assertFailsWith<IllegalArgumentException> {
                HudText.sprite("item/diamond", atlas = "items><red>")
            }.message.orEmpty(),
            "atlas",
        )
        assertContains(
            assertFailsWith<IllegalArgumentException> {
                HudText.toAdventureJson(HudText.icon("rank"))
            }.message.orEmpty(),
            "icons.yml",
        )
    }

    @Test
    fun `Java and Kotlin distinguish named references and explicit alternatives`() {
        val built = richText(
            "",
            children = listOf(
                HudText.icon("rank"),
                HudText.head("%{player}", hat = false, fallback = ""),
                HudText.sprite("hud:item/ruby", atlas = "items", fallback = "Ruby"),
            ),
        )
        assertEquals(built.runs(), JavaGreeting.badges().runs())
        assertEquals(
            listOf(
                HudText.parse("<icon:rank>").inlineObject,
                InlineObject.PlayerHead("%{player}", false, ""),
                InlineObject.Sprite("hud:item/ruby", "items", "Ruby"),
            ),
            built.runs().map { it.inlineObject },
        )
    }

    @Test
    fun `Java and Kotlin preserve the parsed atlas choice and head identity under a shared shadow`() {
        val player = java.util.UUID.fromString("12345678-1234-1234-1234-123456789abc")
        val parsed = HudText.parse(
            """<!shadow>A<sprite:item/diamond><sprite:blocks:item/diamond><head:Alice><head:$player:false><head:"hud:skin/alex":false>!</!shadow>""",
        )
        val built = richText(
            "A",
            shadow = TextShadow.disabled(),
            children = listOf(
                HudText.sprite("item/diamond"),
                HudText.sprite("item/diamond", atlas = "blocks"),
                HudText.head("Alice"),
                HudText.head(player, hat = false),
                HudText.head("hud:skin/alex", hat = false),
                richText("!"),
            ),
        )
        assertEquals(parsed.runs(), built.runs())
        assertEquals(parsed.runs(), JavaGreeting.icons(player).runs())
    }

    @Test
    fun `existing Java callers can copy a style without losing the shadow`() {
        val style = HudText.parse("<shadow:gold>Hi</shadow>").runs().single().style
        assertEquals(style.copy(bold = true), JavaGreeting.bold(style))
    }

    @Test
    fun `shadow opacity includes both endpoints and invalid values never wrap to a different alpha`() {
        val parsed = HudText.parse("<shadow:red:0>A</shadow><shadow:red:1>B</shadow>")
        assertEquals(listOf(0x00FF5555, 0xFFFF5555.toInt()), parsed.runs().map { it.style.shadow?.argb })
        for (invalid in listOf(-0.1, 1.01, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertFailsWith<IllegalArgumentException> { HudText.shadow("red", invalid) }
            val tag = "<shadow:red:$invalid>"
            assertEquals(tag + "A", HudText.parse(tag + "A").runs().joinToString("") { it.text })
        }
        for (invalid in listOf("purple", "#ABC", "#FFG000", "#FF0000GG", "#+12345")) {
            assertFailsWith<IllegalArgumentException> { HudText.shadow(invalid) }
        }
    }

    @Test
    fun `Java Kotlin and MiniMessage agree on shadow inheritance opacity and embedded alpha`() {
        val heading = richText(
            "A",
            shadow = HudText.shadow("black", 0.8),
            children = listOf(
                richText("B", shadow = HudText.shadow("#663300")),
                richText("C", shadow = HudText.shadow("#FFAA007F")),
                richText("D", shadow = TextShadow.disabled()),
                richText("!"),
            ),
        )
        val parsed = HudText.parse(
            "<shadow:black:0.8>A<shadow:#663300>B</shadow><shadow:#FFAA007F:1>C</shadow><shadow:#00000000>D</shadow>!</shadow>",
        )
        assertEquals(
            listOf(0xCC000000.toInt(), 0x3F663300, 0x7FFFAA00, 0, 0xCC000000.toInt()),
            heading.runs().map { it.style.shadow?.argb },
        )
        assertEquals(heading.runs(), parsed.runs())
        assertEquals(heading.runs(), JavaGreeting.heading().runs())
        assertEquals(null, HudText.parse("A").style.shadow)
    }

    @Test
    fun `shadow tags preserve a half transparent gold shadow and restore it after a disabled symbol`() {
        val title = HudText.parse("<shadow:gold:0.5>A<!shadow>☆</!shadow>!</shadow>")
        val expected = HudText.fromAdventureJson(
            """{"text":"A","shadow_color":2147461632,"extra":[{"text":"☆","shadow_color":0},"!"]}""",
        )
        assertEquals(expected.runs(), title.runs())
        assertContains(HudText.toAdventureJson(title), "\"shadow_color\":0")
    }

    @Test
    fun `heads keep skin sources and layer choices beside escaped tags and unresolved sprite expressions`() {
        val uuid = "12345678-1234-1234-1234-123456789abc"
        val title = HudText.parse(
            """\<head:Literal><bold><head:Puharesource:false><head:$uuid><head:entity/player/wide/steve>""" +
                """<head:"hud:skin/alex":true><head:%{player}><head:%{name|default:Alex}:false><sprite:items:"hud:item/%{held-item}"></bold>""",
        )
        val runs = title.runs()
        assertEquals("<head:Literal>", runs.first().text)
        assertEquals(
            listOf(
                InlineObject.PlayerHead("Puharesource", false),
                InlineObject.PlayerHead(uuid),
                InlineObject.PlayerHead("entity/player/wide/steve"),
                InlineObject.PlayerHead("hud:skin/alex", true),
                InlineObject.PlayerHead("%{player}"),
                InlineObject.PlayerHead("%{name|default:Alex}", false),
                InlineObject.Sprite("hud:item/%{held-item}", "items"),
            ),
            runs.drop(1).map { it.inlineObject },
        )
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
        "Welcome ",
        color = "gold",
        font = "hud:heading",
        bold = true,
        children = listOf(richText(name, color = "green", bold = false, underlined = true), richText("!")),
    )

    @Test
    fun `Java and Kotlin build identical nested greetings with literal names`() {
        val name = "<red>%{player}"
        assertEquals(welcome(name), JavaGreeting.welcome(name))
    }

    @Test
    fun `MiniMessage produces the same greeting as Java and Kotlin without a server`() {
        val parsed = HudText.parse(
            "<gold><font:hud:heading><bold>Welcome <green><!bold><underlined>Alice</underlined></!bold></green>!</bold></font></gold>",
        )
        assertEquals(welcome("Alice").runs(), parsed.runs())
        assertEquals(JavaGreeting.welcome("Alice").runs(), parsed.runs())
    }

    @Test
    fun `all decorations support explicit opt outs when nesting literal spans`() {
        val parent = RichText.builder("A").italic(true).strikethrough(true).obfuscated(true)
        val child = RichText.builder("B").italic(false).strikethrough(false).obfuscated(false)
        assertEquals(
            richText(
                "A",
                italic = true,
                strikethrough = true,
                obfuscated = true,
                children = listOf(
                    richText("B", italic = false, strikethrough = false, obfuscated = false),
                ),
            ),
            parent.append(child.build()).build(),
        )
    }
}
