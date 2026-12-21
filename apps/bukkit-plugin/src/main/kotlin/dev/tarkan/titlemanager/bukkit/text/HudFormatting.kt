package dev.tarkan.titlemanager.bukkit.text

import dev.tarkan.titlemanager.bukkit.configuration.FontFallback
import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeServerVersion
import dev.tarkan.titlemanager.minecraft.platform.Support
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.ObjectComponent
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.TranslatableComponent
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.`object`.PlayerHeadObjectContents
import net.kyori.adventure.text.`object`.SpriteObjectContents

/** Shared by live component conversion and offline checks with a supplied Server version. */
internal class ComponentSupport(version: String?) {
    private val release = version?.split('.')?.mapNotNull(String::toIntOrNull).orEmpty()
    private fun since121(patch: Int) = (release.firstOrNull() ?: 0) >= 26 ||
        (release.getOrNull(1) == 21 && (release.getOrNull(2) ?: 0) >= patch)
    val nativeShadows = since121(4)
    val nativeObjects = since121(9)
    val blocks = Key.key("blocks")
    val items = Key.key("items")
    private val itemAtlas = if (since121(11)) items else blocks

    fun vanillaAtlas(sprite: Key): Key? = when {
        sprite.namespace() != "minecraft" -> null
        sprite.value().startsWith("item/") -> itemAtlas
        sprite.value().startsWith("block/") -> blocks
        else -> null
    }
}

/** Convert before component parsing and sidebar splitting so all HUD surfaces
 * see the same colors and duplicate suppression compares what can be sent. */
internal class HudFormatting(private val version: RuntimeServerVersion, private val warn: (String) -> Unit) {
    private val warnings = linkedMapOf<String, String>()
    private val placeholderWarnings = linkedSetOf<String>()
    val warning: String?
        get() = synchronized(placeholderWarnings) {
            (warnings.toSortedMap().values + placeholderWarnings).joinToString(" ").ifEmpty { null }
        }

    fun formatPlaceholder(kind: String, data: String?, fallback: String = "", format: () -> String): String = try {
        format()
    } catch (error: IllegalArgumentException) {
        val message = "Invalid $kind placeholder '${data.orEmpty()}'. ${error.message}"
        val first = synchronized(placeholderWarnings) {
            val added = placeholderWarnings.add(message)
            if (placeholderWarnings.size > MAX_PLACEHOLDER_WARNINGS) {
                placeholderWarnings.remove(placeholderWarnings.first())
            }
            added
        }
        if (first) warn(message)
        fallback
    }

    // Keep per-recipient evidence independent of the global, deduplicated diagnostics log.
    private val request = ScopedValue.newInstance<MutableMap<String, String>>()

    fun deliveryReport(deliver: () -> Support): Support {
        val changes = linkedMapOf<String, String>()
        val route = ScopedValue.where(request, changes).call<Support, RuntimeException> { deliver() }
        return if (changes.isEmpty()) route else Support(SupportLevel.DEGRADED, route.reason + ". " + changes.values.joinToString(" "))
    }

    private fun report(field: String, message: String) {
        if (request.isBound) request.get().putIfAbsent(field, message)
        synchronized(placeholderWarnings) {
            if (warnings.putIfAbsent(field, message) != null) return
            if (warnings.size > MAX_PLACEHOLDER_WARNINGS) warnings.remove(warnings.keys.first())
        }
        warn(message)
    }

    fun resetWarnings() = synchronized(placeholderWarnings) {
        warnings.clear()
        placeholderWarnings.clear()
    }

    fun playerPlaceholder(name: String, message: String) {
        report("placeholder:$name", "%{$name}: $message")
    }

    fun transformation(provider: String, operation: String) {
        report("placeholder.$provider.$operation", "Placeholder '$provider' failed at '$operation'. Check the input or supply |default:Unknown.")
    }

    fun unavailableWelcomeBar(reason: String) {
        report("welcome.boss-bar", "welcome.yml: Skipping the Boss bar ($reason). Other eligible Welcome parts remain available.")
    }

    fun bossBarFrame(path: String) {
        report("boss-bar.$path", "boss-bars.yml: $path produced an invalid frame. Keeping the last valid value or its default.")
    }

    fun invalidChatLink() {
        report("chat-link", "Announcement chat skipped open_url because its resolved value is not an http or https URL.")
    }

    private val inlineClipboard = version.minecraftVersion?.let {
        it.startsWith("1.") && it.substringAfter('.').substringBefore('.').toIntOrNull() in 8..14
    } == true

    fun copyChatValue(message: Component, value: String): Component {
        if (!inlineClipboard) return message.clickEvent(ClickEvent.copyToClipboard(value))
        report("chat-copy", "Minecraft ${version.minecraftVersion} lacks copy_to_clipboard. Showing the value in Announcement chat.")
        return message.append(Component.text(" ($value)"))
    }

    fun inlineValues() {
        report("values", "This server displays Sidebar values inline. Ordering scores remain visible.")
    }

    fun nativeScores() {
        report("style", "This server cannot style Sidebar numbers. Ordering scores use their native colour.")
    }

    fun visibleScores() {
        report("scores", "This server cannot hide Sidebar numbers. Ordering scores remain visible.")
    }

    fun truncated(field: String, limit: Int) {
        report(field, "Minecraft ${version.minecraftVersion} truncated a sidebar $field to fit the $limit UTF-16 unit limit.")
    }

    private val support = ComponentSupport(version.minecraftVersion)

    fun inlineIssue(message: String) = report("inline:$message", message)

    fun spriteAtlas(sprite: Key, explicit: Key?): Key {
        val vanilla = support.vanillaAtlas(sprite)
        val selected = explicit ?: vanilla ?: support.blocks
        if (!support.nativeObjects) return selected
        // Bound diagnostics by category even when a provider returns a new key every frame.
        if (vanilla == null || (selected != support.blocks && selected != support.items)) {
            report("sprite:pack", "Cannot verify $sprite in $selected. Check the player's resource pack.")
        } else if (selected != vanilla) {
            report(
                "sprite:atlas:$vanilla",
                "Vanilla $sprite uses $vanilla on Minecraft ${version.minecraftVersion}. " +
                    "Keeping the explicit $selected atlas. Omit the atlas for automatic selection.",
            )
        }
        return selected
    }

    private fun Component.needsAdaptation(): Boolean = this is ObjectComponent || this is TranslatableComponent || font() != null ||
        shadowColor() != null || children().any { it.needsAdaptation() }

    private fun ObjectComponent.native(portrait: RecipientPortrait): ObjectComponent {
        val head = contents() as? PlayerHeadObjectContents ?: return this
        val texture = head.texture()
        if (texture != null) {
            if (texture.namespace() != "minecraft") {
                report("head:pack", "Cannot verify skin texture $texture. Check the player's resource pack.")
            }
            return this
        }
        return portrait.resolve(head)?.let { contents(it) } ?: this
    }

    private fun ObjectComponent.asText(surface: String, limitation: String, fallback: String?, portrait: RecipientPortrait): Component {
        val label = fallback ?: when (val image = contents()) {
            is PlayerHeadObjectContents -> portrait.label(image)

            is SpriteObjectContents -> image.sprite().takeIf { it.namespace() == "minecraft" }?.value()
                ?.substringAfterLast('/')?.replace('_', ' ')?.replaceFirstChar { it.uppercase() }
        }
        val reason = if (label == null) "No readable alternative available." else "Using fallback text."
        report("object:$surface:$reason", "$limitation cannot display an inline object on $surface. $reason")
        return Component.text(label.orEmpty(), style()).children(children())
    }

    fun delivery(
        text: Component,
        surface: String,
        fonts: Boolean,
        fallbacks: Map<String, FontFallback>,
        loadedPacks: Map<String, Boolean>,
        portrait: RecipientPortrait,
        objectLimitation: Lazy<String?>,
        shadowLimitation: Lazy<String?>,
    ): Component {
        if (!text.needsAdaptation()) return text
        fun limitation(supported: Boolean, adapter: Lazy<String?>) = when {
            !supported -> "Minecraft ${version.minecraftVersion}"
            !fonts -> "This text adapter"
            else -> adapter.value
        }

        fun visit(part: Component, inherited: String?): Component {
            val key = part.font()?.asString()
            val font = key ?: inherited
            val icon = (part as? TranslatableComponent)?.takeIf { it.key() == "titlemanager.icon" }
            val image = if (icon == null) {
                part as? ObjectComponent
            } else {
                (icon.arguments().single().value() as ObjectComponent).style(part.style()).children(part.children())
            }
            var result = if (image == null) {
                part
            } else {
                val limitation = limitation(support.nativeObjects, objectLimitation)
                if (limitation == null) {
                    image.native(portrait)
                } else {
                    image.asText(surface, limitation, icon?.fallback(), portrait)
                }
            }
            if (part.shadowColor() != null) {
                val limitation = limitation(support.nativeShadows, shadowLimitation)
                if (limitation != null) {
                    report(
                        "shadow:$surface",
                        "$limitation cannot apply the shadow override to $surface. " +
                            "Using normal rendering. Custom shading requires a component adapter and Minecraft 1.21.4 or newer.",
                    )
                    result = result.shadowColor(null)
                }
            }
            if (font != null && font != "minecraft:default") {
                val rule = fallbacks[font]
                val loaded = rule?.packId?.let(loadedPacks::get)
                if (!fonts || loaded == false) {
                    val reason = if (!fonts) {
                        "This $surface adapter cannot send $font."
                    } else {
                        "$surface cannot use $font because the required pack is unavailable."
                    }
                    report("font:$surface", "$reason Using the default font.")
                    if (fonts && key != null) result = result.font(Key.key("minecraft:default"))
                    if (result is TextComponent && privateGlyph.containsMatchIn(result.content())) {
                        val replacement = rule?.text
                        if (replacement == null) {
                            report("glyph:$surface", "$surface rejected private-use glyphs in $font. Supply readable fallback text.")
                        } else {
                            report("fallback:$surface", "$surface used fallback text for private-use glyphs in $font.")
                        }
                        result = result.content(privateGlyph.replace(result.content()) { replacement.orEmpty() })
                    }
                } else if (loaded == null && key != null && font != "minecraft:uniform") {
                    report("pack:$surface", "$surface sent $font but resource pack status is unknown. Verify glyphs in game.")
                }
            }
            if (!fonts && key != null) result = result.font(null)
            var changed: MutableList<Component>? = null
            for ((index, child) in part.children().withIndex()) {
                val delivered = visit(child, font)
                if (delivered !== child) {
                    if (changed == null) changed = part.children().toMutableList()
                    changed[index] = delivered
                }
            }
            return if (changed == null) result else result.children(changed)
        }
        val delivered = visit(text, null)
        return if (fonts) delivered else delivered.compact()
    }

    val modernColors get() = !legacy

    private val legacy = usesLegacyColors(version.minecraftVersion)

    fun adapt(text: String): String {
        if (!legacy || !text.contains("§x", ignoreCase = true)) return text
        return rgb.replace(text) { match ->
            val hex = match.value.drop(2).replace("§", "")
            "§" + palette.indexOf(legacyColor(hex)).toString(16)
        }
    }

    fun titleColor(color: String): TextColor {
        NamedTextColor.NAMES.value(color)?.let { return it }
        val value = requireNotNull(TextColor.fromHexString(color)) { "Unknown color $color" }
        return if (legacy) legacyColor(color.drop(1)) else value
    }

    private fun legacyColor(hex: String): NamedTextColor {
        val closest = NamedTextColor.nearestTo(TextColor.color(hex.toInt(16)))
        if (request.isBound || synchronized(placeholderWarnings) { "RGB" !in warnings }) {
            val message = "Minecraft ${version.minecraftVersion} lacks RGB colors. Using the nearest legacy colors, e.g. #$hex → $closest."
            report("RGB", message)
        }
        return closest
    }

    private companion object {
        val privateGlyph = Regex("""\p{Co}""")
        const val MAX_PLACEHOLDER_WARNINGS = 64
        val rgb = Regex("§x(?:§[0-9a-f]){6}", RegexOption.IGNORE_CASE)
        val palette = listOf(
            NamedTextColor.BLACK, NamedTextColor.DARK_BLUE, NamedTextColor.DARK_GREEN, NamedTextColor.DARK_AQUA,
            NamedTextColor.DARK_RED, NamedTextColor.DARK_PURPLE, NamedTextColor.GOLD, NamedTextColor.GRAY,
            NamedTextColor.DARK_GRAY, NamedTextColor.BLUE, NamedTextColor.GREEN, NamedTextColor.AQUA,
            NamedTextColor.RED, NamedTextColor.LIGHT_PURPLE, NamedTextColor.YELLOW, NamedTextColor.WHITE,
        )
    }
}

internal fun usesLegacyColors(minecraftVersion: String?): Boolean = minecraftVersion?.let {
    it.startsWith("1.") && it.substringAfter('.').substringBefore('.').toIntOrNull() in 8..15
} == true
