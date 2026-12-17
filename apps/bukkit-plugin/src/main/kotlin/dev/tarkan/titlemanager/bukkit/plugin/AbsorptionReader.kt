package dev.tarkan.titlemanager.bukkit.plugin

import dev.tarkan.titlemanager.bukkit.text.HudFormatting
import org.bukkit.entity.Player

/** Only constructed for a displayed absorption value. Older Spigot exposes points on the NMS player. */
internal class AbsorptionReader(api: ClassLoader, private val diagnostics: HudFormatting) {
    private val bukkit = api.loadClass("org.bukkit.entity.Damageable").methods.any {
        it.name == "getAbsorptionAmount" && it.parameterCount == 0 && it.returnType == Double::class.java
    }

    private val legacy = object : ClassValue<(Player) -> Double?>() {
        override fun computeValue(type: Class<*>): (Player) -> Double? {
            try {
                val handle = type.getMethod("getHandle")
                val getter = handle.returnType.getMethod("getAbsorptionHearts")
                diagnostics.playerPlaceholder("absorption", "Using the legacy player handle on this server.")
                return { player -> (getter.invoke(handle.invoke(player)) as Number).toDouble() }
            } catch (_: NoSuchMethodException) {
                diagnostics.playerPlaceholder("absorption", "Absorption points are unavailable on this server.")
                return { null }
            }
        }
    }

    fun read(player: Player): Double? =
        if (bukkit) player.absorptionAmount else legacy.get(player.javaClass)(player)
}
