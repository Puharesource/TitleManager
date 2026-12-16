package dev.tarkan.titlemanager.bukkit.text

import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeServerVersion
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import java.util.concurrent.ConcurrentHashMap

/** Convert before component parsing and sidebar splitting so all HUD surfaces
 * see the same colors and duplicate suppression compares what can be sent. */
internal class HudFormatting(private val version: RuntimeServerVersion, private val warn: (String) -> Unit) {
    private val warnings = ConcurrentHashMap<String, String>()
    private val placeholderWarnings = linkedSetOf<String>()
    val warning: String?
        get() = synchronized(placeholderWarnings) {
            (warnings.toSortedMap().values + placeholderWarnings).joinToString(" ").ifEmpty { null }
        }

    fun formatPlaceholder(kind: String, data: String?, fallback: String = "", format: () -> String): String {
        return try {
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
    }

    private fun report(field: String, message: String) {
        if (warnings.putIfAbsent(field, message) == null) warn(message)
    }

    fun truncated(field: String, limit: Int) {
        report(field, "Minecraft ${version.minecraftVersion} truncated a sidebar $field to fit the $limit UTF-16 unit limit.")
    }

    private val legacy = usesLegacyColors(version.minecraftVersion)

    fun adapt(text: String): String {
        if (!legacy || !text.contains("§x", ignoreCase = true)) return text
        return rgb.replace(text) { match ->
            val hex = match.value.drop(2).replace("§", "")
            val closest = NamedTextColor.nearestTo(TextColor.color(hex.toInt(16)))
            if (!warnings.containsKey("RGB")) {
                val message = "Minecraft ${version.minecraftVersion} lacks RGB colors. Using the nearest legacy colors, e.g. #$hex → $closest."
                report("RGB", message)
            }
            "§" + palette.indexOf(closest).toString(16)
        }
    }

    private companion object {
        const val MAX_PLACEHOLDER_WARNINGS = 64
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
