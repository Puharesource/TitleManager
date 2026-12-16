package dev.tarkan.titlemanager.hud

import dev.tarkan.titlemanager.text.RichStyle
import dev.tarkan.titlemanager.text.RichText
import kotlinx.serialization.json.*

private val colors = listOf(
    "black", "dark_blue", "dark_green", "dark_aqua", "dark_red", "dark_purple", "gold", "gray",
    "dark_gray", "blue", "green", "aqua", "red", "light_purple", "yellow", "white"
)
private val styles = mapOf("obfuscated" to 'k', "bold" to 'l', "strikethrough" to 'm', "underlined" to 'n', "italic" to 'o')

internal fun Payload.jsonComponent(styled: Boolean = true): String = Json.parseToJsonElement(string()).let {
    // CraftPlayer sends JSON null for an empty subtitle starting with 1.13.
    if (it == JsonNull) "" else it.formatted(styled)
}
internal fun Payload.component(): String = nbtComponent(byte(), 0).formatted()

internal fun Payload.title(nbt: Boolean): TitlePacket.Title {
    val root = if (nbt) nbtComponent(byte(), 0) else Json.parseToJsonElement(string())
    requireEnd()
    return TitlePacket.Title(root.formatted(), root.richText())
}

private fun JsonElement.richText(): RichText = when (this) {
    JsonNull -> RichText("")
    is JsonPrimitive -> RichText(content)
    is JsonArray -> RichText("", children = map { it.richText() })
    is JsonObject -> RichText(
        getValue("text").jsonPrimitive.content,
        RichStyle(
            color = get("color")?.jsonPrimitive?.content,
            font = get("font")?.jsonPrimitive?.content,
            bold = get("bold")?.jsonPrimitive?.boolean,
            italic = get("italic")?.jsonPrimitive?.boolean,
            underlined = get("underlined")?.jsonPrimitive?.boolean,
            strikethrough = get("strikethrough")?.jsonPrimitive?.boolean,
            obfuscated = get("obfuscated")?.jsonPrimitive?.boolean
        ),
        get("extra")?.jsonArray?.map { it.richText() }.orEmpty()
    )
}

// Styled score formats contain the style compound alone, without component text.
internal fun Payload.scoreStyle(): String {
    val fields = nbtComponent(byte(), 0)
    require(fields is JsonObject && fields.keys.all { it == "color" || it in styles }) { "Expected a score style" }
    val style = Style().child(fields)
    return style.color + style.decorations.joinToString("") { "§$it" }
}

// CraftChatMessage serializes plain runs as strings, styled runs as compounds.
private fun Payload.nbtComponent(type: Int, depth: Int): JsonElement {
    require(depth < 64) { "Component nesting too deep" }
    return when (type) {
        8 -> JsonPrimitive(nbtString())
        10 -> buildJsonObject {
            while (true) {
                val field = byte()
                if (field == 0) break
                val name = nbtString()
                when {
                    field == 1 && name in styles -> put(name, byte().also { require(it in 0..1) } == 1)
                    field == 8 && (name == "text" || name == "color" || name == "font" || name.isEmpty()) -> put(name.ifEmpty { "text" }, nbtString())
                    field == 10 && name == "clickEvent" -> readLink()
                    field == 9 && name == "extra" -> {
                        val item = byte()
                        val size = int().also { require(it >= 0) }
                        putJsonArray(name) { repeat(size) { add(nbtComponent(item, depth + 1)) } }
                    }
                    else -> throw IllegalArgumentException("Unsupported component field $name")
                }
            }
        }
        else -> throw IllegalArgumentException("Expected a text component")
    }
}

// CraftChatMessage auto-links domains. HUD text is visible but never interactive.
private fun Payload.readLink() {
    val fields = mutableMapOf<String, String>()
    while (true) {
        val type = byte()
        if (type == 0) break
        require(type == 8 && fields.put(nbtString(), nbtString()) == null) { "Invalid clickEvent" }
    }
    require(fields.size == 2 && fields["action"] == "open_url" && "value" in fields) { "Unsupported clickEvent" }
}

private data class Style(val color: String = "", val decorations: Set<Char> = emptySet()) {
    fun child(fields: JsonObject): Style {
        val name = fields["color"]?.jsonPrimitive?.content
        val next = when {
            name == null -> color
            name == "reset" -> ""
            name in colors -> "§" + colors.indexOf(name).toString(16)
            name.startsWith('#') -> {
                require(name.length == 7 && name.drop(1).all { it.digitToIntOrNull(16) != null }) { "Invalid RGB color $name" }
                "§x" + name.drop(1).lowercase().map { "§$it" }.joinToString("")
            }
            else -> throw IllegalArgumentException("Invalid component color $name")
        }
        val active = styles.filter { (key, code) ->
            fields[key]?.jsonPrimitive?.boolean ?: (name != "reset" && code in decorations)
        }.values.toSet()
        return Style(next, active)
    }
}

// Siblings inherit from their parent, never from the preceding run. Translate
// back to a flat string only after resolving explicit false flags and resets.
private fun JsonElement.formatted(styled: Boolean = true): String = buildString {
    var previous = Style()
    fun run(text: String, style: Style) {
        if (text.isEmpty()) return
        if (styled && previous != style) {
            val reset = previous.color != style.color || !style.decorations.containsAll(previous.decorations)
            if (reset) append(style.color.ifEmpty { "§r" })
            for (code in style.decorations) if (reset || code !in previous.decorations) append('§').append(code)
            previous = style
        }
        append(text)
    }
    fun visit(node: JsonElement, parent: Style) {
        when (node) {
            JsonNull -> Unit // Spigot may write JSON null for an empty title or subtitle.
            is JsonPrimitive -> run(node.content, parent)
            is JsonArray -> node.forEach { visit(it, parent) }
            is JsonObject -> {
                val style = if (styled) parent.child(node) else parent
                run(requireNotNull(node["text"]) { "Missing component text" }.jsonPrimitive.content, style)
                node["extra"]?.let { visit(it, style) }
            }
        }
    }
    visit(this@formatted, Style())
}
