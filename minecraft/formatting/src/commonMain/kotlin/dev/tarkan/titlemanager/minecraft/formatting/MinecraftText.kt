@file:OptIn(ExperimentalJsExport::class)

package dev.tarkan.titlemanager.minecraft.formatting

import dev.tarkan.titlemanager.engine.text.RichStyle
import dev.tarkan.titlemanager.engine.text.RichText
import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport
import kotlin.jvm.JvmOverloads
import kotlin.jvm.JvmStatic

/** Select the installation or display's configured syntax explicitly. */
@JsExport
enum class TextMode { LEGACY, MIXED, MINIMESSAGE }

/** Parse authored visual formatting separately from rendering a particular player's assets. */
@JsExport
object MinecraftText {
    /** Each `<tm_0>`, `<tm_1>`, … inserts an entry from [values] as structured, unparsed content. */
    @JvmStatic
    @JvmOverloads
    fun parse(source: String, mode: TextMode = TextMode.MINIMESSAGE, values: Array<RichText> = emptyArray()): RichText = Parser(mode, values).parse(source)
}

private class Parser(private val mode: TextMode, private val values: Array<RichText>) {
    private data class Frame(val name: String, val style: RichStyle, val paint: Paint? = null, val start: Int = 0)
    private val frames = mutableListOf(Frame("", RichStyle()))
    private val style get() = frames.last().style
    private val runs = mutableListOf<RichText>()
    private val literal = StringBuilder()

    fun parse(source: String): RichText {
        val markup = mode != TextMode.LEGACY
        val nested = markup && '<' in source
        var offset = 0
        while (offset < source.length) {
            val current = source[offset++]
            val end = when (current) {
                '§' -> legacy(source, offset, nested)
                '&' -> if (mode == TextMode.MINIMESSAGE) offset else legacy(source, offset, nested)
                '\\' -> if (markup) escape(source, offset) else offset
                '<' -> tag(source, offset)
                else -> offset
            }
            if (end == offset) literal.append(current)
            offset = end
        }
        close(1)
        return RichText(children = runs)
    }

    private fun tag(source: String, offset: Int): Int {
        if (mode == TextMode.LEGACY && (values.isEmpty() || !source.startsWith("tm_", offset))) return offset
        return readTag(source, offset, values)?.takeIf(::apply)?.end ?: offset
    }

    private fun escape(source: String, offset: Int): Int {
        val next = source.getOrNull(offset)
        if (next != '<' && next != '\\') return offset
        literal.append(next)
        return offset + 1
    }

    private fun legacy(source: String, offset: Int, nested: Boolean): Int {
        val code = source.getOrNull(offset)?.lowercaseChar() ?: return offset
        val hex = if (code == 'x') source.legacyHex(offset + 1) else null
        val next = style.legacy(code, hex, nested) ?: return offset
        flush()
        if (code == 'r') close(1)
        frames[frames.lastIndex] = frames.last().copy(style = next)
        return offset + if (hex == null) 1 else 13
    }

    private fun flush() {
        if (literal.isEmpty()) return
        runs.add(RichText(literal.toString(), style))
        literal.clear()
    }

    private fun close(index: Int) {
        flush()
        while (frames.size > index) {
            val frame = frames.removeLast()
            frame.paint?.apply(runs, frame.start)
        }
    }

    private fun apply(tag: Tag): Boolean {
        val name = tag.name
        when {
            name == "reset" -> {
                close(1)
                frames[0] = Frame("", RichStyle())
            }

            name.startsWith('/') -> {
                val opening = name.drop(1)
                val index = frames.indexOfLast { it.name == opening }
                if (index <= 0) return false
                close(index)
            }

            name.startsWith("tm_") -> {
                val index = name.drop(3).toIntOrNull() ?: return false
                val value = values.getOrNull(index) ?: return false
                flush()
                runs.addAll(RichText(style = style, children = listOf(value)).runs())
            }

            name == "sprite" || name == "head" || name == "icon" -> {
                val asset = tag.asset() ?: return false
                flush()
                runs.add(RichText(style = style, element = asset))
            }

            else -> {
                val paint = tag.paint()
                val next = if (paint != null) style.withColor(null) else style.styled(name, tag.args) ?: return false
                flush()
                frames.add(Frame(name, next, paint, runs.size))
            }
        }
        return true
    }
}
