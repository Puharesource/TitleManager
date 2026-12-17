package dev.tarkan.titlemanager.bukkit.integration

import java.util.regex.Pattern
import me.clip.placeholderapi.PlaceholderAPI
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin

// Animation frames combine the results of explicit lookups with unexpanded %requests%
// in one string. Keep literal percent signs out of both ordinary parsers until delivery.
// A single Unicode noncharacter preserves offsets in MiniMessage gradients.
internal const val LITERAL_PERCENT = '\uFDD0'
internal val externalTokens: Pattern = Pattern.compile("%[^% $LITERAL_PERCENT]+%|$LITERAL_PERCENT")

class ExternalPlaceholderIntegration @JvmOverloads constructor(
    private val plugin: JavaPlugin,
    private val expand: (Player, String) -> String = { player, text -> PlaceholderAPI.setPlaceholders(player, text) }
) {
    private companion object {
        private const val PLACEHOLDER_API_PLUGIN = "PlaceholderAPI"
        private const val PLACEHOLDER_API_CLASS = "me.clip.placeholderapi.PlaceholderAPI"
    }

    private val isPlaceholderApiAvailable = isClassPresent(PLACEHOLDER_API_CLASS)

    fun replace(player: Player, text: String): String {
        if (!isPlaceholderApiAvailable || !plugin.server.pluginManager.isPluginEnabled(PLACEHOLDER_API_PLUGIN)) {
            return text
        }

        return expand(player, text)
    }

    private fun isClassPresent(className: String): Boolean {
        return try {
            Class.forName(className, false, plugin.javaClass.classLoader)
            true
        } catch (_: ClassNotFoundException) {
            false
        }
    }
}
