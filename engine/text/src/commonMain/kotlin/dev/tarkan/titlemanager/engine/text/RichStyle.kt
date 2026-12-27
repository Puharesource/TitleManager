@file:OptIn(ExperimentalJsExport::class)

package dev.tarkan.titlemanager.engine.text

import kotlin.js.ExperimentalJsExport
import kotlin.js.JsExport
import kotlin.js.JsName

/**
 * Null inherits each property independently. False disables a decoration.
 * Fonts and colours are application-defined. Shadow is packed ARGB, with zero disabling it.
 */
@JsExport
class RichStyle private constructor(private val fields: Fields) {
    @JsName("empty")
    constructor() : this(emptyFields)

    val color get() = fields.color
    val font get() = fields.font
    val bold get() = fields.bold
    val italic get() = fields.italic
    val underlined get() = fields.underlined
    val strikethrough get() = fields.strikethrough
    val obfuscated get() = fields.obfuscated
    val shadow get() = fields.shadow

    fun withColor(value: String?) = RichStyle(fields.copy(color = value))
    fun withFont(value: String?) = RichStyle(fields.copy(font = value))
    fun withBold(value: Boolean?) = RichStyle(fields.copy(bold = value))
    fun withItalic(value: Boolean?) = RichStyle(fields.copy(italic = value))
    fun withUnderlined(value: Boolean?) = RichStyle(fields.copy(underlined = value))
    fun withStrikethrough(value: Boolean?) = RichStyle(fields.copy(strikethrough = value))
    fun withObfuscated(value: Boolean?) = RichStyle(fields.copy(obfuscated = value))
    fun withShadow(value: Int?) = RichStyle(fields.copy(shadow = value))

    internal fun inherit(parent: RichStyle): RichStyle = when {
        parent.fields === emptyFields -> this

        fields === emptyFields -> parent

        else -> RichStyle(
            Fields(
                color ?: parent.color,
                font ?: parent.font,
                bold ?: parent.bold,
                italic ?: parent.italic,
                underlined ?: parent.underlined,
                strikethrough ?: parent.strikethrough,
                obfuscated ?: parent.obfuscated,
                shadow ?: parent.shadow,
            ),
        )
    }

    override fun equals(other: Any?) = other is RichStyle && fields == other.fields
    override fun hashCode() = fields.hashCode()
}

private data class Fields(
    val color: String? = null,
    val font: String? = null,
    val bold: Boolean? = null,
    val italic: Boolean? = null,
    val underlined: Boolean? = null,
    val strikethrough: Boolean? = null,
    val obfuscated: Boolean? = null,
    val shadow: Int? = null,
)

private val emptyFields = Fields()
