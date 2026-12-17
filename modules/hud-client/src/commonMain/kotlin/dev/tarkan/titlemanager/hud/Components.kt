package dev.tarkan.titlemanager.hud

import dev.tarkan.titlemanager.text.RichStyle
import dev.tarkan.titlemanager.text.RichText
import dev.tarkan.titlemanager.text.TextShadow
import kotlinx.serialization.json.*

private val colors = listOf(
    "black", "dark_blue", "dark_green", "dark_aqua", "dark_red", "dark_purple", "gold", "gray",
    "dark_gray", "blue", "green", "aqua", "red", "light_purple", "yellow", "white"
)
private val styles = setOf("obfuscated", "bold", "strikethrough", "underlined", "italic")

internal class DecodedText(val text: String, val rich: RichText = RichText(text))

internal fun Payload.readText(nbt: Boolean = false, styled: Boolean = true): DecodedText {
    val root = if (nbt) nbtComponent(byte(), 0) else Json.parseToJsonElement(string())
    val rich = root.richText(styled, supportsShadows)
    return DecodedText(rich.formatted(), rich)
}

internal fun Payload.message(nbt: Boolean = false) = readText(nbt).also { requireEnd() }

private fun JsonElement.richText(styled: Boolean, supportsShadows: Boolean): RichText = when (this) {
    JsonNull -> RichText("")
    is JsonPrimitive -> RichText(content)
    // A component array appends to its first element. The extra field instead
    // appends each child independently to its enclosing object.
    is JsonArray -> {
        val parent = firstOrNull()?.richText(styled, supportsShadows) ?: RichText("")
        parent.copy(children = parent.children + drop(1).map { it.richText(styled, supportsShadows) })
    }
    is JsonObject -> RichText(
        requireNotNull(get("text")) { "Missing component text" }.jsonPrimitive.content,
        if (styled) richStyle(supportsShadows) else RichStyle(),
        get("extra")?.jsonArray?.map { it.richText(styled, supportsShadows) }.orEmpty()
    )
}

private fun JsonObject.richStyle(supportsShadows: Boolean): RichStyle {
    val color = get("color")?.jsonPrimitive?.content
    fun decoration(name: String) = get(name)?.jsonPrimitive?.boolean ?: if (color == "reset") false else null
    return RichStyle(
        color = color,
        font = get("font")?.jsonPrimitive?.content ?: if (color == "reset") "minecraft:default" else null,
        bold = decoration("bold"),
        italic = decoration("italic"),
        underlined = decoration("underlined"),
        strikethrough = decoration("strikethrough"),
        obfuscated = decoration("obfuscated"),
        shadow = if (supportsShadows) get("shadow_color")?.jsonPrimitive?.int?.let(::TextShadow) else null
    )
}

// Styled score formats contain the style compound alone, without component text.
internal fun Payload.scoreStyle(): ScoreFormat.Styled {
    val fields = nbtComponent(byte(), 0)
    require(fields is JsonObject && fields.keys.all { it == "color" || it == "font" || it == "shadow_color" || it in styles }) { "Expected a score style" }
    val rich = fields.richStyle(supportsShadows)
    val style = Style().child(rich)
    return ScoreFormat.Styled(style.color + style.decorations.joinToString("") { "§$it" }).apply {
        richStyle = rich
    }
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
                    field == 3 && name == "shadow_color" -> put(name, int())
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
    fun child(fields: RichStyle): Style {
        val name = fields.color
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
        val active = buildSet {
            if (fields.obfuscated ?: ('k' in decorations)) add('k')
            if (fields.bold ?: ('l' in decorations)) add('l')
            if (fields.strikethrough ?: ('m' in decorations)) add('m')
            if (fields.underlined ?: ('n' in decorations)) add('n')
            if (fields.italic ?: ('o' in decorations)) add('o')
        }
        return Style(next, active)
    }
}

// Siblings inherit from their parent, never from the preceding run. Translate
// back to a flat string only after resolving explicit false flags and resets.
private fun RichText.formatted(): String = buildString {
    var previous = Style()
    fun run(text: String, style: Style) {
        if (text.isEmpty()) return
        if (previous != style) {
            val reset = previous.color != style.color || !style.decorations.containsAll(previous.decorations)
            if (reset) append(style.color.ifEmpty { "§r" })
            for (code in style.decorations) if (reset || code !in previous.decorations) append('§').append(code)
            previous = style
        }
        append(text)
    }
    fun visit(node: RichText, parent: Style) {
        val style = parent.child(node.style)
        run(node.text, style)
        node.children.forEach { visit(it, style) }
    }
    visit(this@formatted, Style())
}
