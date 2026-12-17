package dev.tarkan.titlemanager.text

import kotlin.jvm.JvmStatic

private val fontKey = Regex("[a-z0-9._-]+:[a-z0-9._/-]+")

/** An unset property inherits from the parent. False explicitly disables a decoration. */
data class RichStyle(
    val color: String? = null,
    val font: String? = null,
    val bold: Boolean? = null,
    val italic: Boolean? = null,
    val underlined: Boolean? = null,
    val strikethrough: Boolean? = null,
    val obfuscated: Boolean? = null
) {
    init {
        require(font == null || fontKey.matches(font)) {
            "Invalid font '$font'. Expected a lowercase namespace:path such as minecraft:uniform."
        }
    }

    internal fun inherit(parent: RichStyle) = RichStyle(
        color = color ?: parent.color,
        font = font ?: parent.font,
        bold = bold ?: parent.bold,
        italic = italic ?: parent.italic,
        underlined = underlined ?: parent.underlined,
        strikethrough = strikethrough ?: parent.strikethrough,
        obfuscated = obfuscated ?: parent.obfuscated
    )
}

/**
 * Constructs a literal span from Kotlin. Omit a property to inherit it from the parent.
 * The factory also works across the plugin's relocated Kotlin runtime, where constructor
 * default arguments would depend on Kotlin's private DefaultConstructorMarker.
 */
fun richText(
    text: String,
    color: String? = null,
    font: String? = null,
    bold: Boolean? = null,
    italic: Boolean? = null,
    underlined: Boolean? = null,
    strikethrough: Boolean? = null,
    obfuscated: Boolean? = null,
    children: List<RichText> = emptyList()
) = RichText(text, RichStyle(color, font, bold, italic, underlined, strikethrough, obfuscated), children.toList())

/** Literal text followed by ordered children. Each child inherits the enclosing style independently. */
data class RichText(
    val text: String,
    val style: RichStyle = RichStyle(),
    val children: List<RichText> = emptyList()
) {
    companion object {
        /** Starts a literal span. Use [Builder.append] to nest separately styled children. */
        @JvmStatic
        fun builder(text: String) = Builder(text)
    }

    class Builder internal constructor(private val text: String) {
        private var style = RichStyle()
        private val children = mutableListOf<RichText>()

        fun color(value: String) = apply { style = style.copy(color = value) }
        fun font(value: String) = apply { style = style.copy(font = value) }
        fun bold(value: Boolean) = apply { style = style.copy(bold = value) }
        fun italic(value: Boolean) = apply { style = style.copy(italic = value) }
        fun underlined(value: Boolean) = apply { style = style.copy(underlined = value) }
        fun strikethrough(value: Boolean) = apply { style = style.copy(strikethrough = value) }
        fun obfuscated(value: Boolean) = apply { style = style.copy(obfuscated = value) }
        fun append(child: RichText) = apply { children.add(child) }
        fun append(text: String) = append(RichText(text))
        fun build() = RichText(text, style, children.toList())
    }

    /** Nonempty runs in display order, with inheritance resolved for rendering. */
    fun runs(): List<RichText> = buildList {
        fun visit(span: RichText, parent: RichStyle) {
            val current = span.style.inherit(parent)
            if (span.text.isNotEmpty()) add(RichText(span.text, current))
            for (child in span.children) visit(child, current)
        }
        visit(this@RichText, RichStyle())
    }
}
