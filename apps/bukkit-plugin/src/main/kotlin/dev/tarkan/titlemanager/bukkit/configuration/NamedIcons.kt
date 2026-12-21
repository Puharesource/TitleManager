package dev.tarkan.titlemanager.bukkit.configuration

import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.decodeFromStream
import dev.tarkan.titlemanager.bukkit.api.internal.inlineMarker
import dev.tarkan.titlemanager.bukkit.api.internal.validHeadSource
import dev.tarkan.titlemanager.bukkit.api.internal.validSpriteKey
import dev.tarkan.titlemanager.bukkit.context.PlayerContext
import dev.tarkan.titlemanager.bukkit.integration.LITERAL_PERCENT
import dev.tarkan.titlemanager.bukkit.integration.externalTokens
import dev.tarkan.titlemanager.bukkit.plugin.compilePipeline
import dev.tarkan.titlemanager.bukkit.text.ComponentSerializer
import dev.tarkan.titlemanager.parser.IntermediaryParsedAnimationLine
import dev.tarkan.titlemanager.parser.IntermediaryTextNode
import dev.tarkan.titlemanager.parser.IntermediaryVariablePlaceholderNode
import dev.tarkan.titlemanager.parser.placeholder.variable.VariablePlaceholderRegistry
import dev.tarkan.titlemanager.text.InlineObject
import dev.tarkan.titlemanager.time.Timing
import kotlinx.serialization.Serializable
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.tag.Tag
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import java.nio.file.Path
import kotlin.io.path.inputStream
import kotlin.io.path.name
import kotlin.io.path.notExists

@Serializable
internal class IconsConfiguration(val icons: Map<String, NamedIcon>)

@Serializable
internal class NamedIcon(
    val sprite: String? = null,
    val head: String? = null,
    val atlas: String? = null,
    val fallback: String? = null,
) {
    fun validate(path: String) {
        require((sprite == null) != (head == null)) { "$path: Specify exactly one sprite or head." }
        require(atlas == null || (sprite != null && validSpriteKey(atlas))) { "$path.atlas: Use a valid atlas key on a sprite only." }
        require(sprite == null || validSpriteKey(sprite, template = true)) { "$path.sprite: Invalid sprite identifier." }
        require(head == null || validHeadSource(head, template = true)) { "$path.head: Supply a player name, UUID or texture key." }
    }

    fun compile(
        name: String?,
        variables: VariablePlaceholderRegistry<PlayerContext>,
        placeholders: PlaceholderConfiguration,
        hat: Boolean = true,
    ): (PlayerContext) -> Component {
        val path = if (name == null) "Inline object" else "icons.yml: icons.$name"
        fun template(field: String, source: String): (PlayerContext) -> String? {
            if ('%' !in source) return { source }
            val nodes = IntermediaryParsedAnimationLine(Timing.default, source).parseVariables()
            val parts = nodes.map { node ->
                when (node) {
                    is IntermediaryTextNode -> { context: PlayerContext ->
                        var missing = false
                        externalTokens.replace(node.text) { token ->
                            context.expandExternal(token.value).also { if (it.isEmpty() || it == token.value) missing = true }
                        }.takeUnless { missing }
                    }

                    is IntermediaryVariablePlaceholderNode -> {
                        val pipeline = try {
                            variables.compilePipeline(node, placeholders)
                        } catch (failure: IllegalArgumentException) {
                            throw ConfigurationException("$path.$field: ${failure.message}", failure)
                        }

                        // Icon arguments are data. Never parse a resolved value as markup.
                        fun value(context: PlayerContext) = pipeline?.resolve(context, TextFormat.LEGACY)
                            ?.takeIf { it.available && it.display.isNotEmpty() }?.display?.replace(LITERAL_PERCENT, '%')
                        ::value
                    }

                    else -> error("Unexpected icon node")
                }
            }
            return resolve@{ context ->
                val value = buildString {
                    for (part in parts) append(part(context) ?: return@resolve null)
                }
                if ('§' in value) {
                    PlainTextComponentSerializer.plainText().serialize(ComponentSerializer.deserialize(value))
                } else {
                    value
                }
            }
        }
        val source = if (sprite != null) template("sprite", sprite) else template("head", requireNotNull(head))
        val alternative = fallback?.let { template("fallback", it) }
        return { context ->
            val label = alternative?.invoke(context)
            if (alternative != null && label == null) {
                context.plugin.hudFormatting.inlineIssue("$path.fallback: Placeholder unavailable or empty. Check its provider.")
            }
            val id = source(context)
            val image = when {
                id == null -> null
                sprite != null && validSpriteKey(id) -> InlineObject.Sprite(id, atlas, label)
                head != null && validHeadSource(id) -> InlineObject.PlayerHead(id, hat, label)
                else -> null
            }
            if (image != null) {
                image.inlineMarker()
            } else {
                val reason = if (id == null) "Placeholder unavailable or empty" else "Invalid identifier after substitution"
                val action = if (label == null) "No readable alternative available." else "Using fallback text."
                context.plugin.hudFormatting.inlineIssue("$path: $reason. $action")
                Component.text(label.orEmpty())
            }
        }
    }
}

internal fun loadIcons(folder: Path): Map<String, NamedIcon> {
    val file = folder.resolve(ConfigurationFiles.ICONS_CONFIGURATION_FILE_NAME)
    if (file.notExists()) return emptyMap()
    try {
        val icons = file.inputStream().use { Yaml.default.decodeFromStream<IconsConfiguration>(it).icons }
        for ((name, icon) in icons) icon.validate("icons.$name")
        return icons
    } catch (error: Exception) {
        throw ConfigurationLoadException(file.name, error)
    }
}

internal fun iconTag(resolve: (String) -> Component?): TagResolver = TagResolver.resolver("icon") { args, context ->
    val name = args.popOr("Missing icon name").value()
    if (args.hasNext()) throw context.newException("Use <icon:name> with one name.")
    val icon = resolve(name) ?: throw context.newException("Unknown icon '$name'. Define icons.$name in icons.yml.")
    Tag.selfClosingInserting(icon)
}
