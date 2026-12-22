@file:OptIn(ExperimentalJsExport::class)

package dev.tarkan.titlemanager.engine.text

import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport
import kotlin.jvm.JvmOverloads

/**
 * Implement this with an immutable application value. A renderer may substitute [fallback]
 * when it cannot draw the element. Null leaves that choice to the renderer.
 */
@JsExport
interface InlineElement {
    val fallback: String?
}

/** Shared callback contract for Java and Kotlin, including callers of a relocated runtime. */
fun interface GraphemeStyle {
    fun apply(index: Int, style: RichStyle): RichStyle
}

/** A literal or one [element], followed by children that independently inherit this span's style. */
@JsExport
class RichText
@JsExport.Ignore @JvmOverloads
constructor(
    val text: String = "",
    val style: RichStyle = RichStyle(),
    children: List<RichText> = emptyList(),
    val element: InlineElement? = null,
) {
    @JsExport.Ignore
    val children: List<RichText> = if (children.isEmpty()) emptyList() else buildList { addAll(children) }

    init {
        require(element == null || text.isEmpty()) { "An inline element occupies its own span." }
    }

    /** Nonempty leaf spans in display order, with inheritance resolved. */
    @JsExport.Ignore
    fun runs(): List<RichText> = buildList {
        fun visit(span: RichText, parent: RichStyle) {
            val current = span.style.inherit(parent)
            if (span.text.isNotEmpty() || span.element != null) {
                if (span.children.isEmpty() && span.style === current) {
                    add(span)
                } else {
                    add(RichText(span.text, current, element = span.element))
                }
            }
            for (child in span.children) visit(child, current)
        }
        visit(this@RichText, RichStyle())
    }

    /** Render literal text and explicit fallbacks. Omit elements with no fallback. */
    fun plainText(): String = buildString {
        fun appendSpan(span: RichText) {
            append(span.element?.fallback ?: span.text)
            for (child in span.children) appendSpan(child)
        }
        appendSpan(this@RichText)
    }

    /** Each item is one whole grapheme (possibly several styled runs) or one inline element. */
    @JsExport.Ignore
    fun graphemes(): List<RichText> = runs().segment()

    /**
     * Transform resolved styles by visible index. All runs in one grapheme share an index.
     * Each inline element receives its own index, regardless of fallback length.
     */
    @JsExport.Ignore
    fun styleGraphemes(transform: GraphemeStyle): RichText {
        val styled = graphemes().mapIndexed { index, unit ->
            fun restyle(run: RichText) = RichText(run.text, transform.apply(index, run.style), element = run.element)
            if (unit.children.isEmpty()) restyle(unit) else RichText(children = unit.children.map(::restyle))
        }
        return RichText(children = styled)
    }

    /** Limit visible length. For repeated reveals, prepare [graphemes] once and reuse its entries. */
    fun truncate(count: Int): RichText {
        require(count >= 0) { "A grapheme count cannot be negative." }
        if (count == 0) return RichText()
        val units = graphemes()
        return if (count >= units.size) this else RichText(children = units.subList(0, count))
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        return other is RichText && text == other.text && style == other.style &&
            element == other.element && children == other.children
    }

    override fun hashCode() = ((text.hashCode() * 31 + style.hashCode()) * 31 + element.hashCode()) * 31 + children.hashCode()
}

/** Literal factory for browser and Kotlin callers, including plugins with a relocated runtime. */
@JsExport
fun richText(
    text: String = "",
    style: RichStyle = RichStyle(),
    children: Array<RichText> = emptyArray(),
    element: InlineElement? = null,
) = RichText(text, style, children.asList(), element)
