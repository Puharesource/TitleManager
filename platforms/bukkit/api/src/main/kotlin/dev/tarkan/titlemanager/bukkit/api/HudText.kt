package dev.tarkan.titlemanager.bukkit.api

import dev.tarkan.titlemanager.bukkit.api.internal.inlineMarker
import dev.tarkan.titlemanager.bukkit.api.internal.miniMessage
import dev.tarkan.titlemanager.bukkit.api.internal.toComponent
import dev.tarkan.titlemanager.bukkit.api.internal.toRichText
import dev.tarkan.titlemanager.bukkit.api.internal.validHeadSource
import dev.tarkan.titlemanager.bukkit.api.internal.validSpriteKey
import dev.tarkan.titlemanager.text.InlineObject
import dev.tarkan.titlemanager.text.RichText
import dev.tarkan.titlemanager.text.TextShadow
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.ShadowColor
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.minimessage.tag.Tag
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer
import java.util.UUID

/** Server-independent conversions for literal HUD content. */
object HudText {
    private val shadowHex = Regex("#[0-9a-fA-F]{6}([0-9a-fA-F]{2})?")

    /** Omit [atlas] for version-aware selection. An empty [fallback] hides a decorative image. */
    @JvmStatic
    @JvmOverloads
    fun sprite(source: String, atlas: String? = null, fallback: String? = null): RichText {
        require(validSpriteKey(source, template = true)) { "Invalid sprite identifier '$source'." }
        require(atlas == null || validSpriteKey(atlas)) { "Invalid atlas identifier '$atlas'." }
        return RichText("", inlineObject = InlineObject.Sprite(source, atlas, fallback))
    }

    /** A player name, UUID or skin texture path. Set [hat] to false to hide the outer layer. */
    @JvmStatic
    @JvmOverloads
    fun head(source: String, hat: Boolean = true, fallback: String? = null): RichText {
        require(validHeadSource(source, template = true)) { "Invalid head identifier '$source'." }
        return RichText("", inlineObject = InlineObject.PlayerHead(source, hat, fallback))
    }

    @JvmStatic
    @JvmOverloads
    fun head(player: UUID, hat: Boolean = true, fallback: String? = null) = head(player.toString(), hat, fallback)

    /** A reference resolved against icons.yml when a Title or Sidebar is shown. */
    @JvmStatic
    fun icon(name: String): RichText {
        require(name.isNotBlank()) { "Supply a named icon from icons.yml." }
        return RichText("", inlineObject = InlineObject.NamedIcon(name))
    }

    // Only the standalone parser defers name resolution. The configured parser
    // validates references and resolves the definition for the current player.
    private val iconReference = TagResolver.resolver("icon") { args, context ->
        val name = args.popOr("Missing icon name").value()
        if (name.isBlank() || args.hasNext()) throw context.newException("Use <icon:name> with one name.")
        Tag.selfClosingInserting(InlineObject.NamedIcon(name).inlineMarker())
    }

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
    fun parse(source: String): RichText = miniMessage.deserialize(source, iconReference).toRichText()

    /**
     * Imports visual text spans serialized with Adventure's GsonComponentSerializer.
     * Hover, click and insertion events are discarded.
     * @throws IllegalArgumentException if any span is a non-text component.
     */
    @JvmStatic
    fun fromAdventureJson(json: String): RichText = GsonComponentSerializer.gson().deserialize(json).toRichText(authored = false)

    /** Exports Adventure JSON without linking the caller to TitleManager's private Adventure classes. */
    @JvmStatic
    fun toAdventureJson(text: RichText): String = GsonComponentSerializer.gson().serialize(
        text.toComponent { color ->
            NamedTextColor.NAMES.value(color) ?: requireNotNull(TextColor.fromHexString(color)) { "Unknown color $color" }
        },
    )
}
