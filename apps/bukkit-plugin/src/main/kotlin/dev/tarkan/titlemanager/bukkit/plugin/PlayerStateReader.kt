package dev.tarkan.titlemanager.bukkit.plugin

import dev.tarkan.titlemanager.bukkit.text.HudFormatting
import org.bukkit.entity.Player

internal class PlayerStateReader(private val api: ClassLoader, private val diagnostics: HudFormatting) {
    private val hasSwimming by lazy {
        val supported = api.loadClass("org.bukkit.entity.LivingEntity").methods.any {
            it.name == "isSwimming" && it.parameterCount == 0 && it.returnType == Boolean::class.java
        }
        if (!supported) diagnostics.playerPlaceholder("is-swimming",
            "Swimming state is unavailable on this server. Use %{is-swimming|default:Unknown} for a fallback.")
        supported
    }

    fun swimming(player: Player): Boolean? = if (hasSwimming) player.isSwimming else null

    private val bukkitLocale by lazy {
        api.loadClass("org.bukkit.entity.Player").methods.any { it.name == "getLocale" && it.parameterCount == 0 }
    }

    private val legacyLocale = object : ClassValue<(Player.Spigot) -> String?>() {
        override fun computeValue(type: Class<*>): (Player.Spigot) -> String? {
            // CraftPlayer returns an anonymous implementation. The modern API removed this getter.
            val getter = type.methods.firstOrNull { it.name == "getLocale" && it.parameterCount == 0 }
            if (getter == null || !getter.trySetAccessible()) {
                diagnostics.playerPlaceholder("locale", "The player locale is unavailable on this server.")
                return { null }
            }
            diagnostics.playerPlaceholder("locale", "Reading the player locale through the legacy Spigot API.")
            return { getter.invoke(it) as String? }
        }
    }

    @Suppress("DEPRECATION") // Bukkit's String getter is also present on servers without Paper's locale().
    fun locale(player: Player): String? {
        val locale = if (bukkitLocale) player.locale else player.spigot().let { legacyLocale.get(it.javaClass)(it) }
        return locale?.replace('-', '_')?.lowercase()
    }
}
