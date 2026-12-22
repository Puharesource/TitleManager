package dev.tarkan.titlemanager.minecraft.json

import dev.tarkan.titlemanager.minecraft.authoring.SidebarSource
import dev.tarkan.titlemanager.minecraft.authoring.SourceException
import dev.tarkan.titlemanager.minecraft.authoring.SourceLocation
import dev.tarkan.titlemanager.minecraft.authoring.SourceValue
import dev.tarkan.titlemanager.minecraft.authoring.SourceValue.Scalar

object JsonReader {
    fun sidebar(name: String, source: String) = SidebarSource(read(name, source))

    fun read(name: String, source: String): SourceValue = Document(name, source).read()
}

internal const val MAX_DEPTH = 64
internal val number = Regex("""-?(?:0|[1-9][0-9]*)(?:\.[0-9]+)?(?:[eE][+-]?[0-9]+)?""")
private val primitive = Regex("true|false|null|${number.pattern}")

private class Document(private val name: String, private val source: String) {
    private var offset = 0
    private var line = 1
    private var start = 0

    fun read(): SourceValue {
        val root = value("", 0)
        if (offset != source.length) fail("", "Unexpected input after JSON value")
        return root
    }

    private fun location(path: String) = SourceLocation(name, path, line, offset - start + 1)

    private fun fail(path: String, message: String): Nothing = throw SourceException(location(path), message)

    private fun space() {
        while (offset < source.length) {
            when (source[offset]) {
                ' ', '\t' -> offset++

                '\r', '\n' -> {
                    if (source[offset++] == '\r') take('\n')
                    line++
                    start = offset
                }

                else -> return
            }
        }
    }

    private fun take(token: Char): Boolean {
        if (source.getOrNull(offset) != token) return false
        offset++
        return true
    }

    private fun value(path: String, depth: Int): SourceValue {
        space()
        if (depth >= MAX_DEPTH && offset < source.length && source[offset] in "[{") {
            fail(path, "JSON nesting exceeds $MAX_DEPTH levels")
        }
        val at = location(path)
        val result = when {
            take('{') -> mapping(at, depth + 1)

            take('[') -> sequence(at, depth + 1)

            take('"') -> Scalar(at, string(path), Scalar.Kind.STRING)

            else -> {
                val match = primitive.matchAt(source, offset) ?: fail(path, "Expected a JSON value")
                offset += match.value.length
                when (val text = match.value) {
                    "null" -> SourceValue.Null(at)
                    "true", "false" -> Scalar(at, text, Scalar.Kind.BOOLEAN)
                    else -> Scalar(at, text, Scalar.Kind.NUMBER)
                }
            }
        }
        space()
        if (offset < source.length && source[offset] !in ",]}") fail(path, "Unexpected input after JSON value")
        return result
    }

    private fun mapping(at: SourceLocation, depth: Int): SourceValue {
        val entries = mutableMapOf<String, SourceValue>()
        space()
        if (!take('}')) {
            do {
                space()
                if (!take('"')) fail(at.path, "Expected a quoted key")
                val column = offset - start
                val key = string(at.path)
                val path = if (at.path.isEmpty()) key else "${at.path}.$key"
                if (key in entries) throw SourceException(SourceLocation(name, path, line, column), "Duplicate key $key")
                space()
                if (!take(':')) fail(path, "Expected ':' after key")
                entries[key] = value(path, depth)
            } while (take(','))
            if (!take('}')) fail(at.path, "Expected ',' or '}'")
        }
        return SourceValue.Mapping(at, entries)
    }

    private fun sequence(at: SourceLocation, depth: Int): SourceValue {
        val items = mutableListOf<SourceValue>()
        space()
        if (!take(']')) {
            do {
                items.add(value("${at.path}[${items.size}]", depth))
            } while (take(','))
            if (!take(']')) fail(at.path, "Expected ',' or ']'")
        }
        return SourceValue.Sequence(at, items)
    }

    private fun string(path: String): String = buildString {
        while (offset < source.length) {
            when {
                take('"') -> return@buildString
                take('\\') -> append(escape(path))
                source[offset] < ' ' -> fail(path, "Unescaped control character")
                else -> append(source[offset++])
            }
        }
        fail(path, "Unterminated JSON string")
    }

    private fun escape(path: String): Char {
        if (offset == source.length) fail(path, "Incomplete escape")
        val char = source[offset]
        if (char !in "\"\\/bfnrtu") fail(path, "Invalid JSON escape")
        offset++
        return when (char) {
            'b' -> '\b'

            'f' -> '\u000c'

            'n' -> '\n'

            'r' -> '\r'

            't' -> '\t'

            'u' -> {
                var code = 0
                repeat(4) {
                    val digit = source.getOrNull(offset)
                    if (digit == null || digit !in "0123456789ABCDEFabcdef") fail(path, "Expected hexadecimal digit")
                    code = code * 16 + digit.digitToInt(16)
                    offset++
                }
                code.toChar()
            }

            else -> char
        }
    }
}
