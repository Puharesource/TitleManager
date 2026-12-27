package dev.tarkan.titlemanager.minecraft.json

import dev.tarkan.titlemanager.minecraft.authoring.SourceValue
import dev.tarkan.titlemanager.minecraft.authoring.SourceValue.Scalar

/** Serialize an edited source tree, including opaque sections. Untyped scalars become strings. */
object JsonWriter {
    fun write(source: SourceValue): String = buildString { value(source, 0) }

    private fun StringBuilder.value(source: SourceValue, depth: Int) {
        if (depth >= MAX_DEPTH && (source is SourceValue.Mapping || source is SourceValue.Sequence)) {
            source.fail("JSON nesting exceeds $MAX_DEPTH levels")
        }
        when (source) {
            is SourceValue.Mapping -> {
                append('{')
                for ((index, entry) in source.entries.entries.withIndex()) {
                    if (index != 0) append(',')
                    quoted(entry.key)
                    append(':')
                    value(entry.value, depth + 1)
                }
                append('}')
            }

            is SourceValue.Sequence -> {
                append('[')
                for ((index, child) in source.items.withIndex()) {
                    if (index != 0) append(',')
                    value(child, depth + 1)
                }
                append(']')
            }

            is SourceValue.Null -> append("null")

            is Scalar -> scalar(source)
        }
    }

    private fun StringBuilder.scalar(source: Scalar) {
        when (source.kind) {
            Scalar.Kind.UNTYPED, Scalar.Kind.STRING -> quoted(source.value)

            Scalar.Kind.BOOLEAN -> append(source.boolean())

            Scalar.Kind.NUMBER -> {
                if (!number.matches(source.value)) source.fail("Invalid JSON number")
                append(source.value)
            }
        }
    }

    private fun StringBuilder.quoted(text: String) {
        append('"')
        for (char in text) {
            when (char) {
                '\\', '"' -> append('\\').append(char)

                '\n' -> append("\\n")

                '\r' -> append("\\r")

                '\t' -> append("\\t")

                else -> if (char < ' ' || char.isSurrogate()) {
                    append("\\u").append(char.code.toString(16).padStart(4, '0'))
                } else {
                    append(char)
                }
            }
        }
        append('"')
    }
}
