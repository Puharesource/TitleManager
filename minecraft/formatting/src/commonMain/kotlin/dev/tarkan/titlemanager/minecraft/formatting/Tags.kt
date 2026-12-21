package dev.tarkan.titlemanager.minecraft.formatting

import dev.tarkan.titlemanager.text.InlineObject

internal data class Tag(val name: String, val args: List<String>, val end: Int)

/** Split on unquoted colons, leaving resource locations and quoted names intact. */
internal fun readTag(source: String, start: Int): Tag? {
    val fields = mutableListOf<String>()
    val field = StringBuilder()
    var quote: Char? = null
    var index = start
    while (index < source.length) {
        val c = source[index++]
        when {
            c == quote -> quote = null
            quote != null -> {
                if (c == '\\' && source.getOrNull(index) == quote) index++
                field.append(source[index - 1])
            }
            c == '<' -> return null
            c == '>' -> {
                fields.add(field.toString())
                return Tag(fields.first().lowercase(), fields.drop(1), index)
            }
            c == ':' -> {
                fields.add(field.toString())
                field.clear()
            }
            (c == '\'' || c == '"') && field.isEmpty() -> quote = c
            else -> field.append(c)
        }
    }
    return null
}

private val key = Regex("(?:[a-z0-9._-]+:)?[a-z0-9._/-]+")
private val playerName = Regex("[A-Za-z0-9_]{1,16}")
private val uuid = Regex("[a-fA-F0-9]{8}(?:-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}")

internal fun Tag.asset(): InlineObject? {
    val source = args.firstOrNull() ?: return null
    return when (name) {
        "icon" if args.size == 1 && source.isNotBlank() -> InlineObject.NamedIcon(source)
        "sprite" if args.size <= 2 && args.all(key::matches) -> InlineObject.Sprite(args.last(), source.takeIf { args.size == 2 })
        "head" if args.size <= 2 -> {
            val hat = args.getOrElse(1) { "true" }.toBooleanStrictOrNull() ?: return null
            val texture = ('/' in source || ':' in source) && key.matches(source)
            if (texture || uuid.matches(source) || playerName.matches(source)) InlineObject.PlayerHead(source, hat) else null
        }
        else -> null
    }
}
