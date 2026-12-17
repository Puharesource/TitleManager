package dev.tarkan.titlemanager.bukkit.text

import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeServerVersion
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.event.ClickEvent
import dev.tarkan.titlemanager.bukkit.runtime.adapter.bukkitapi.hasFont
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import java.util.concurrent.ConcurrentHashMap

/** Convert before component parsing and sidebar splitting so all HUD surfaces
 * see the same colors and duplicate suppression compares what can be sent. */
internal class HudFormatting(private val version: RuntimeServerVersion, private val warn: (String) -> Unit) {
    private val warnings = ConcurrentHashMap<String, String>()
    val warning: String? get() = warnings.takeIf { it.isNotEmpty() }?.toSortedMap()?.values?.joinToString(" ")

    private fun report(field: String, message: String) {
        if (warnings.putIfAbsent(field, message) == null) warn(message)
    }

    fun playerPlaceholder(name: String, message: String) {
        report("placeholder:$name", "%{$name}: $message")
    }

    fun transformation(provider: String, operation: String) {
        report("placeholder.$provider.$operation", "Placeholder '$provider' failed at '$operation'. Check the input or supply |default:Unknown.")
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

    fun delivery(text: Component, surface: String, fonts: Boolean): Component {
        if (fonts || !text.hasFont()) return text
        fun fallback(part: Component, inherited: String?): Component {
            val font = part.font()?.asString() ?: inherited
            var result = part
            if (font != null && font != "minecraft:default" && part is TextComponent) {
                val readable = privateGlyph.replace(part.content(), "")
                if (readable != part.content()) {
                    report("glyph:$surface", "$surface rejected private-use glyphs in $font. Supply readable fallback text.")
                    result = part.content(readable)
                }
                if (readable.isNotEmpty()) {
                    report("font:$surface", "This $surface adapter cannot send $font. Using the default font.")
                }
            }
            return result.font(null).children(part.children().map { fallback(it, font) })
        }
        return fallback(text, null).compact()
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
        if (!warnings.containsKey("RGB")) {
            val message = "Minecraft ${version.minecraftVersion} lacks RGB colors. Using the nearest legacy colors, e.g. #$hex → $closest."
            report("RGB", message)
        }
        return closest
    }

    private companion object {
        val privateGlyph = Regex("""\p{Co}""")
        val rgb = Regex("§x(?:§[0-9a-f]){6}", RegexOption.IGNORE_CASE)
        val palette = listOf(
            NamedTextColor.BLACK, NamedTextColor.DARK_BLUE, NamedTextColor.DARK_GREEN, NamedTextColor.DARK_AQUA,
            NamedTextColor.DARK_RED, NamedTextColor.DARK_PURPLE, NamedTextColor.GOLD, NamedTextColor.GRAY,
            NamedTextColor.DARK_GRAY, NamedTextColor.BLUE, NamedTextColor.GREEN, NamedTextColor.AQUA,
            NamedTextColor.RED, NamedTextColor.LIGHT_PURPLE, NamedTextColor.YELLOW, NamedTextColor.WHITE
        )
    }
}

internal fun usesLegacyColors(minecraftVersion: String?): Boolean = minecraftVersion?.let {
    it.startsWith("1.") && it.substringAfter('.').substringBefore('.').toIntOrNull() in 8..15
} == true
