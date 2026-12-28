package dev.tarkan.titlemanager.bukkit.configuration

import dev.tarkan.titlemanager.bukkit.api.HudText
import dev.tarkan.titlemanager.bukkit.api.internal.inlineMarker
import dev.tarkan.titlemanager.bukkit.api.internal.miniMessage
import dev.tarkan.titlemanager.bukkit.api.internal.toComponent
import dev.tarkan.titlemanager.bukkit.api.internal.visualTags
import dev.tarkan.titlemanager.bukkit.text.createLint
import dev.tarkan.titlemanager.minecraft.authoring.SourceValue
import dev.tarkan.titlemanager.text.InlineObject
import dev.tarkan.titlemanager.text.TextShadow
import dev.tarkan.titlemanager.text.richText
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.minimessage.tag.Tag
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import java.nio.file.Path
import kotlin.io.path.name
import kotlin.io.path.notExists

private val styleName = Regex("[a-zA-Z0-9._-]+")

@Serializable
internal class StylesConfiguration(val styles: Map<String, NamedStyle>)

@Serializable
internal class ShadowSettings(val color: String, val opacity: Double = 0.25)

private fun JsonElement.toShadow(): TextShadow {
    if (this is JsonPrimitive) {
        require(content.equals("false", ignoreCase = true)) { "Use shadow: false or specify shadow.color and optional shadow.opacity." }
        return TextShadow.disabled()
    }
    val settings = try {
        Json.decodeFromJsonElement(ShadowSettings.serializer(), this)
    } catch (error: IllegalArgumentException) {
        throw IllegalArgumentException("shadow: ${error.message}", error)
    }
    return HudText.shadow(settings.color, settings.opacity)
}

@Serializable
internal class NamedStyle(
    val color: String? = null,
    val font: String? = null,
    val bold: Boolean? = null,
    val italic: Boolean? = null,
    val underlined: Boolean? = null,
    val strikethrough: Boolean? = null,
    val obfuscated: Boolean? = null,
    val shadow: JsonElement? = null,
    val fallback: FontFallback? = null,
) {
    fun tag(): Tag {
        val style = richText("", color, font, bold, italic, underlined, strikethrough, obfuscated, shadow = shadow?.toShadow()).toComponent { value ->
            NamedTextColor.NAMES.value(value) ?: TextColor.fromHexString(value)?.takeIf { value.length == 7 }
                ?: throw IllegalArgumentException("Invalid color '$value'. Use a named color or #RRGGBB.")
        }.style()
        require(!style.isEmpty) { "Specify at least one formatting property." }
        return Tag.styling { it.merge(style) }
    }

    // Delivery only sees the font key. Combine matching rules without losing
    // a pack ID supplied separately in advanced.yml.
    fun addFallback(path: String, rules: MutableMap<String, FontFallback>) {
        if (fallback == null) return
        requireNotNull(font) { "$path.fallback requires a font." }
        fallback.validate("$path.fallback")
        val existing = rules[font]
        fun merge(field: String, previous: String?, value: String?): String? {
            require(previous == null || value == null || previous == value) {
                "$path.fallback.$field conflicts with another fallback for $font in styles.yml or advanced.yml."
            }
            return value ?: previous
        }
        rules[font] = fallback.copy(
            text = merge("text", existing?.text, fallback.text),
            packId = merge("packId", existing?.packId, fallback.packId),
        )
    }
}

/** Compile once per reload. All players and features share the same immutable tags. */
internal class NamedStyles(folder: Path, advanced: AdvancedConfiguration, settings: (Path) -> SourceValue.Mapping) {
    val icons = loadIcons(folder, settings)
    val parser: MiniMessage
    val validationTags: TagResolver
    val validation by lazy { createLint(validationTags) }
    val fallbacks: Map<String, FontFallback>

    init {
        val file = folder.resolve(ConfigurationFiles.STYLES_CONFIGURATION_FILE_NAME)
        try {
            val styles = if (file.notExists()) {
                emptyMap()
            } else {
                settings(file).decodeSettings<StylesConfiguration>().styles
            }
            val rules = advanced.fontFallbacks.toMutableMap()
            val tags = styles.mapValues { (name, style) ->
                val path = "styles.$name"
                require(styleName.matches(name)) { "$path: Use letters, digits, dot, underscore or hyphen in a style name." }
                style.addFallback(path, rules)
                try {
                    style.tag()
                } catch (error: IllegalArgumentException) {
                    throw IllegalArgumentException("$path: ${error.message}", error)
                }
            }
            fallbacks = rules
            val styleTag = TagResolver.resolver("style") { args, context ->
                val name = args.popOr("Missing style name").value()
                if (args.hasNext()) throw context.newException("Use <style:name> with one name.")
                tags[name] ?: throw context.newException("Unknown style '$name'. Define styles.$name in styles.yml.")
            }
            parser = if (tags.isEmpty()) miniMessage else MiniMessage.builder().tags(TagResolver.resolver(visualTags, styleTag)).build()
            val icon = iconTag { name -> if (name in icons) InlineObject.NamedIcon(name).inlineMarker() else null }
            validationTags = TagResolver.resolver(styleTag, icon)
        } catch (error: Exception) {
            throw ConfigurationLoadException(file.name, error)
        }
    }
}
