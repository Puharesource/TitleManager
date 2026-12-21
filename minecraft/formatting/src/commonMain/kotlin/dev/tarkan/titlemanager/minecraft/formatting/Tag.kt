package dev.tarkan.titlemanager.minecraft.formatting

import dev.tarkan.titlemanager.engine.text.RichText
import dev.tarkan.titlemanager.text.InlineObject

internal data class Tag(val name: String, val args: List<String>, val end: Int)

private val assetNames = setOf("icon", "head", "sprite")
private val slot = Regex("tm_([0-9]+)>")

/** Split on unquoted colons, leaving resource locations and quoted names intact. */
internal fun readTag(source: String, start: Int, values: Array<RichText>): Tag? {
    val fields = mutableListOf<String>()
    val field = StringBuilder()
    var quote: Char? = null
    var index = start
    while (index < source.length) {
        val c = source[index++]
        when {
            c == '<' && fields.isAsset() -> index = field.appendSlot(source, index, values) ?: return null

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

            field.isSeparator(c) -> {
                fields.add(field.toString())
                field.clear()
            }

            field.opensQuote(c) -> quote = c

            else -> field.append(c)
        }
    }
    return null
}

private fun List<String>.isAsset() = firstOrNull()?.lowercase() in assetNames

private fun StringBuilder.isSeparator(c: Char) = c == ':' && lastIndexOf("%{") <= lastIndexOf("}")

private fun StringBuilder.opensQuote(c: Char) = (c == '\'' || c == '"') && isEmpty()

// A slot supplies one literal argument fragment. Never parse its text as tags or delimiters.
private fun StringBuilder.appendSlot(source: String, index: Int, values: Array<RichText>): Int? {
    val match = slot.matchAt(source, index) ?: return null
    val position = match.groupValues[1].toIntOrNull() ?: return null
    append(values.getOrNull(position)?.plainText() ?: return null)
    return match.range.last + 1
}

private val key = Regex("(?:[a-z0-9._-]+:)?[a-z0-9._/-]+")
private val playerName = Regex("[A-Za-z0-9_]{1,16}")
private val uuid = Regex("[a-fA-F0-9]{8}(?:-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}")

private val placeholder = Regex("""%\{[^}]+\}|%[^% ]+%""")

// Validation preserves the source expression. Resolution belongs to the recipient's renderer.
private fun String.identifier() = if ('%' in this) placeholder.replace(this, "x") else this

internal fun Tag.asset(): InlineObject? {
    val source = args.firstOrNull() ?: return null
    return when (name) {
        "icon" if args.size == 1 && source.isNotBlank() -> InlineObject.NamedIcon(source)

        "sprite" if args.size <= 2 && args.all { key.matches(it.identifier()) } -> InlineObject.Sprite(args.last(), source.takeIf { args.size == 2 })

        "head" if args.size <= 2 -> {
            val hat = args.getOrElse(1) { "true" }.toBooleanStrictOrNull() ?: return null
            val id = source.identifier()
            val texture = ('/' in id || ':' in id) && key.matches(id)
            if (texture || uuid.matches(id) || playerName.matches(id)) InlineObject.PlayerHead(source, hat) else null
        }

        else -> null
    }
}
