package dev.tarkan.titlemanager.bukkit.api

import dev.tarkan.titlemanager.bukkit.api.internal.miniMessage
import dev.tarkan.titlemanager.bukkit.api.internal.toComponent
import dev.tarkan.titlemanager.bukkit.api.internal.toRichText
import dev.tarkan.titlemanager.text.RichText
import dev.tarkan.titlemanager.text.TextShadow
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.ShadowColor
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer

/** Server-independent conversions for literal HUD content. */
object HudText {
    private val shadowHex = Regex("#[0-9a-fA-F]{6}([0-9a-fA-F]{2})?")

    /** Uses a named colour or #RRGGBB at the given opacity. #RRGGBBAA supplies its own alpha. */
    @JvmStatic
    fun shadow(color: String): TextShadow = shadow(color, 0.25)

    @JvmStatic
    fun shadow(color: String, opacity: Double): TextShadow {
        require(opacity in 0.0..1.0) { "Invalid shadow opacity '$opacity'. Use a decimal from 0 to 1." }
        val named = NamedTextColor.NAMES.value(color.lowercase())
        require(named != null || shadowHex.matches(color)) {
            "Invalid shadow color '$color'. Use a named color, #RRGGBB or #RRGGBBAA."
        }
        if (named == null && color.length == 9) return TextShadow(requireNotNull(ShadowColor.fromHexString(color)).value())
        val rgb = named ?: requireNotNull(TextColor.fromHexString(color))
        return TextShadow(ShadowColor.shadowColor(rgb, (opacity.toFloat() * 255).toInt()).value())
    }

    /**
     * Parses visual MiniMessage tags, independently of server configuration.
     * Append untrusted values with [RichText.builder] instead of interpolating them into [source].
     */
    @JvmStatic
    fun parse(source: String): RichText = miniMessage.deserialize(source).toRichText()

    /**
     * Imports visual text spans serialized with Adventure's GsonComponentSerializer.
     * Hover, click and insertion events are discarded.
     * @throws IllegalArgumentException if any span is a non-text component.
     */
    @JvmStatic
    fun fromAdventureJson(json: String): RichText = GsonComponentSerializer.gson().deserialize(json).toRichText(authored = false)

    /** Exports Adventure JSON without linking the caller to TitleManager's private Adventure classes. */
    @JvmStatic
    fun toAdventureJson(text: RichText): String = GsonComponentSerializer.gson().serialize(text.toComponent { color ->
        NamedTextColor.NAMES.value(color) ?: requireNotNull(TextColor.fromHexString(color)) { "Unknown color $color" }
    })
}
