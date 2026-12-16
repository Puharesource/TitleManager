package dev.tarkan.titlemanager.bukkit.text

import dev.tarkan.titlemanager.bukkit.diagnostics.RuntimeServerVersion
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import java.util.concurrent.atomic.AtomicBoolean

/** Convert before component parsing and sidebar splitting so all HUD surfaces
 * see the same colors and duplicate suppression compares what can be sent. */
internal class HudFormatting(private val version: RuntimeServerVersion, private val warn: (String) -> Unit) {
    private val reported = AtomicBoolean()
    private val legacy = version.minecraftVersion?.let {
        it.startsWith("1.") && it.substringAfter('.').substringBefore('.').toIntOrNull() in 8..15
    } == true

    fun adapt(text: String): String {
        if (!legacy || !text.contains("§x", ignoreCase = true)) return text
        return rgb.replace(text) { match ->
            val hex = match.value.drop(2).replace("§", "")
            val closest = NamedTextColor.nearestTo(TextColor.color(hex.toInt(16)))
            if (reported.compareAndSet(false, true)) {
                warn("Minecraft ${version.minecraftVersion} lacks RGB colors. Using the nearest legacy colors, e.g. #$hex → $closest.")
            }
            "§" + palette.indexOf(closest).toString(16)
        }
    }

    private companion object {
        val rgb = Regex("§x(?:§[0-9a-f]){6}", RegexOption.IGNORE_CASE)
        val palette = listOf(
            NamedTextColor.BLACK, NamedTextColor.DARK_BLUE, NamedTextColor.DARK_GREEN, NamedTextColor.DARK_AQUA,
            NamedTextColor.DARK_RED, NamedTextColor.DARK_PURPLE, NamedTextColor.GOLD, NamedTextColor.GRAY,
            NamedTextColor.DARK_GRAY, NamedTextColor.BLUE, NamedTextColor.GREEN, NamedTextColor.AQUA,
            NamedTextColor.RED, NamedTextColor.LIGHT_PURPLE, NamedTextColor.YELLOW, NamedTextColor.WHITE
        )
    }
}
