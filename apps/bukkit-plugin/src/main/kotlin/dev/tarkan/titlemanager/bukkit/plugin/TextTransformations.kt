package dev.tarkan.titlemanager.bukkit.plugin

import dev.tarkan.titlemanager.bukkit.animation.characters
import dev.tarkan.titlemanager.bukkit.animation.window
import dev.tarkan.titlemanager.bukkit.text.ComponentSerializer
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.format.Style

internal val textArity = mapOf(
    "default" to 1, "upper" to 0, "lower" to 0, "title" to 0, "capitalize" to 0, "replace" to 2, "truncate" to 1, "trim" to 0, "strip" to 0,
)

internal fun textOperation(name: String, parts: List<String>): Transformation = when (name) {
    "default" -> Transformation(name, parts[1]) { if (VisibleText(it).plain.isEmpty()) PlaceholderValue(parts[1]) else it }

    "title", "capitalize" -> editText(name) { capitalize(firstOnly = name == "capitalize") }

    "upper" -> editText(name) { mapRuns { text, _ -> text.uppercase() } }

    "lower" -> editText(name) { mapRuns { text, _ -> text.lowercase() } }

    "strip" -> editText(name) { strip() }

    "trim" -> editText(name) { trim() }

    "truncate" -> {
        val count = parts[1].toIntOrNull()
        require(count != null && count >= 0) { "'truncate' expects a nonnegative character count, got '${parts[1]}'." }
        editText(name) { truncate(count) }
    }

    "replace" -> {
        require(parts[1].isNotEmpty()) { "'replace' expects nonempty search text." }
        editText(name) { replace(parts[1], parts[2]) }
    }

    else -> error("Missing transformation '$name'")
}

private fun editText(name: String, edit: VisibleText.() -> PlaceholderValue) = Transformation(name) { value -> VisibleText(value).edit() }

private val grapheme = Regex("""\X""")
private val word = Regex("""\p{L}[\p{L}\p{M}]*""")

/** Locate edits on visible text, then apply them at the original offsets in the component tree. */
private class VisibleText(private val value: PlaceholderValue) {
    private val component = value.component ?: value.display.takeIf { '§' in it }?.let(ComponentSerializer::deserialize)
    private fun Component.visibleText() = (this as? TextComponent)?.content() ?: OBJECT_CHARACTER
    val plain get() = if (component == null) {
        value.display
    } else {
        buildString {
            fun visit(span: Component) {
                append(span.visibleText())
                span.children().forEach(::visit)
            }
            visit(component)
        }
    }

    fun strip(): PlaceholderValue {
        if (component == null || component.isTextTree()) return PlaceholderValue(plain)
        fun visit(span: Component): Component = span.style(Style.empty()).children(span.children().map(::visit))
        return PlaceholderValue.authored(visit(component))
    }

    fun mapRuns(edit: (String, Int) -> String): PlaceholderValue {
        if (component == null) return PlaceholderValue(edit(value.display, 0))

        var offset = 0
        fun visit(span: Component): Component {
            val text = span.visibleText()
            val edited = edit(text, offset)
            offset += text.length
            val result = if (edited == text) span else Component.text(edited, span.style())
            return result.children(span.children().map(::visit))
        }
        return PlaceholderValue.authored(visit(component))
    }

    fun trim(): PlaceholderValue {
        val text = plain
        val start = text.indexOfFirst { !it.isWhitespace() }
        if (start < 0) return PlaceholderValue("")
        return slice(start, text.indexOfLast { !it.isWhitespace() } + 1)
    }

    private fun slice(start: Int, end: Int) = mapRuns { run, offset ->
        run.substring((start - offset).coerceIn(0, run.length), (end - offset).coerceIn(0, run.length))
    }

    fun truncate(count: Int): PlaceholderValue {
        if (component != null && !component.isTextTree()) {
            val units = component.characters()
            return if (count >= units.size) value else PlaceholderValue.authored(units.window(0, count))
        }
        val text = plain
        if (count >= text.length) return value
        val matcher = grapheme.toPattern().matcher(text)
        repeat(count) { if (!matcher.find()) return value }
        val end = if (count == 0) 0 else matcher.end()
        return slice(0, end)
    }

    fun replace(old: String, new: String): PlaceholderValue {
        if (component == null) return PlaceholderValue(value.display.replace(old, new))
        val text = plain
        var match = text.indexOf(old)
        if (match < 0) return value
        // New text inherits the style of the start of the match. Skip the rest, even in later spans.
        var consumed = 0
        return mapRuns { run, offset ->
            val end = offset + run.length
            buildString {
                var cursor = maxOf(consumed, offset)
                while (match in offset until end) {
                    append(text, cursor, match)
                    append(new)
                    consumed = match + old.length
                    cursor = consumed
                    match = text.indexOf(old, consumed)
                }
                if (cursor < end) append(text, cursor, end)
            }
        }
    }

    fun capitalize(firstOnly: Boolean): PlaceholderValue {
        val words = word.findAll(plain).iterator()
        var start = words.nextStart()
        return mapRuns { text, offset ->
            buildString {
                var cursor = 0
                while (start < offset + text.length) {
                    val index = start - offset
                    val prefix = text.substring(cursor, index)
                    append(if (firstOnly) prefix else prefix.lowercase())
                    val initial = text.codePointAt(index)
                    if (Character.isSupplementaryCodePoint(initial)) {
                        appendCodePoint(Character.toTitleCase(initial))
                    } else {
                        append(initial.toChar().titlecase())
                    }
                    cursor = index + Character.charCount(initial)
                    start = if (firstOnly) Int.MAX_VALUE else words.nextStart()
                }
                val rest = text.substring(cursor)
                append(if (firstOnly) rest else rest.lowercase())
            }
        }
    }

    private fun Iterator<MatchResult>.nextStart() = if (hasNext()) next().range.first else Int.MAX_VALUE
}
