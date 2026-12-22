package dev.tarkan.titlemanager.bukkit.api.internal

import dev.tarkan.titlemanager.text.InlineObject
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.TranslatableComponent
import net.kyori.adventure.text.minimessage.tag.Tag
import net.kyori.adventure.text.minimessage.tag.resolver.ArgumentQueue
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import net.kyori.adventure.text.`object`.ObjectContents
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import java.util.UUID

// Native Adventure sprites always have an atlas. Carry the original arguments through
// MiniMessage's style processing, then convert to RichText before choosing a target.
private const val ICON = "titlemanager.named_icon"
private const val SPRITE = "titlemanager.sprite"
private const val HEAD = "titlemanager.head"

private val key = Regex("(?:[a-z0-9._-]+:)?[a-z0-9._/-]+")
private val name = Regex("[A-Za-z0-9_]{1,16}")
private val uuid = Regex("[a-fA-F0-9]{8}(?:-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}")
private val expression = Regex("""%\{[^}]+}|%[^% ]+%""")

private fun String.identifier() = if ('%' in this) expression.replace(this, "x") else this

/** @suppress */
@JvmSynthetic
fun validSpriteKey(value: String, template: Boolean = false) = key.matches(if (template) value.identifier() else value)

/** @suppress */
@JvmSynthetic
fun validHeadSource(value: String, template: Boolean = false): Boolean {
    val id = if (template) value.identifier() else value
    return name.matches(id) || uuid.matches(id) || (('/' in id || ':' in id) && key.matches(id))
}

// Colons inside unresolved placeholder expressions separate provider arguments,
// even in an unquoted MiniMessage identifier. At runtime the slots have no colons.
private fun ArgumentQueue.source(): String = buildString {
    append(popOr("Missing inline object identifier").value())
    while (hasNext() && lastIndexOf("%{") > lastIndexOf("}")) {
        append(':').append(pop().value())
    }
}

private val slot = Regex("""%\{tm_(\d+)}""")
internal val inlineTags = inlineTags(emptyList())

/** @suppress */
@JvmSynthetic
fun inlineTags(
    values: List<Component>,
    unavailable: Set<Int> = emptySet(),
    inlineIssue: (String) -> Unit = {},
): TagResolver {
    // Replace slots after MiniMessage has determined argument boundaries, exactly once.
    fun String.resolve(missing: () -> Unit = {}): String = if (values.isEmpty()) {
        this
    } else {
        slot.replace(this) { match ->
            val index = match.groupValues[1].toIntOrNull()
            val value = index?.let { values.getOrNull(it) }
            val text = value?.let { PlainTextComponentSerializer.plainText().serialize(it) }.orEmpty()
            if (text.isEmpty() || index in unavailable) missing()
            text
        }
    }
    fun String.checkable() = if (values.isEmpty()) identifier() else this
    return TagResolver.builder()
        .tag("sprite") { args, context ->
            var missing = false
            val first = args.source().resolve { missing = true }
            val second = if (args.hasNext()) args.source().resolve { missing = true } else null
            if (missing || args.hasNext() || !key.matches(first.checkable()) || (second != null && !key.matches(second.checkable()))) {
                if (values.isNotEmpty()) {
                    inlineIssue(
                        if (missing) {
                            "Sprite placeholder unavailable or empty. Check its provider or supply a default."
                        } else {
                            "Invalid sprite identifier after substitution. Check the sprite and atlas keys."
                        },
                    )
                    return@tag Tag.selfClosingInserting(Component.empty())
                }
                throw context.newException("Invalid sprite. Use <sprite:item/diamond> or <sprite:items:'hud:item/ruby'>.")
            }
            Tag.selfClosingInserting(Component.translatable(SPRITE, listOfNotNull(first, second).map { Component.text(it) }))
        }
        .tag("head") { args, context ->
            var missing = false
            val source = args.source().resolve { missing = true }
            if (missing) {
                inlineIssue("Head placeholder unavailable or empty. Check its provider or supply a default.")
                return@tag Tag.selfClosingInserting(Component.empty())
            }
            val hat = if (args.hasNext()) args.pop().value() else "true"
            if (!validHeadSource(source.checkable())) {
                if (values.isNotEmpty()) {
                    inlineIssue("Invalid head identifier after substitution. Supply a player name, UUID or skin texture path.")
                    return@tag Tag.selfClosingInserting(Component.empty())
                }
                throw context.newException("Invalid head. Supply a player name, UUID or skin texture path.")
            }
            if (args.hasNext() || hat.toBooleanStrictOrNull() == null) {
                throw context.newException("Use true or false for the optional outer layer of a head.")
            }
            Tag.selfClosingInserting(Component.translatable(HEAD, Component.text(source), Component.text(hat)))
        }
        .build()
}

/** @suppress */
@JvmSynthetic
fun InlineObject.inlineMarker(): TranslatableComponent = when (this) {
    is InlineObject.NamedIcon -> Component.translatable(ICON, Component.text(name))
    is InlineObject.PlayerHead -> Component.translatable(HEAD, Component.text(source), Component.text(hat))
    is InlineObject.Sprite -> Component.translatable(SPRITE, listOfNotNull(atlas, source).map { Component.text(it) })
}.fallback(fallback)

internal fun TranslatableComponent.inlineObject(): InlineObject {
    val args = arguments().map { (it.value() as TextComponent).content() }
    return when (key()) {
        ICON -> InlineObject.NamedIcon(args.single())
        HEAD -> InlineObject.PlayerHead(args.first(), args.last().toBooleanStrict(), fallback())
        SPRITE -> InlineObject.Sprite(args.last(), args.first().takeIf { args.size == 2 }, fallback())
        else -> error("Unknown inline object")
    }
}

internal fun InlineObject.contents(spriteAtlas: (Key, Key?) -> Key?): ObjectContents? = when (this) {
    is InlineObject.NamedIcon -> throw IllegalArgumentException("Resolve icon '$name' with the server's icons.yml before export.")

    is InlineObject.Sprite -> {
        val explicit = atlas
        if (!key.matches(source) || (explicit != null && !key.matches(explicit))) {
            null
        } else {
            val sprite = Key.key(source)
            val target = spriteAtlas(sprite, explicit?.let { Key.key(it) })
            if (target == null) ObjectContents.sprite(sprite) else ObjectContents.sprite(target, sprite)
        }
    }

    is InlineObject.PlayerHead -> ObjectContents.playerHead().hat(hat).let { head ->
        when {
            name.matches(source) -> head.name(source).build()
            uuid.matches(source) -> head.id(UUID.fromString(source)).build()
            key.matches(source) -> head.texture(Key.key(source)).build()
            else -> null
        }
    }
}
