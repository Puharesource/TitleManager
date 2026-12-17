package dev.tarkan.titlemanager.bukkit.api

import dev.tarkan.titlemanager.bukkit.api.internal.miniMessage
import dev.tarkan.titlemanager.bukkit.api.internal.toComponent
import dev.tarkan.titlemanager.bukkit.api.internal.toRichText
import dev.tarkan.titlemanager.text.RichText
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer

/** Server-independent conversions for literal HUD content. */
object HudText {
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
