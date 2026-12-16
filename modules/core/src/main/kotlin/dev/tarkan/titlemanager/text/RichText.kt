package dev.tarkan.titlemanager.text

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

/** Literal text followed by ordered children. Each child inherits the enclosing style independently. */
data class RichText(
    val text: String,
    val style: RichStyle = RichStyle(),
    val children: List<RichText> = emptyList()
) {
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
