package dev.tarkan.titlemanager.bukkit.api.internal

import dev.tarkan.titlemanager.text.InlineObject
import java.util.UUID
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.`object`.ObjectContents
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.TranslatableComponent
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import net.kyori.adventure.text.minimessage.tag.Tag
import net.kyori.adventure.text.minimessage.tag.resolver.ArgumentQueue
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver

// Native Adventure sprites always have an atlas. Carry the original arguments through
// MiniMessage's style processing, then convert to RichText before choosing a target.
private const val SPRITE = "titlemanager.sprite"
private const val HEAD = "titlemanager.head"

private val key = Regex("(?:[a-z0-9._-]+:)?[a-z0-9._/-]+")
private val name = Regex("[A-Za-z0-9_]{1,16}")
private val uuid = Regex("[a-fA-F0-9]{8}(?:-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}")
private val expression = Regex("""%\{[^}]+}|%[^% ]+%""")

private fun String.identifier() = if ('%' in this) expression.replace(this, "x") else this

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
fun inlineTags(values: List<Component>): TagResolver {
    // Replace slots after MiniMessage has determined argument boundaries, exactly once.
    fun String.resolve(): String = if (values.isEmpty()) this else slot.replace(this) { match ->
        val index = match.groupValues[1].toIntOrNull() ?: return@replace ""
        values.getOrNull(index)?.let { PlainTextComponentSerializer.plainText().serialize(it) }.orEmpty()
    }
    fun String.checkable() = if (values.isEmpty()) identifier() else this
    return TagResolver.builder()
        .tag("sprite") { args, context ->
            val first = args.source().resolve()
            val second = if (args.hasNext()) args.source().resolve() else null
            if (args.hasNext() || !key.matches(first.checkable()) || (second != null && !key.matches(second.checkable()))) {
                if (values.isNotEmpty()) return@tag Tag.selfClosingInserting(Component.empty())
                throw context.newException("Invalid sprite. Use <sprite:item/diamond> or <sprite:items:'hud:item/ruby'>.")
            }
            Tag.selfClosingInserting(Component.translatable(SPRITE, listOfNotNull(first, second).map { Component.text(it) }))
        }
        .tag("head") { args, context ->
            val source = args.source().resolve()
            val hat = if (args.hasNext()) args.pop().value() else "true"
            val id = source.checkable()
            if (!name.matches(id) && !uuid.matches(id) && !(('/' in id || ':' in id) && key.matches(id))) {
                if (values.isNotEmpty()) return@tag Tag.selfClosingInserting(Component.empty())
                throw context.newException("Invalid head. Supply a player name, UUID or skin texture path.")
            }
            if (args.hasNext() || hat.toBooleanStrictOrNull() == null) {
                throw context.newException("Use true or false for the optional outer layer of a head.")
            }
            Tag.selfClosingInserting(Component.translatable(HEAD, Component.text(source), Component.text(hat)))
        }
        .build()
}

internal fun TranslatableComponent.inlineObject(): InlineObject {
    val args = arguments().map { (it.value() as TextComponent).content() }
    return when (key()) {
        HEAD -> InlineObject.PlayerHead(args.first(), args.last().toBooleanStrict())
        SPRITE -> InlineObject.Sprite(args.last(), args.first().takeIf { args.size == 2 })
        else -> error("Unknown inline object")
    }
}

internal fun InlineObject.contents(): ObjectContents? = when (this) {
    is InlineObject.Sprite -> {
        val explicit = atlas
        when {
            !key.matches(source) -> null
            explicit == null -> ObjectContents.sprite(Key.key(source))
            key.matches(explicit) -> ObjectContents.sprite(Key.key(explicit), Key.key(source))
            else -> null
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
