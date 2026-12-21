package dev.tarkan.titlemanager.minecraft.formatting

import dev.tarkan.titlemanager.engine.text.RichStyle

internal val palette = linkedMapOf(
    "black" to 0x000000, "dark_blue" to 0x0000aa, "dark_green" to 0x00aa00, "dark_aqua" to 0x00aaaa,
    "dark_red" to 0xaa0000, "dark_purple" to 0xaa00aa, "gold" to 0xffaa00, "gray" to 0xaaaaaa,
    "dark_gray" to 0x555555, "blue" to 0x5555ff, "green" to 0x55ff55, "aqua" to 0x55ffff,
    "red" to 0xff5555, "light_purple" to 0xff55ff, "yellow" to 0xffff55, "white" to 0xffffff,
)
private val hex = Regex("#[a-fA-F0-9]{6}")
private val rgba = Regex("#[a-fA-F0-9]{8}")
private val fontKey = Regex("[a-z0-9._-]+:[a-z0-9._/-]+")

internal fun color(value: String): String? = when (val name = value.lowercase()) {
    in palette -> name
    "grey" -> "gray"
    "dark_grey" -> "dark_gray"
    else -> value.takeIf(hex::matches)?.uppercase()
}

internal fun rgb(color: String) = palette[color] ?: color.drop(1).toInt(16)

private fun shadow(arguments: List<String>): Int? {
    if (arguments.size !in 1..2) return null
    val opacity = if (arguments.size == 2) arguments[1].toDoubleOrNull() ?: return null else 0.25
    if (opacity !in 0.0..1.0) return null
    val value = arguments.first()
    if (rgba.matches(value)) {
        return (value.takeLast(2).toInt(16) shl 24) or value.substring(1, 7).toInt(16)
    }
    val color = color(value) ?: return null
    return ((opacity.toFloat() * 255).toInt() shl 24) or rgb(color)
}

private fun font(args: List<String>): String? {
    val key = args.take(2).joinToString(":")
    val full = if (':' in key) key else "minecraft:$key"
    return full.takeIf(fontKey::matches)
}

private val disabled = setOf("false", "off")

internal fun RichStyle.styled(name: String, args: List<String>): RichStyle? {
    val enabled = !name.startsWith('!') && args.firstOrNull()?.lowercase() !in disabled
    return when (name) {
        "font" -> font(args)?.let(::withFont)
        "shadow" -> shadow(args)?.let(::withShadow)
        "!shadow" -> if (args.isEmpty()) withShadow(0) else null
        "color", "colour", "c" -> args.firstOrNull()?.let(::color)?.let(::withColor)
        else -> decorate(name, enabled)
    }
}

private fun RichStyle.decorate(name: String, enabled: Boolean): RichStyle? = when (name.removePrefix("!")) {
    "b", "bold" -> withBold(enabled)
    "i", "em", "italic" -> withItalic(enabled)
    "st", "strikethrough" -> withStrikethrough(enabled)
    "u", "underlined" -> withUnderlined(enabled)
    "obf", "obfuscated" -> withObfuscated(enabled)
    else -> color(name)?.let(::withColor)
}

private val legacyColors = palette.keys.toList()

internal fun RichStyle.legacy(code: Char, hex: String?, nested: Boolean): RichStyle? = when (code) {
    'l' -> withBold(true)
    'o' -> withItalic(true)
    'm' -> withStrikethrough(true)
    'n' -> withUnderlined(true)
    'k' -> withObfuscated(true)
    'r' -> RichStyle()
    else -> legacyColor(hex ?: legacyColors.getOrNull(code.digitToIntOrNull(16) ?: -1), nested)
}

private fun RichStyle.legacyColor(color: String?, nested: Boolean): RichStyle? = when {
    color == null -> null

    !nested -> RichStyle().withColor(color)

    else -> withColor(color).withBold(false).withItalic(false).withStrikethrough(false)
        .withUnderlined(false).withObfuscated(false)
}

internal fun String.legacyHex(start: Int): String? {
    if (start + 12 > length) return null
    val result = StringBuilder("#")
    for (i in start until start + 12 step 2) {
        if ((this[i] != '&' && this[i] != '§') || this[i + 1].digitToIntOrNull(16) == null) return null
        result.append(this[i + 1].uppercaseChar())
    }
    return result.toString()
}
