package dev.tarkan.titlemanager.bukkit.integration

import me.clip.placeholderapi.PlaceholderAPI
import org.bukkit.Server
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin

internal val externalTokens = Regex("%[^%_\\s]+_[^%\\r\\n]*%")

class ExternalPlaceholderIntegration @JvmOverloads constructor(
    private val plugin: JavaPlugin,
    private val expand: (Player, String) -> String = { player, text -> PlaceholderAPI.setPlaceholders(player, text) },
) {
    internal companion object {
        private val linked by lazy {
            try {
                Class.forName("me.clip.placeholderapi.PlaceholderAPI", false, ExternalPlaceholderIntegration::class.java.classLoader)
                true
            } catch (_: ClassNotFoundException) {
                false
            } catch (_: LinkageError) {
                false
            }
        }

        fun available(server: Server) = server.pluginManager.isPluginEnabled("PlaceholderAPI") && linked
    }

    fun replace(player: Player, text: String): String = resolve(player, text) ?: text

    internal fun resolve(player: Player, text: String): String? = if (available(plugin.server)) expand(player, text) else null
}
