@file:OptIn(kotlin.js.ExperimentalJsExport::class)

package dev.tarkan.titlemanager.text

import dev.tarkan.titlemanager.engine.text.InlineElement
import kotlin.jvm.JvmOverloads
import kotlin.jvm.JvmStatic

private val fontKey = Regex("[a-z0-9._-]+:[a-z0-9._/-]+")

/** An explicit shadow in Minecraft's packed ARGB format. Zero disables the shadow. */
data class TextShadow(val argb: Int) {
    companion object {
        @JvmStatic
        fun disabled() = TextShadow(0)
    }
}

/** An unset property inherits from the parent. False explicitly disables a decoration. */
data class RichStyle(
    val color: String? = null,
    val font: String? = null,
    val bold: Boolean? = null,
    val italic: Boolean? = null,
    val underlined: Boolean? = null,
    val strikethrough: Boolean? = null,
    val obfuscated: Boolean? = null,
    val shadow: TextShadow? = null,
) {
    // Keep the constructor used by existing Java and Kotlin plugins.
    constructor(
        color: String? = null,
        font: String? = null,
        bold: Boolean? = null,
        italic: Boolean? = null,
        underlined: Boolean? = null,
        strikethrough: Boolean? = null,
        obfuscated: Boolean? = null,
    ) : this(color, font, bold, italic, underlined, strikethrough, obfuscated, null)

    init {
        require(font == null || fontKey.matches(font)) {
            "Invalid font '$font'. Expected a lowercase namespace:path such as minecraft:uniform."
        }
    }

    // Retain the original copy and copy$default signatures for compiled plugins.
    fun copy(
        color: String? = this.color,
        font: String? = this.font,
        bold: Boolean? = this.bold,
        italic: Boolean? = this.italic,
        underlined: Boolean? = this.underlined,
        strikethrough: Boolean? = this.strikethrough,
        obfuscated: Boolean? = this.obfuscated,
    ) = RichStyle(color, font, bold, italic, underlined, strikethrough, obfuscated, shadow)

    internal fun inherit(parent: RichStyle) = RichStyle(
        color = color ?: parent.color,
        font = font ?: parent.font,
        bold = bold ?: parent.bold,
        italic = italic ?: parent.italic,
        underlined = underlined ?: parent.underlined,
        strikethrough = strikethrough ?: parent.strikethrough,
        obfuscated = obfuscated ?: parent.obfuscated,
        shadow = shadow ?: parent.shadow,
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
    children: List<RichText> = emptyList(),
) = richText(text, color, font, bold, italic, underlined, strikethrough, obfuscated, children, null)

/** Sets a shadow on this span and its children. Pass null to inherit. */
fun richText(
    text: String,
    color: String? = null,
    font: String? = null,
    bold: Boolean? = null,
    italic: Boolean? = null,
    underlined: Boolean? = null,
    strikethrough: Boolean? = null,
    obfuscated: Boolean? = null,
    children: List<RichText> = emptyList(),
    shadow: TextShadow?,
) = RichText(text, RichStyle(color, font, bold, italic, underlined, strikethrough, obfuscated, shadow), children.toList())

/** One object in a rich text span. Sources may still contain placeholder expressions. */
@kotlin.js.JsExport
sealed interface InlineObject : InlineElement {
    /** Null selects an automatic alternative. An empty string hides a decorative image. */
    override val fallback: String?

    /** The server supplies the image and its alternative from icons.yml for the recipient. */
    data class NamedIcon(val name: String) : InlineObject {
        override val fallback: String? get() = null
    }

    data class PlayerHead @JvmOverloads constructor(
        val source: String,
        val hat: Boolean = true,
        override val fallback: String? = null,
    ) : InlineObject

    /** A null atlas means the author left atlas selection to the target. */
    data class Sprite @JvmOverloads constructor(
        val source: String,
        val atlas: String? = null,
        override val fallback: String? = null,
    ) : InlineObject
}

/** A literal or inline object followed by children, each inheriting the enclosing style independently. */
data class RichText(
    val text: String,
    val style: RichStyle = RichStyle(),
    val children: List<RichText> = emptyList(),
    val inlineObject: InlineObject?,
) {
    constructor(text: String, style: RichStyle = RichStyle(), children: List<RichText> = emptyList()) :
        this(text, style, children, null)

    init {
        require(inlineObject == null || text.isEmpty()) { "An inline object occupies its own span." }
    }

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
        fun shadow(value: TextShadow?) = apply { style = style.copy(shadow = value) }
        fun append(child: RichText) = apply { children.add(child) }
        fun append(text: String) = append(RichText(text))
        fun build() = RichText(text, style, children.toList())
    }

    /** Nonempty runs in display order, with inheritance resolved for rendering. */
    fun runs(): List<RichText> = buildList {
        fun visit(span: RichText, parent: RichStyle) {
            val current = span.style.inherit(parent)
            if (span.text.isNotEmpty() || span.inlineObject != null) add(RichText(span.text, current, inlineObject = span.inlineObject))
            for (child in span.children) visit(child, current)
        }
        visit(this@RichText, RichStyle())
    }
}
