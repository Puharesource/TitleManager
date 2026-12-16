package dev.tarkan.titlemanager.bukkit.text

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import dev.tarkan.titlemanager.bukkit.runtime.hudTextSerializer

object ComponentSerializer {
    fun deserialize(input: String): TextComponent {
        return hudTextSerializer.deserialize(input)
    }

    fun serialize(component: Component): String {
        return hudTextSerializer.serialize(component)
    }
}