package dev.tarkan.titlemanager.hud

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
                    field == 8 && (name == "text" || name == "color") -> put(name, nbtString())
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

private fun JsonElement.formatted(styled: Boolean = true): String = when (this) {
    is JsonPrimitive -> content
    is JsonArray -> joinToString("") { it.formatted(styled) }
    is JsonObject -> buildString {
        val fields = this@formatted
        if (styled) fields["color"]?.jsonPrimitive?.content?.let { color ->
            val index = colors.indexOf(color)
            if (index >= 0) append('§').append(index.toString(16))
            else if (color == "reset") append("§r")
            else if (color.startsWith('#')) append("§x" + color.drop(1).map { "§$it" }.joinToString(""))
        }
        if (styled) for ((key, code) in styles) if (fields[key]?.jsonPrimitive?.boolean == true) append('§').append(code)
        append(requireNotNull(fields["text"]) { "Missing component text" }.jsonPrimitive.content)
        fields["extra"]?.let { append(it.formatted(styled)) }
    }
}
