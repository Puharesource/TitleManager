@file:Suppress("DEPRECATION")

package dev.tarkan.titlemanager.bukkit.titles

import dev.tarkan.titlemanager.engine.text.RichText
import dev.tarkan.titlemanager.minecraft.hud.title.ActiveTitle
import dev.tarkan.titlemanager.minecraft.platform.Support
import dev.tarkan.titlemanager.minecraft.platform.SupportLevel
import org.bukkit.ChatColor
import org.bukkit.entity.Player

/** Only link Bukkit types. A host may be running without Paper, Adventure or the installed plugin. */
@dev.tarkan.titlemanager.ExperimentalTitleManagerApi
internal class NativeTitles(version: String) : BukkitTitleRoute {
    private val release = version.substringBefore('-').split('.')
    private val major = release.first().toIntOrNull()
    private val minor = release.getOrNull(1)?.toIntOrNull()
    private val rgb = major != 1 || (minor ?: 0) >= 16
    private val support = when {
        major == null || minor == null -> Support(SupportLevel.UNKNOWN, "Unknown Bukkit version $version")
        major == 1 && minor < 12 -> Support(SupportLevel.UNAVAILABLE, "Bukkit $version lacks timed Titles. Supply a packet route.")
        else -> Support(SupportLevel.FULL, "Bukkit Player.sendTitle supports both lines and timing")
    }

    override fun support(player: Player) = support

    override fun show(player: Player, title: ActiveTitle) {
        val frame = title.title
        player.sendTitle(frame.text.line(), frame.subtitle?.line().orEmpty(), frame.fadeIn, frame.stay, frame.fadeOut)
    }

    override fun clear(player: Player) = player.sendTitle("", "", 0, 0, 0)

    private fun RichText.line() = buildString {
        for (span in runs()) {
            val style = span.style
            require(span.element == null && style.font == null && style.shadow == null) {
                "Inline elements, font keys and shadows need a component Title route."
            }
            require('§' !in span.text && '\n' !in span.text && '\r' !in span.text) {
                "Bukkit cannot send literal legacy codes or line breaks in a Title line."
            }
            appendColor(style.color)
            if (style.obfuscated == true) append("§k")
            if (style.bold == true) append("§l")
            if (style.strikethrough == true) append("§m")
            if (style.underlined == true) append("§n")
            if (style.italic == true) append("§o")
            append(span.text)
        }
    }

    private fun StringBuilder.appendColor(color: String?) {
        when {
            color == null -> if (isNotEmpty()) append("§r")

            color.startsWith('#') -> {
                require(rgb && color.length == 7 && color.drop(1).all { it in '0'..'9' || it.lowercaseChar() in 'a'..'f' }) {
                    "Unsupported Bukkit Title color $color"
                }
                append("§x")
                for (digit in color.drop(1)) append('§').append(digit)
            }

            else -> append(ChatColor.valueOf(color.uppercase()).also { require(it.isColor) })
        }
    }
}
